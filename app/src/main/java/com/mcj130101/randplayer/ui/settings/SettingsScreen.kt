package com.mcj130101.randplayer.ui.settings

import androidx.compose.material.icons.outlined.Description
import androidx.compose.foundation.BorderStroke
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.mcj130101.randplayer.BuildConfig
import com.mcj130101.randplayer.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PictureInPicture
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcj130101.randplayer.domain.model.AppTheme
import com.mcj130101.randplayer.domain.model.PlayerSelectionMode
import com.mcj130101.randplayer.domain.model.RandomMode

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onOpenStats: () -> Unit = {}
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val players by viewModel.installedPlayers.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    var showPlayerPicker by remember { mutableStateOf(false) }
    var showSourcePicker by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }
    var showLicences by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(viewModel::exportBackup)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importBackup)
    }

    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        snackbar.showSnackbar(
            when (m) {
                is SettingsMessage.BackupDone -> context.getString(R.string.backup_done, m.videos)
                is SettingsMessage.RestoreDone -> context.getString(R.string.restore_done, m.sources, m.videos, m.history)
                is SettingsMessage.Failed -> context.getString(R.string.backup_failed, m.reason)
                SettingsMessage.CacheCleared -> context.getString(R.string.setting_cache_cleared)
            }
        )
        viewModel.clearMessage()
    }

    // Simple search: show only rows whose title contains the query.
    val q = searchQuery.trim()
    fun visible(vararg titles: String) = q.isEmpty() || titles.any { it.contains(q, ignoreCase = true) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), tint = MaterialTheme.colorScheme.onBackground)
                    }
                    IconButton(
                        onClick = {
                            isSearchActive = !isSearchActive
                            if (!isSearchActive) searchQuery = ""
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.settings_search), tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.settings),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )
                if (isSearchActive) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.settings_search_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // ---------------- Appearance ----------------
            val tTheme = stringResource(R.string.setting_theme)
            val tAmoled = stringResource(R.string.setting_amoled)
            val tDynamic = stringResource(R.string.setting_dynamic_color)
            val tAccent = stringResource(R.string.setting_accent)
            if (visible(tTheme, tAmoled, tDynamic, tAccent)) {
                SettingsSectionHeader(title = stringResource(R.string.section_appearance))
                SettingsGroupCard {
                    var themeMenu by remember { mutableStateOf(false) }
                    SettingRowSelector(
                        icon = Icons.Outlined.Palette,
                        title = tTheme,
                        valueText = stringResource(themeLabel(settings.theme)),
                        onClick = { themeMenu = true },
                        dropdownMenu = {
                            DropdownMenu(expanded = themeMenu, onDismissRequest = { themeMenu = false }) {
                                AppTheme.entries.forEach { t ->
                                    DropdownMenuItem(text = { Text(stringResource(themeLabel(t))) }, onClick = { viewModel.setTheme(t); themeMenu = false })
                                }
                            }
                        }
                    )
                    Divider()
                    SettingRowToggle(Icons.Outlined.DarkMode, tAmoled, stringResource(R.string.setting_amoled_desc), settings.amoledBlack, viewModel::setAmoled)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Divider()
                        SettingRowToggle(Icons.Outlined.ColorLens, tDynamic, stringResource(R.string.setting_dynamic_color_desc), settings.dynamicColor, viewModel::setDynamicColor)
                    }
                    Divider()
                    AccentPicker(tAccent, settings.accentColorHex, viewModel::setAccentColor)
                }
            }

            // ---------------- Randomization ----------------
            val tMode = stringResource(R.string.setting_random_mode)
            val tFav = stringResource(R.string.setting_dice_favorites)
            val tUnw = stringResource(R.string.setting_dice_unwatched)
            val tSrc = stringResource(R.string.setting_dice_sources)
            val tShake = stringResource(R.string.setting_play_on_shake)
            if (visible(tMode, tFav, tUnw, tSrc, tShake)) {
                SettingsSectionHeader(title = stringResource(R.string.section_randomization))
                SettingsGroupCard {
                    var randomMenuExpanded by remember { mutableStateOf(false) }
                    SettingRowSelector(
                        icon = Icons.Outlined.Shuffle,
                        title = tMode,
                        valueText = stringResource(randomModeLabel(settings.randomMode)),
                        onClick = { randomMenuExpanded = true },
                        dropdownMenu = {
                            DropdownMenu(expanded = randomMenuExpanded, onDismissRequest = { randomMenuExpanded = false }) {
                                RandomMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(stringResource(randomModeLabel(mode)))
                                                Text(stringResource(randomModeDesc(mode)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        },
                                        onClick = { viewModel.setRandomMode(mode); randomMenuExpanded = false }
                                    )
                                }
                            }
                        }
                    )
                    if (settings.randomMode == RandomMode.SMART_SHUFFLE) {
                        Divider()
                        SettingChipsRow(
                            title = stringResource(R.string.setting_history_limit),
                            options = listOf(10, 25, 50, 100, 200),
                            selected = settings.smartShuffleHistoryLimit,
                            label = { "$it" },
                            onSelect = viewModel::setSmartShuffleLimit
                        )
                    }
                    Divider()
                    SettingRowToggle(Icons.Outlined.FavoriteBorder, tFav, stringResource(R.string.setting_dice_favorites_desc), settings.diceFavoritesOnly, viewModel::setDiceFavoritesOnly)
                    Divider()
                    SettingRowToggle(Icons.Outlined.NewReleases, tUnw, stringResource(R.string.setting_dice_unwatched_desc), settings.diceUnwatchedOnly, viewModel::setDiceUnwatchedOnly)
                    Divider()
                    SettingActionRow(
                        icon = Icons.Outlined.FolderOpen,
                        title = tSrc,
                        subtitle = if (settings.diceSourceIds.isEmpty()) stringResource(R.string.all_sources)
                        else sources.filter { it.id in settings.diceSourceIds }.joinToString { it.name },
                        onClick = { showSourcePicker = true }
                    )
                    Divider()
                    SettingRowToggle(Icons.Outlined.Vibration, tShake, stringResource(R.string.setting_play_on_shake_desc), settings.playOnShakeEnabled, viewModel::setPlayOnShake)
                }
            }

            // ---------------- Playback ----------------
            val tPlayer = stringResource(R.string.setting_player)
            val tSecure = stringResource(R.string.setting_secure_streaming)
            val tResume = stringResource(R.string.setting_resume)
            val tAuto = stringResource(R.string.setting_autoplay_next)
            val tClose = stringResource(R.string.setting_close_on_end)
            val tMini = stringResource(R.string.player_mini_player)
            val tBg = stringResource(R.string.player_background_play)
            val tHw = stringResource(R.string.player_hw_decoding)
            val tOverlays = stringResource(R.string.setting_hide_overlays)
            val tSeek = stringResource(R.string.setting_seek_step)
            val offLabel = stringResource(R.string.off)
            val tCombine = stringResource(R.string.setting_skip_combine)
            val tCache = stringResource(R.string.setting_network_cache)
            val tDownload = stringResource(R.string.setting_download_while_playing)
            if (visible(tPlayer, tSecure, tResume, tAuto, tClose, tMini, tBg, tHw, tOverlays, tSeek, tCombine, tCache, tDownload)) {
                SettingsSectionHeader(title = stringResource(R.string.section_playback))
                SettingsGroupCard {
                    var playerMenuExpanded by remember { mutableStateOf(false) }
                    val specificLabel = viewModel.preferredPlayerLabel(settings.preferredPlayerPackage)
                    SettingRowSelector(
                        icon = Icons.Outlined.PlayCircle,
                        title = tPlayer,
                        valueText = when (settings.playerSelectionMode) {
                            PlayerSelectionMode.SPECIFIC_APP -> specificLabel ?: stringResource(R.string.player_mode_specific)
                            else -> stringResource(playerModeLabel(settings.playerSelectionMode))
                        },
                        onClick = { playerMenuExpanded = true },
                        dropdownMenu = {
                            DropdownMenu(expanded = playerMenuExpanded, onDismissRequest = { playerMenuExpanded = false }) {
                                PlayerSelectionMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(playerModeLabel(mode)) + if (mode == PlayerSelectionMode.SPECIFIC_APP) "…" else "") },
                                        onClick = {
                                            playerMenuExpanded = false
                                            if (mode == PlayerSelectionMode.SPECIFIC_APP) {
                                                // Must pick an app: the old menu set the mode without one, so nothing changed.
                                                viewModel.loadInstalledPlayers()
                                                showPlayerPicker = true
                                            } else {
                                                viewModel.setPlayerSelectionMode(mode)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    )
                    Divider()
                    SettingRowToggle(Icons.Outlined.Lock, tSecure, stringResource(R.string.setting_secure_streaming_desc), settings.secureStreaming, viewModel::setSecureStreaming)
                    Divider()
                    SettingRowToggle(Icons.Outlined.History, tResume, stringResource(R.string.setting_resume_desc), settings.resumePlayback, viewModel::setResumePlayback)
                    Divider()
                    SettingRowToggle(Icons.Outlined.SkipNext, tAuto, stringResource(R.string.setting_autoplay_next_desc), settings.autoPlayNextRandom, viewModel::setAutoPlayNext)
                    Divider()
                    SettingRowToggle(Icons.AutoMirrored.Outlined.ExitToApp, tClose, stringResource(R.string.setting_close_on_end_desc), settings.closePlayerOnEnd, viewModel::setClosePlayerOnEnd)
                    Divider()
                    SettingRowToggle(Icons.Outlined.PictureInPicture, tMini, stringResource(R.string.setting_mini_player_desc), settings.playerMiniPlayer, viewModel::setPlayerMiniPlayer)
                    Divider()
                    SettingRowToggle(Icons.Outlined.Headphones, tBg, stringResource(R.string.setting_background_desc), settings.backgroundPlayback, viewModel::setBackgroundPlayback)
                    Divider()
                    SettingRowToggle(Icons.Outlined.Memory, tHw, stringResource(R.string.setting_hw_desc), settings.hardwareDecoding, viewModel::setHardwareDecoding)
                    Divider()
                    SettingRowToggle(Icons.Outlined.LayersClear, tOverlays, stringResource(R.string.setting_hide_overlays_desc), settings.hideOverlays, viewModel::setHideOverlays)
                    Divider()
                    SettingChipsRow(
                        title = tSeek,
                        options = listOf(5, 10, 15, 30),
                        selected = settings.seekStepSeconds,
                        label = { "${it}s" },
                        onSelect = viewModel::setSeekStep
                    )
                    Divider()
                    SettingChipsRow(
                        title = tCombine,
                        options = listOf(0, 250, 350, 500),
                        selected = settings.skipDebounceMs,
                        label = { if (it == 0) offLabel else "$it ms" },
                        onSelect = viewModel::setSkipDebounce
                    )
                    Divider()
                    SettingChipsRow(
                        title = tCache,
                        options = listOf(0, 256, 512, 1024),
                        selected = settings.networkCacheMb,
                        label = { when (it) { 0 -> offLabel; 1024 -> "1 GB"; else -> "$it MB" } },
                        onSelect = viewModel::setNetworkCache
                    )
                    Divider()
                    SettingRowToggle(
                        Icons.Outlined.Download,
                        stringResource(R.string.setting_download_while_playing),
                        stringResource(R.string.setting_download_while_playing_desc),
                        settings.downloadWhilePlaying,
                        viewModel::setDownloadWhilePlaying
                    )
                    Divider()
                    SettingActionRow(
                        Icons.Outlined.DeleteSweep,
                        stringResource(R.string.setting_clear_cache),
                        stringResource(R.string.setting_clear_cache_desc),
                        viewModel::clearVideoCache
                    )
                }
            }

            // ---------------- Sync ----------------
            val tAutoSync = stringResource(R.string.setting_auto_sync)
            if (visible(tAutoSync, stringResource(R.string.setting_sync_interval), stringResource(R.string.setting_wifi_only))) {
                SettingsSectionHeader(title = stringResource(R.string.section_sync))
                SettingsGroupCard {
                    SettingRowToggle(Icons.Outlined.Sync, tAutoSync, stringResource(R.string.setting_auto_sync_desc), settings.autoSyncEnabled, viewModel::setAutoSync)
                    if (settings.autoSyncEnabled) {
                        Divider()
                        SettingChipsRow(
                            title = stringResource(R.string.setting_sync_interval),
                            options = listOf(1, 3, 6, 12, 24),
                            selected = settings.syncIntervalHours,
                            label = { "${it}h" },
                            onSelect = viewModel::setSyncInterval
                        )
                        Divider()
                        SettingRowToggle(Icons.Outlined.Wifi, stringResource(R.string.setting_wifi_only), stringResource(R.string.setting_wifi_only_desc), settings.syncWifiOnly, viewModel::setSyncWifiOnly)
                        Divider()
                        SettingRowToggle(Icons.Outlined.BatteryChargingFull, stringResource(R.string.setting_charging_only), stringResource(R.string.setting_charging_only_desc), settings.syncWhileCharging, viewModel::setSyncWhileCharging)
                    }
                    Divider()
                    SettingRowToggle(Icons.Outlined.Update, stringResource(R.string.setting_sync_before_play), stringResource(R.string.setting_sync_before_play_desc), settings.syncBeforePlayback, viewModel::setSyncBeforePlayback)
                }
            }

            // ---------------- Data ----------------
            if (visible(stringResource(R.string.setting_backup), stringResource(R.string.setting_restore), stringResource(R.string.stats_title))) {
                SettingsSectionHeader(title = stringResource(R.string.section_data))
                SettingsGroupCard {
                    SettingActionRow(Icons.Outlined.BarChart, stringResource(R.string.stats_title), stringResource(R.string.stats_desc), onOpenStats)
                    Divider()
                    SettingActionRow(Icons.Outlined.Upload, stringResource(R.string.setting_backup), stringResource(R.string.setting_backup_desc)) {
                        exportLauncher.launch("randplayer-backup.json")
                    }
                    Divider()
                    SettingActionRow(Icons.Outlined.Download, stringResource(R.string.setting_restore), stringResource(R.string.setting_restore_desc)) {
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                }
            }

            // ---------------- About ----------------
            SettingsSectionHeader(title = stringResource(R.string.section_about))
            SettingsGroupCard {
                SettingActionRow(
                    icon = Icons.Outlined.Info,
                    title = stringResource(R.string.about_app),
                    subtitle = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    onClick = { showAbout = true }
                )
                Divider()
                SettingActionRow(
                    icon = Icons.Outlined.PrivacyTip,
                    title = stringResource(R.string.privacy_policy),
                    subtitle = stringResource(R.string.privacy_policy_desc),
                    onClick = { showPrivacyPolicy = true }
                )
                Divider()
                SettingActionRow(
                    icon = Icons.Outlined.Description,
                    title = stringResource(R.string.licences),
                    subtitle = stringResource(R.string.licences_desc),
                    onClick = { showLicences = true }
                )
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    if (showAbout) AboutDialog(onDismiss = { showAbout = false })
    if (showLicences) LicencesDialog(onDismiss = { showLicences = false })
    if (showPrivacyPolicy) PrivacyPolicyDialog(onDismiss = { showPrivacyPolicy = false })

    if (showPlayerPicker) {
        AlertDialog(
            onDismissRequest = { showPlayerPicker = false },
            title = { Text(stringResource(R.string.choose_player_app)) },
            text = {
                if (players.isEmpty()) {
                    Text(stringResource(R.string.no_player_apps))
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        players.forEach { app ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.choosePlayerApp(app.packageName)
                                        showPlayerPicker = false
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(app.label, modifier = Modifier.weight(1f))
                                if (settings.playerSelectionMode == PlayerSelectionMode.SPECIFIC_APP &&
                                    settings.preferredPlayerPackage == app.packageName
                                ) Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPlayerPicker = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (showSourcePicker) {
        var selected by remember { mutableStateOf(settings.diceSourceIds) }
        AlertDialog(
            onDismissRequest = { showSourcePicker = false },
            title = { Text(stringResource(R.string.setting_dice_sources)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.setting_dice_sources_hint), style = MaterialTheme.typography.bodySmall)
                    sources.forEach { src ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                selected = if (src.id in selected) selected - src.id else selected + src.id
                            }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = src.id in selected, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Text(src.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.setDiceSourceIds(selected); showSourcePicker = false }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setDiceSourceIds(emptySet()); showSourcePicker = false }) { Text(stringResource(R.string.all_sources)) }
            }
        )
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

private val ACCENTS = listOf("#3B82F6", "#8B5CF6", "#EC4899", "#EF4444", "#F97316", "#EAB308", "#22C55E", "#14B8A6", "#64748B")

@Composable
private fun AccentPicker(title: String, current: String, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ACCENTS.forEach { hex ->
                val color = Color(android.graphics.Color.parseColor(hex))
                val isSelected = hex.equals(current, ignoreCase = true)
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(if (isSelected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        .clickable { onPick(hex) }
                        .semantics { contentDescription = hex }
                )
            }
        }
    }
}

@Composable
private fun <T> SettingChipsRow(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        // Chips share the row equally and never wrap their text: one that doesn't fit moves to
        // the next line instead of being squeezed (narrow screens, large font sizes).
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            options.forEach { opt ->
                FilterChip(
                    selected = opt == selected,
                    onClick = { onSelect(opt) },
                    label = {
                        Text(
                            label(opt),
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun themeLabel(t: AppTheme) = when (t) {
    AppTheme.SYSTEM -> R.string.theme_system
    AppTheme.LIGHT -> R.string.theme_light
    AppTheme.DARK -> R.string.theme_dark
}

private fun randomModeLabel(m: RandomMode) = when (m) {
    RandomMode.UNIFORM -> R.string.mode_uniform
    RandomMode.WEIGHTED -> R.string.mode_weighted
    RandomMode.SMART_SHUFFLE -> R.string.mode_smart
    RandomMode.RANDOM_FOLDER -> R.string.mode_folder
}

private fun randomModeDesc(m: RandomMode) = when (m) {
    RandomMode.UNIFORM -> R.string.mode_uniform_desc
    RandomMode.WEIGHTED -> R.string.mode_weighted_desc
    RandomMode.SMART_SHUFFLE -> R.string.mode_smart_desc
    RandomMode.RANDOM_FOLDER -> R.string.mode_folder_desc
}

private fun playerModeLabel(m: PlayerSelectionMode) = when (m) {
    PlayerSelectionMode.BUILT_IN -> R.string.player_mode_builtin
    PlayerSelectionMode.SYSTEM_DEFAULT -> R.string.player_mode_default
    PlayerSelectionMode.ASK_EVERY_TIME -> R.string.player_mode_ask
    PlayerSelectionMode.SPECIFIC_APP -> R.string.player_mode_specific
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun SettingsGroupCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingRowToggle(
    icon: ImageVector,
    title: String,
    description: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
    }
}

@Composable
private fun SettingRowSelector(
    icon: ImageVector,
    title: String,
    valueText: String,
    onClick: () -> Unit,
    dropdownMenu: @Composable () -> Unit
) {
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 160.dp)
            )

            Spacer(modifier = Modifier.width(6.dp))

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        dropdownMenu()
    }
}

@Composable
private fun SettingActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
    }
}
