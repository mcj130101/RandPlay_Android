@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.mcj130101.randplayer.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.DefaultTrackNameProvider
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.playback.PlayError
import com.mcj130101.randplayer.ui.components.playErrorMessage
import com.mcj130101.randplayer.ui.theme.LocalAccentColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class Panel { NONE, AUDIO, SUBTITLES, SPEED, MORE, INFO, BUTTONS }
private enum class DragMode { NONE, SEEK, BRIGHTNESS, VOLUME, ZOOM, SWITCH }

/** Fit / Crop / Stretch, mapped to AspectRatioFrameLayout resize modes. */
@OptIn(UnstableApi::class)
internal enum class ScaleMode(val resizeMode: Int, val label: Int) {
    FIT(AspectRatioFrameLayout.RESIZE_MODE_FIT, R.string.player_scale_fit),
    CROP(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, R.string.player_scale_crop),
    STRETCH(AspectRatioFrameLayout.RESIZE_MODE_FILL, R.string.player_scale_stretch)
}

/** Speed while the screen is pressed and held. */
private const val HOLD_SPEED = 2f

/** Controls hide after this long without a touch; sooner right after pressing play. */
private const val HIDE_DELAY_MS = 3500L
private const val HIDE_AFTER_PLAY_MS = 1200L
/** Below this width the player controls use their compact (portrait phone) layout. */
private val COMPACT_WIDTH = 480.dp

/** The up-next card shows this long before the end of a video. */
private const val UP_NEXT_LEAD_MS = 12_000L

/** Scrubbing gives a light tick each time it crosses one of these. */
private const val SCRUB_TICK_MS = 10_000L

internal fun formatSpeed(speed: Float): String = plainSpeed(speed) + "×"

private fun rewindIcon(stepSeconds: Int): ImageVector = when (stepSeconds) {
    5 -> Icons.Rounded.Replay5; 10 -> Icons.Rounded.Replay10; 30 -> Icons.Rounded.Replay30; else -> Icons.Rounded.FastRewind
}

private fun forwardIcon(stepSeconds: Int): ImageVector = when (stepSeconds) {
    5 -> Icons.Rounded.Forward5; 10 -> Icons.Rounded.Forward10; 30 -> Icons.Rounded.Forward30; else -> Icons.Rounded.FastForward
}

internal val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f, 4f)
internal val SUB_SIZES = listOf(0.75f, 1f, 1.3f, 1.6f)
internal val SLEEP_OPTIONS = listOf(0, 15, 30, 45, 60, -1) // minutes; -1 = end of video

/**
 * Gesture feedback. [side]: -1 = left level meter (brightness), 1 = right level meter (volume),
 * 0 = pill in the middle. [boostFrom]: where volume boost starts on the meter.
 */
