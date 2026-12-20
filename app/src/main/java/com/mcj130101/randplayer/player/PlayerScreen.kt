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
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.rounded.Casino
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
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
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

private enum class Panel { NONE, AUDIO, SUBTITLES, SPEED, MORE, INFO }
private enum class DragMode { NONE, SEEK, BRIGHTNESS, VOLUME, ZOOM }

/** Fit / Crop / Stretch, mapped to AspectRatioFrameLayout resize modes. */
@OptIn(UnstableApi::class)
private enum class ScaleMode(val resizeMode: Int, val label: Int) {
    FIT(AspectRatioFrameLayout.RESIZE_MODE_FIT, R.string.player_scale_fit),
    CROP(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, R.string.player_scale_crop),
    STRETCH(AspectRatioFrameLayout.RESIZE_MODE_FILL, R.string.player_scale_stretch)
}

private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f, 4f)
private val SUB_SIZES = listOf(0.75f, 1f, 1.3f, 1.6f)
private val SLEEP_OPTIONS = listOf(0, 15, 30, 45, 60, -1) // minutes; -1 = end of video

private class GestureFeedback(val icon: ImageVector?, val text: String, val level: Float? = null)

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    inPip: Boolean,
    orientationMode: OrientationMode,
    onOrientationModeChange: (OrientationMode) -> Unit,
    onEnterPip: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as Activity
    val accent = LocalAccentColor.current
    val scope = rememberCoroutineScope()
    val player = viewModel.player as ExoPlayer
    val ui by viewModel.state.collectAsStateLifecycleAware()
    val settings by viewModel.settings.collectAsStateLifecycleAware()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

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
    var scaleMode by remember { mutableStateOf(ScaleMode.FIT) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var showRemaining by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<GestureFeedback?>(null) }
    var scrubPosition by remember { mutableStateOf<Long?>(null) }
    var interaction by remember { mutableIntStateOf(0) }
    var subtitleScale by remember { mutableFloatStateOf(1f) }
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var sleepEndsAt by remember { mutableLongStateOf(0L) }
    var boost by remember { mutableFloatStateOf(0f) } // 0..1 => +0..+100 %

    fun poke() { interaction++ ; controlsVisible = true }

    // Seek-bar preview frame while scrubbing (one request per 5 s bucket, latest wins).
    var previewFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    val previewBucket = scrubPosition?.let { it / SeekPreview.BUCKET_MS }
    LaunchedEffect(previewBucket, ui.video?.id) {
        val target = scrubPosition
        if (target == null) { previewFrame = null; return@LaunchedEffect }
        viewModel.previewFrame(target)?.let { previewFrame = it.asImageBitmap() }
    }

    // Poll position (cheap) while visible.
    LaunchedEffect(player) {
        while (isActive) {
            if (scrubPosition == null) position = player.currentPosition
            buffered = player.bufferedPosition
            if (duration <= 0 && player.duration > 0) duration = player.duration
            delay(if (controlsVisible) 200 else 1000)
        }
    }

    // Periodically persist resume position.
    LaunchedEffect(player, ui.video?.id) {
        while (isActive) { delay(10_000); if (player.isPlaying) viewModel.saveProgress() }
    }

    // Auto-hide controls.
    LaunchedEffect(controlsVisible, isPlaying, interaction, panel, locked) {
        if (controlsVisible && isPlaying && panel == Panel.NONE) {
            delay(if (locked) 1500 else 3500)
            controlsVisible = false
        }
    }

    // Resume hint disappears on its own.
    LaunchedEffect(ui.resumedFromMs) {
        if (ui.resumedFromMs != null) { delay(7000); viewModel.clearResumeHint() }
    }

    // Sleep timer.
    LaunchedEffect(sleepEndsAt, sleepMinutes, playbackState) {
        if (sleepMinutes > 0 && sleepEndsAt > 0) {
            delay((sleepEndsAt - System.currentTimeMillis()).coerceAtLeast(0))
            player.pause(); sleepMinutes = 0; sleepEndsAt = 0
        } else if (sleepMinutes == -1 && playbackState == Player.STATE_ENDED) {
            sleepMinutes = 0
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

    BackHandler(enabled = panel != Panel.NONE || locked) {
        if (panel != Panel.NONE) panel = Panel.NONE else poke()
    }

    val trackNames = remember { DefaultTrackNameProvider(context.resources) }
    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.addExternalSubtitle(uri, displayName(context, uri))
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // ---- Video surface --------------------------------------------------------
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setKeepContentOnPlayerReset(true)
                    setBackgroundColor(android.graphics.Color.BLACK)
                    this.player = player
                }
            },
            update = { view ->
                view.player = player
                view.resizeMode = scaleMode.resizeMode
                view.subtitleView?.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subtitleScale)
                view.subtitleView?.setApplyEmbeddedStyles(true)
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
                val widthPx = constraints.maxWidth.toFloat()
                val heightPx = constraints.maxHeight.toFloat()
                val slop = with(LocalDensity.current) { 16.dp.toPx() }
                var doubleTapAccum by remember { mutableIntStateOf(0) }
                var lastDoubleTapAt by remember { mutableLongStateOf(0L) }

                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(locked, settings.seekStepSeconds) {
                            detectTapGestures(
                                onTap = { if (controlsVisible) controlsVisible = false else poke() },
                                onDoubleTap = { offset ->
                                    if (locked) { poke(); return@detectTapGestures }
                                    val step = settings.seekStepSeconds * 1000L
                                    val now = System.currentTimeMillis()
                                    when {
                                        offset.x < widthPx * 0.35f -> {
                                            doubleTapAccum = if (now - lastDoubleTapAt < 900 && doubleTapAccum < 0) doubleTapAccum - 1 else -1
                                            player.seekTo((player.currentPosition - step).coerceAtLeast(0))
                                            feedback = GestureFeedback(Icons.Default.FastRewind, "${doubleTapAccum * settings.seekStepSeconds}s")
                                        }
                                        offset.x > widthPx * 0.65f -> {
                                            doubleTapAccum = if (now - lastDoubleTapAt < 900 && doubleTapAccum > 0) doubleTapAccum + 1 else 1
                                            player.seekTo(player.currentPosition + step)
                                            feedback = GestureFeedback(Icons.Default.FastForward, "+${doubleTapAccum * settings.seekStepSeconds}s")
                                        }
                                        else -> {
                                            if (player.isPlaying) player.pause() else player.play()
                                            feedback = GestureFeedback(if (player.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "")
                                        }
                                    }
                                    lastDoubleTapAt = now
                                    scope.launch {
                                        val mark = lastDoubleTapAt
                                        delay(700)
                                        if (mark == lastDoubleTapAt) feedback = null
                                    }
                                }
                            )
                        }
                        .pointerInput(locked) {
                            if (locked) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                // Ignore drags starting in system-gesture edge areas.
                                val edge = heightPx * 0.06f
                                val fromEdge = down.position.y < edge || down.position.y > heightPx - edge
                                var mode = DragMode.NONE
                                var dx = 0f
                                var dy = 0f
                                val seekStart = player.currentPosition
                                val dur = player.duration.takeIf { it > 0 } ?: 0L
                                val seekSpan = (dur * 0.2).toLong().coerceIn(60_000L, 300_000L)
                                var lastLiveSeek = 0L
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
                                var volLevel = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) / maxVol + boost
                                var bright = activity.window.attributes.screenBrightness.let { if (it < 0) systemBrightness(context) else it }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (pressed.size >= 2) {
                                        mode = DragMode.ZOOM
                                        zoom = (zoom * event.calculateZoom()).coerceIn(0.5f, 5f)
                                        pan = if (zoom <= 1.01f) Offset.Zero else pan + event.calculatePan()
                                        feedback = GestureFeedback(Icons.Default.AspectRatio, "${(zoom * 100).roundToInt()}%")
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
                                                down.position.x < widthPx / 2 -> DragMode.BRIGHTNESS
                                                else -> DragMode.VOLUME
                                            }
                                            if (mode == DragMode.SEEK) player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                                        }
                                        continue
                                    }
                                    change.consume()
                                    when (mode) {
                                        DragMode.SEEK -> {
                                            dx += delta.x
                                            val target = (seekStart + (dx / widthPx * seekSpan).toLong()).coerceIn(0, dur)
                                            scrubPosition = target
                                            val diff = (target - seekStart) / 1000
                                            feedback = GestureFeedback(
                                                null,
                                                "${if (diff >= 0) "+" else "-"}${formatTime(abs(diff) * 1000)}\n${formatTime(target)} / ${formatTime(dur)}"
                                            )
                                            // Live preview, throttled so a network source isn't flooded.
                                            val now = System.currentTimeMillis()
                                            if (now - lastLiveSeek > 150) { player.seekTo(target); lastLiveSeek = now }
                                        }
                                        DragMode.BRIGHTNESS -> {
                                            bright = (bright - delta.y / (heightPx * 0.7f)).coerceIn(0.01f, 1f)
                                            activity.window.attributes = activity.window.attributes.apply { screenBrightness = bright }
                                            feedback = GestureFeedback(Icons.Default.BrightnessMedium, "${(bright * 100).roundToInt()}%", bright)
                                        }
                                        DragMode.VOLUME -> {
                                            // 0..1 = system volume, 1..2 = boost (+0..+100 %)
                                            volLevel = (volLevel - delta.y / (heightPx * 0.7f)).coerceIn(0f, 2f)
                                            val sys = volLevel.coerceAtMost(1f)
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (sys * maxVol).roundToInt(), 0)
                                            boost = (volLevel - 1f).coerceAtLeast(0f)
                                            feedback = GestureFeedback(Icons.Default.VolumeUp, "${(volLevel * 100).roundToInt()}%", volLevel / 2f)
                                        }
                                        else -> Unit
                                    }
                                }
                                if (mode == DragMode.SEEK) {
                                    player.setSeekParameters(SeekParameters.EXACT)
                                    scrubPosition?.let { player.seekTo(it) }
                                    scrubPosition = null
                                }
                                if (mode != DragMode.NONE) {
                                    scope.launch { delay(500); feedback = null }
                                }
                            }
                        }
                )
            }

            // ---- Gesture feedback bubble -------------------------------------------
            feedback?.let { fb ->
                Surface(
                    color = Color.Black.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        fb.icon?.let { Icon(it, null, tint = Color.White, modifier = Modifier.size(32.dp)) }
                        if (fb.text.isNotEmpty()) Text(fb.text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        fb.level?.let {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(progress = { it }, color = accent, trackColor = Color.White.copy(alpha = 0.25f), modifier = Modifier.width(120.dp))
                        }
                    }
                }
            }

            // ---- Buffering ---------------------------------------------------------
            if (ui.loading || playbackState == Player.STATE_BUFFERING) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center).size(48.dp))
            }

            // ---- Controls -----------------------------------------------------------
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                if (locked) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        PlayerIconButton(Icons.Default.Lock, stringResource(R.string.player_unlock), Modifier.align(Alignment.CenterStart).padding(16.dp)) {
                            locked = false; poke()
                        }
                    }
                } else {
                    ControlsOverlay(
                        title = ui.title,
                        isFavorite = ui.isFavorite,
                        showFavorite = ui.video != null,
                        isPlaying = isPlaying,
                        ended = playbackState == Player.STATE_ENDED,
                        // Lambdas: the 200 ms position ticks then only recompose the seek row,
                        // not the whole player screen.
                        position = { scrubPosition ?: position },
                        scrubbing = scrubPosition != null,
                        previewFrame = previewFrame,
                        showPreviewFrame = viewModel.canPreviewFrames,
                        buffered = { buffered },
                        duration = duration,
                        showRemaining = showRemaining,
                        speed = speed,
                        scaleLabel = stringResource(scaleMode.label),
                        canRollNext = ui.canRollNext,
                        accent = accent,
                        onBack = onBack,
                        onFavorite = { viewModel.toggleFavorite(); poke() },
                        onPanel = { panel = it; poke() },
                        onPlayPause = {
                            if (playbackState == Player.STATE_ENDED) { player.seekTo(0); player.play() }
                            else if (player.isPlaying) player.pause() else player.play()
                            poke()
                        },
                        onRewind = { player.seekTo((player.currentPosition - settings.seekStepSeconds * 1000L).coerceAtLeast(0)); poke() },
                        onForward = { player.seekTo(player.currentPosition + settings.seekStepSeconds * 1000L); poke() },
                        onPrevious = { viewModel.playPrevious(); poke() },
                        onNextRandom = { viewModel.rollNext(); poke() },
                        onScrub = { scrubPosition = it; poke() },
                        onScrubEnd = { scrubPosition?.let(player::seekTo); scrubPosition = null },
                        onToggleRemaining = { showRemaining = !showRemaining },
                        onLock = { locked = true; panel = Panel.NONE; poke() },
                        onCycleScale = {
                            scaleMode = ScaleMode.entries[(scaleMode.ordinal + 1) % ScaleMode.entries.size]
                            zoom = 1f; pan = Offset.Zero
                            feedback = GestureFeedback(Icons.Default.AspectRatio, context.getString(scaleMode.label))
                            scope.launch { delay(700); feedback = null }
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
                            feedback = GestureFeedback(Icons.Default.ScreenRotation, context.getString(orientationLabel(next)))
                            scope.launch { delay(900); feedback = null }
                            poke()
                        },
                        onPip = onEnterPip
                    )
                }
            }

            // ---- Resume hint ----------------------------------------------------------
            ui.resumedFromMs?.let { resumed ->
                Surface(
                    color = Color.Black.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(start = 16.dp, bottom = 120.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp)) {
                        Text(stringResource(R.string.player_resumed_at, formatTime(resumed)), color = Color.White)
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

            // ---- Side panels --------------------------------------------------------------
            AnimatedVisibility(
                visible = panel != Panel.NONE,
                enter = slideInHorizontally { it } + fadeIn(),
                exit = slideOutHorizontally { it } + fadeOut(),
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                SidePanel(onClose = { panel = Panel.NONE }) {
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
                            backgroundPlay = settings.backgroundPlayback,
                            onBackgroundPlay = viewModel::setBackgroundPlayback,
                            hardwareDecoding = settings.hardwareDecoding,
                            onHardwareDecoding = { viewModel.setPreferSoftwareDecoding(!it) },
                            sleepMinutes = sleepMinutes,
                            sleepEndsAt = sleepEndsAt,
                            onSleep = { m ->
                                sleepMinutes = m
                                sleepEndsAt = if (m > 0) System.currentTimeMillis() + m * 60_000L else 0L
                                if (m == -1) player.repeatMode = Player.REPEAT_MODE_OFF
                            },
                            onInfo = { panel = Panel.INFO }
                        )
                        Panel.INFO -> InfoPanel(player, ui.video, tracks)
                        Panel.NONE -> Unit
                    }
                }
            }
        }
    }

    // "Sleep at end of video": stop instead of auto-rolling next.
    LaunchedEffect(playbackState) {
        if (playbackState == Player.STATE_ENDED && sleepMinutes == -1) { sleepMinutes = 0; onBack() }
    }
}

