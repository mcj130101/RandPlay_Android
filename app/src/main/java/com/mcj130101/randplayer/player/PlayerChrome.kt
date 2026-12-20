package com.mcj130101.randplayer.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.BatteryManager
import android.os.Build
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Battery2Bar
import androidx.compose.material.icons.rounded.Battery4Bar
import androidx.compose.material.icons.rounded.Battery6Bar
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.ui.components.VideoThumbnail
import kotlinx.coroutines.delay
import java.util.Date

/** Player buttons that can be turned off in "Customise buttons". */
internal enum class PlayerButton(@StringRes val label: Int, val icon: ImageVector) {
    FAVORITE(R.string.like, Icons.Rounded.Favorite),
    AUDIO(R.string.player_audio, Icons.Rounded.Audiotrack),
    SUBTITLES(R.string.player_subtitles, Icons.Rounded.ClosedCaption),
    MUTE(R.string.player_mute, Icons.AutoMirrored.Rounded.VolumeUp),
    PREVIOUS(R.string.player_previous, Icons.Rounded.SkipPrevious),
    NEXT_RANDOM(R.string.player_next_random, Icons.Rounded.Casino),
    QUEUE(R.string.player_up_next, Icons.AutoMirrored.Rounded.PlaylistPlay),
    LOCK(R.string.player_lock, Icons.Rounded.LockOpen),
    ROTATE(R.string.player_rotate, Icons.Rounded.ScreenRotation),
    SCALE(R.string.player_scale, Icons.Rounded.AspectRatio),
    SPEED(R.string.player_speed, Icons.Rounded.Speed),
    PIP(R.string.player_pip, Icons.Rounded.PictureInPictureAlt)
}

/** Translucent rounded container used to group player buttons. */
internal fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(50)): Modifier =
    this
        .clip(shape)
        .background(Color.Black.copy(alpha = 0.32f))
        .border(1.dp, Color.White.copy(alpha = 0.08f), shape)

// ================================================================================================
// Clock + battery
// ================================================================================================

private class BatteryState(val percent: Int, val charging: Boolean)

@Composable
private fun rememberBattery(): BatteryState? {
    val context = LocalContext.current
    var state by remember { mutableStateOf<BatteryState?>(null) }
    DisposableEffect(context) {
        fun read(i: Intent?): BatteryState? {
            i ?: return null
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level < 0 || scale <= 0) return null
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            return BatteryState(level * 100 / scale, charging)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { read(i)?.let { state = it } }
        }
        // Sticky broadcast: registering returns the current state right away.
        val sticky = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }
        read(sticky)?.let { state = it }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return state
}

@Composable
private fun rememberClock(): String {
    val context = LocalContext.current
    val format = remember { DateFormat.getTimeFormat(context) }
    var now by remember { mutableStateOf(format.format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            now = format.format(Date())
            // Wake at the start of the next minute.
            delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
        }
    }
    return now
}

