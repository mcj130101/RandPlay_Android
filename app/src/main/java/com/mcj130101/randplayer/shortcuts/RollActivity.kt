package com.mcj130101.randplayer.shortcuts

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.playback.PlaybackManager
import com.mcj130101.randplayer.playback.PlayerLauncher
import com.mcj130101.randplayer.playback.PrepareResult
import com.mcj130101.randplayer.ui.components.playErrorMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Invisible trampoline used by the home-screen widget, the Quick Settings tile and the
 * "Roll dice" app shortcut: picks a random video, launches the configured player, finishes.
 * Being an Activity, it's allowed to start other activities from those background entry points.
 */
@AndroidEntryPoint
class RollActivity : ComponentActivity() {

    @Inject lateinit var playbackManager: PlaybackManager
    @Inject lateinit var playerLauncher: PlayerLauncher
    @Inject lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) { finish(); return }
        lifecycleScope.launch {
            when (val result = playbackManager.rollRandom()) {
                is PrepareResult.Ready -> {
                    val error = playerLauncher.launch(this@RollActivity, result.source, settingsRepository.settingsFlow.first())
                    if (error != null) Toast.makeText(this@RollActivity, playErrorMessage(error), Toast.LENGTH_LONG).show()
                }
                is PrepareResult.Failed ->
                    Toast.makeText(this@RollActivity, playErrorMessage(result.error), Toast.LENGTH_LONG).show()
            }
            finish()
            overrideTransitionCompat()
        }
    }

    @Suppress("DEPRECATION")
    private fun overrideTransitionCompat() {
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }
}