// ================================================================================================
// Controls
// ================================================================================================

@Composable
private fun ControlsOverlay(
    title: String,
    isFavorite: Boolean,
    showFavorite: Boolean,
    isPlaying: Boolean,
    ended: Boolean,
    position: () -> Long,
    scrubbing: Boolean,
    previewFrame: ImageBitmap?,
    showPreviewFrame: Boolean,
    buffered: () -> Long,
    duration: Long,
    showRemaining: Boolean,
    speed: Float,
    scaleLabel: String,
    canRollNext: Boolean,
    accent: Color,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onPanel: (Panel) -> Unit,
    onPlayPause: () -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit,
    onPrevious: () -> Unit,
    onNextRandom: () -> Unit,
    onScrub: (Long) -> Unit,
    onScrubEnd: () -> Unit,
    onToggleRemaining: () -> Unit,
    onLock: () -> Unit,
    onCycleScale: () -> Unit,
    onRotate: () -> Unit,
    onPip: () -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        // Scrims for legibility.
        Box(
            Modifier.fillMaxWidth().height(140.dp).align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
        )
        Box(
            Modifier.fillMaxWidth().height(180.dp).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
        )

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            // Top bar
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                PlayerIconButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onClick = onBack)
                Text(
                    title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                if (showFavorite) {
                    PlayerIconButton(
                        if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        stringResource(if (isFavorite) R.string.unlike else R.string.like),
                        tint = if (isFavorite) Color(0xFFFF4D6D) else Color.White,
                        onClick = onFavorite
                    )
                }
                PlayerIconButton(Icons.Default.Audiotrack, stringResource(R.string.player_audio)) { onPanel(Panel.AUDIO) }
                PlayerIconButton(Icons.Default.Subtitles, stringResource(R.string.player_subtitles)) { onPanel(Panel.SUBTITLES) }
                PlayerIconButton(Icons.Default.MoreVert, stringResource(R.string.more_options)) { onPanel(Panel.MORE) }
            }

            Spacer(Modifier.weight(1f))

            // Centre transport
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerIconButton(Icons.Default.SkipPrevious, stringResource(R.string.player_previous), size = 40.dp, onClick = onPrevious)
                PlayerIconButton(Icons.Default.FastRewind, stringResource(R.string.player_rewind), size = 40.dp, onClick = onRewind)
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.15f),
                    modifier = Modifier.size(72.dp).clickable(onClick = onPlayPause)
                        .semantics { contentDescription = if (isPlaying) "Pause" else "Play" }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            when { ended -> Icons.Default.Replay; isPlaying -> Icons.Default.Pause; else -> Icons.Default.PlayArrow },
                            contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp)
                        )
                    }
                }
                PlayerIconButton(Icons.Default.FastForward, stringResource(R.string.player_forward), size = 40.dp, onClick = onForward)
                PlayerIconButton(
                    Icons.Rounded.Casino, stringResource(R.string.player_next_random), size = 40.dp,
                    tint = if (canRollNext) accent else Color.White.copy(alpha = 0.3f),
                    onClick = { if (canRollNext) onNextRandom() }
                )
            }

            Spacer(Modifier.weight(1f))

            SeekSection(
                position = position, buffered = buffered, duration = duration,
                scrubbing = scrubbing, previewFrame = previewFrame, showPreviewFrame = showPreviewFrame,
                showRemaining = showRemaining, accent = accent,
                onScrub = onScrub, onScrubEnd = onScrubEnd, onToggleRemaining = onToggleRemaining
            )

            // Bottom tools
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                PlayerIconButton(Icons.Default.LockOpen, stringResource(R.string.player_lock), onClick = onLock)
                ToolChip(scaleLabel, Icons.Default.AspectRatio, onCycleScale)
                PlayerIconButton(Icons.Default.ScreenRotation, stringResource(R.string.player_rotate), onClick = onRotate)
                Spacer(Modifier.weight(1f))
                ToolChip(String.format(Locale.US, "%.2gx", speed), Icons.Default.Speed) { onPanel(Panel.SPEED) }
                PlayerIconButton(Icons.Default.PictureInPictureAlt, stringResource(R.string.player_pip), onClick = onPip)
            }
        }
    }
}

