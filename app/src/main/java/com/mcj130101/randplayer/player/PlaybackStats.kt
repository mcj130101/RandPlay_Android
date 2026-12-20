package com.mcj130101.randplayer.player

import android.os.Debug
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.mcj130101.randplayer.data.smb.SmbReadAhead
import java.util.concurrent.atomic.AtomicLong

/**
 * Switches for the streaming optimisations. Normally all on; turning [optimized] off brings back
 * the old behaviour (exact seeks, one seek per skip press, a new SMB handle per seek, no disk
 * cache) so before/after can be measured on the same device, share and file.
 * The load-control buffers can't change on a live player and stay on either way.
 */
object PlaybackTuning {
    @Volatile var optimized = true
        set(value) { field = value; SmbReadAhead.pooling = value }
}

/**
 * Measurements for the performance panel (Video info) and the "RandPlayerPerf" Logcat tag.
 * Everything counts from the last [reset].
 *
 * Seek time = from the seek call until the first frame at the new position is rendered (or the
 * player is READY, for files without video), which is what the user perceives.
 */
@OptIn(UnstableApi::class)
object PlaybackStats : AnalyticsListener, CacheDataSource.EventListener {
    private const val TAG = "RandPlayerPerf"

    val skipPresses = AtomicLong()
    private val seeks = AtomicLong()
    private val seeksCompleted = AtomicLong()
    private val seekTotalMs = AtomicLong()
    @Volatile private var lastSeekMs = 0L
    @Volatile private var maxSeekMs = 0L
    @Volatile private var seekStartedAt = 0L // elapsedRealtime; 0 = none pending
    private val rebuffers = AtomicLong()
    private val droppedFrames = AtomicLong()
    private val cachedBytes = AtomicLong()
    @Volatile private var lastState = Player.STATE_IDLE

    @Volatile private var resetAt = SystemClock.elapsedRealtime()
    @Volatile private var cpuAtReset = Process.getElapsedCpuTime()

    fun reset() {
        listOf(skipPresses, seeks, seeksCompleted, seekTotalMs, rebuffers, droppedFrames, cachedBytes).forEach { it.set(0) }
        lastSeekMs = 0; maxSeekMs = 0; seekStartedAt = 0
        SmbReadAhead.Stats.reset()
        resetAt = SystemClock.elapsedRealtime()
        cpuAtReset = Process.getElapsedCpuTime()
    }

    // ---- Player events -----------------------------------------------------------------------

    override fun onPositionDiscontinuity(
        eventTime: AnalyticsListener.EventTime,
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
            seeks.incrementAndGet()
            seekStartedAt = SystemClock.elapsedRealtime()
        }
    }

    override fun onRenderedFirstFrame(eventTime: AnalyticsListener.EventTime, output: Any, renderTimeMs: Long) =
        finishSeek()

    override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
        if (state == Player.STATE_BUFFERING && lastState == Player.STATE_READY && seekStartedAt == 0L) {
            rebuffers.incrementAndGet()
        }
        // Audio-only files never render a frame; a READY after the seek is the end of it.
        if (state == Player.STATE_READY && !hasVideo) finishSeek()
        lastState = state
    }

    @Volatile private var hasVideo = true

    /** Name of the video decoder in use, to verify hardware decoding (c2.android / OMX.google = software). */
    @Volatile var videoDecoder: String? = null
        private set

    override fun onVideoDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long
    ) {
        videoDecoder = decoderName
        Log.i(TAG, "video decoder: $decoderName (init ${initializationDurationMs} ms)")
    }

    override fun onTracksChanged(eventTime: AnalyticsListener.EventTime, tracks: Tracks) {
        if (!tracks.isEmpty) hasVideo = tracks.containsType(C.TRACK_TYPE_VIDEO)
    }

    override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, count: Int, elapsedMs: Long) {
        droppedFrames.addAndGet(count.toLong())
    }

    private fun finishSeek() {
        val started = seekStartedAt
        if (started == 0L) return
        seekStartedAt = 0
        val ms = SystemClock.elapsedRealtime() - started
        lastSeekMs = ms
        if (ms > maxSeekMs) maxSeekMs = ms
        val n = seeksCompleted.incrementAndGet()
        val total = seekTotalMs.addAndGet(ms)
        Log.i(TAG, "seek #$n: ${ms} ms (avg ${total / n} ms, optimised=${PlaybackTuning.optimized})")
    }

    // ---- Cache events ------------------------------------------------------------------------

    override fun onCachedBytesRead(cacheSizeBytes: Long, cachedBytesRead: Long) {
        cachedBytes.addAndGet(cachedBytesRead)
    }

    override fun onCacheIgnored(reason: Int) {
        Log.w(TAG, "disk cache bypassed (reason $reason): reading the share directly")
    }

    // ---- Snapshot ----------------------------------------------------------------------------

    class Snapshot(
        val optimized: Boolean,
        val skipPresses: Long,
        val seeks: Long,
        val lastSeekMs: Long,
        val avgSeekMs: Long,
        val maxSeekMs: Long,
        val rebuffers: Long,
        val droppedFrames: Long,
        val smbHandlesOpened: Long,
        val smbHandlesReused: Long,
        val smbReadRequests: Long,
        val networkBytes: Long,
        val cacheBytes: Long,
        val cacheHitPercent: Int,
        val diskCacheBytes: Long,
        val javaHeapBytes: Long,
        val nativeHeapBytes: Long,
        val cpuPercent: Int,
        val elapsedSeconds: Long
    )

    fun snapshot(diskCacheBytes: Long): Snapshot {
        val net = SmbReadAhead.Stats.bytesRead.get()
        val cached = cachedBytes.get()
        val now = SystemClock.elapsedRealtime()
        val wall = (now - resetAt).coerceAtLeast(1)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val cpu = ((Process.getElapsedCpuTime() - cpuAtReset) * 100 / (wall * cores)).toInt()
        val rt = Runtime.getRuntime()
        val done = seeksCompleted.get()
        return Snapshot(
            optimized = PlaybackTuning.optimized,
            skipPresses = skipPresses.get(),
            seeks = seeks.get(),
            lastSeekMs = lastSeekMs,
            avgSeekMs = if (done > 0) seekTotalMs.get() / done else 0,
            maxSeekMs = maxSeekMs,
            rebuffers = rebuffers.get(),
            droppedFrames = droppedFrames.get(),
            smbHandlesOpened = SmbReadAhead.Stats.handlesOpened.get(),
            smbHandlesReused = SmbReadAhead.Stats.handlesReused.get(),
            smbReadRequests = SmbReadAhead.Stats.readRequests.get(),
            networkBytes = net,
            cacheBytes = cached,
            cacheHitPercent = if (net + cached > 0) (cached * 100 / (net + cached)).toInt() else 0,
            diskCacheBytes = diskCacheBytes,
            javaHeapBytes = rt.totalMemory() - rt.freeMemory(),
            nativeHeapBytes = Debug.getNativeHeapAllocatedSize(),
            cpuPercent = cpu,
            elapsedSeconds = wall / 1000
        )
    }
}
