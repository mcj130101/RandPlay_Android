package com.mcj130101.randplayer.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.local.dao.VideoHistoryItem
import com.mcj130101.randplayer.player.formatTime
import com.mcj130101.randplayer.ui.components.ActionSheet
import com.mcj130101.randplayer.ui.components.ChipRow
import com.mcj130101.randplayer.ui.components.CompactIconButton
import com.mcj130101.randplayer.ui.components.ConfirmDialog
import com.mcj130101.randplayer.ui.components.EmptyState
import com.mcj130101.randplayer.ui.components.LikeButton
import com.mcj130101.randplayer.ui.components.LocalSnackbar
import com.mcj130101.randplayer.ui.components.MediaRow
import com.mcj130101.randplayer.ui.components.PillChip
import com.mcj130101.randplayer.ui.components.ScreenHeader
import com.mcj130101.randplayer.ui.components.SearchPill
import com.mcj130101.randplayer.ui.components.SectionLabel
import com.mcj130101.randplayer.ui.components.SheetAction
import com.mcj130101.randplayer.ui.components.SortSheet
import com.mcj130101.randplayer.ui.components.VideoGridCard
import com.mcj130101.randplayer.ui.components.VideoGridMinCell
import com.mcj130101.randplayer.ui.components.VideoThumbnail
import com.mcj130101.randplayer.ui.components.ViewModeButton
import com.mcj130101.randplayer.ui.components.resumeProgress
import com.mcj130101.randplayer.ui.components.showUndo
import com.mcj130101.randplayer.ui.components.videoTitle
import com.mcj130101.randplayer.util.formatClock
import com.mcj130101.randplayer.util.formatDayHeading
import com.mcj130101.randplayer.util.formatShortDate
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