/** Preview bubble + seek bar with times. The only part that reads the ticking position. */
@Composable
private fun SeekSection(
    position: () -> Long,
    buffered: () -> Long,
    duration: Long,
    scrubbing: Boolean,
    previewFrame: ImageBitmap?,
    showPreviewFrame: Boolean,
    showRemaining: Boolean,
    accent: Color,
    onScrub: (Long) -> Unit,
    onScrubEnd: () -> Unit,
    onToggleRemaining: () -> Unit
) {
    val pos = position()
    Column(Modifier.fillMaxWidth()) {
        if (scrubbing && duration > 0) {
            SeekPreviewBubble(position = pos, duration = duration, frame = previewFrame, showFrame = showPreviewFrame || previewFrame != null, accent = accent)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Text(formatTime(pos), color = Color.White, fontSize = 13.sp, modifier = Modifier.widthIn(min = 52.dp))
            SeekBar(
                position = pos, buffered = buffered(), duration = duration, accent = accent,
                onScrub = onScrub, onScrubEnd = onScrubEnd,
                modifier = Modifier.weight(1f).height(32.dp).padding(horizontal = 8.dp)
            )
            Text(
                if (showRemaining && duration > 0) "-" + formatTime(duration - pos) else formatTime(duration),
                color = Color.White, fontSize = 13.sp,
                modifier = Modifier.widthIn(min = 52.dp).clickable(onClick = onToggleRemaining)
            )
        }
    }
}

