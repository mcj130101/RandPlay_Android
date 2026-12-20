package com.mcj130101.randplayer.player

import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * Fast seeking. An EXACT seek makes the decoder start at the keyframe before the target and
 * decode (and, over SMB, first download) every frame up to it, which takes seconds on files with
 * long keyframe intervals. Landing on a nearby keyframe instead starts playback almost at once.
 */

/**
 * Seeks to [target], having started from [origin]. Lands on a keyframe if there is one up to half
 * the distance (max 4 s) beyond the target in the direction of travel, so a skip never goes the
 * wrong way and never overshoots by much; otherwise seeks exactly.
 */
@OptIn(UnstableApi::class)
fun ExoPlayer.seekDirectional(target: Long, origin: Long) {
    if (!PlaybackTuning.optimized) { setSeekParameters(SeekParameters.EXACT); seekTo(target); return }
    val delta = target - origin
    val slackUs = (abs(delta) / 2).coerceIn(500, 4_000) * 1000
    setSeekParameters(
        when {
            delta > 0 -> SeekParameters(0, slackUs)
            delta < 0 -> SeekParameters(slackUs, 0)
            else -> SeekParameters.EXACT
        }
    )
    seekTo(target)
}

/** Seeks to the keyframe closest to [positionMs]: used when scrubbing, matching the preview frame. */
@OptIn(UnstableApi::class)
fun ExoPlayer.seekToNearestKeyframe(positionMs: Long) {
    setSeekParameters(if (PlaybackTuning.optimized) SeekParameters.CLOSEST_SYNC else SeekParameters.EXACT)
    seekTo(positionMs)
}

/**
 * The one place relative skips (buttons, double-taps, held buttons) go through.
 *
 * Skips are accumulated rather than executed one by one: each press moves [pendingTarget] from
 * the position where the burst started, and only after [debounceMs] without another press is a
 * single seek issued to the final target. Five quick +10 s presses are one seek to +50 s, so no
 * network reads or decoder work are spent on the four intermediate positions. Play/pause state
 * is untouched: the player keeps its playWhenReady across the seek.
 */
class SeekController(
    private val player: ExoPlayer,
    private val scope: CoroutineScope
) {
    /** Gap after the last press before the accumulated seek runs; 0 = seek on every press. */
    var debounceMs: Long = DEFAULT_DEBOUNCE_MS

    /** Where the pending burst will land; null when no skip is pending. Compose-observable. */
    var pendingTarget by mutableStateOf<Long?>(null)
        private set

    /** Target and accumulated offset of the latest burst (kept after it was committed). */
    var lastTarget = 0L
        private set
    var lastDelta = 0L
        private set

    private var origin = 0L
    private var job: Job? = null

    fun skip(deltaMs: Long) {
        if (deltaMs == 0L) return
        PlaybackStats.skipPresses.incrementAndGet()
        val base = pendingTarget ?: player.currentPosition.also { origin = it }
        var target = (base + deltaMs).coerceAtLeast(0)
        val dur = player.duration
        if (dur != C.TIME_UNSET && dur > 0) target = target.coerceAtMost(dur)
        pendingTarget = target
        lastTarget = target
        lastDelta = target - origin
        job?.cancel()
        if (debounceMs <= 0 || !PlaybackTuning.optimized) { commit(); return }
        job = scope.launch {
            delay(debounceMs)
            commit()
        }
    }

    /** Issues the pending seek now (e.g. when a held button is released). */
    fun commit() {
        job?.cancel()
        job = null
        val target = pendingTarget ?: return
        pendingTarget = null
        player.seekDirectional(target, origin)
    }

    /**
     * Drops a pending burst: the user started scrubbing to an absolute position, the video
     * changed, or the player is going away. Keeps an old target from landing on a new video.
     */
    fun cancel() {
        job?.cancel()
        job = null
        pendingTarget = null
    }

    companion object {
        /** Gap after the last press before the accumulated seek runs. */
        const val DEFAULT_DEBOUNCE_MS = 350L
        /** Repeat rate while a skip button is held down. */
        const val HOLD_REPEAT_MS = 200L
        /** How long a press must last before it starts repeating. */
        const val HOLD_DELAY_MS = 400L
    }
}
