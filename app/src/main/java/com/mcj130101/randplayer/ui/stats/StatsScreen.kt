package com.mcj130101.randplayer.ui.stats

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.local.dao.DayPlays
import com.mcj130101.randplayer.data.local.dao.PlaybackHistoryDao
import com.mcj130101.randplayer.data.local.dao.SourceVideoCount
import com.mcj130101.randplayer.data.local.dao.TopVideo
import com.mcj130101.randplayer.data.local.dao.VideoDao
import com.mcj130101.randplayer.playback.PlaybackManager
import com.mcj130101.randplayer.ui.components.VideoThumbnail
import com.mcj130101.randplayer.ui.theme.LocalAccentColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class StatsUiState(
    val totalVideos: Int = 0,
    val watched: Int = 0,
    val favorites: Int = 0,
    val totalPlays: Int = 0,
    val perDay: List<DayPlays> = emptyList(),
    val top: List<TopVideo> = emptyList(),
    val perSource: List<SourceVideoCount> = emptyList()
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    videoDao: VideoDao,
    historyDao: PlaybackHistoryDao,
    private val playbackManager: PlaybackManager
) : ViewModel() {
    private val since = System.currentTimeMillis() - 30L * 24 * 3600 * 1000

    private val counts = combine(
        videoDao.getVideoCount(), videoDao.getWatchedCount(), videoDao.getFavoriteCount(), videoDao.getTotalPlays()
    ) { total, watched, fav, plays -> listOf(total, watched, fav, plays) }

    val state: StateFlow<StatsUiState> = combine(
        counts, historyDao.getPlaysPerDay(since), videoDao.getTopPlayed(10), videoDao.getCountsPerSource()
    ) { c, perDay, top, perSource ->
        StatsUiState(c[0], c[1], c[2], c[3], perDay, top, perSource)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StatsUiState())

    fun play(videoId: String) {
        viewModelScope.launch { playbackManager.playVideo(videoId) }
    }
}

@Composable
fun StatsScreen(viewModel: StatsViewModel, onNavigateBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
                Text(stringResource(R.string.stats_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }
        item(key = "tiles") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(stringResource(R.string.stats_videos), state.totalVideos.toString(), Modifier.weight(1f))
                StatTile(stringResource(R.string.stats_watched), state.watched.toString(), Modifier.weight(1f))
                StatTile(stringResource(R.string.stats_favorites), state.favorites.toString(), Modifier.weight(1f))
                StatTile(stringResource(R.string.stats_plays), state.totalPlays.toString(), Modifier.weight(1f))
            }
        }
        item(key = "chart") {
            Card(stringResource(R.string.stats_last_30_days)) { PlaysChart(state.perDay) }
        }
        if (state.top.isNotEmpty()) {
            item(key = "top_title") { SectionTitle(stringResource(R.string.stats_most_played)) }
            items(state.top, key = { "top_" + it.id }) { v ->
                Row(
                    Modifier.fillMaxWidth().clickable { viewModel.play(v.id) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VideoThumbnail(v.id, Modifier.size(width = 80.dp, height = 45.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(v.fileName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(
                        pluralStringResource(R.plurals.play_count, v.playCount, v.playCount),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        if (state.perSource.isNotEmpty()) {
            item(key = "src_title") { SectionTitle(stringResource(R.string.stats_by_source)) }
            items(state.perSource, key = { "src_" + it.sourceId }) { s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(s.name, modifier = Modifier.weight(1f))
                    Text(s.count.toString(), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/** 30 bars, one per day (oldest left), height proportional to plays. */
@Composable
private fun PlaysChart(perDay: List<DayPlays>) {
    val accent = LocalAccentColor.current
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val byDay = perDay.associate { it.day to it.plays }
    val today = LocalDate.now()
    val values = (29 downTo 0).map { byDay[today.minusDays(it.toLong()).toString()] ?: 0 }
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val total = values.sum()
    Canvas(
        Modifier.fillMaxWidth().height(120.dp)
            .semantics { contentDescription = "$total plays in the last 30 days" }
    ) {
        val gap = 3.dp.toPx()
        val barW = (size.width - gap * 29) / 30
        values.forEachIndexed { i, v ->
            val x = i * (barW + gap)
            drawRoundRect(track, Offset(x, 0f), Size(barW, size.height), CornerRadius(barW / 2))
            if (v > 0) {
                val h = size.height * v / max
                drawRoundRect(accent, Offset(x, size.height - h), Size(barW, h), CornerRadius(barW / 2))
            }
        }
    }
}