/**
 * Frame + time above the seek bar, following the scrub position. Laid out with zero height so it
 * floats over the controls instead of pushing them up.
 */
@Composable
private fun SeekPreviewBubble(position: Long, duration: Long, frame: ImageBitmap?, showFrame: Boolean, accent: Color) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(0.dp)
            // Roughly the seek bar's horizontal extent (time labels + padding on each side).
            .padding(horizontal = 76.dp)
    ) {
        val w = 160.dp
        val frac = (position.toFloat() / duration).coerceIn(0f, 1f)
        val x = (maxWidth * frac - w / 2).coerceIn(0.dp, (maxWidth - w).coerceAtLeast(0.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .offset(x = x)
                .width(w)
                .wrapContentHeight(Alignment.Bottom, unbounded = true)
                .padding(bottom = 8.dp)
        ) {
            if (showFrame) Box(
                Modifier
                    .width(w)
                    .height(w * 9 / 16)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black)
                    .border(2.dp, accent, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (frame != null) {
                    Image(frame, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                } else {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                formatTime(position),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun SeekBar(
    position: Long,
    buffered: Long,
    duration: Long,
    accent: Color,
    onScrub: (Long) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    fun posAt(x: Float) = (x / widthPx).coerceIn(0f, 1f).let { (it * duration).toLong() }
    Canvas(
        modifier
            .pointerInput(duration) {
                widthPx = size.width.toFloat()
                detectTapGestures { if (duration > 0) { onScrub(posAt(it.x)); onScrubEnd() } }
            }
            .pointerInput(duration) {
                widthPx = size.width.toFloat()
                detectDragGestures(
                    onDragStart = { if (duration > 0) onScrub(posAt(it.x)) },
                    onDragEnd = onScrubEnd,
                    onDragCancel = onScrubEnd
                ) { change, _ -> if (duration > 0) onScrub(posAt(change.position.x)) }
            }
            .semantics { contentDescription = "Seek bar" }
    ) {
        val h = 4.dp.toPx()
        val y = size.height / 2 - h / 2
        val frac = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        val bfrac = if (duration > 0) (buffered.toFloat() / duration).coerceIn(0f, 1f) else 0f
        val r = CornerRadius(h / 2, h / 2)
        drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(0f, y), Size(size.width, h), r)
        drawRoundRect(Color.White.copy(alpha = 0.45f), Offset(0f, y), Size(size.width * bfrac, h), r)
        drawRoundRect(accent, Offset(0f, y), Size(size.width * frac, h), r)
        drawCircle(accent, radius = 7.dp.toPx(), center = Offset(size.width * frac, size.height / 2))
    }
}

@Composable
private fun PlayerIconButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 24.dp,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, modifier = modifier.size(size + 24.dp)) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(size))
    }
}

@Composable
private fun ToolChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.12f),
        modifier = Modifier.padding(horizontal = 4.dp).clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = Color.White, fontSize = 13.sp)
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
    Surface(color = Color(0xEE1A1A1A), shape = RoundedCornerShape(20.dp), modifier = modifier.padding(32.dp).widthIn(max = 420.dp)) {
        Column(Modifier.padding(20.dp)) {
            Text(message, color = Color.White, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onClose) { Text(stringResource(R.string.close)) }
                if (!canSwitchDecoder) TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                if (canSwitchDecoder) TextButton(onClick = onSwitchDecoder) { Text(stringResource(R.string.player_switch_decoder)) }
                if (canRollNext) TextButton(onClick = onNext) { Text(stringResource(R.string.player_next_random)) }
            }
        }
    }
}