private class GestureFeedback(
    val icon: ImageVector?,
    val text: String,
    val level: Float? = null,
    val side: Int = 0,
    val boostFrom: Float? = null
)

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    inPip: Boolean,
    orientationMode: OrientationMode,
    onOrientationModeChange: (OrientationMode) -> Unit,
    onEnterPip: () -> Unit,
    onBack: () -> Unit,
    onShowInFolder: (sourceId: String, folder: String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as Activity
    val view = LocalView.current
    val accent = LocalAccentColor.current
    val scope = rememberCoroutineScope()
    val player = viewModel.player as ExoPlayer
    val ui by viewModel.state.collectAsStateLifecycleAware()
    val settings by viewModel.settings.collectAsStateLifecycleAware()
    val upNext by viewModel.upNext.collectAsStateLifecycleAware()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT

    // ---- Player state mirrored into Compose --------------------------------------
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var playbackState by remember { mutableIntStateOf(player.playbackState) }
    var duration by remember { mutableLongStateOf(0L) }
    var position by remember { mutableLongStateOf(0L) }
    var buffered by remember { mutableLongStateOf(0L) }
    var tracks by remember { mutableStateOf(player.currentTracks) }
    var playerError by remember { mutableStateOf<PlaybackException?>(null) }
    var speed by remember { mutableFloatStateOf(player.playbackParameters.speed) }
    var repeatOne by remember { mutableStateOf(player.repeatMode == Player.REPEAT_MODE_ONE) }
    var videoSize by remember { mutableStateOf(player.videoSize) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                if (state == Player.STATE_READY) duration = player.duration.coerceAtLeast(0)
            }
            override fun onTracksChanged(t: Tracks) { tracks = t }
            override fun onPlayerError(error: PlaybackException) { playerError = error }
            override fun onPlaybackParametersChanged(p: PlaybackParameters) { speed = p.speed }
            override fun onRepeatModeChanged(mode: Int) { repeatOne = mode == Player.REPEAT_MODE_ONE }
            override fun onVideoSizeChanged(size: VideoSize) { videoSize = size }
            override fun onMediaItemTransition(item: androidx.media3.common.MediaItem?, reason: Int) {
                playerError = null
                duration = 0
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // ---- UI state ------------------------------------------------------------------
    var controlsVisible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(Panel.NONE) }
    var queueOpen by remember { mutableStateOf(false) }
    var scaleMode by remember { mutableStateOf(ScaleMode.FIT) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var feedback by remember { mutableStateOf<GestureFeedback?>(null) }
    var scrubPosition by remember { mutableStateOf<Long?>(null) }
    var fineScrub by remember { mutableStateOf(false) }
    var interaction by remember { mutableIntStateOf(0) }
    var hideDelay by remember { mutableLongStateOf(HIDE_DELAY_MS) }
    var subtitleScale by remember { mutableFloatStateOf(1f) }
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var sleepEndsAt by remember { mutableLongStateOf(0L) }
    var boost by remember { mutableFloatStateOf(0f) } // 0..1 => +0..+100 %
    var seekFlash by remember { mutableStateOf<SeekFlash?>(null) }
    var seekFlashMark by remember { mutableLongStateOf(0L) }
    /** Up / down swipe for next / previous video in progress: signed progress, ±1 = far enough. */
    var switchProgress by remember { mutableFloatStateOf(0f) }
    var upNextDismissedFor by remember { mutableStateOf<String?>(null) }
    val seeker = remember(player) { SeekController(player, scope) }
    seeker.debounceMs = settings.skipDebounceMs.toLong()
    /** Quick mute: silences the player only (system volume and boost are left alone). */
    var muted by remember(player) { mutableStateOf(player.volume == 0f) }
    // A pending skip belongs to the video it was made on: drop it when the video changes or the
    // screen goes away, so it can't land on the next video.
    DisposableEffect(player, seeker) {
        val l = object : Player.Listener {
            override fun onMediaItemTransition(item: androidx.media3.common.MediaItem?, reason: Int) = seeker.cancel()
            override fun onVolumeChanged(volume: Float) { muted = volume == 0f }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); seeker.cancel() }
    }

    // Brightness and volume boost from last time.
    LaunchedEffect(Unit) {
        val s = viewModel.loadedSettings()
        if (s.playerBrightness >= 0f) {
            activity.window.attributes = activity.window.attributes.apply { screenBrightness = s.playerBrightness.coerceIn(0.01f, 1f) }
        }
        boost = s.playerVolumeBoost
    }
    LaunchedEffect(boost) {
        delay(800)
        if (boost != settings.playerVolumeBoost) viewModel.updatePlayerSetting { updatePlayerVolumeBoost(boost) }
    }

    /** All relative skips go through [seeker]: bursts of presses become one seek. */
    fun skip(deltaMs: Long, flash: Boolean) {
        seeker.skip(deltaMs)
        val d = seeker.lastDelta
        if (flash) {
            seekFlash = SeekFlash(forward = d >= 0, text = "${if (d >= 0) "+" else "−"}${abs(d) / 1000}s", time = formatTime(seeker.lastTarget))
            val mark = System.nanoTime().also { seekFlashMark = it }
            scope.launch { delay(seeker.debounceMs + 450); if (seekFlashMark == mark) seekFlash = null }
        }
    }
    /** Speed to restore when a press-and-hold 2x ends; non-null while holding. */
    var holdSpeedFrom by remember { mutableStateOf<Float?>(null) }

    fun poke() { interaction++; hideDelay = HIDE_DELAY_MS; controlsVisible = true }

    /** Scrub preview position; ticks lightly every [SCRUB_TICK_MS]. */
    fun scrubTo(target: Long) {
        val old = scrubPosition
        if (old != null && old / SCRUB_TICK_MS != target / SCRUB_TICK_MS) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        scrubPosition = target
    }

    fun showFeedback(fb: GestureFeedback, forMs: Long) {
        feedback = fb
        scope.launch { delay(forMs); if (feedback === fb) feedback = null }
    }

    fun toggleMute() {
        val mute = !muted
        player.volume = if (mute) 0f else 1f
        muted = mute
        showFeedback(
            GestureFeedback(if (mute) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, context.getString(if (mute) R.string.player_muted else R.string.player_unmuted)),
            700
        )
    }

    // Seek-bar preview frame while scrubbing (one request per 5 s bucket, latest wins).
    var previewFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    val previewBucket = scrubPosition?.let { it / SeekPreview.BUCKET_MS }
    LaunchedEffect(previewBucket, ui.video?.id) {
        val target = scrubPosition
        if (target == null) { previewFrame = null; return@LaunchedEffect }
        viewModel.previewFrame(target)?.let { previewFrame = it.asImageBitmap() }
    }

    // Ambient mode: a blurred recent frame behind the picture (only where there are bars).
    val ambientOn = settings.playerAmbientMode && AMBIENT_SUPPORTED && scaleMode == ScaleMode.FIT && zoom <= 1.01f
    var ambientFrame by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(ambientOn, ui.video?.id) {
        ambientFrame = null
        if (!ambientOn) return@LaunchedEffect
        delay(1500)
        while (isActive) {
            if (scrubPosition == null && viewModel.canPreviewFrames) {
                viewModel.previewFrame(player.currentPosition)?.let { ambientFrame = it }
            }
            delay(5000)
        }
    }

    // Downloaded parts of a network video, shown on the seek bar (cheap; once a second).
    var cachedRanges by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    LaunchedEffect(ui.video?.id) {
        cachedRanges = emptyList()
        while (isActive) {
            if (controlsVisible) cachedRanges = viewModel.cachedRanges()
            delay(1000)
        }
    }

    // Poll position (cheap) while visible.
    LaunchedEffect(player) {
        while (isActive) {
            if (scrubPosition == null) position = player.currentPosition
            buffered = player.bufferedPosition
            if (duration <= 0 && player.duration > 0) duration = player.duration
            delay(if (controlsVisible) 200 else 500)
        }
    }

    // Periodically persist resume position.
    LaunchedEffect(player, ui.video?.id) {
        while (isActive) { delay(10_000); if (player.isPlaying) viewModel.saveProgress() }
    }

    // Auto-hide controls.
    LaunchedEffect(controlsVisible, isPlaying, interaction, panel, locked, queueOpen) {
        if (controlsVisible && isPlaying && panel == Panel.NONE && !queueOpen) {
            delay(if (locked) 1500 else hideDelay)
            controlsVisible = false
        }
    }

    // Resume hint disappears on its own.
    LaunchedEffect(ui.resumedFromMs) {
        if (ui.resumedFromMs != null) { delay(7000); viewModel.clearResumeHint() }
    }

    // Sleep timer.
    LaunchedEffect(sleepMinutes) { viewModel.stopAtEnd = sleepMinutes == -1 }
    LaunchedEffect(sleepEndsAt, sleepMinutes) {
        if (sleepMinutes > 0 && sleepEndsAt > 0) {
            delay((sleepEndsAt - System.currentTimeMillis()).coerceAtLeast(0))
            player.pause(); sleepMinutes = 0; sleepEndsAt = 0
        }
    }

    // Volume boost through LoudnessEnhancer on the player's audio session.
    val enhancer = remember(player.audioSessionId) {
        runCatching { LoudnessEnhancer(player.audioSessionId) }.getOrNull()
    }
    LaunchedEffect(boost, enhancer) {
        enhancer?.runCatching {
            setTargetGain((boost * 1000).roundToInt()) // up to +10 dB
            enabled = boost > 0f
        }
    }
    DisposableEffect(enhancer) { onDispose { enhancer?.release() } }

    BackHandler(enabled = panel != Panel.NONE || locked || queueOpen) {
        when {
            panel != Panel.NONE -> panel = if (panel == Panel.BUTTONS || panel == Panel.INFO) Panel.MORE else Panel.NONE
            queueOpen -> queueOpen = false
            else -> poke()
        }
    }

    val trackNames = remember { DefaultTrackNameProvider(context.resources) }
    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.addExternalSubtitle(uri, displayName(context, uri))
    }
    val hidden = settings.playerHiddenButtons
    fun shown(b: PlayerButton) = b.name !in hidden

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // ---- Ambient background ------------------------------------------------------
        if (ambientOn && !inPip) AmbientBackground(ambientFrame, Modifier.fillMaxSize())

        // ---- Video surface --------------------------------------------------------
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setKeepContentOnPlayerReset(true)
                    this.player = player
                }
            },
            update = { v ->
                v.player = player
                v.resizeMode = scaleMode.resizeMode
                // Transparent around the picture so the ambient background shows in the bars.
                val bg = if (ambientOn) android.graphics.Color.TRANSPARENT else android.graphics.Color.BLACK
                v.setBackgroundColor(bg)
                v.setShutterBackgroundColor(bg)
                v.subtitleView?.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subtitleScale)
                v.subtitleView?.setApplyEmbeddedStyles(true)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom; scaleY = zoom
                    translationX = pan.x; translationY = pan.y
                }
        )

        if (!inPip) {
            // ---- Gesture layer ----------------------------------------------------
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val slop = with(LocalDensity.current) { 16.dp.toPx() }
                val swipeVideos = settings.playerSwipeVideos

                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(locked, settings.seekStepSeconds) {
                            detectTapGestures(
                                onTap = {
                                    when {
                                        queueOpen -> queueOpen = false
                                        controlsVisible -> controlsVisible = false
                                        else -> poke()
                                    }
                                },
                                onPress = {
                                    tryAwaitRelease()
                                    // Releasing after a long-press ends the temporary 2x.
                                    holdSpeedFrom?.let { player.setPlaybackSpeed(it); holdSpeedFrom = null }
                                },
                                onLongPress = {
                                    if (!locked && player.isPlaying && holdSpeedFrom == null) {
                                        holdSpeedFrom = player.playbackParameters.speed
                                        player.setPlaybackSpeed(HOLD_SPEED)
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        controlsVisible = false
                                    }
                                },
                                onDoubleTap = { offset ->
                                    if (locked) { poke(); return@detectTapGestures }
                                    val step = settings.seekStepSeconds * 1000L
                                    // Read here, not outside: the width changes when the screen rotates.
                                    val widthPx = size.width.toFloat()
                                    when {
                                        offset.x < widthPx * 0.35f -> skip(-step, flash = true)
                                        offset.x > widthPx * 0.65f -> skip(step, flash = true)
                                        else -> {
                                            val wasPlaying = player.isPlaying
                                            if (wasPlaying) player.pause() else player.play()
                                            showFeedback(GestureFeedback(if (wasPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, ""), 650)
                                        }
                                    }
                                }
                            )
                        }
                        .pointerInput(locked, swipeVideos, ui.canRollNext) {
                            if (locked) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val widthPx = size.width.toFloat()
                                val heightPx = size.height.toFloat()
                                // Ignore drags starting in system-gesture edge areas.
                                val edge = heightPx * 0.06f
                                val fromEdge = down.position.y < edge || down.position.y > heightPx - edge
                                var mode = DragMode.NONE
                                var dx = 0f
                                var dy = 0f
                                val seekStart = player.currentPosition
                                val dur = player.duration.takeIf { it > 0 } ?: 0L
                                val seekSpan = (dur * 0.2).toLong().coerceIn(60_000L, 300_000L)
                                // With preview frames the picture comes from the thumbnails, so the
                                // stream is only seeked once, on release. Otherwise preview by seeking.
                                val liveSeek = !viewModel.canPreviewFrames
                                var lastLiveSeek = 0L
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
                                val startVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) / maxVol
                                // Boost sits on top of full volume; below that, adding it would make the sound jump.
                                val boostInLevel = startVol >= 1f
                                var volLevel = if (boostInLevel) startVol + boost else startVol
                                var bright = activity.window.attributes.screenBrightness.let { if (it < 0) systemBrightness(context) else it }
                                // Middle strip: up / down for next / previous video (when on).
                                val inMiddle = swipeVideos && down.position.x in widthPx * 0.35f..widthPx * 0.65f

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (holdSpeedFrom != null) continue
                                    if (pressed.size >= 2) {
                                        mode = DragMode.ZOOM
                                        switchProgress = 0f
                                        zoom = (zoom * event.calculateZoom()).coerceIn(0.5f, 5f)
                                        pan = if (zoom <= 1.01f) Offset.Zero else pan + event.calculatePan()
                                        feedback = GestureFeedback(Icons.Rounded.AspectRatio, "${(zoom * 100).roundToInt()}%")
                                        event.changes.forEach { it.consume() }
                                        continue
                                    }
                                    if (fromEdge || mode == DragMode.ZOOM) continue
                                    val change = event.changes.first()
                                    val delta = change.positionChange()
                                    if (mode == DragMode.NONE) {
                                        dx += delta.x; dy += delta.y
                                        if (abs(dx) > slop || abs(dy) > slop) {
                                            mode = when {
                                                abs(dx) > abs(dy) -> if (dur > 0) DragMode.SEEK else DragMode.NONE
                                                inMiddle -> DragMode.SWITCH
                                                down.position.x < widthPx / 2 -> DragMode.BRIGHTNESS
                                                else -> DragMode.VOLUME
                                            }
                                            if (mode == DragMode.SEEK) {
                                                seeker.cancel()
                                                player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                                                poke() // show the seek bar + preview bubble
                                            }
                                        }
                                        continue
                                    }
                                    change.consume()
                                    when (mode) {
                                        DragMode.SEEK -> {
                                            dx += delta.x
                                            val target = (seekStart + (dx / widthPx * seekSpan).toLong()).coerceIn(0, dur)
                                            scrubTo(target)
                                            interaction++
                                            val diff = target - seekStart
                                            feedback = GestureFeedback(null, "${if (diff >= 0) "+" else "−"}${formatTime(abs(diff))}")
                                            if (liveSeek) {
                                                val now = System.currentTimeMillis()
                                                if (now - lastLiveSeek > 250) { player.seekTo(target); lastLiveSeek = now }
                                            }
                                        }
                                        DragMode.SWITCH -> {
                                            dy += delta.y
                                            val p = (-dy / (heightPx * 0.18f)).coerceIn(-1.3f, 1.3f)
                                            if (abs(p) >= 1f && abs(switchProgress) < 1f) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                            switchProgress = p
                                        }
                                        DragMode.BRIGHTNESS -> {
                                            bright = (bright - delta.y / (heightPx * 0.7f)).coerceIn(0.01f, 1f)
                                            activity.window.attributes = activity.window.attributes.apply { screenBrightness = bright }
                                            feedback = GestureFeedback(Icons.Rounded.LightMode, "${(bright * 100).roundToInt()}%", bright, side = -1)
                                        }
                                        DragMode.VOLUME -> {
                                            // 0..1 = system volume, 1..2 = boost (+0..+100 %)
                                            val before = volLevel
                                            volLevel = (volLevel - delta.y / (heightPx * 0.7f)).coerceIn(0f, 2f)
                                            if ((before < 1f) != (volLevel < 1f)) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            if (muted && volLevel > 0f) { player.volume = 1f; muted = false }
                                            val sys = volLevel.coerceAtMost(1f)
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (sys * maxVol).roundToInt(), 0)
                                            if (boostInLevel || volLevel > 1f) boost = (volLevel - 1f).coerceAtLeast(0f)
                                            feedback = GestureFeedback(
                                                if (volLevel <= 0.001f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                                "${(volLevel * 100).roundToInt()}%", volLevel / 2f, side = 1, boostFrom = 0.5f
                                            )
                                        }
                                        else -> Unit
                                    }
                                }
                                when (mode) {
                                    DragMode.SEEK -> {
                                        scrubPosition?.let { player.seekToNearestKeyframe(it) }
                                        scrubPosition = null
                                    }
                                    DragMode.SWITCH -> {
                                        val p = switchProgress
                                        switchProgress = 0f
                                        when {
                                            p >= 1f && ui.canRollNext -> viewModel.rollNext()
                                            p <= -1f -> viewModel.playPrevious()
                                        }
                                    }
                                    DragMode.BRIGHTNESS -> viewModel.updatePlayerSetting { updatePlayerBrightness(bright) }
                                    else -> Unit
                                }
                                if (mode != DragMode.NONE && mode != DragMode.SWITCH) {
                                    val last = feedback
                                    scope.launch { delay(600); if (feedback === last) feedback = null }
                                }
                            }
                        }
                )
            }

            // ---- Double-tap skip ripple ------------------------------------------------
            seekFlash?.let { flash -> SeekFlashOverlay(flash, Modifier.align(if (flash.forward) Alignment.CenterEnd else Alignment.CenterStart)) }

            // ---- Gesture feedback ----------------------------------------------------
            feedback?.let { fb ->
                when {
                    fb.side != 0 && fb.level != null && fb.icon != null -> LevelIndicator(
                        icon = fb.icon, level = fb.level, text = fb.text, accent = accent, boostFrom = fb.boostFrom,
                        modifier = Modifier
                            .align(if (fb.side < 0) Alignment.CenterStart else Alignment.CenterEnd)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 28.dp)
                    )
                    else -> FeedbackPill(fb, accent, Modifier.align(Alignment.Center))
                }
            }

            // ---- Swipe for next / previous -----------------------------------------
            if (switchProgress != 0f) {
                SwipeHint(
                    up = switchProgress > 0f, progress = abs(switchProgress), accent = accent,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // ---- Hold for 2x ---------------------------------------------------------
            AnimatedVisibility(
                visible = holdSpeedFrom != null,
                enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.glass().padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(formatSpeed(HOLD_SPEED), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(6.dp))
                    ChevronRun(forward = true)
                }
            }

            // ---- Buffering ---------------------------------------------------------
            // (With controls showing, the play button turns into the spinner instead.)
            val buffering = ui.loading || playbackState == Player.STATE_BUFFERING
            if (buffering && (!controlsVisible || locked)) {
                CircularProgressIndicator(
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.15f),
                    strokeWidth = 3.dp,
                    modifier = Modifier.align(Alignment.Center).size(44.dp)
                )
            }

            // ---- Controls -----------------------------------------------------------
            AnimatedVisibility(
                visible = controlsVisible && !queueOpen,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.fillMaxSize()
            ) {
                if (locked) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        UnlockPill(
                            onUnlock = { locked = false; poke() },
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp)
                        )
                    }
                } else {
                    ControlsOverlay(
                        title = ui.title,
                        resolution = resolutionLabel(videoSize.width, videoSize.height),
                        showClock = settings.playerShowClock,
                        isFavorite = ui.isFavorite,
                        showFavorite = ui.video != null,
                        isPlaying = isPlaying,
                        ended = playbackState == Player.STATE_ENDED,
                        buffering = buffering,
                        // Lambdas: the 200 ms position ticks then only recompose the seek row,
                        // not the whole player screen.
                        position = { scrubPosition ?: seeker.pendingTarget ?: position },
                        scrubbing = scrubPosition != null,
                        fineScrub = fineScrub,
                        previewFrame = previewFrame,
                        showPreviewFrame = viewModel.canPreviewFrames,
                        buffered = { buffered },
                        cachedRanges = cachedRanges,
                        duration = duration,
                        showRemaining = settings.playerShowRemaining,
                        speed = speed,
                        seekStepSeconds = settings.seekStepSeconds,
                        scaleLabel = stringResource(scaleMode.label),
                        canRollNext = ui.canRollNext,
                        queueCount = upNext.size,
                        oneHanded = settings.playerOneHanded && portrait,
                        shown = ::shown,
                        accent = accent,
                        onBack = onBack,
                        onFavorite = { viewModel.toggleFavorite(); poke() },
                        onPanel = { panel = it; poke() },
                        onPlayPause = {
                            val startPlaying = !player.isPlaying
                            if (playbackState == Player.STATE_ENDED) { player.seekTo(0); player.play() }
                            else if (player.isPlaying) player.pause() else player.play()
                            poke()
                            // Pressing play: get the controls out of the way quickly.
                            if (startPlaying) hideDelay = HIDE_AFTER_PLAY_MS
                        },
                        onRewind = { skip(-settings.seekStepSeconds * 1000L, flash = false); poke() },
                        onForward = { skip(settings.seekStepSeconds * 1000L, flash = false); poke() },
                        onSkipHoldEnd = seeker::commit,
                        onPrevious = { viewModel.playPrevious(); poke() },
                        onNextRandom = { viewModel.rollNext(); poke() },
                        onQueue = { queueOpen = true },
                        onScrub = { pos, fine -> seeker.cancel(); scrubTo(pos); fineScrub = fine; poke() },
                        onScrubEnd = { scrubPosition?.let(player::seekToNearestKeyframe); scrubPosition = null; fineScrub = false },
                        onToggleRemaining = { viewModel.updatePlayerSetting { updatePlayerShowRemaining(!settings.playerShowRemaining) } },
                        onLock = { locked = true; panel = Panel.NONE; poke() },
                        onCycleScale = {
                            scaleMode = ScaleMode.entries[(scaleMode.ordinal + 1) % ScaleMode.entries.size]
                            zoom = 1f; pan = Offset.Zero
                            showFeedback(GestureFeedback(Icons.Rounded.AspectRatio, context.getString(scaleMode.label)), 700)
                            poke()
                        },
                        onRotate = {
                            val next = when (orientationMode) {
                                OrientationMode.AUTO_VIDEO -> OrientationMode.LANDSCAPE
                                OrientationMode.LANDSCAPE -> OrientationMode.PORTRAIT
                                OrientationMode.PORTRAIT -> OrientationMode.SENSOR
                                OrientationMode.SENSOR -> OrientationMode.AUTO_VIDEO
                            }
                            onOrientationModeChange(next)
                            showFeedback(GestureFeedback(Icons.Rounded.ScreenRotation, context.getString(orientationLabel(next))), 900)
                            poke()
                        },
                        onPip = onEnterPip,
                        muted = muted,
                        onToggleMute = { toggleMute(); poke() }
                    )
                }
            }

            // ---- Up next card ----------------------------------------------------------
            val nearEnd = duration > 0 && duration - position in 0..UP_NEXT_LEAD_MS
            val videoId = ui.video?.id
            val showUpNext = nearEnd && ui.canRollNext && upNext.isNotEmpty() && !repeatOne && sleepMinutes != -1 &&
                playbackState != Player.STATE_ENDED && upNextDismissedFor != videoId && !queueOpen && panel == Panel.NONE && !locked
            AnimatedVisibility(
                visible = showUpNext,
                enter = fadeIn() + slideInHorizontally { it / 2 },
                exit = fadeOut() + slideOutHorizontally { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 16.dp, end = 16.dp, bottom = if (controlsVisible) 110.dp else 24.dp)
            ) {
                val secondsLeft = if (settings.autoPlayNextRandom) (((duration - position) / 1000) + 1).toInt() else null
                UpNextCard(
                    picks = upNext,
                    secondsLeft = secondsLeft,
                    accent = accent,
                    onPlay = { viewModel.playQueued(it) },
                    onDismiss = { upNextDismissedFor = videoId }
                )
            }

            // ---- Resume hint ----------------------------------------------------------
            ui.resumedFromMs?.let { resumed ->
                Surface(
                    color = Color.Black.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(start = 16.dp, bottom = 120.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp)) {
                        Text(stringResource(R.string.player_resumed_at, formatTime(resumed)), color = Color.White, fontSize = 13.sp)
                        TextButton(onClick = { player.seekTo(0); viewModel.clearResumeHint() }) {
                            Text(stringResource(R.string.player_start_over), color = accent)
                        }
                    }
                }
            }

            // ---- Errors -----------------------------------------------------------------
            val errorText = ui.error?.let { playErrorMessage(it) } ?: playerError?.let { describePlayerError(context, it) }
            if (errorText != null) {
                ErrorCard(
                    message = errorText,
                    canRollNext = ui.canRollNext || ui.error != null,
                    canSwitchDecoder = playerError?.errorCode in DECODER_ERRORS,
                    onSwitchDecoder = { playerError = null; viewModel.setPreferSoftwareDecoding(settings.hardwareDecoding) },
                    onNext = { playerError = null; viewModel.clearError(); viewModel.rollNext() },
                    onRetry = { playerError = null; viewModel.retry() },
                    onClose = onBack,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // ---- Up next queue -----------------------------------------------------------
            AnimatedVisibility(
                visible = queueOpen,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                QueueSheet(
                    picks = upNext,
                    accent = accent,
                    onPlay = { queueOpen = false; viewModel.playQueued(it) },
                    onFront = viewModel::moveQueuedToFront,
                    onReroll = viewModel::rerollQueued,
                    onRerollAll = viewModel::rerollQueue,
                    onClose = { queueOpen = false }
                )
            }

            // ---- Side panels --------------------------------------------------------------
            AnimatedVisibility(
                visible = panel != Panel.NONE,
                enter = slideInHorizontally { it } + fadeIn(),
                exit = slideOutHorizontally { it } + fadeOut(),
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                val (panelTitle, panelIcon) = when (panel) {
                    Panel.AUDIO -> R.string.player_audio to Icons.Rounded.Audiotrack
                    Panel.SUBTITLES -> R.string.player_subtitles to Icons.Rounded.ClosedCaption
                    Panel.SPEED -> R.string.player_speed to Icons.Rounded.Speed
                    Panel.BUTTONS -> R.string.player_customise_buttons to Icons.Rounded.MoreVert
                    Panel.INFO -> R.string.player_info to Icons.Rounded.MoreVert
                    else -> R.string.player_options to Icons.Rounded.Tune
                }
                SidePanel(
                    title = stringResource(panelTitle),
                    icon = panelIcon,
                    onBack = if (panel == Panel.BUTTONS || panel == Panel.INFO) ({ panel = Panel.MORE }) else null,
                    onClose = { panel = Panel.NONE }
                ) {
                    when (panel) {
                        Panel.AUDIO -> AudioPanel(player, tracks, trackNames, boost) { boost = it }
                        Panel.SUBTITLES -> SubtitlePanel(
                            player, tracks, trackNames, subtitleScale,
                            onScale = { subtitleScale = it },
                            onLoadFile = { subtitlePicker.launch(arrayOf("*/*")) }
                        )
                        Panel.SPEED -> SpeedPanel(speed) { player.setPlaybackSpeed(it) }
                        Panel.MORE -> MorePanel(
                            scaleMode = scaleMode,
                            onScale = { scaleMode = it; zoom = 1f; pan = Offset.Zero },
                            orientationMode = orientationMode,
                            onOrientation = onOrientationModeChange,
                            repeatOne = repeatOne,
                            onRepeat = { player.repeatMode = if (it) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF },
                            settings = settings,
                            onSetting = viewModel::updatePlayerSetting,
                            onHardwareDecoding = { viewModel.setPreferSoftwareDecoding(!it) },
                            onHideOverlays = viewModel::setHideOverlays,
                            sleepMinutes = sleepMinutes,
                            sleepEndsAt = sleepEndsAt,
                            onSleep = { m ->
                                sleepMinutes = m
                                sleepEndsAt = if (m > 0) System.currentTimeMillis() + m * 60_000L else 0L
                                if (m == -1) player.repeatMode = Player.REPEAT_MODE_OFF
                            },
                            onButtons = { panel = Panel.BUTTONS },
                            onInfo = { panel = Panel.INFO }
                        )
                        Panel.BUTTONS -> ButtonsPanel(hidden) { ids -> viewModel.updatePlayerSetting { updatePlayerHiddenButtons(ids) } }
                        Panel.INFO -> {
                            val video = ui.video
                            if (video != null) {
                                VideoActions(
                                    isFavorite = ui.isFavorite,
                                    onFavorite = viewModel::toggleFavorite,
                                    onShowInFolder = { onShowInFolder(video.sourceId, video.folderPath) },
                                    onExclude = { panel = Panel.NONE; viewModel.excludeCurrent() }
                                )
                            }
                            InfoPanel(player, ui.video, tracks)
                            PerformanceSection(cacheUsedBytes = viewModel::cacheUsedBytes)
                        }
                        Panel.NONE -> Unit
                    }
                }
            }
        }
    }
}

