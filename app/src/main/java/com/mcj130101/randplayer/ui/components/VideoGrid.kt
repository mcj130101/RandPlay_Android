package com.mcj130101.randplayer.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Minimum cell width for video grids; the column count adapts to the screen. */
val VideoGridMinCell = 156.dp

/** Toolbar button switching between list and grid layouts. */
@Composable
fun ViewModeButton(grid: Boolean, onToggle: () -> Unit) {
    CompactIconButton(
        if (grid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
        contentDescription = if (grid) "Show as list" else "Show as grid",
        onClick = onToggle
    )
}

/** Grid cell: a large thumbnail with the same text and buttons as [MediaRow] under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoGridCard(
    videoId: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    durationMs: Long? = null,
    progress: Float? = null,
    unavailable: String? = null,
    trailing: @Composable RowScope.() -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "More options")
    ) {
        VideoThumbnail(
            videoId = videoId,
            durationMs = durationMs,
            progress = progress,
            unavailable = unavailable,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            trailing()
        }
    }
}