// ================================================================================================
// Side panels
// ================================================================================================

@Composable
private fun SidePanel(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = Color(0xF0121212),
        shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
        modifier = Modifier.fillMaxHeight().width(320.dp)
    ) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PlayerIconButton(Icons.Default.Close, stringResource(R.string.close), onClick = onClose)
            }
            content()
        }
    }
}

@Composable
private fun PanelTitle(text: String) {
    Text(text, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
private fun OptionRow(label: String, selected: Boolean, sub: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = if (selected) LocalAccentColor.current else Color.White)
            if (sub != null) Text(sub, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        }
        if (selected) Icon(Icons.Default.Check, null, tint = LocalAccentColor.current)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ChipRow(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val accent = LocalAccentColor.current
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEachIndexed { i, label ->
            Surface(
                shape = RoundedCornerShape(50),
                color = if (i == selectedIndex) accent else Color.White.copy(alpha = 0.12f),
                modifier = Modifier.clickable { onSelect(i) }
            ) {
                Text(label, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 13.sp)
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun AudioPanel(player: Player, tracks: Tracks, names: DefaultTrackNameProvider, boost: Float, onBoost: (Float) -> Unit) {
    PanelTitle(stringResource(R.string.player_audio_track))
    val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    if (groups.isEmpty()) Text(stringResource(R.string.player_no_tracks), color = Color.White.copy(alpha = 0.6f))
    groups.forEach { group ->
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val format = group.getTrackFormat(i)
            OptionRow(names.getTrackName(format), group.isTrackSelected(i), sub = format.sampleMimeType?.substringAfter('/')) {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                    .build()
            }
        }
    }
    HorizontalDivider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.padding(vertical = 8.dp))
    PanelTitle(stringResource(R.string.player_volume_boost))
    ChipRow(listOf("Off", "+25%", "+50%", "+75%", "+100%"), (boost * 4).roundToInt()) { onBoost(it / 4f) }
}

@OptIn(UnstableApi::class)
@Composable
private fun SubtitlePanel(
    player: Player,
    tracks: Tracks,
    names: DefaultTrackNameProvider,
    scale: Float,
    onScale: (Float) -> Unit,
    onLoadFile: () -> Unit
) {
    PanelTitle(stringResource(R.string.player_subtitles))
    val disabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
    val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    val anySelected = groups.any { it.isSelected }
    OptionRow(stringResource(R.string.off), disabled || !anySelected) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
    }
    groups.forEach { group ->
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val format = group.getTrackFormat(i)
            OptionRow(format.label ?: names.getTrackName(format), !disabled && group.isTrackSelected(i)) {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                    .build()
            }
        }
    }
    TextButton(onClick = onLoadFile) { Text(stringResource(R.string.player_load_subtitle)) }
    HorizontalDivider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.padding(vertical = 8.dp))
    PanelTitle(stringResource(R.string.player_subtitle_size))
    ChipRow(listOf("S", "M", "L", "XL"), SUB_SIZES.indexOf(scale).coerceAtLeast(0)) { onScale(SUB_SIZES[it]) }
}