/** "1080p · 21:43 · 78%" under the title. */
@Composable
internal fun StatusLine(resolution: String?, showClock: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val dim = Color.White.copy(alpha = 0.7f)
        var first = true
        @Composable
        fun dot() { if (!first) Text("  ·  ", color = dim.copy(alpha = 0.5f), fontSize = 11.sp, maxLines = 1, softWrap = false); first = false }
        if (resolution != null) {
            dot()
            Text(
                resolution, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
        if (showClock) {
            dot()
            Text(rememberClock(), color = dim, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
            rememberBattery()?.let { b ->
                dot()
                val icon = when {
                    b.charging -> Icons.Rounded.BatteryChargingFull
                    b.percent >= 95 -> Icons.Rounded.BatteryFull
                    b.percent >= 70 -> Icons.Rounded.Battery6Bar
                    b.percent >= 40 -> Icons.Rounded.Battery4Bar
                    b.percent >= 15 -> Icons.Rounded.Battery2Bar
                    else -> Icons.Rounded.BatteryAlert
                }
                val tint = if (b.percent < 15 && !b.charging) Color(0xFFFF6B6B) else dim
                Icon(icon, null, tint = tint, modifier = Modifier.size(13.dp).graphicsLayer { rotationZ = 90f })
                Spacer(Modifier.width(2.dp))
                Text("${b.percent}%", color = tint, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Short label for a video height: 2160 → 4K, 1080 → 1080p. */
internal fun resolutionLabel(width: Int, height: Int): String? {
    if (width <= 0 || height <= 0) return null
    val short = minOf(width, height)
    return when {
        short >= 2000 -> "4K"
        short >= 1400 -> "1440p"
        short >= 1000 -> "1080p"
        short >= 700 -> "720p"
        short >= 470 -> "480p"
        else -> "${short}p"
    }
}

// ================================================================================================
// Gesture feedback
// ================================================================================================

/**
 * Tall level meter shown on the side being swiped (brightness on the left, volume on the right).
 * [level] is 0..1; with [boostFrom] set, the part above it is drawn in [accent] (volume boost).
 */
@Composable
internal fun LevelIndicator(icon: ImageVector, level: Float, text: String, accent: Color, boostFrom: Float?, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(52.dp)
            .glass(RoundedCornerShape(26.dp))
            .padding(vertical = 12.dp)
    ) {
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .width(8.dp)
                .height(150.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.2f)),
            contentAlignment = Alignment.BottomCenter
        ) {
            val l = level.coerceIn(0f, 1f)
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(l)
                    .clip(RoundedCornerShape(50))
                    .background(if (boostFrom != null && l > boostFrom) accent else Color.White)
            )
            if (boostFrom != null) {
                // Marker at 100 % system volume.
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = (150 * boostFrom).dp)
                        .width(8.dp)
                        .height(2.dp)
                        .background(Color.Black.copy(alpha = 0.6f))
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** Arrows that light up one after another, for the double-tap skip ripple. */
@Composable
internal fun ChevronRun(forward: Boolean) {
    val t = rememberInfiniteTransition(label = "chev")
    val phase by t.animateFloat(0f, 3f, infiniteRepeatable(tween(750, easing = LinearEasing), RepeatMode.Restart), label = "chevPhase")
    Row {
        for (i in 0 until 3) {
            val idx = if (forward) i else 2 - i
            val a = (1f - kotlin.math.abs(phase - idx - 0.5f) / 1.5f).coerceIn(0.25f, 1f)
            Icon(
                Icons.Rounded.PlayArrow, null,
                tint = Color.White.copy(alpha = a),
                modifier = Modifier.size(18.dp).graphicsLayer { if (!forward) rotationZ = 180f }
            )
        }
    }
}

/** Pill shown while swiping up / down for the next / previous video. */
@Composable
internal fun SwipeHint(up: Boolean, progress: Float, accent: Color, modifier: Modifier = Modifier) {
    val ready = progress >= 1f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .graphicsLayer { alpha = (0.4f + progress).coerceAtMost(1f); translationY = (if (up) -1 else 1) * 40f * progress.coerceAtMost(1f) }
            .clip(RoundedCornerShape(50))
            .background(if (ready) accent.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Icon(if (up) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(if (up) R.string.player_next_random else R.string.player_previous),
            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
        )
    }
}

// ================================================================================================
// Ambient background
// ================================================================================================

/** Ambient mode needs Modifier.blur, which only works from Android 12. */
internal val AMBIENT_SUPPORTED = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
internal fun AmbientBackground(frame: Bitmap?, modifier: Modifier = Modifier) {
    Crossfade(frame, animationSpec = tween(1200), label = "ambient", modifier = modifier) { bmp ->
        if (bmp != null) {
            Image(
                bmp.asImageBitmap(), null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = 1.15f; scaleY = 1.15f; alpha = 0.55f }
                    .blur(48.dp)
            )
        }
    }
}

// ================================================================================================
// Up next
// ================================================================================================

/**
 * Card near the end of a video with the next two random picks. With auto-play on, the first one
 * plays when the countdown ends.
 */
@Composable
internal fun UpNextCard(
    picks: List<VideoEntity>,
    secondsLeft: Int?,
    accent: Color,
    onPlay: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(color = Color(0xE6161618), shape = RoundedCornerShape(18.dp), modifier = modifier.widthIn(max = 300.dp)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (secondsLeft != null) stringResource(R.string.player_up_next_in, secondsLeft) else stringResource(R.string.player_up_next),
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onDismiss)
                ) { Icon(Icons.Rounded.Close, stringResource(R.string.close), tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp)) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                picks.take(2).forEachIndexed { i, v ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPlay(i) }
                    ) {
                        Box {
                            VideoThumbnail(videoId = v.id, durationMs = v.durationMs, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                            if (i == 0 && secondsLeft != null) {
                                Box(
                                    Modifier.matchParentSize().clip(RoundedCornerShape(12.dp)).border(2.dp, accent, RoundedCornerShape(12.dp))
                                )
                            }
                            Icon(
                                Icons.Rounded.PlayArrow, null, tint = Color.White,
                                modifier = Modifier.align(Alignment.Center).size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).padding(4.dp)
                            )
                        }
                        Text(
                            v.fileName, color = Color.White, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp, bottom = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Strip of upcoming random picks: play one now, move it to the front, re-roll it or all. */
@Composable
internal fun QueueSheet(
    picks: List<VideoEntity>,
    accent: Color,
    onPlay: (Int) -> Unit,
    onFront: (Int) -> Unit,
    onReroll: (Int) -> Unit,
    onRerollAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xF0141416),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 8.dp, bottom = 12.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.3f)))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 18.dp, end = 6.dp, top = 6.dp)) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.player_up_next), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = onRerollAll) {
                    Icon(Icons.Rounded.Casino, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.player_reroll_all))
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClose)
                ) { Icon(Icons.Rounded.Close, stringResource(R.string.close), tint = Color.White, modifier = Modifier.size(18.dp)) }
            }
            if (picks.isEmpty()) {
                Text(
                    stringResource(R.string.player_up_next_empty), color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 24.dp)
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(picks, key = { _, v -> v.id }) { i, v ->
                        Column(Modifier.width(168.dp).animateItem()) {
                            Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable { onPlay(i) }) {
                                VideoThumbnail(videoId = v.id, durationMs = v.durationMs, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                                Text(
                                    if (i == 0) stringResource(R.string.player_next_label) else "${i + 1}",
                                    color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (i == 0) accent else Color.Black.copy(alpha = 0.6f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                v.fileName, color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp).height(32.dp)
                            )
                            Row {
                                SmallAction(Icons.Rounded.PlayArrow, stringResource(R.string.player_play_now)) { onPlay(i) }
                                if (i > 0) SmallAction(Icons.Rounded.VerticalAlignTop, stringResource(R.string.player_play_next)) { onFront(i) }
                                SmallAction(Icons.Rounded.Refresh, stringResource(R.string.player_reroll)) { onReroll(i) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(end = 6.dp)
            .size(34.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
    ) { Icon(icon, description, tint = Color.White, modifier = Modifier.size(18.dp)) }
}

/** Lock screen: a single pill to unlock. */
@Composable
internal fun UnlockPill(onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .glass()
            .clickable(onClick = onUnlock)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Icon(androidx.compose.material.icons.Icons.Rounded.LockOpen, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.player_tap_to_unlock), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
