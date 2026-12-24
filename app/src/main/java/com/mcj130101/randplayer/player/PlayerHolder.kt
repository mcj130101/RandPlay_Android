package com.mcj130101.randplayer.player

import android.media.audiofx.LoudnessEnhancer
import kotlin.math.roundToInt
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.data.smb.SmbReadAhead
import dagger.hilt.android.qualifiers.ApplicationContext
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.repository.VideoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the single ExoPlayer shared by [PlayerActivity] and [PlaybackService] (background
 * playback / media notification), and the disk cache for share videos.
 */
@OptIn(UnstableApi::class)
@Singleton
class PlayerHolder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val smbContextProvider: SmbContextProvider,
    private val videoRepository: VideoRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** When true, software decoders are tried before hardware ones (takes effect on re-prepare). */
    @Volatile var preferSoftwareDecoding = false

    private var player: ExoPlayer? = null

    // ---- Session (outlives PlayerActivity, e.g. while the mini player shows) --------------------

    /** Videos played before the current one in this session, for "previous". */
    val previousIds = ArrayDeque<String>()

    /** Random picks lined up to play next. */
    val upNext = MutableStateFlow<List<VideoEntity>>(emptyList())

    /** The video shown in the in-app mini player, or null when it is closed. */
    val miniPlayer = MutableStateFlow<MiniPlayerInfo?>(null)

    val current: ExoPlayer? get() = player

    /** Player screens that exist right now. They handle the end of a video themselves. */
    var openScreens = 0

    /** Called when a video ends and no player screen is there to deal with it. */
    var onEndedWithoutScreen: (() -> Unit)? = null

    /** Sleep timer set to "end of video": nothing plays after the current one. */
    var stopAtEnd = false

    // ---- Volume boost ----------------------------------------------------------------------------

    private var enhancer: LoudnessEnhancer? = null

    /** 0..1 for up to +10 dB. Lives here so it carries on when the player screen closes. */
    var volumeBoost = 0f
        set(value) {
            field = value
            applyBoost()
        }

    private fun applyBoost() {
        val p = player ?: return
        if (enhancer == null) {
            if (volumeBoost <= 0f) return
            enhancer = runCatching { LoudnessEnhancer(p.audioSessionId) }.getOrNull()
        }
        enhancer?.runCatching {
            setTargetGain((volumeBoost * 1000).roundToInt())
            enabled = volumeBoost > 0f
        }
    }

    private fun releaseEnhancer() {
        enhancer?.release()
        enhancer = null
    }

    // ---- Disk cache ------------------------------------------------------------------------------

    @Volatile private var cacheLimitBytes = DEFAULT_CACHE_MB * MB
    /** Extra room for the video being downloaded in full, on top of the user's cache size. */
    @Volatile private var prefetchAllowance = 0L
    private val evictor = AdjustableLruEvictor(cacheLimitBytes)
    @Volatile private var cacheInstance: SimpleCache? = null

    private val cacheFolder = File(context.cacheDir, "video-cache")

    @Volatile private var prefetchEnabled = false
    private var prefetcher: VideoPrefetcher? = null

    /**
     * Recently played parts of share videos (LRU, size from settings). Seeking back to, or
     * re-opening, something already watched reads it from here instead of the network. Created
     * on first use and kept for the process: only one SimpleCache may use a directory.
     */
    private fun cache(): SimpleCache = cacheInstance ?: synchronized(this) {
        cacheInstance ?: SimpleCache(
            cacheFolder, evictor, StandaloneDatabaseProvider(context)
        ).also { cacheInstance = it }
    }

    /** The cache to read share videos through right now, or null to read the share directly. */
    private fun activeCache(): Cache? =
        if (PlaybackTuning.optimized && (cacheLimitBytes > 0 || prefetchEnabled)) cache() else null

    private fun applyEvictorLimit() {
        evictor.maxBytes = cacheLimitBytes + prefetchAllowance
        // Shrinking: evict now (blocking, so off the main thread).
        cacheInstance?.let { c -> Thread { evictor.trim(c) }.apply { isDaemon = true }.start() }
    }

    /** "Download whole video while playing" setting. Call on the main thread. */
    fun setDownloadWhilePlaying(enabled: Boolean) {
        if (prefetchEnabled == enabled) return
        prefetchEnabled = enabled
        prefetcher?.enabled = enabled
    }

    /**
     * Parts of [key] (the video's URI) that are on disk, as start..end fractions of the file, for
     * drawing on the seek bar. Blocking: call off the main thread.
     */
    fun cachedRanges(key: String): List<Pair<Float, Float>> {
        val c = cacheInstance ?: return emptyList()
        val length = ContentMetadata.getContentLength(c.getContentMetadata(key))
        if (length <= 0) return emptyList()
        val out = ArrayList<Pair<Float, Float>>()
        for (span in c.getCachedSpans(key)) {
            if (!span.isCached) continue
            val s = span.position.toFloat() / length
            val e = (span.position + span.length).toFloat() / length
            val last = out.lastOrNull()
            if (last != null && s - last.second < 0.002f) out[out.lastIndex] = last.first to maxOf(last.second, e)
            else out += s to e
        }
        return out
    }

    /** Applies the cache size setting; 0 turns the cache off and frees its disk space. */
    suspend fun setCacheLimitMb(mb: Int) {
        val bytes = mb.coerceAtLeast(0) * MB
        if (bytes == cacheLimitBytes) return
        cacheLimitBytes = bytes
        evictor.maxBytes = bytes + prefetchAllowance
        withContext(Dispatchers.IO) {
            val c = existingCache() ?: return@withContext
            if (bytes == 0L && !prefetchEnabled) clear(c) else evictor.trim(c)
        }
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) { existingCache()?.let(::clear); Unit }

    /** The cache if it holds anything, including files left by an earlier run of the app. */
    private fun existingCache(): SimpleCache? =
        cacheInstance ?: if (cacheFolder.walk().any { it.extension == "exo" }) cache() else null

    /** Disk space used by the cache, in bytes (0 if it was never opened). */
    fun cacheUsedBytes(): Long = cacheInstance?.cacheSpace ?: 0L

    private fun clear(c: SimpleCache) {
        c.keys.toList().forEach { key -> runCatching { c.removeResource(key) } }
    }

    // ---- Player ----------------------------------------------------------------------------------

    fun get(): ExoPlayer = player ?: create().also { player = it }

    private fun create(): ExoPlayer {
        val codecSelector = MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
            val infos = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
            if (preferSoftwareDecoding) infos.sortedBy { !it.softwareOnly } else infos
        }
        val renderers = DefaultRenderersFactory(context)
            .setMediaCodecSelector(codecSelector)
            // If the preferred decoder fails to initialise, try the next one instead of erroring.
            .setEnableDecoderFallback(true)
            // Apply playback speed through the platform AudioTrack instead of software
            // time-stretching: much cheaper at 1.5x-4x, leaving CPU for the video decoder.
            .setEnableAudioTrackPlaybackParams(true)

        // Network shares: start (and resume after a seek) with only 0.5 s buffered, but keep up to
        // 60 s ahead to ride out Wi-Fi dips. The 30 s back buffer makes rewinds instant: they are
        // served from memory instead of re-reading the file.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 500, 1_500)
            .setBackBuffer(30_000, /* retainBackBufferFromKeyframe = */ true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val mediaSources = DefaultMediaSourceFactory(
            SmbDataSource.Factory(context, smbContextProvider, ::activeCache, PlaybackStats)
        )
            // Ride out Wi-Fi drops / server hiccups: retry a failed read up to 6 times (with
            // growing delays, up to 5 s each) before showing an error.
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(NETWORK_RETRIES))

        return ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(mediaSources)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .also { p ->
                p.addAnalyticsListener(PlaybackStats)
                p.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (!isPlaying) saveProgress(p)
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED && openScreens == 0) onEndedWithoutScreen?.invoke()
                    }

                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        releaseEnhancer()
                        applyBoost()
                    }
                })
                prefetcher = VideoPrefetcher(
                    player = p,
                    cache = ::cache,
                    contextProvider = smbContextProvider,
                    cacheDir = context.cacheDir,
                    onAllowance = { bytes -> prefetchAllowance = bytes; applyEvictorLimit() }
                ).also { it.enabled = prefetchEnabled }
            }
    }

    /** Keeps the resume position up to date without the player screen: mini player, notification, background. */
    private fun saveProgress(p: ExoPlayer) {
        val id = p.currentMediaItem?.mediaId?.takeIf { it.isNotEmpty() } ?: return
        val duration = p.duration.takeIf { it > 0 } ?: return
        val position = p.currentPosition
        val resumeAt = if (position > duration - 15_000) 0 else position
        scope.launch { videoRepository.updatePlaybackPosition(id, resumeAt, duration) }
    }

    fun release() {
        player?.let(::saveProgress)
        releaseEnhancer()
        volumeBoost = 0f
        stopAtEnd = false
        miniPlayer.value = null
        previousIds.clear()
        upNext.value = emptyList()
        prefetcher?.release()
        prefetcher = null
        player?.release()
        player = null
        // Nothing is playing any more: don't keep file handles open on the server.
        SmbReadAhead.releaseIdleHandles()
    }

    private companion object {
        const val MB = 1024L * 1024
        const val DEFAULT_CACHE_MB = 512L
        const val NETWORK_RETRIES = 6
    }
}

/** What the in-app mini player shows; [videoId] is null for a file opened from another app. */
data class MiniPlayerInfo(val videoId: String?, val title: String, val uri: String? = null)