// ================================================================================================
// Controls
// ================================================================================================

@Composable
private fun AnimatedVisibilityScope.ControlsOverlay(
    title: String,
    resolution: String?,
    showClock: Boolean,
    isFavorite: Boolean,
    showFavorite: Boolean,
    isPlaying: Boolean,
    ended: Boolean,
    buffering: Boolean,
    position: () -> Long,
    scrubbing: Boolean,
    fineScrub: Boolean,
    previewFrame: ImageBitmap?,
    showPreviewFrame: Boolean,
    buffered: () -> Long,
    cachedRanges: List<Pair<Float, Float>>,
    duration: Long,
    showRemaining: Boolean,
    speed: Float,
    seekStepSeconds: Int,
    scaleLabel: String,
    canRollNext: Boolean,
    queueCount: Int,
    oneHanded: Boolean,
    shown: (PlayerButton) -> Boolean,
    accent: Color,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onPanel: (Panel) -> Unit,
    onPlayPause: () -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit,
    onSkipHoldEnd: () -> Unit,
    onPrevious: () -> Unit,
    onNextRandom: () -> Unit,
    onQueue: () -> Unit,
    onScrub: (Long, Boolean) -> Unit,
    onScrubEnd: () -> Unit,
    onToggleRemaining: () -> Unit,
    onLock: () -> Unit,
    onCycleScale: () -> Unit,
    onRotate: () -> Unit,
    onPip: () -> Unit,
    muted: Boolean,
    onToggleMute: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Narrow layout (phones in portrait): tighter spacing, icon-only chips.
        val compact = maxWidth < COMPACT_WIDTH
        val iconSize = if (compact) 20.dp else 22.dp
        // Soft scrims for legibility; light enough to keep the picture visible.
        Box(
            Modifier.fillMaxWidth().height(120.dp).align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
        )
        Box(
            Modifier.fillMaxWidth().height(if (oneHanded) 300.dp else 170.dp).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
        )

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 6.dp)
        ) {
            // ---- Top bar: back, title + status, grouped actions -------------------------
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateEnterExit(enter = slideInVertically { -it / 2 }, exit = slideOutVertically { -it / 2 })
            ) {
                PlayerIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), size = iconSize, onClick = onBack)
                Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text(
                        title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (resolution != null || showClock) {
                        Spacer(Modifier.height(2.dp))
                        StatusLine(resolution, showClock)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.glass().padding(horizontal = 2.dp)) {
                    if (showFavorite && shown(PlayerButton.FAVORITE)) {
                        PlayerIconButton(
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            stringResource(if (isFavorite) R.string.unlike else R.string.like),
                            size = iconSize,
                            tint = if (isFavorite) Color(0xFFFF4D6D) else Color.White,
                            onClick = onFavorite
                        )
                    }
                    if (shown(PlayerButton.AUDIO)) PlayerIconButton(Icons.Rounded.Audiotrack, stringResource(R.string.player_audio), size = iconSize) { onPanel(Panel.AUDIO) }
                    if (shown(PlayerButton.SUBTITLES)) PlayerIconButton(Icons.Rounded.ClosedCaption, stringResource(R.string.player_subtitles), size = iconSize) { onPanel(Panel.SUBTITLES) }
                    PlayerIconButton(Icons.Rounded.MoreVert, stringResource(R.string.more_options), size = iconSize) { onPanel(Panel.MORE) }
                }
            }

            Spacer(Modifier.weight(1f))

            // In one-handed mode the transport sits low, right above the seek bar.
            if (!oneHanded) {
                Transport(
                    isPlaying, ended, buffering, scrubbing, seekStepSeconds, canRollNext, shown, accent, compact,
                    onPlayPause, onRewind, onForward, onSkipHoldEnd, onPrevious, onNextRandom
                )
                Spacer(Modifier.weight(1f))
            }

            Column(Modifier.animateEnterExit(enter = slideInVertically { it / 2 }, exit = slideOutVertically { it / 2 })) {
                if (oneHanded) {
                    Transport(
                        isPlaying, ended, buffering, scrubbing, seekStepSeconds, canRollNext, shown, accent, compact,
                        onPlayPause, onRewind, onForward, onSkipHoldEnd, onPrevious, onNextRandom
                    )
                    Spacer(Modifier.height(20.dp))
                }

                SeekSection(
                    position = position, buffered = buffered, cachedRanges = cachedRanges, duration = duration,
                    scrubbing = scrubbing, fineScrub = fineScrub, previewFrame = previewFrame, showPreviewFrame = showPreviewFrame,
                    showRemaining = showRemaining, accent = accent,
                    onScrub = onScrub, onScrubEnd = onScrubEnd, onToggleRemaining = onToggleRemaining
                )

                // Bottom tools
                // Left group scrolls sideways if a very narrow screen can't fit everything,
                // so nothing gets squeezed or wrapped.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                    ) {
                        if (shown(PlayerButton.MUTE)) {
                            PlayerIconButton(
                                if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                stringResource(if (muted) R.string.player_unmute else R.string.player_mute),
                                size = 20.dp,
                                tint = if (muted) accent else Color.White,
                                onClick = onToggleMute
                            )
                        }
                        if (shown(PlayerButton.LOCK)) PlayerIconButton(Icons.Rounded.LockOpen, stringResource(R.string.player_lock), size = 20.dp, onClick = onLock)
                        if (shown(PlayerButton.ROTATE)) PlayerIconButton(Icons.Rounded.ScreenRotation, stringResource(R.string.player_rotate), size = 20.dp, onClick = onRotate)
                        if (shown(PlayerButton.SCALE)) ToolChip(scaleLabel.takeUnless { compact }, Icons.Rounded.AspectRatio, compact = compact, description = scaleLabel, onClick = onCycleScale)
                    }
                    if (canRollNext && shown(PlayerButton.QUEUE)) {
                        val upNextLabel = stringResource(R.string.player_up_next)
                        ToolChip(
                            when {
                                compact -> queueCount.takeIf { it > 0 }?.toString()
                                queueCount > 0 -> "$upNextLabel · $queueCount"
                                else -> upNextLabel
                            },
                            Icons.AutoMirrored.Rounded.PlaylistPlay, compact = compact, description = upNextLabel, onClick = onQueue
                        )
                    }
                    if (shown(PlayerButton.SPEED)) {
                        ToolChip(formatSpeed(speed), Icons.Rounded.Speed, highlighted = abs(speed - 1f) > 0.01f, accent = accent, compact = compact) { onPanel(Panel.SPEED) }
                    }
                    if (shown(PlayerButton.PIP)) PlayerIconButton(Icons.Rounded.PictureInPictureAlt, stringResource(R.string.player_pip), size = 20.dp, onClick = onPip)
                }
            }
        }
    }
}

