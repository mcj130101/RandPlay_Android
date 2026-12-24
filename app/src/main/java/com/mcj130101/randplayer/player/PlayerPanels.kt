package com.mcj130101.randplayer.player

import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.DefaultTrackNameProvider
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.domain.model.AppSettings
import com.mcj130101.randplayer.ui.theme.LocalAccentColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// ================================================================================================
// Shell and building blocks
// ================================================================================================

private val CardColor = Color.White.copy(alpha = 0.06f)
private val CardShape = RoundedCornerShape(16.dp)
private val Dim = Color.White.copy(alpha = 0.6f)

private const val MIN_SPEED = 0.1f
private const val MAX_SPEED = 4f
private const val SPEED_STEP = 0.05f

/**
 * Right-hand shelf: a fixed header (icon or back arrow, title, close) over a scrolling list of
 * grouped sections.
 */
@Composable
internal fun SidePanel(
    title: String,
    icon: ImageVector,
    onBack: (() -> Unit)?,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = Color(0xF2121214),
        shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
        modifier = Modifier.fillMaxHeight().widthIn(max = 320.dp).fillMaxWidth()
    ) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (onBack != null) 4.dp else 18.dp, end = 4.dp, top = 8.dp, bottom = 6.dp)
            ) {
                if (onBack != null) {
                    PlayerIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), size = 20.dp, onClick = onBack)
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(32.dp).clip(CircleShape).background(LocalAccentColor.current.copy(alpha = 0.22f))
                    ) { Icon(icon, null, tint = LocalAccentColor.current, modifier = Modifier.size(18.dp)) }
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                PlayerIconButton(Icons.Rounded.Close, stringResource(R.string.close), size = 18.dp, onClick = onClose)
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 20.dp)
            ) {
                content()
            }
        }
    }
}

/** Labelled group: small caps heading over a rounded card holding the rows. */
@Composable
internal fun PanelSection(
    title: String?,
    icon: ImageVector? = null,
    trailing: String? = null,
    contentPadding: PaddingValues = PaddingValues(vertical = 4.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 8.dp)) {
                if (icon != null) {
                    Icon(icon, null, tint = Dim, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    title.uppercase(Locale.getDefault()), color = Dim, fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp, letterSpacing = 1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (trailing != null) {
                    Text(trailing, color = LocalAccentColor.current, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(CardShape).background(CardColor).padding(contentPadding),
            content = content
        )
    }
}

/** Hairline between rows of one card, indented past the row icons. */
@Composable
internal fun RowDivider(indent: Dp = 46.dp) {
    HorizontalDivider(color = Color.White.copy(alpha = 0.07f), modifier = Modifier.padding(start = indent, end = 12.dp))
}

@Composable
private fun RowIcon(icon: ImageVector, tint: Color = Color.White.copy(alpha = 0.85f)) {
    Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(14.dp))
}

/** Switch row with an optional icon and one-line explanation. */
@Composable
internal fun ToggleRow(label: String, checked: Boolean, icon: ImageVector? = null, sub: String? = null, onChange: (Boolean) -> Unit) {
    val accent = LocalAccentColor.current
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) RowIcon(icon)
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(label, color = Color.White, fontSize = 14.sp)
            if (sub != null) Text(sub, color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color.White),
            modifier = Modifier.graphicsLayer { scaleX = 0.8f; scaleY = 0.8f }
        )
    }
}

/** Row that opens a sub-page or runs an action. */
@Composable
private fun NavRow(icon: ImageVector, label: String, sub: String? = null, tint: Color = Color.White.copy(alpha = 0.85f), onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon, tint)
        Column(Modifier.weight(1f)) {
            Text(label, color = Color.White, fontSize = 14.sp)
            if (sub != null) Text(sub, color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(20.dp))
    }
}