@Composable
fun HistoryScreen(viewModel: HistoryViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val grid by viewModel.gridView.collectAsStateWithLifecycle()
    var showSort by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<VideoHistoryItem?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current

    fun remove(item: VideoHistoryItem) = viewModel.removeItem(item.videoId) { removed ->
        scope.launch { if (snackbar.showUndo("Removed from history")) viewModel.restore(removed) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        ScreenHeader(
            "History",
            if (uiState.total == 0) null else pluralStringResource(R.plurals.videos_watched, uiState.total, uiState.total)
        ) {
            if (uiState.total > 0) {
                CompactIconButton(Icons.Rounded.DeleteSweep, "Clear history", onClick = { confirmClear = true })
                ViewModeButton(grid = grid, onToggle = viewModel::toggleGridView)
            }
        }

        if (uiState.total == 0) {
            if (!uiState.isLoading) {
                EmptyState(Icons.Rounded.History, "Nothing watched yet", "Videos you play show up here, so you can find them again.")
            }
            return@Column
        }

        SearchPill(uiState.searchQuery, viewModel::setSearchQuery, "Search history")
        ChipRow {
            PillChip(
                uiState.sortOrder.label, onClick = { showSort = true },
                icon = Icons.AutoMirrored.Rounded.Sort, dropdown = true
            )
            HistoryFilter.entries.forEach { filter ->
                PillChip(filter.label, selected = uiState.filter == filter, onClick = { viewModel.setFilter(filter) })
            }
        }

        if (uiState.recentItems.isEmpty()) {
            EmptyState(
                Icons.Rounded.SearchOff, "No matches", "No watched video fits this search and filter.",
                actionLabel = "Show all",
                onAction = { viewModel.setSearchQuery(""); viewModel.setFilter(HistoryFilter.ALL) }
            )
        } else {
            HistoryList(
                uiState, grid,
                onPlay = { viewModel.playVideo(it.videoId) },
                onLike = { viewModel.toggleFavorite(it.videoId, it.isFavorite) },
                onMenu = { menuFor = it }
            )
        }
    }

    if (showSort) {
        SortSheet(HistorySortOrder.entries, uiState.sortOrder, { it.label }, viewModel::setSortOrder) { showSort = false }
    }
    if (confirmClear) {
        ConfirmDialog(
            "Clear history?", "The list of watched videos will be emptied. Likes and resume positions stay.", "Clear",
            onConfirm = viewModel::clearHistory, onDismiss = { confirmClear = false }
        )
    }
    menuFor?.let { item ->
        fun run(action: () -> Unit) = { menuFor = null; action() }
        ActionSheet(videoTitle(item.fileName), pluralStringResource(R.plurals.played_times, item.playCount, item.playCount), { menuFor = null }) {
            SheetAction(Icons.Rounded.PlayArrow, "Play", run { viewModel.playVideo(item.videoId) })
            SheetAction(
                if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                stringResource(if (item.isFavorite) R.string.unlike else R.string.like),
                run { viewModel.toggleFavorite(item.videoId, item.isFavorite) }
            )
            SheetAction(Icons.Rounded.RemoveCircleOutline, "Remove from history", run { remove(item) })
        }
    }
}

@Composable
private fun HistoryList(
    state: HistoryUiState,
    grid: Boolean,
    onPlay: (VideoHistoryItem) -> Unit,
    onLike: (VideoHistoryItem) -> Unit,
    onMenu: (VideoHistoryItem) -> Unit
) {
    val byDay = state.sortOrder == HistorySortOrder.RECENT
    // Days only make sense while the list is in time order.
    val sections: List<Pair<String?, List<VideoHistoryItem>>> = remember(state.recentItems, byDay) {
        if (!byDay) listOf(null to state.recentItems)
        else state.recentItems
            .groupBy { Instant.ofEpochMilli(it.playedAt).atZone(ZoneId.systemDefault()).toLocalDate() }
            .map { (day, items) -> formatDayHeading(day) to items }
    }
    if (grid) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(VideoGridMinCell),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            sections.forEach { (day, items) ->
                if (day != null) item(key = "day_$day", span = { GridItemSpan(maxLineSpan) }) { SectionLabel(day) }
                items(items, key = { it.videoId }) { item ->
                    VideoGridCard(
                        videoId = item.videoId,
                        title = videoTitle(item.fileName),
                        subtitle = subtitle(item, byDay),
                        durationMs = item.durationMs,
                        progress = resumeProgress(item.resumePositionMs, item.durationMs),
                        unavailable = state.unavailable[item.sourceId],
                        onClick = { onPlay(item) },
                        onLongClick = { onMenu(item) },
                        modifier = Modifier.animateItem()
                    ) { MoreButton(item, onMenu) }
                }
            }
        }
    } else {
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
            sections.forEach { (day, items) ->
                if (day != null) item(key = "day_$day") { SectionLabel(day) }
                items(items, key = { it.videoId }) { item ->
                    MediaRow(
                        title = videoTitle(item.fileName),
                        subtitle = subtitle(item, byDay),
                        onClick = { onPlay(item) },
                        onLongClick = { onMenu(item) },
                        modifier = Modifier.animateItem(),
                        leading = {
                            VideoThumbnail(
                                item.videoId,
                                Modifier.size(width = 108.dp, height = 61.dp),
                                durationMs = item.durationMs,
                                progress = resumeProgress(item.resumePositionMs, item.durationMs),
                                unavailable = state.unavailable[item.sourceId]
                            )
                        },
                        trailing = {
                            LikeButton(item.isFavorite) { onLike(item) }
                            MoreButton(item, onMenu)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreButton(item: VideoHistoryItem, onMenu: (VideoHistoryItem) -> Unit) {
    CompactIconButton(
        Icons.Rounded.MoreVert, "More options for ${videoTitle(item.fileName)}",
        onClick = { onMenu(item) },
        tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun subtitle(item: VideoHistoryItem, byDay: Boolean): String {
    val left = item.durationMs?.let { it - item.resumePositionMs }?.takeIf { it > 0 && item.resumePositionMs > 0 }
    val time = formatClock(item.playedAt)
    return listOf(
        if (byDay) time else formatShortDate(item.playedAt),
        if (left != null) "${formatTime(left)} left" else pluralStringResource(R.plurals.play_count, item.playCount, item.playCount)
    ).joinToString(" · ")
}
