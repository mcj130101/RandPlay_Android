package com.mcj130101.randplayer.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.mcj130101.randplayer.domain.model.AppSettings
import com.mcj130101.randplayer.domain.model.AppTheme
import com.mcj130101.randplayer.domain.model.PlayerSelectionMode
import com.mcj130101.randplayer.domain.model.RandomMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    internal object Keys {
        val RANDOM_MODE = stringPreferencesKey("random_mode")
        val SMART_SHUFFLE_LIMIT = intPreferencesKey("smart_shuffle_limit")
        val PLAY_ON_SHAKE = booleanPreferencesKey("play_on_shake")
        val DICE_FAVORITES_ONLY = booleanPreferencesKey("dice_favorites_only")
        val DICE_UNWATCHED_ONLY = booleanPreferencesKey("dice_unwatched_only")
        val DICE_SOURCE_IDS = stringSetPreferencesKey("dice_source_ids")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val SYNC_INTERVAL = intPreferencesKey("sync_interval")
        val SYNC_WIFI_ONLY = booleanPreferencesKey("sync_wifi_only")
        val SYNC_WHILE_CHARGING = booleanPreferencesKey("sync_while_charging")
        val SYNC_BEFORE_PLAYBACK = booleanPreferencesKey("sync_before_playback")
        val SUPPORTED_EXTENSIONS = stringSetPreferencesKey("supported_extensions")
        val PREFERRED_PLAYER = stringPreferencesKey("preferred_player")
        val PLAYER_SELECTION_MODE = stringPreferencesKey("player_selection_mode")
        val SECURE_STREAMING = booleanPreferencesKey("secure_streaming")
        val NOTIFICATIONS_ASKED = booleanPreferencesKey("notifications_asked")
        val RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next_random")
        val CLOSE_PLAYER_ON_END = booleanPreferencesKey("close_player_on_end")
        val BACKGROUND_PLAYBACK = booleanPreferencesKey("background_playback")
        val HARDWARE_DECODING = booleanPreferencesKey("hardware_decoding")
        val HIDE_OVERLAYS = booleanPreferencesKey("hide_overlays")
        val PLAYER_CLOCK = booleanPreferencesKey("player_show_clock")
        val PLAYER_REMAINING = booleanPreferencesKey("player_show_remaining")
        val PLAYER_AMBIENT = booleanPreferencesKey("player_ambient_mode")
        val PLAYER_SWIPE_VIDEOS = booleanPreferencesKey("player_swipe_videos")
        val PLAYER_MINI = booleanPreferencesKey("player_mini_player")
        val PLAYER_ONE_HANDED = booleanPreferencesKey("player_one_handed")
        val PLAYER_HIDDEN_BUTTONS = stringSetPreferencesKey("player_hidden_buttons")
        val PLAYER_BRIGHTNESS = floatPreferencesKey("player_brightness")
        val PLAYER_BOOST = floatPreferencesKey("player_volume_boost")
        val SEEK_STEP = intPreferencesKey("seek_step_seconds")
        val SKIP_DEBOUNCE = intPreferencesKey("skip_debounce_ms")
        val NETWORK_CACHE_MB = intPreferencesKey("network_cache_mb")
        val DOWNLOAD_WHILE_PLAYING = booleanPreferencesKey("download_while_playing")
        val THEME = stringPreferencesKey("theme")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AMOLED = booleanPreferencesKey("amoled_black")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val LIBRARY_GRID = booleanPreferencesKey("library_grid_view")
    }

    companion object {
        /** Older restores could store 0.0 or 1.0 as a whole number, which a plain read crashes on. */
        private fun Preferences.float(key: Preferences.Key<Float>): Float? = (asMap()[key] as? Number)?.toFloat()

        /** Names of the settings stored as floats, for restoring them from JSON. */
        val FLOAT_KEYS: Set<String> = setOf(Keys.PLAYER_BRIGHTNESS.name, Keys.PLAYER_BOOST.name)
    }

    private inline fun <reified T : Enum<T>> enumOr(value: String?, default: T): T =
        value?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default

    val settingsFlow: Flow<AppSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { p ->
            val d = AppSettings()
            AppSettings(
                randomMode = enumOr(p[Keys.RANDOM_MODE], d.randomMode),
                smartShuffleHistoryLimit = p[Keys.SMART_SHUFFLE_LIMIT] ?: d.smartShuffleHistoryLimit,
                playOnShakeEnabled = p[Keys.PLAY_ON_SHAKE] ?: d.playOnShakeEnabled,
                diceFavoritesOnly = p[Keys.DICE_FAVORITES_ONLY] ?: d.diceFavoritesOnly,
                diceUnwatchedOnly = p[Keys.DICE_UNWATCHED_ONLY] ?: d.diceUnwatchedOnly,
                diceSourceIds = p[Keys.DICE_SOURCE_IDS] ?: d.diceSourceIds,
                autoSyncEnabled = p[Keys.AUTO_SYNC] ?: d.autoSyncEnabled,
                syncIntervalHours = p[Keys.SYNC_INTERVAL] ?: d.syncIntervalHours,
                syncWifiOnly = p[Keys.SYNC_WIFI_ONLY] ?: d.syncWifiOnly,
                syncWhileCharging = p[Keys.SYNC_WHILE_CHARGING] ?: d.syncWhileCharging,
                syncBeforePlayback = p[Keys.SYNC_BEFORE_PLAYBACK] ?: d.syncBeforePlayback,
                supportedExtensions = (p[Keys.SUPPORTED_EXTENSIONS] ?: d.supportedExtensions.toSet()).toList(),
                preferredPlayerPackage = p[Keys.PREFERRED_PLAYER],
                playerSelectionMode = enumOr(p[Keys.PLAYER_SELECTION_MODE], d.playerSelectionMode),
                secureStreaming = p[Keys.SECURE_STREAMING] ?: d.secureStreaming,
                notificationsAsked = p[Keys.NOTIFICATIONS_ASKED] ?: d.notificationsAsked,
                resumePlayback = p[Keys.RESUME_PLAYBACK] ?: d.resumePlayback,
                autoPlayNextRandom = p[Keys.AUTO_PLAY_NEXT] ?: d.autoPlayNextRandom,
                closePlayerOnEnd = p[Keys.CLOSE_PLAYER_ON_END] ?: d.closePlayerOnEnd,
                backgroundPlayback = p[Keys.BACKGROUND_PLAYBACK] ?: d.backgroundPlayback,
                hardwareDecoding = p[Keys.HARDWARE_DECODING] ?: d.hardwareDecoding,
                hideOverlays = p[Keys.HIDE_OVERLAYS] ?: d.hideOverlays,
                playerShowClock = p[Keys.PLAYER_CLOCK] ?: d.playerShowClock,
                playerShowRemaining = p[Keys.PLAYER_REMAINING] ?: d.playerShowRemaining,
                playerAmbientMode = p[Keys.PLAYER_AMBIENT] ?: d.playerAmbientMode,
                playerSwipeVideos = p[Keys.PLAYER_SWIPE_VIDEOS] ?: d.playerSwipeVideos,
                playerMiniPlayer = p[Keys.PLAYER_MINI] ?: d.playerMiniPlayer,
                playerOneHanded = p[Keys.PLAYER_ONE_HANDED] ?: d.playerOneHanded,
                playerHiddenButtons = p[Keys.PLAYER_HIDDEN_BUTTONS] ?: d.playerHiddenButtons,
                playerBrightness = p.float(Keys.PLAYER_BRIGHTNESS) ?: d.playerBrightness,
                playerVolumeBoost = p.float(Keys.PLAYER_BOOST) ?: d.playerVolumeBoost,
                seekStepSeconds = p[Keys.SEEK_STEP] ?: d.seekStepSeconds,
                skipDebounceMs = p[Keys.SKIP_DEBOUNCE] ?: d.skipDebounceMs,
                networkCacheMb = p[Keys.NETWORK_CACHE_MB] ?: d.networkCacheMb,
                downloadWhilePlaying = p[Keys.DOWNLOAD_WHILE_PLAYING] ?: d.downloadWhilePlaying,
                theme = enumOr(p[Keys.THEME], d.theme),
                dynamicColor = p[Keys.DYNAMIC_COLOR] ?: d.dynamicColor,
                amoledBlack = p[Keys.AMOLED] ?: d.amoledBlack,
                accentColorHex = p[Keys.ACCENT_COLOR] ?: d.accentColorHex,
                libraryGridView = p[Keys.LIBRARY_GRID] ?: d.libraryGridView
            )
        }
        .distinctUntilChanged()

    private suspend fun <T> set(key: Preferences.Key<T>, value: T?) {
        dataStore.edit { if (value == null) it.remove(key) else it[key] = value }
    }

    suspend fun updateRandomMode(mode: RandomMode) = set(Keys.RANDOM_MODE, mode.name)
    suspend fun updateSmartShuffleLimit(limit: Int) = set(Keys.SMART_SHUFFLE_LIMIT, limit)
    suspend fun updatePlayOnShake(enabled: Boolean) = set(Keys.PLAY_ON_SHAKE, enabled)
    suspend fun updateDiceFavoritesOnly(enabled: Boolean) = set(Keys.DICE_FAVORITES_ONLY, enabled)
    suspend fun updateDiceUnwatchedOnly(enabled: Boolean) = set(Keys.DICE_UNWATCHED_ONLY, enabled)
    suspend fun updateDiceSourceIds(ids: Set<String>) = set(Keys.DICE_SOURCE_IDS, ids)
    suspend fun updateAutoSync(enabled: Boolean) = set(Keys.AUTO_SYNC, enabled)
    suspend fun updateSyncInterval(hours: Int) = set(Keys.SYNC_INTERVAL, hours)
    suspend fun updateSyncWifiOnly(wifiOnly: Boolean) = set(Keys.SYNC_WIFI_ONLY, wifiOnly)
    suspend fun updateSyncWhileCharging(enabled: Boolean) = set(Keys.SYNC_WHILE_CHARGING, enabled)
    suspend fun updateSyncBeforePlayback(enabled: Boolean) = set(Keys.SYNC_BEFORE_PLAYBACK, enabled)
    suspend fun updateSupportedExtensions(extensions: List<String>) = set(Keys.SUPPORTED_EXTENSIONS, extensions.toSet())
    suspend fun updatePreferredPlayer(packageName: String?) = set(Keys.PREFERRED_PLAYER, packageName)
    suspend fun updatePlayerSelectionMode(mode: PlayerSelectionMode) = set(Keys.PLAYER_SELECTION_MODE, mode.name)
    suspend fun markNotificationsAsked() = set(Keys.NOTIFICATIONS_ASKED, true)
    suspend fun updateSecureStreaming(enabled: Boolean) = set(Keys.SECURE_STREAMING, enabled)
    suspend fun updateResumePlayback(enabled: Boolean) = set(Keys.RESUME_PLAYBACK, enabled)
    suspend fun updateAutoPlayNext(enabled: Boolean) = set(Keys.AUTO_PLAY_NEXT, enabled)
    suspend fun updateClosePlayerOnEnd(enabled: Boolean) = set(Keys.CLOSE_PLAYER_ON_END, enabled)
    suspend fun updateBackgroundPlayback(enabled: Boolean) = set(Keys.BACKGROUND_PLAYBACK, enabled)
    suspend fun updateHardwareDecoding(enabled: Boolean) = set(Keys.HARDWARE_DECODING, enabled)
    suspend fun updateHideOverlays(enabled: Boolean) = set(Keys.HIDE_OVERLAYS, enabled)
    suspend fun updatePlayerShowClock(enabled: Boolean) = set(Keys.PLAYER_CLOCK, enabled)
    suspend fun updatePlayerShowRemaining(enabled: Boolean) = set(Keys.PLAYER_REMAINING, enabled)
    suspend fun updatePlayerAmbientMode(enabled: Boolean) = set(Keys.PLAYER_AMBIENT, enabled)
    suspend fun updatePlayerSwipeVideos(enabled: Boolean) = set(Keys.PLAYER_SWIPE_VIDEOS, enabled)
    suspend fun updatePlayerMiniPlayer(enabled: Boolean) = set(Keys.PLAYER_MINI, enabled)
    suspend fun updatePlayerOneHanded(enabled: Boolean) = set(Keys.PLAYER_ONE_HANDED, enabled)
    suspend fun updatePlayerHiddenButtons(ids: Set<String>) = set(Keys.PLAYER_HIDDEN_BUTTONS, ids)
    suspend fun updatePlayerBrightness(level: Float) = set(Keys.PLAYER_BRIGHTNESS, level)
    suspend fun updatePlayerVolumeBoost(level: Float) = set(Keys.PLAYER_BOOST, level)
    suspend fun updateSeekStep(seconds: Int) = set(Keys.SEEK_STEP, seconds)
    suspend fun updateSkipDebounce(ms: Int) = set(Keys.SKIP_DEBOUNCE, ms)
    suspend fun updateNetworkCache(mb: Int) = set(Keys.NETWORK_CACHE_MB, mb)
    suspend fun updateDownloadWhilePlaying(enabled: Boolean) = set(Keys.DOWNLOAD_WHILE_PLAYING, enabled)
    suspend fun updateTheme(theme: AppTheme) = set(Keys.THEME, theme.name)
    suspend fun updateDynamicColor(enabled: Boolean) = set(Keys.DYNAMIC_COLOR, enabled)
    suspend fun updateAmoled(enabled: Boolean) = set(Keys.AMOLED, enabled)
    suspend fun updateAccentColor(hex: String) = set(Keys.ACCENT_COLOR, hex)
    suspend fun updateLibraryGridView(grid: Boolean) = set(Keys.LIBRARY_GRID, grid)

    /** Raw access for backup/restore. */
    suspend fun snapshot(): Preferences = dataStore.data.catch { emit(emptyPreferences()) }.first()

    suspend fun restore(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        dataStore.edit(block)
    }
}