/** Previous · rewind · play · forward · next random. Fades out while scrubbing. */
@Composable
private fun Transport(
    isPlaying: Boolean,
    ended: Boolean,
    buffering: Boolean,
    scrubbing: Boolean,
    seekStepSeconds: Int,
    canRollNext: Boolean,
    shown: (PlayerButton) -> Boolean,
    accent: Color,
    compact: Boolean,
    onPlayPause: () -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit,
    onSkipHoldEnd: () -> Unit,
    onPrevious: () -> Unit,
    onNextRandom: () -> Unit
) {
    val centreAlpha by animateFloatAsState(if (scrubbing) 0f else 1f, label = "centreAlpha")
    Row(
        Modifier.fillMaxWidth().graphicsLayer { alpha = centreAlpha },
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 22.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (shown(PlayerButton.PREVIOUS)) {
            CircleButton(Icons.Rounded.SkipPrevious, stringResource(R.string.player_previous), onClick = onPrevious)
        }
        RepeatingIconButton(rewindIcon(seekStepSeconds), stringResource(R.string.player_rewind), onStep = onRewind, onHoldEnd = onSkipHoldEnd)
        val pressScale = remember { androidx.compose.animation.core.Animatable(1f) }
        val scope = rememberCoroutineScope()
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(68.dp)
                .graphicsLayer { scaleX = pressScale.value; scaleY = pressScale.value }
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.75f))))
                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                .clickable {
                    scope.launch { pressScale.snapTo(0.9f); pressScale.animateTo(1f, spring(dampingRatio = 0.45f)) }
                    onPlayPause()
                }
                .semantics { contentDescription = if (isPlaying) "Pause" else "Play" }
        ) {
            if (buffering) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
            } else {
                Crossfade(
                    targetState = when { ended -> Icons.Rounded.Replay; isPlaying -> Icons.Rounded.Pause; else -> Icons.Rounded.PlayArrow },
                    label = "playIcon"
                ) { icon -> Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp)) }
            }
        }
        RepeatingIconButton(forwardIcon(seekStepSeconds), stringResource(R.string.player_forward), onStep = onForward, onHoldEnd = onSkipHoldEnd)
        if (shown(PlayerButton.NEXT_RANDOM)) {
            CircleButton(
                Icons.Rounded.Casino, stringResource(R.string.player_next_random),
                tint = if (canRollNext) Color.White else Color.White.copy(alpha = 0.3f),
                onClick = { if (canRollNext) onNextRandom() }
            )
        }
    }
}

