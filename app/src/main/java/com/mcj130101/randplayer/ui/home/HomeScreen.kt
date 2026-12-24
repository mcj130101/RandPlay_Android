package com.mcj130101.randplayer.ui.home

import com.mcj130101.randplayer.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.style.TextOverflow
import com.mcj130101.randplayer.player.formatTime
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Source
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.ui.components.DiceButton
import com.mcj130101.randplayer.ui.components.ShakeDetector
import com.mcj130101.randplayer.ui.components.VideoThumbnail
import com.mcj130101.randplayer.ui.components.CompactIconButton
import com.mcj130101.randplayer.ui.components.LikeButton
import com.mcj130101.randplayer.ui.components.ScreenHeader
import com.mcj130101.randplayer.ui.components.videoTitle
import com.mcj130101.randplayer.ui.components.resumeProgress
import com.mcj130101.randplayer.ui.settings.SettingsViewModel

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    settingsViewModel: SettingsViewModel,
    onNavigateToSettings: () -> Unit,
    onOpenStats: () -> Unit = {},
    onOpenSources: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settingState by settingsViewModel.settings.collectAsStateWithLifecycle()

    if (settingState.playOnShakeEnabled) {
        ShakeDetector(onShake = { viewModel.rollDice() })
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        // Outside the spaced area below, so it stays at the top whatever else is on the page.
        ScreenHeader(stringResource(R.string.app_name), "Discover your next watch") {
            CompactIconButton(Icons.Default.Settings, stringResource(R.string.settings), onClick = onNavigateToSettings)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                // Fills the page when there is room, scrolls when there isn't (landscape, large fonts).
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                DiceButton(isRolling = uiState.isRolling, onClick = { viewModel.rollDice() })

                val lastPlayed = uiState.lastPlayedVideo
                when {
                    uiState.inProgress.isNotEmpty() -> ContinueWatchingRow(
                        videos = uiState.inProgress,
                        unavailable = uiState.unavailable,
                        onPlay = { viewModel.playVideo(it.id, recordHistory = false) }
                    )
                    lastPlayed != null -> LastPlayedCard(
                        video = lastPlayed,
                        unavailable = uiState.unavailable[lastPlayed.sourceId],
                        onPlayClick = { viewModel.playVideo(lastPlayed.id, recordHistory = false) },
                        onFavoriteClick = { viewModel.toggleFavorite(lastPlayed.id, lastPlayed.isFavorite) }
                    )
                    !uiState.isLoading && uiState.sourceCount == 0 -> FirstSourceHint(onOpenSources)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StatCard(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpenStats),
                        label = "Videos",
                        value = uiState.videoCount.toString(),
                        icon = Icons.Default.Movie,
                    )
                    StatCard(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpenSources),
                        label = "Sources",
                        value = uiState.sourceCount.toString(),
                        icon = Icons.Default.Source,
                    )
                }
            }
        }
    }
}

@Composable
private fun FirstSourceHint(onOpenSources: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 12.dp)) {
        Text(
            "Add a phone folder or a network share, and the dice will pick from it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        FilledTonalButton(onClick = onOpenSources) { Text("Add a source") }
    }
}

/** Horizontally scrolling thumbnails of unfinished videos, with how much is left. */
@Composable
fun ContinueWatchingRow(videos: List<VideoEntity>, unavailable: Map<String, String>, onPlay: (VideoEntity) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = "Continue watching",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(videos, key = { it.id }) { video ->
                Column(
                    Modifier
                        .width(168.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlay(video) }
                        .animateItem()
                ) {
                    Box {
                        VideoThumbnail(
                            videoId = video.id,
                            progress = video.resumeProgress(),
                            unavailable = unavailable[video.sourceId],
                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                        )
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(36.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                                .padding(6.dp)
                        )
                    }
                    Text(
                        text = videoTitle(video.fileName),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    val left = video.durationMs?.let { it - video.resumePositionMs }?.takeIf { it > 0 }
                    if (left != null) {
                        Text(
                            text = "${formatTime(left)} left",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LastPlayedCard(
    video: VideoEntity,
    unavailable: String?,
    onPlayClick: () -> Unit,
    onFavoriteClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onPlayClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
        ),
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            VideoThumbnail(
                videoId = video.id,
                modifier = Modifier.size(width = 96.dp, height = 56.dp),
                progress = video.resumeProgress(),
                unavailable = unavailable
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Last played",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = videoTitle(video.fileName),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = pluralStringResource(R.plurals.played_times, video.playCount, video.playCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LikeButton(video.isFavorite, onFavoriteClick)
        }
    }
}

@Composable
fun StatCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    icon: ImageVector,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
