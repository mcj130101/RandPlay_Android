package com.mcj130101.randplayer.player

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.exoplayer.ExoPlayer
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.data.smb.SmbReadAhead
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * "Download whole video while playing": copies the share video being played into the disk cache
 * in the background, so a seek anywhere is served from local storage.
 *
 * Playback always comes first: the download only runs while the player isn't loading (its own
 * buffer is full, or it's paused) and is cancelled the moment the player needs the network. It
 * starts at the current position (where seeks are likeliest) and then wraps round to the start;
 * parts already cached are skipped, so pausing and resuming costs nothing.
 */
@OptIn(UnstableApi::class)
class VideoPrefetcher(
    private val player: ExoPlayer,
    private val cache: () -> Cache,
    private val contextProvider: SmbContextProvider,
    private val cacheDir: File,
    /** Tells the cache how many extra bytes the current video needs (0 = none). */
    private val onAllowance: (Long) -> Unit
) : Player.Listener {

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "video-prefetch").apply { isDaemon = true } }
    /** Bumped to invalidate the running job; the worker checks it between steps. */
    private val generation = AtomicInteger()
    @Volatile private var writer: CacheWriter? = null
    @Volatile private var runningUrl: String? = null
    @Volatile private var completedUrl: String? = null

    var enabled = false
        set(value) { field = value; if (!value) onAllowance(0); update() }

    init { player.addListener(this) }

    override fun onIsLoadingChanged(isLoading: Boolean) = update()
    override fun onPlaybackStateChanged(playbackState: Int) = update()
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        pause()
        completedUrl = null
        onAllowance(0)
        update()
    }

    /** Re-evaluates whether to download; call on the player's thread (main). */
    fun update() {
        val uri = player.currentMediaItem?.localConfiguration?.uri
        val url = uri?.toString()
        val allowed = enabled && PlaybackTuning.optimized &&
            uri?.scheme.equals("smb", ignoreCase = true) &&
            player.playbackState != Player.STATE_IDLE &&
            !player.isLoading
        if (!allowed || url == null) { pause(); return }
        if (url == runningUrl || url == completedUrl) return
        val dur = player.duration
        val fraction = if (dur > 0) (player.currentPosition.toDouble() / dur).coerceIn(0.0, 1.0) else 0.0
        val gen = generation.incrementAndGet()
        runningUrl = url
        executor.execute { download(gen, url, fraction) }
    }

    private fun pause() {
        generation.incrementAndGet()
        runningUrl = null
        writer?.cancel()
        writer = null
    }

    fun release() {
        player.removeListener(this)
        pause()
        executor.shutdown()
    }

    private fun download(gen: Int, url: String, fraction: Double) {
        fun current() = gen == generation.get()
        try {
            if (!current()) return
            val ctx = contextProvider.contextForUrl(url) ?: return
            val length = SmbReadAhead.length(ctx, url)
            if (cacheDir.usableSpace < length + MIN_FREE_BYTES) {
                Log.w(TAG, "not enough free space to download ${length / MB} MB; skipping")
                return
            }
            onAllowance(length)
            val start = ((length * fraction).toLong() / MB) * MB
            val dataSource = CacheDataSource.Factory()
                .setCache(cache())
                .setUpstreamDataSourceFactory { SmbDataSource(contextProvider) }
                .createDataSource()
            // From the playback point to the end, then the beginning up to it.
            val ranges = listOf(start to C.LENGTH_UNSET.toLong(), 0L to start)
            for ((position, len) in ranges) {
                if (len == 0L) continue
                val spec = DataSpec.Builder().setUri(url).setPosition(position).setLength(len).build()
                val w = CacheWriter(dataSource, spec, null, null)
                writer = w
                if (!current()) return
                w.cache()
            }
            if (current()) {
                completedUrl = url
                Log.i(TAG, "downloaded whole video (${length / MB} MB)")
            }
        } catch (_: InterruptedIOException) {
            // Cancelled because playback needed the network, or the video changed.
        } catch (e: IOException) {
            Log.w(TAG, "background download stopped: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "background download failed", e)
        } finally {
            if (current()) { runningUrl = null; writer = null }
        }
    }

    private companion object {
        const val TAG = "RandPlayerPrefetch"
        const val MB = 1024L * 1024
        /** Leave at least this much free storage after the download. */
        const val MIN_FREE_BYTES = 512 * MB
    }
}
