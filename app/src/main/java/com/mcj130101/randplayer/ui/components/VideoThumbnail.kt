package com.mcj130101.randplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.thumbnail.VideoThumb
import com.mcj130101.randplayer.player.formatTime
import com.mcj130101.randplayer.ui.theme.LocalAccentColor

/** Fraction watched (0..1) for videos with a resume point, else null. */
fun VideoEntity.resumeProgress(): Float? = resumeProgress(resumePositionMs, durationMs)

fun resumeProgress(positionMs: Long, durationMs: Long?): Float? {
    if (durationMs == null || durationMs <= 0 || positionMs <= 0) return null
    return (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}

/**
 * Video frame thumbnail with a placeholder icon, optional duration badge and resume bar.
 * Loaded lazily through Coil (see VideoThumbnailFetcher) and cached on disk.
 */
@Composable
fun VideoThumbnail(
    videoId: String,
    modifier: Modifier = Modifier,
    durationMs: Long? = null,
    progress: Float? = null
) {
    val model = remember(videoId) { VideoThumb(videoId) }
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        SubcomposeAsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { Placeholder() },
            error = { Placeholder() }
        )
        if (durationMs != null && durationMs > 0) {
            Text(
                formatTime(durationMs),
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                color = LocalAccentColor.current,
                trackColor = Color.Black.copy(alpha = 0.4f),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp)
            )
        }
    }
}

@Composable
private fun Placeholder() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(
            Icons.Default.Movie,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}