/** Radio-style row for track lists. */
@Composable
private fun OptionRow(label: String, selected: Boolean, sub: String? = null, onClick: () -> Unit) {
    val accent = LocalAccentColor.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(2.dp, if (selected) accent else Color.White.copy(alpha = 0.35f), CircleShape)
                .background(if (selected) accent else Color.Transparent)
        ) { if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(13.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label, color = Color.White, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (sub != null) Text(sub, color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
        }
    }
}

/** iOS-style segmented control: equal segments, the selected one filled with the accent. */
@Composable
private fun SegmentedSelector(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val accent = LocalAccentColor.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.3f))
            .padding(3.dp)
    ) {
        options.forEachIndexed { i, label ->
            val selected = i == selectedIndex
            val bg by animateColorAsState(if (selected) accent else Color.Transparent, label = "segment")
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .clickable { onSelect(i) }
            ) {
                Text(
                    label, color = if (selected) Color.White else Color.White.copy(alpha = 0.75f), fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false
                )
            }
        }
    }
}

/** Grid of tappable tiles (icon over label); the selected tile is outlined in the accent. */
@Composable
private fun OptionTiles(options: List<Pair<ImageVector?, String>>, selectedIndex: Int, columns: Int, onSelect: (Int) -> Unit) {
    val accent = LocalAccentColor.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.withIndex().chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (i, opt) ->
                    val selected = i == selectedIndex
                    val shape = RoundedCornerShape(12.dp)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(if (opt.first != null) 64.dp else 44.dp)
                            .clip(shape)
                            .background(if (selected) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f))
                            .border(1.5.dp, if (selected) accent else Color.Transparent, shape)
                            .clickable { onSelect(i) }
                            .padding(horizontal = 4.dp)
                    ) {
                        opt.first?.let {
                            Icon(it, null, tint = if (selected) accent else Color.White.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.height(5.dp))
                        }
                        Text(
                            opt.second, color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ================================================================================================
// Audio · subtitles
// ================================================================================================

@OptIn(UnstableApi::class)
@Composable
internal fun AudioPanel(player: Player, tracks: Tracks, names: DefaultTrackNameProvider, boost: Float, onBoost: (Float) -> Unit) {
    PanelSection(stringResource(R.string.player_audio_track), Icons.Rounded.Audiotrack) {
        val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        if (groups.isEmpty()) EmptyRow(stringResource(R.string.player_no_tracks))
        var first = true
        groups.forEach { group ->
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                if (!first) RowDivider()
                first = false
                val format = group.getTrackFormat(i)
                OptionRow(names.getTrackName(format), group.isTrackSelected(i), sub = format.sampleMimeType?.substringAfter('/')) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                        .build()
                }
            }
        }
    }
    PanelSection(
        stringResource(R.string.player_volume_boost), Icons.AutoMirrored.Rounded.VolumeUp,
        trailing = if (boost > 0f) "+${(boost * 100).roundToInt()}%" else null,
        contentPadding = PaddingValues(10.dp)
    ) {
        SegmentedSelector(listOf(stringResource(R.string.off), "+25%", "+50%", "+75%", "+100%"), (boost * 4).roundToInt()) { onBoost(it / 4f) }
        Hint(stringResource(R.string.player_volume_boost_hint))
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun SubtitlePanel(
    player: Player,
    tracks: Tracks,
    names: DefaultTrackNameProvider,
    scale: Float,
    onScale: (Float) -> Unit,
    onLoadFile: () -> Unit
) {
    PanelSection(stringResource(R.string.player_subtitle_track), Icons.Rounded.ClosedCaption) {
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
                RowDivider()
                val format = group.getTrackFormat(i)
                OptionRow(format.label ?: names.getTrackName(format), !disabled && group.isTrackSelected(i)) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                        .build()
                }
            }
        }
    }
    PanelSection(null) {
        NavRow(Icons.Rounded.FileOpen, stringResource(R.string.player_load_subtitle), onClick = onLoadFile)
    }
    PanelSection(stringResource(R.string.player_subtitle_size), Icons.Rounded.FormatSize, contentPadding = PaddingValues(10.dp)) {
        SegmentedSelector(listOf("S", "M", "L", "XL"), SUB_SIZES.indexOf(scale).coerceAtLeast(0)) { onScale(SUB_SIZES[it]) }
    }
}