@Composable
private fun SpeedPanel(speed: Float, onSpeed: (Float) -> Unit) {
    PanelTitle(stringResource(R.string.player_speed))
    ChipRow(SPEEDS.map { String.format(Locale.US, "%.2gx", it) }, SPEEDS.indexOfFirst { abs(it - speed) < 0.01f }) { onSpeed(SPEEDS[it]) }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onSpeed((speed - 0.05f).coerceAtLeast(0.1f)) }) { Text("−0.05") }
        Text(String.format(Locale.US, "%.2fx", speed), color = Color.White, modifier = Modifier.padding(horizontal = 8.dp))
        TextButton(onClick = { onSpeed((speed + 0.05f).coerceAtMost(4f)) }) { Text("+0.05") }
    }
}

@Composable
private fun MorePanel(
    scaleMode: ScaleMode,
    onScale: (ScaleMode) -> Unit,
    orientationMode: OrientationMode,
    onOrientation: (OrientationMode) -> Unit,
    repeatOne: Boolean,
    onRepeat: (Boolean) -> Unit,
    backgroundPlay: Boolean,
    onBackgroundPlay: (Boolean) -> Unit,
    hardwareDecoding: Boolean,
    onHardwareDecoding: (Boolean) -> Unit,
    sleepMinutes: Int,
    sleepEndsAt: Long,
    onSleep: (Int) -> Unit,
    onInfo: () -> Unit
) {
    PanelTitle(stringResource(R.string.player_scale))
    ChipRow(ScaleMode.entries.map { stringResource(it.label) }, scaleMode.ordinal) { onScale(ScaleMode.entries[it]) }
    PanelTitle(stringResource(R.string.player_orientation))
    ChipRow(OrientationMode.entries.map { stringResource(orientationLabel(it)) }, orientationMode.ordinal) {
        onOrientation(OrientationMode.entries[it])
    }
    HorizontalDivider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.padding(vertical = 8.dp))
    ToggleRow(stringResource(R.string.player_repeat_one), repeatOne, onRepeat)
    ToggleRow(stringResource(R.string.player_background_play), backgroundPlay, onBackgroundPlay)
    ToggleRow(stringResource(R.string.player_hw_decoding), hardwareDecoding, onHardwareDecoding)
    HorizontalDivider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.padding(vertical = 8.dp))
    PanelTitle(
        if (sleepMinutes > 0) stringResource(R.string.player_sleep_timer_remaining, ((sleepEndsAt - System.currentTimeMillis()) / 60_000 + 1).coerceAtLeast(1))
        else stringResource(R.string.player_sleep_timer)
    )
    ChipRow(
        SLEEP_OPTIONS.map {
            when (it) { 0 -> stringResource(R.string.off); -1 -> stringResource(R.string.player_end_of_video); else -> "$it min" }
        },
        SLEEP_OPTIONS.indexOf(sleepMinutes).coerceAtLeast(0)
    ) { onSleep(SLEEP_OPTIONS[it]) }
    HorizontalDivider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.padding(vertical = 8.dp))
    TextButton(onClick = onInfo) { Text(stringResource(R.string.player_info)) }
}

