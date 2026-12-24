package com.mcj130101.randplayer.ui.liked

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.ui.components.ChipRow
import com.mcj130101.randplayer.ui.components.EmptyState
import com.mcj130101.randplayer.ui.components.LikeButton
import com.mcj130101.randplayer.ui.components.LocalSnackbar
import com.mcj130101.randplayer.ui.components.MediaRow
import com.mcj130101.randplayer.ui.components.PillChip
import com.mcj130101.randplayer.ui.components.ScreenHeader
import com.mcj130101.randplayer.ui.components.SearchPill
import com.mcj130101.randplayer.ui.components.SortSheet
import com.mcj130101.randplayer.ui.components.VideoGridCard
import com.mcj130101.randplayer.ui.components.VideoGridMinCell
import com.mcj130101.randplayer.ui.components.VideoThumbnail
import com.mcj130101.randplayer.ui.components.ViewModeButton
import com.mcj130101.randplayer.ui.components.resumeProgress
import com.mcj130101.randplayer.ui.components.showUndo
import com.mcj130101.randplayer.ui.components.videoTitle
import com.mcj130101.randplayer.util.SourceLocation
import com.mcj130101.randplayer.util.formatTotalTime
import kotlinx.coroutines.launch

@Composable
fun LikedScreen(viewModel: LikedViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val grid by viewModel.gridView.collectAsStateWithLifecycle()
    var showSort by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current

    // The row disappears at once, so a slip of the finger needs a way back.
    fun unlike(video: VideoEntity) {
        viewModel.setLiked(video.id, false)
        scope.launch { if (snackbar.showUndo("Removed from liked")) viewModel.setLiked(video.id, true) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        val summary = if (uiState.total == 0) null else {
            val videos = pluralStringResource(R.plurals.video_count, uiState.total, uiState.total)
            if (uiState.totalDurationMs >= 60_000) "$videos · ${formatTotalTime(uiState.totalDurationMs)}" else videos
        }
        ScreenHeader("Liked", summary) {
            if (uiState.total > 0) ViewModeButton(grid = grid, onToggle = viewModel::toggleGridView)
        }

        if (uiState.total == 0) {
            if (!uiState.isLoading) {
                EmptyState(Icons.Default.FavoriteBorder, "No liked videos yet", "Tap the heart on a video to keep it here.")
            }
            return@Column
        }

        SearchPill(uiState.searchQuery, viewModel::setSearchQuery, "Search liked videos")
        ChipRow {
            PillChip("Shuffle", primary = true, onClick = viewModel::shuffle, icon = Icons.Rounded.Shuffle)
            PillChip(
                uiState.sortOrder.label, onClick = { showSort = true },
                icon = Icons.AutoMirrored.Rounded.Sort, dropdown = true
            )
        }

        if (uiState.videos.isEmpty()) {
            EmptyState(
                Icons.Rounded.SearchOff, "No matches", "No liked video has “${uiState.searchQuery.trim()}” in its name.",
                actionLabel = "Clear search", onAction = { viewModel.setSearchQuery("") }
            )
        } else if (grid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(VideoGridMinCell),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(uiState.videos, key = { it.id }) { video ->
                    VideoGridCard(
                        videoId = video.id,
                        title = videoTitle(video.fileName),
                        subtitle = subtitle(video),
                        durationMs = video.durationMs,
                        progress = video.resumeProgress(),
                        unavailable = uiState.unavailable[video.sourceId],
                        onClick = { viewModel.playVideo(video.id) },
                        modifier = Modifier.animateItem()
                    ) { LikeButton(liked = true) { unlike(video) } }
                }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
                items(uiState.videos, key = { it.id }) { video ->
                    MediaRow(
                        title = videoTitle(video.fileName),
                        subtitle = subtitle(video),
                        onClick = { viewModel.playVideo(video.id) },
                        modifier = Modifier.animateItem(),
                        leading = {
                            VideoThumbnail(
                                video.id,
                                Modifier.size(width = 108.dp, height = 61.dp),
                                durationMs = video.durationMs,
                                progress = video.resumeProgress(),
                                unavailable = uiState.unavailable[video.sourceId]
                            )
                        },
                        trailing = { LikeButton(liked = true) { unlike(video) } }
                    )
                }
            }
        }
    }

    if (showSort) {
        SortSheet(SortOrder.entries, uiState.sortOrder, { it.label }, viewModel::setSortOrder) { showSort = false }
    }
}

@Composable
private fun subtitle(video: VideoEntity): String = listOf(
    if (video.playCount == 0) "Not played yet" else pluralStringResource(R.plurals.play_count, video.playCount, video.playCount),
    SourceLocation.folderName(video.folderPath)
).filter { it.isNotEmpty() }.joinToString(" · ")
