package com.mcj130101.randplayer.player

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.ui.theme.RandPlayerTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class OrientationMode { AUTO_VIDEO, SENSOR, LANDSCAPE, PORTRAIT }

@AndroidEntryPoint
class PlayerActivity : ComponentActivity() {

    @Inject lateinit var playerHolder: PlayerHolder

    private val viewModel: PlayerViewModel by viewModels()
    private val inPip = mutableStateOf(false)
    private val orientationMode = mutableStateOf(OrientationMode.AUTO_VIDEO)
    private var videoAspect: Rational? = null
    /** Closing into the in-app mini player: keep the player alive and playing. */
    private var leavingToMini = false

    private val listener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width <= 0 || videoSize.height <= 0) return
            val w = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt()
            videoAspect = Rational(w, videoSize.height).coerceForPip()
            applyOrientation()
            updatePipParams()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            // Keep the screen on only while actually playing.
            if (isPlaying) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            updatePipParams()
            if (!isPlaying) viewModel.saveProgress()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) viewModel.onPlaybackEnded(::closeAfterEnd)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        playerHolder.openScreens++
        setPlayerTransitions()
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        hideSystemBars()

        lifecycleScope.launch {
            viewModel.initialSettings()
            handleIntent(intent)
        }
        viewModel.player.addListener(listener)
        // Each video gets the orientation picked for it last time (or follows its shape).
        lifecycleScope.launch {
            viewModel.state.map { it.video?.id }.distinctUntilChanged().collect { id ->
                orientationMode.value = viewModel.orientationFor(id)
                applyOrientation()
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = close()
        })
        // Media session (notification, headset & lock-screen controls).
        // Plain startService: we're in the foreground, and Media3 promotes the service itself
        // once playback starts (startForegroundService would crash if nothing ever plays).
        runCatching { startService(Intent(this, PlaybackService::class.java)) }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            RandPlayerTheme(accentColorHex = settings.accentColorHex, darkTheme = true) {
                PlayerScreen(
                    viewModel = viewModel,
                    inPip = inPip.value,
                    orientationMode = orientationMode.value,
                    onOrientationModeChange = {
                        orientationMode.value = it
                        viewModel.saveOrientation(it)
                        applyOrientation()
                    },
                    onEnterPip = { enterPip() },
                    onBack = ::close,
                    onShowInFolder = ::showInFolder
                )
            }
        }
    }

    /**
     * Volume up while the player is muted (quick-mute button) brings the sound back. The key still
     * goes on to the system, so the volume changes and its slider shows as usual.
     */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) {
            val player = viewModel.player
            if (player.volume == 0f) player.volume = 1f
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        val videoId = intent.getStringExtra(EXTRA_VIDEO_ID)
        when {
            videoId != null -> viewModel.openVideo(videoId)
            intent.action == Intent.ACTION_VIEW && intent.data != null ->
                viewModel.openUri(intent.data!!, intent.getStringExtra("title") ?: intent.getStringExtra(Intent.EXTRA_TITLE))
            else -> {
                // From the media notification: show whatever is playing.
                val item = playerHolder.current?.currentMediaItem
                val uri = item?.localConfiguration?.uri
                when {
                    item != null && item.mediaId.isNotEmpty() -> viewModel.openVideo(item.mediaId)
                    uri != null -> viewModel.openUri(uri, item.mediaMetadata.title?.toString())
                    else -> finish()
                }
            }
        }
    }

    /** Zoom/fade the player in over the app and back out when it closes. */
    private fun setPlayerTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.player_enter, R.anim.hold)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.hold, R.anim.player_exit)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.player_enter, R.anim.hold)
        }
    }

    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.hold, R.anim.player_exit)
        }
    }

    /** Back / close: hands a playing video to the in-app mini player when that is turned on. */
    private fun close() {
        if (viewModel.enterMiniPlayer()) {
            leavingToMini = true
            // Started from the widget / tile / shortcut there is no app screen to show it in.
            if (isTaskRoot) startActivity(Intent(this, com.mcj130101.randplayer.MainActivity::class.java))
        }
        finish()
    }

    /** Opens the video's folder in the app's file explorer. */
    private fun showInFolder(sourceId: String, folder: String) {
        if (viewModel.enterMiniPlayer()) leavingToMini = true
        startActivity(
            Intent(this, com.mcj130101.randplayer.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(com.mcj130101.randplayer.MainActivity.EXTRA_EXPLORE_SOURCE, sourceId)
                .putExtra(com.mcj130101.randplayer.MainActivity.EXTRA_EXPLORE_FOLDER, folder)
        )
        finish()
    }

    /** Leaves the player when a video finishes; lands on the app's home screen. */
    private fun closeAfterEnd() {
        if (isFinishing || isDestroyed) return
        // Started from the widget / tile / shortcut there is no app screen underneath: open it.
        if (isTaskRoot && intent.getStringExtra(EXTRA_VIDEO_ID) != null) {
            startActivity(Intent(this, com.mcj130101.randplayer.MainActivity::class.java))
        }
        finish()
    }

    private fun applyOrientation() {
        requestedOrientation = when (orientationMode.value) {
            OrientationMode.SENSOR -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            OrientationMode.AUTO_VIDEO -> {
                val a = videoAspect
                when {
                    a == null -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    a.toFloat() >= 1f -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                }
            }
        }
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    // ---- Picture-in-picture ---------------------------------------------------------

    private fun pipSupported() =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun updatePipParams() {
        if (!pipSupported() || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val builder = PictureInPictureParams.Builder()
        videoAspect?.let { builder.setAspectRatio(it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(playerHolder.current?.isPlaying == true)
            builder.setSeamlessResizeEnabled(true)
        }
        runCatching { setPictureInPictureParams(builder.build()) }
    }

    private fun enterPip() {
        if (!pipSupported() || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val builder = PictureInPictureParams.Builder()
        videoAspect?.let { builder.setAspectRatio(it) }
        runCatching { enterPictureInPictureMode(builder.build()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Pre-Android 12 has no auto-enter: do it manually when leaving while playing.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && playerHolder.current?.isPlaying == true) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
    }

    // ---- Lifecycle ------------------------------------------------------------------

    override fun onStop() {
        super.onStop()
        viewModel.saveProgress()
        val background = viewModel.settings.value.backgroundPlayback
        // Leaving PiP (closed) or going to background without background playback: pause.
        if (!background && !isInPictureInPictureMode && !leavingToMini) playerHolder.current?.pause()
    }

    override fun onDestroy() {
        playerHolder.openScreens--
        playerHolder.current?.removeListener(listener)
        if (isFinishing && !leavingToMini) {
            val keepPlaying = viewModel.settings.value.backgroundPlayback && playerHolder.current?.isPlaying == true
            if (!keepPlaying) {
                stopService(Intent(this, PlaybackService::class.java))
                playerHolder.release()
            }
        }
        super.onDestroy()
    }

    private fun Rational.coerceForPip(): Rational {
        // Android only accepts PiP ratios between 1:2.39 and 2.39:1.
        val v = toFloat()
        return when {
            v > 2.39f -> Rational(239, 100)
            v < 1 / 2.39f -> Rational(100, 239)
            else -> this
        }
    }

    companion object {
        const val EXTRA_VIDEO_ID = "video_id"
    }
}