@Composable
private fun CircleButton(icon: ImageVector, description: String, tint: Color = Color.White, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** Times either side of the seek bar, with the preview bubble above it. Reads the ticking position. */
@Composable
private fun SeekSection(
    position: () -> Long,
    buffered: () -> Long,
    cachedRanges: List<Pair<Float, Float>>,
    duration: Long,
    scrubbing: Boolean,
    fineScrub: Boolean,
    previewFrame: ImageBitmap?,
    showPreviewFrame: Boolean,
    showRemaining: Boolean,
    accent: Color,
    onScrub: (Long, Boolean) -> Unit,
    onScrubEnd: () -> Unit,
    onToggleRemaining: () -> Unit
) {
    val pos = position()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text(
            formatTime(pos), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.widthIn(min = 44.dp)
        )
        Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Column {
                if (scrubbing && duration > 0) {
                    SeekPreviewBubble(
                        position = pos, duration = duration, frame = previewFrame,
                        showFrame = showPreviewFrame || previewFrame != null, fine = fineScrub, accent = accent
                    )
                }
                SeekBar(
                    position = pos, buffered = buffered(), cachedRanges = cachedRanges, duration = duration, accent = accent, active = scrubbing,
                    onScrub = onScrub, onScrubEnd = onScrubEnd,
                    modifier = Modifier.fillMaxWidth().height(32.dp)
                )
            }
        }
        Text(
            if (showRemaining && duration > 0) "−" + formatTime(duration - pos) else formatTime(duration),
            color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier
                .widthIn(min = 44.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onToggleRemaining)
                .padding(vertical = 4.dp)
        )
    }
}