@Composable
private fun EmptyRow(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
}

// ================================================================================================
// Speed
// ================================================================================================

/** Big readout, a stepped selector over the presets, and −/+ fine steps around a typed value. */
@Composable
internal fun SpeedPanel(speed: Float, onSpeed: (Float) -> Unit) {
    val accent = LocalAccentColor.current
    fun set(v: Float) = onSpeed(((v / SPEED_STEP).roundToInt() * SPEED_STEP).coerceIn(MIN_SPEED, MAX_SPEED))

    PanelSection(null, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 14.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(plainSpeed(speed) + "×", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Text(
                when {
                    abs(speed - 1f) < 0.001f -> stringResource(R.string.player_speed_normal)
                    speed < 1f -> stringResource(R.string.player_speed_slower)
                    else -> stringResource(R.string.player_speed_faster)
                },
                color = if (abs(speed - 1f) < 0.001f) Dim else accent, fontSize = 12.sp, fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.height(18.dp))
        SpeedStepSelector(speed, accent, onSpeed)
    }

    PanelSection(stringResource(R.string.player_speed_custom), Icons.Rounded.Tune, contentPadding = PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StepButton(Icons.Rounded.Remove, stringResource(R.string.player_speed_decrease), enabled = speed > MIN_SPEED + 0.001f) { set(speed - SPEED_STEP) }
            SpeedInput(speed, onCommit = ::set, modifier = Modifier.weight(1f))
            StepButton(Icons.Rounded.Add, stringResource(R.string.player_speed_increase), enabled = speed < MAX_SPEED - 0.001f) { set(speed + SPEED_STEP) }
        }
        Hint(stringResource(R.string.player_speed_custom_hint))
    }

    if (abs(speed - 1f) > 0.001f) {
        PanelSection(null) {
            NavRow(Icons.Rounded.Speed, stringResource(R.string.player_speed_reset), tint = accent) { onSpeed(1f) }
        }
    }
    Hint(stringResource(R.string.player_speed_hold_hint))
}

