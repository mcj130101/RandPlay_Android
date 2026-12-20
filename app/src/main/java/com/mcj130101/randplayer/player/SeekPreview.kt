package com.mcj130101.randplayer.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.data.smb.SmbMediaDataSource
import com.mcj130101.randplayer.playback.PlaybackSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Frames for the seek-bar preview of one video. Keeps a single MediaMetadataRetriever open for
 * the whole video (opening one over SMB costs several round-trips), extracts small frames at the
 * nearest keyframe, and caches them per [BUCKET_MS] bucket.
 *
 * Requests run one at a time on a private thread (the retriever isn't thread-safe). While the
 * user drags, only the latest request matters: queued ones that were superseded return null
 * without touching the file.
 */
class SeekPreview private constructor(private val open: (MediaMetadataRetriever) -> AutoCloseable?) {

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "seek-preview").apply { isDaemon = true } }
    private val dispatcher = executor.asCoroutineDispatcher()
    private val latest = AtomicLong(-1)
    @Volatile private var closed = false

    // Only touched on the executor thread.
    private var retriever: MediaMetadataRetriever? = null
    private var dataSource: AutoCloseable? = null
    @Volatile private var failed = false

    /** False once the file turned out not to support frame extraction. */
    val usable: Boolean get() = !closed && !failed
    private val cache = object : LinkedHashMap<Long, Bitmap>(MAX_FRAMES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Bitmap>?) = size > MAX_FRAMES
    }

    /** Frame near [positionMs], or null if it isn't available (or a newer request replaced it). */
    suspend fun frameAt(positionMs: Long): Bitmap? {
        if (closed) return null
        val bucket = positionMs / BUCKET_MS
        latest.set(bucket)
        return withContext(dispatcher) {
            cache[bucket]?.let { return@withContext it }
            if (closed || failed || latest.get() != bucket) return@withContext null
            extract(bucket)?.also { cache[bucket] = it }
        }
    }

    private fun extract(bucket: Long): Bitmap? = try {
        val r = retriever ?: MediaMetadataRetriever().also {
            retriever = it
            dataSource = open(it)
        }
        val atUs = (bucket * BUCKET_MS + BUCKET_MS / 2) * 1000
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            r.getScaledFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, WIDTH, WIDTH * 9 / 16)
        } else {
            r.getFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let {
                Bitmap.createScaledBitmap(it, WIDTH, WIDTH * it.height / it.width.coerceAtLeast(1), true)
            }
        }
    } catch (e: Exception) {
        // Unsupported container / unreachable file: stop trying for this video.
        failed = true
        null
    }

    fun close() {
        closed = true
        executor.execute {
            runCatching { retriever?.release() }
            runCatching { dataSource?.close() }
            retriever = null
            dataSource = null
            cache.clear()
        }
        executor.shutdown()
    }

    @Singleton
    class Factory @Inject constructor(
        @param:ApplicationContext private val context: Context,
        private val smbContextProvider: SmbContextProvider
    ) {
        fun forSource(source: PlaybackSource): SeekPreview = when (source) {
            is PlaybackSource.Smb -> {
                val ctx = smbContextProvider.contextForSource(source.source)
                SeekPreview { r -> SmbMediaDataSource(ctx, source.smbUrl).also { r.setDataSource(it) } }
            }
            is PlaybackSource.Local -> forUri(source.uri)!!
        }

        /** Null for streams we can't random-access cheaply (http from other apps). */
        fun forUri(uri: Uri): SeekPreview? = when (uri.scheme?.lowercase()) {
            "content", "file" -> SeekPreview { r -> r.setDataSource(context, uri); null }
            else -> null
        }
    }

    companion object {
        /** Frames are cached per 5 s of video; finer than this isn't visible at preview size. */
        const val BUCKET_MS = 5_000L
        private const val WIDTH = 256
        private const val MAX_FRAMES = 60
    }
}