/**
 * Frame + time above the seek bar, following the scrub position. Laid out with zero height so it
 * floats over the controls instead of pushing them up.
 */
@Composable
private fun SeekPreviewBubble(position: Long, duration: Long, frame: ImageBitmap?, showFrame: Boolean, fine: Boolean, accent: Color) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(0.dp)
    ) {
        val w = 176.dp
        val frac = (position.toFloat() / duration).coerceIn(0f, 1f)
        val x = (maxWidth * frac - w / 2).coerceIn(0.dp, (maxWidth - w).coerceAtLeast(0.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .offset(x = x)
                .width(w)
                .wrapContentHeight(Alignment.Bottom, unbounded = true)
                .padding(bottom = 10.dp)
        ) {
            if (showFrame) Box(
                Modifier
                    .width(w)
                    .height(w * 9 / 16)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black)
                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (frame != null) {
                    Image(frame, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                formatTime(position),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (fine) accent else Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )
            if (fine) {
                Text(
                    stringResource(R.string.player_fine_scrub), color = Color.White, fontSize = 10.sp,
                    modifier = Modifier.padding(top = 3.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/**
 * Seek bar. Dragging follows the finger; sliding the finger up away from the bar while dragging
 * switches to fine scrubbing (a tenth of the speed) for precise positioning.
 */
@Composable
private fun SeekBar(
    position: Long,
    buffered: Long,
    cachedRanges: List<Pair<Float, Float>>,
    duration: Long,
    accent: Color,
    active: Boolean,
    onScrub: (Long, Boolean) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    // Thin at rest, thicker with a bigger thumb while being dragged.
    val grow by animateFloatAsState(if (active) 1f else 0f, label = "seekGrow")
    val fineDistance = with(LocalDensity.current) { 56.dp.toPx() }
    fun posAt(x: Float) = (x / widthPx).coerceIn(0f, 1f).let { (it * duration).toLong() }
    Canvas(
        modifier
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1).toFloat() }
            .pointerInput(duration) {
                detectTapGestures { if (duration > 0) { onScrub(posAt(it.x), false); onScrubEnd() } }
            }
            .pointerInput(duration) {
                var current = 0L
                detectDragGestures(
                    onDragStart = { if (duration > 0) { current = posAt(it.x); onScrub(current, false) } },
                    onDragEnd = onScrubEnd,
                    onDragCancel = onScrubEnd
                ) { change, drag ->
                    if (duration <= 0) return@detectDragGestures
                    val fine = change.position.y < -fineDistance
                    val factor = if (fine) 0.1f else 1f
                    current = (current + drag.x / widthPx * duration * factor).toLong().coerceIn(0L, duration)
                    // Back to normal: snap to the finger again.
                    if (!fine && abs(posAt(change.position.x) - current) > duration / 50) current = posAt(change.position.x)
                    onScrub(current, fine)
                }
            }
            .semantics { contentDescription = "Seek bar" }
    ) {
        val h = (4f + 4f * grow).dp.toPx()
        val y = size.height / 2 - h / 2
        val frac = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        val bfrac = if (duration > 0) (buffered.toFloat() / duration).coerceIn(0f, 1f) else 0f
        val r = CornerRadius(h / 2, h / 2)
        drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(0f, y), Size(size.width, h), r)
        // Downloaded to local storage (byte ranges mapped onto time: approximate for VBR files).
        cachedRanges.forEach { (s, e) ->
            drawRoundRect(Color.White.copy(alpha = 0.16f), Offset(size.width * s, y), Size(size.width * (e - s), h), r)
        }
        drawRoundRect(Color.White.copy(alpha = 0.38f), Offset(0f, y), Size(size.width * bfrac, h), r)
        drawRoundRect(accent, Offset(0f, y), Size(size.width * frac, h), r)
        val center = Offset(size.width * frac, size.height / 2)
        if (grow > 0f) drawCircle(accent.copy(alpha = 0.25f * grow), radius = (7f + 9f * grow).dp.toPx(), center = center)
        drawCircle(Color.White, radius = (6f + 3f * grow).dp.toPx(), center = center)
    }
}

@Composable
internal fun PlayerIconButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 22.dp,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, modifier = modifier.size(size + 18.dp)) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(size))
    }
}