/** "1", "1.25", "0.5" */
internal fun plainSpeed(speed: Float): String =
    String.format(Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.')

/** Where [speed] falls on the evenly spaced preset ticks (fractional between two presets). */
private fun speedPosition(speed: Float): Float {
    if (speed <= SPEEDS.first()) return 0f
    for (i in 0 until SPEEDS.lastIndex) {
        val a = SPEEDS[i]; val b = SPEEDS[i + 1]
        if (speed <= b) return i + (speed - a) / (b - a)
    }
    return SPEEDS.lastIndex.toFloat()
}

/** Preset ticks to label under the track (the rest are too close together for text). */
private val LABELLED_SPEEDS = setOf(0.25f, 1f, 1.5f, 2f, 4f)

/** Track with a dot per preset; tap or slide to snap to one. */
@Composable
private fun SpeedStepSelector(speed: Float, accent: Color, onSelect: (Float) -> Unit) {
    val select by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(speed)
    val n = SPEEDS.size
    val pos by animateFloatAsState(speedPosition(speed), label = "speedPos")
    val inset = 14.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val trackWidth = maxWidth - inset * 2
        Column {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .semantics { contentDescription = "Speed presets" }
                    .pointerInput(Unit) {
                        val insetPx = inset.toPx()
                        fun pick(x: Float) {
                            val i = ((x - insetPx) / (size.width - 2 * insetPx) * (n - 1)).roundToInt().coerceIn(0, n - 1)
                            if (abs(SPEEDS[i] - current) > 0.001f) select(SPEEDS[i])
                        }
                        detectTapGestures { pick(it.x) }
                    }
                    .pointerInput(Unit) {
                        val insetPx = inset.toPx()
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val i = ((change.position.x - insetPx) / (size.width - 2 * insetPx) * (n - 1)).roundToInt().coerceIn(0, n - 1)
                            if (abs(SPEEDS[i] - current) > 0.001f) select(SPEEDS[i])
                        }
                    }
            ) {
                val insetPx = inset.toPx()
                val w = size.width - 2 * insetPx
                val cy = size.height / 2
                val stroke = 4.dp.toPx()
                val thumbX = insetPx + w * pos / (n - 1)
                drawLine(Color.White.copy(alpha = 0.18f), Offset(insetPx, cy), Offset(insetPx + w, cy), stroke, StrokeCap.Round)
                drawLine(accent, Offset(insetPx, cy), Offset(thumbX, cy), stroke, StrokeCap.Round)
                for (i in 0 until n) {
                    val x = insetPx + w * i / (n - 1)
                    val active = i <= pos + 0.001f
                    drawCircle(if (active) Color.White else Color.White.copy(alpha = 0.4f), radius = 2.5.dp.toPx(), center = Offset(x, cy))
                }
                drawCircle(accent.copy(alpha = 0.3f), radius = 14.dp.toPx(), center = Offset(thumbX, cy))
                drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(thumbX, cy))
            }
            Box(Modifier.fillMaxWidth().height(18.dp)) {
                SPEEDS.forEachIndexed { i, s ->
                    if (s !in LABELLED_SPEEDS) return@forEachIndexed
                    val selected = abs(s - speed) < 0.001f
                    Text(
                        plainSpeed(s) + "×",
                        color = if (selected) accent else Color.White.copy(alpha = 0.55f),
                        fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                        modifier = Modifier
                            .width(40.dp)
                            .offset(x = inset + trackWidth * i / (n - 1) - 20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    val accent = LocalAccentColor.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (enabled) accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.05f))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Icon(icon, null, tint = if (enabled) Color.White else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(22.dp))
    }
}