@OptIn(UnstableApi::class)
@Composable
private fun InfoPanel(player: Player, video: com.mcj130101.randplayer.data.local.entity.VideoEntity?, tracks: Tracks) {
    PanelTitle(stringResource(R.string.player_info))
    val vFormat = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }?.let { g ->
        (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) }
    }
    val aFormat = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }?.let { g ->
        (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) }
    }
    val rows = buildList {
        video?.let {
            add("File" to it.fileName)
            add("Location" to it.path)
            it.sizeBytes?.let { s -> add("Size" to formatBytes(s)) }
        }
        add("Duration" to formatTime(player.duration.coerceAtLeast(0)))
        vFormat?.let { f ->
            add("Video" to listOfNotNull(f.sampleMimeType?.substringAfter('/'), f.codecs).joinToString(" · "))
            add("Resolution" to "${f.width} × ${f.height}")
            if (f.frameRate > 0) add("Frame rate" to String.format(Locale.US, "%.3g fps", f.frameRate))
            if (f.bitrate > 0) add("Video bitrate" to "${f.bitrate / 1000} kbps")
        }
        aFormat?.let { f ->
            add("Audio" to listOfNotNull(f.sampleMimeType?.substringAfter('/'), f.codecs).joinToString(" · "))
            add("Channels" to "${f.channelCount} @ ${f.sampleRate} Hz")
            f.language?.let { l -> add("Language" to l) }
        }
    }
    rows.forEach { (k, v) ->
        Column(Modifier.padding(vertical = 6.dp)) {
            Text(k, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            Text(v, color = Color.White)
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

private fun orientationLabel(mode: OrientationMode) = when (mode) {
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

private fun formatBytes(bytes: Long): String {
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