/**
 * Skip button: a tap is one step; holding it repeats steps (all accumulated by the
 * [SeekController]) and seeks once, as soon as it is released.
 */
@Composable
private fun RepeatingIconButton(icon: ImageVector, description: String, onStep: () -> Unit, onHoldEnd: () -> Unit) {
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    val bg by animateFloatAsState(if (pressed) 0.2f else 0f, label = "skipPressed")
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, label = "skipScale")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(50.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = bg))
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    pressed = true
                    var repeating = false
                    val repeater = scope.launch {
                        delay(SeekController.HOLD_DELAY_MS)
                        repeating = true
                        while (isActive) { onStep(); delay(SeekController.HOLD_REPEAT_MS) }
                    }
                    val released = tryAwaitRelease()
                    repeater.cancel()
                    pressed = false
                    when {
                        repeating -> onHoldEnd()
                        released -> onStep()
                    }
                })
            }
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun ToolChip(
    label: String?,
    icon: ImageVector,
    highlighted: Boolean = false,
    accent: Color = Color.White,
    compact: Boolean = false,
    description: String? = null,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = if (compact) 2.dp else 4.dp)
            .clip(RoundedCornerShape(50))
            .background(if (highlighted) accent.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.3f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .padding(horizontal = if (compact) 9.dp else 11.dp, vertical = 7.dp)
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
        if (label != null) {
            Spacer(Modifier.width(if (compact) 4.dp else 6.dp))
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        }
    }
}