/** Typed speed: applied on Done or when the field loses focus; invalid input turns red and reverts. */
@Composable
private fun SpeedInput(speed: Float, onCommit: (Float) -> Unit, modifier: Modifier = Modifier) {
    val accent = LocalAccentColor.current
    val focus = LocalFocusManager.current
    var text by remember(speed) { mutableStateOf(plainSpeed(speed)) }
    var focused by remember { mutableStateOf(false) }
    val parsed = text.replace(',', '.').toFloatOrNull()
    val valid = parsed != null && parsed in MIN_SPEED..MAX_SPEED
    fun commit() {
        if (valid) onCommit(parsed!!) else text = plainSpeed(speed)
    }
    val shape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.3f))
            .border(1.5.dp, if (!valid) Color(0xFFFF6B6B) else if (focused) accent else Color.White.copy(alpha = 0.1f), shape)
            .padding(horizontal = 12.dp)
    ) {
        BasicTextField(
            value = text,
            onValueChange = { v -> if (v.length <= 5 && v.all { it.isDigit() || it == '.' || it == ',' }) text = v },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit(); focus.clearFocus() }),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { f ->
                    if (focused && !f.isFocused) commit()
                    focused = f.isFocused
                }
        )
        Text("×", color = Dim, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ================================================================================================
// More
// ================================================================================================

@Composable
internal fun MorePanel(
    scaleMode: ScaleMode,
    onScale: (ScaleMode) -> Unit,
    orientationMode: OrientationMode,
    onOrientation: (OrientationMode) -> Unit,
    repeatOne: Boolean,
    onRepeat: (Boolean) -> Unit,
    settings: AppSettings,
    onSetting: (suspend SettingsRepository.() -> Unit) -> Unit,
    onHardwareDecoding: (Boolean) -> Unit,
    onHideOverlays: (Boolean) -> Unit,
    sleepMinutes: Int,
    sleepEndsAt: Long,
    onSleep: (Int) -> Unit,
    onButtons: () -> Unit,
    onInfo: () -> Unit
) {
    // ---- Display -----------------------------------------------------------------------
    PanelSection(stringResource(R.string.player_scale), Icons.Rounded.FitScreen, contentPadding = PaddingValues(10.dp)) {
        OptionTiles(
            ScaleMode.entries.map { scaleIcon(it) to stringResource(it.label) },
            scaleMode.ordinal, columns = 3
        ) { onScale(ScaleMode.entries[it]) }
    }
    PanelSection(stringResource(R.string.player_orientation), Icons.Rounded.ScreenRotation, contentPadding = PaddingValues(10.dp)) {
        OptionTiles(
            OrientationMode.entries.map { orientationIcon(it) to stringResource(orientationLabel(it)) },
            orientationMode.ordinal, columns = 2
        ) { onOrientation(OrientationMode.entries[it]) }
    }

    // ---- Playback ----------------------------------------------------------------------
    PanelSection(stringResource(R.string.section_playback)) {
        ToggleRow(stringResource(R.string.player_repeat_one), repeatOne, Icons.Rounded.RepeatOne, onChange = onRepeat)
        RowDivider()
        ToggleRow(stringResource(R.string.player_background_play), settings.backgroundPlayback, Icons.Rounded.Headphones) { v -> onSetting { updateBackgroundPlayback(v) } }
        RowDivider()
        ToggleRow(stringResource(R.string.player_hw_decoding), settings.hardwareDecoding, Icons.Rounded.Memory, onChange = onHardwareDecoding)
        RowDivider()
        ToggleRow(stringResource(R.string.setting_download_while_playing), settings.downloadWhilePlaying, Icons.Rounded.Download) { v -> onSetting { updateDownloadWhilePlaying(v) } }
        RowDivider()
        ToggleRow(stringResource(R.string.setting_hide_overlays), settings.hideOverlays, Icons.Rounded.LayersClear, onChange = onHideOverlays)
    }

    // ---- Sleep timer -------------------------------------------------------------------
    PanelSection(
        stringResource(R.string.player_sleep_timer), Icons.Rounded.Bedtime,
        trailing = if (sleepMinutes > 0) stringResource(R.string.player_sleep_left, ((sleepEndsAt - System.currentTimeMillis()) / 60_000 + 1).coerceAtLeast(1).toInt()) else null,
        contentPadding = PaddingValues(10.dp)
    ) {
        OptionTiles(
            SLEEP_OPTIONS.map {
                null to when (it) { 0 -> stringResource(R.string.off); -1 -> stringResource(R.string.player_end_of_video_short); else -> "$it min" }
            },
            SLEEP_OPTIONS.indexOf(sleepMinutes).coerceAtLeast(0), columns = 3
        ) { onSleep(SLEEP_OPTIONS[it]) }
    }

    // ---- Look and feel -----------------------------------------------------------------
    PanelSection(stringResource(R.string.player_look_and_feel)) {
        ToggleRow(stringResource(R.string.player_show_clock), settings.playerShowClock, Icons.Rounded.Schedule) { v -> onSetting { updatePlayerShowClock(v) } }
        if (AMBIENT_SUPPORTED) {
            RowDivider()
            ToggleRow(stringResource(R.string.player_ambient_mode), settings.playerAmbientMode, Icons.Rounded.BlurOn) { v -> onSetting { updatePlayerAmbientMode(v) } }
        }
        RowDivider()
        ToggleRow(stringResource(R.string.player_swipe_videos), settings.playerSwipeVideos, Icons.Rounded.SwipeVertical) { v -> onSetting { updatePlayerSwipeVideos(v) } }
        RowDivider()
        ToggleRow(stringResource(R.string.player_mini_player), settings.playerMiniPlayer, Icons.Rounded.PictureInPicture) { v -> onSetting { updatePlayerMiniPlayer(v) } }
        RowDivider()
        ToggleRow(stringResource(R.string.player_one_handed), settings.playerOneHanded, Icons.Rounded.PanTool) { v -> onSetting { updatePlayerOneHanded(v) } }
    }

    // ---- Sub-pages ---------------------------------------------------------------------
    PanelSection(null) {
        NavRow(Icons.Rounded.Tune, stringResource(R.string.player_customise_buttons), onClick = onButtons)
        RowDivider()
        NavRow(Icons.Rounded.Info, stringResource(R.string.player_info), onClick = onInfo)
    }
}

private fun scaleIcon(mode: ScaleMode): ImageVector = when (mode) {
    ScaleMode.FIT -> Icons.Rounded.FitScreen
    ScaleMode.CROP -> Icons.Rounded.Crop
    ScaleMode.STRETCH -> Icons.Rounded.Fullscreen
}

private fun orientationIcon(mode: OrientationMode): ImageVector = when (mode) {
    OrientationMode.AUTO_VIDEO -> Icons.Rounded.Movie
    OrientationMode.SENSOR -> Icons.Rounded.ScreenRotation
    OrientationMode.LANDSCAPE -> Icons.Rounded.StayCurrentLandscape
    OrientationMode.PORTRAIT -> Icons.Rounded.StayCurrentPortrait
}

// ================================================================================================
// Video info
// ================================================================================================

/** Like · show in folder · don't play again, at the top of Video info. */
@Composable
internal fun VideoActions(
    isFavorite: Boolean,
    onFavorite: () -> Unit,
    onShowInFolder: () -> Unit,
    onExclude: () -> Unit
) {
    PanelSection(stringResource(R.string.player_video)) {
        NavRow(
            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            stringResource(if (isFavorite) R.string.unlike else R.string.like),
            tint = if (isFavorite) Color(0xFFFF4D6D) else Color.White.copy(alpha = 0.85f),
            onClick = onFavorite
        )
        RowDivider()
        NavRow(Icons.Rounded.FolderOpen, stringResource(R.string.player_show_in_folder), onClick = onShowInFolder)
        RowDivider()
        NavRow(Icons.Rounded.Block, stringResource(R.string.player_dont_play_again), tint = Color(0xFFFF8A8A), onClick = onExclude)
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun InfoPanel(player: Player, video: VideoEntity?, tracks: Tracks) {
    val vFormat = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }?.let { g ->
        (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) }
    }
    val aFormat = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }?.let { g ->
        (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) }
    }
    val file = buildList {
        video?.let {
            add("File" to it.fileName)
            add("Location" to it.path)
            it.sizeBytes?.let { s -> add("Size" to formatBytes(s)) }
        }
        add("Duration" to formatTime(player.duration.coerceAtLeast(0)))
    }
    val videoRows = buildList {
        vFormat?.let { f ->
            add("Codec" to listOfNotNull(f.sampleMimeType?.substringAfter('/'), f.codecs).joinToString(" · "))
            add("Resolution" to "${f.width} × ${f.height}")
            if (f.frameRate > 0) add("Frame rate" to String.format(Locale.US, "%.3g fps", f.frameRate))
            if (f.bitrate > 0) add("Bitrate" to "${f.bitrate / 1000} kbps")
        }
    }
    val audioRows = buildList {
        aFormat?.let { f ->
            add("Codec" to listOfNotNull(f.sampleMimeType?.substringAfter('/'), f.codecs).joinToString(" · "))
            add("Channels" to "${f.channelCount} @ ${f.sampleRate} Hz")
            f.language?.let { l -> add("Language" to l) }
        }
    }
    InfoSection("File", file)
    if (videoRows.isNotEmpty()) InfoSection("Video", videoRows)
    if (audioRows.isNotEmpty()) InfoSection("Audio", audioRows)
}

