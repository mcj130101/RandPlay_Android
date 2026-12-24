package com.mcj130101.randplayer.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcj130101.randplayer.data.backup.BackupManager
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.domain.model.AppSettings
import com.mcj130101.randplayer.domain.model.AppTheme
import com.mcj130101.randplayer.domain.model.PlayerSelectionMode
import com.mcj130101.randplayer.domain.model.RandomMode
import com.mcj130101.randplayer.playback.PlayerLauncher
import com.mcj130101.randplayer.playback.VideoPlayerApp
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface SettingsMessage {
    data class BackupDone(val videos: Int) : SettingsMessage
    data class RestoreDone(val sources: Int, val videos: Int, val history: Int) : SettingsMessage
    data class Failed(val reason: String) : SettingsMessage
    data object CacheCleared : SettingsMessage
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    sourceRepository: SourceRepository,
    private val playerLauncher: PlayerLauncher,
    private val backupManager: BackupManager,
    private val playerHolder: com.mcj130101.randplayer.player.PlayerHolder
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val sources: StateFlow<List<VideoSourceEntity>> = sourceRepository.getAllSources()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _players = MutableStateFlow<List<VideoPlayerApp>>(emptyList())
    val installedPlayers: StateFlow<List<VideoPlayerApp>> = _players.asStateFlow()

    private val _message = MutableStateFlow<SettingsMessage?>(null)
    val message: StateFlow<SettingsMessage?> = _message.asStateFlow()

    private fun update(block: suspend SettingsRepository.() -> Unit) {
        viewModelScope.launch { settingsRepository.block() }
    }

    fun setRandomMode(mode: RandomMode) = update { updateRandomMode(mode) }
    fun setSmartShuffleLimit(limit: Int) = update { updateSmartShuffleLimit(limit) }
    fun setPlayOnShake(enabled: Boolean) = update { updatePlayOnShake(enabled) }
    fun setDiceFavoritesOnly(enabled: Boolean) = update { updateDiceFavoritesOnly(enabled) }
    fun setDiceUnwatchedOnly(enabled: Boolean) = update { updateDiceUnwatchedOnly(enabled) }
    fun setDiceSourceIds(ids: Set<String>) = update { updateDiceSourceIds(ids) }

    fun setTheme(theme: AppTheme) = update { updateTheme(theme) }
    fun setDynamicColor(enabled: Boolean) = update { updateDynamicColor(enabled) }
    fun setAmoled(enabled: Boolean) = update { updateAmoled(enabled) }
    fun setAccentColor(hex: String) = update { updateAccentColor(hex) }

    fun setAutoSync(enabled: Boolean) = update { updateAutoSync(enabled) }
    fun setSyncInterval(hours: Int) = update { updateSyncInterval(hours) }
    fun setSyncWifiOnly(enabled: Boolean) = update { updateSyncWifiOnly(enabled) }
    fun setSyncWhileCharging(enabled: Boolean) = update { updateSyncWhileCharging(enabled) }
    fun setSyncBeforePlayback(enabled: Boolean) = update { updateSyncBeforePlayback(enabled) }

    fun setPlayerSelectionMode(mode: PlayerSelectionMode) = update { updatePlayerSelectionMode(mode) }
    fun setSecureStreaming(enabled: Boolean) = update { updateSecureStreaming(enabled) }
    fun markNotificationsAsked() = update { markNotificationsAsked() }
    fun setResumePlayback(enabled: Boolean) = update { updateResumePlayback(enabled) }
    fun setAutoPlayNext(enabled: Boolean) = update { updateAutoPlayNext(enabled) }
    fun setClosePlayerOnEnd(enabled: Boolean) = update { updateClosePlayerOnEnd(enabled) }
    fun setPlayerMiniPlayer(enabled: Boolean) = update { updatePlayerMiniPlayer(enabled) }
    fun setBackgroundPlayback(enabled: Boolean) = update { updateBackgroundPlayback(enabled) }
    fun setHardwareDecoding(enabled: Boolean) = update { updateHardwareDecoding(enabled) }
    fun setHideOverlays(enabled: Boolean) = update { updateHideOverlays(enabled) }
    fun setSeekStep(seconds: Int) = update { updateSeekStep(seconds) }
    fun setSkipDebounce(ms: Int) = update { updateSkipDebounce(ms) }
    fun setNetworkCache(mb: Int) = update { updateNetworkCache(mb) }
    fun setDownloadWhilePlaying(enabled: Boolean) = update { updateDownloadWhilePlaying(enabled) }

    fun clearVideoCache() {
        viewModelScope.launch {
            playerHolder.clearCache()
            _message.value = SettingsMessage.CacheCleared
        }
    }

    /** Picking a specific app stores the package *and* switches the mode, so it takes effect. */
    fun choosePlayerApp(packageName: String) = update {
        updatePreferredPlayer(packageName)
        updatePlayerSelectionMode(PlayerSelectionMode.SPECIFIC_APP)
    }

    fun loadInstalledPlayers() {
        viewModelScope.launch {
            _players.value = withContext(Dispatchers.IO) { playerLauncher.installedVideoPlayers() }
        }
    }

    fun preferredPlayerLabel(pkg: String?): String? = playerLauncher.appLabel(pkg)

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            _message.value = runCatching { SettingsMessage.BackupDone(backupManager.export(uri)) }
                .getOrElse { SettingsMessage.Failed(it.message ?: it.toString()) }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            _message.value = runCatching {
                backupManager.import(uri).let { SettingsMessage.RestoreDone(it.sources, it.videos, it.history) }
            }.getOrElse { SettingsMessage.Failed(it.message ?: it.toString()) }
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