/** Icon + value pill shown in the middle of the screen for gestures. */
@Composable
private fun FeedbackPill(fb: GestureFeedback, accent: Color, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .glass()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        fb.icon?.let {
            Icon(it, null, tint = Color.White, modifier = Modifier.size(20.dp))
            if (fb.text.isNotEmpty() || fb.level != null) Spacer(Modifier.width(10.dp))
        }
        fb.level?.let { level ->
            Box(
                Modifier.width(96.dp).height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(level.coerceIn(0f, 1f)).background(accent))
            }
            Spacer(Modifier.width(10.dp))
        }
        if (fb.text.isNotEmpty()) {
            Text(
                fb.text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                modifier = if (fb.level != null) Modifier.widthIn(min = 40.dp) else Modifier
            )
        }
    }
}

private class SeekFlash(val forward: Boolean, val text: String, val time: String)

/** Soft half-oval on the tapped side with running arrows and the accumulated skip. */
@Composable
private fun SeekFlashOverlay(flash: SeekFlash, modifier: Modifier = Modifier) {
    val shape = if (flash.forward) RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
    else RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(0.32f)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.1f))
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ChevronRun(flash.forward)
            Spacer(Modifier.height(4.dp))
            Text(flash.text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(flash.time, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    canRollNext: Boolean,
    canSwitchDecoder: Boolean,
    onSwitchDecoder: () -> Unit,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(color = Color(0xF01C1C1E), shape = RoundedCornerShape(24.dp), modifier = modifier.padding(32.dp).widthIn(max = 400.dp)) {
        Column(Modifier.padding(start = 22.dp, end = 12.dp, top = 20.dp, bottom = 8.dp)) {
            Text(message, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onClose) { Text(stringResource(R.string.close)) }
                if (!canSwitchDecoder) TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                if (canSwitchDecoder) TextButton(onClick = onSwitchDecoder) { Text(stringResource(R.string.player_switch_decoder)) }
                if (canRollNext) TextButton(onClick = onNext) { Text(stringResource(R.string.player_next_random)) }
            }
        }
    }
}

// ================================================================================================
// Helpers
// ================================================================================================

private val DECODER_ERRORS = setOf(
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
)

private fun describePlayerError(context: Context, e: PlaybackException): String = when (e.errorCode) {
    in DECODER_ERRORS -> context.getString(R.string.player_error_decoder)
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> context.getString(R.string.player_error_format)
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> context.getString(R.string.player_error_network)
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> context.getString(R.string.error_file_unavailable)
    else -> context.getString(R.string.player_error_generic, e.errorCodeName)
}

internal fun orientationLabel(mode: OrientationMode) = when (mode) {
    OrientationMode.AUTO_VIDEO -> R.string.player_orientation_auto
    OrientationMode.SENSOR -> R.string.player_orientation_sensor
    OrientationMode.LANDSCAPE -> R.string.player_orientation_landscape
    OrientationMode.PORTRAIT -> R.string.player_orientation_portrait
}

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%02d:%02d", m, s)
}

internal fun formatBytes(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble(); var i = 0
    while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
    return String.format(Locale.US, "%.1f %s", v, units[i])
}

private fun systemBrightness(context: Context): Float = try {
    android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f
} catch (_: Exception) { 0.5f }

private fun displayName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }

@Composable
private fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsStateLifecycleAware() = collectAsStateWithLifecycle()