@Composable
private fun InfoSection(title: String, rows: List<Pair<String, String>>) {
    PanelSection(title) {
        rows.forEachIndexed { i, (k, v) ->
            if (i > 0) RowDivider(indent = 12.dp)
            InfoRow(k, v)
        }
    }
}

/** Short values sit beside their label; long ones (paths) go underneath. */
@Composable
private fun InfoRow(key: String, value: String) {
    if (value.length <= 22) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(key, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(value, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.End)
        }
    } else {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(key, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
            Text(value, color = Color.White, fontSize = 13.sp)
        }
    }
}

/**
 * Live streaming/seek measurements (see [PlaybackStats]) plus the optimisations switch, so the
 * effect of the changes can be measured: reset, do the same seeks with the switch on and off,
 * compare. The same numbers go to Logcat under "RandPlayerPerf".
 */
@Composable
internal fun PerformanceSection(cacheUsedBytes: () -> Long) {
    var snap by remember { mutableStateOf(PlaybackStats.snapshot(cacheUsedBytes())) }
    var optimized by remember { mutableStateOf(PlaybackTuning.optimized) }
    LaunchedEffect(Unit) {
        while (isActive) { snap = PlaybackStats.snapshot(cacheUsedBytes()); delay(1000) }
    }
    PanelSection("Performance", Icons.Rounded.Insights) {
        ToggleRow(
            "Streaming optimisations", optimized,
            sub = "Off = exact seeks, one seek per press, new SMB handle per seek, no disk cache. Reset, repeat the same seeks in both modes and compare."
        ) {
            PlaybackTuning.optimized = it; optimized = it
            PlaybackStats.reset(); snap = PlaybackStats.snapshot(cacheUsedBytes())
        }
        val rows = listOf(
            "Decoder" to (PlaybackStats.videoDecoder?.let { name ->
                val sw = name.startsWith("c2.android.") || name.startsWith("OMX.google.") || name.contains("ffmpeg", true)
                "$name (${if (sw) "software" else "hardware"})"
            } ?: "—"),
            "Skip presses → seeks" to "${snap.skipPresses} → ${snap.seeks}",
            "Seek → first frame" to if (snap.seeks > 0) "last ${snap.lastSeekMs} ms · avg ${snap.avgSeekMs} · max ${snap.maxSeekMs}" else "—",
            "Rebuffers · dropped frames" to "${snap.rebuffers} · ${snap.droppedFrames}",
            "SMB opens (new · reused)" to "${snap.smbHandlesOpened} · ${snap.smbHandlesReused}",
            "SMB read requests" to "${snap.smbReadRequests}",
            "From network · from cache" to "${formatBytes(snap.networkBytes)} · ${formatBytes(snap.cacheBytes)} (${snap.cacheHitPercent}% hit)",
            "Disk cache used" to formatBytes(snap.diskCacheBytes),
            "Memory (Java · native)" to "${formatBytes(snap.javaHeapBytes)} · ${formatBytes(snap.nativeHeapBytes)}",
            "App CPU" to "${snap.cpuPercent}% over ${snap.elapsedSeconds}s"
        )
        rows.forEach { (k, v) ->
            RowDivider(indent = 12.dp)
            InfoRow(k, v)
        }
        RowDivider(indent = 12.dp)
        NavRow(Icons.Rounded.Speed, "Reset measurements") { PlaybackStats.reset(); snap = PlaybackStats.snapshot(cacheUsedBytes()) }
    }
}

// ================================================================================================
// Customise buttons
// ================================================================================================

@Composable
internal fun ButtonsPanel(hidden: Set<String>, onChange: (Set<String>) -> Unit) {
    Text(
        stringResource(R.string.player_customise_buttons_desc),
        color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp)
    )
    PanelSection(null) {
        PlayerButton.entries.forEachIndexed { i, b ->
            if (i > 0) RowDivider()
            ToggleRow(stringResource(b.label), b.name !in hidden, b.icon) { show ->
                onChange(if (show) hidden - b.name else hidden + b.name)
            }
        }
    }
}
