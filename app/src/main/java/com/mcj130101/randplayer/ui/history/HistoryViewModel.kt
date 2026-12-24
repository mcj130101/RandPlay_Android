package com.mcj130101.randplayer.ui.history

import com.mcj130101.randplayer.data.repository.SourceRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcj130101.randplayer.data.local.dao.VideoHistoryItem
import com.mcj130101.randplayer.data.local.entity.PlaybackHistoryEntity
import com.mcj130101.randplayer.data.repository.PlaybackRepository
import com.mcj130101.randplayer.playback.PlaybackManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import com.mcj130101.randplayer.data.repository.VideoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class HistorySortOrder(val label: String) {
    RECENT("Recent"), NAME("Name"), PLAY_COUNT("Most played")
}

enum class HistoryFilter(val label: String) {
    ALL("All"), UNFINISHED("Unfinished"), LIKED("Liked")
}

data class HistoryUiState(
    val recentItems: List<VideoHistoryItem> = emptyList(),
    /** Videos in the history before search and filter. */
    val total: Int = 0,
    val filter: HistoryFilter = HistoryFilter.ALL,
    /** Reasons by source id, for sources that can't play right now. */
    val unavailable: Map<String, String> = emptyMap(),
    val searchQuery: String = "",
    val sortOrder: HistorySortOrder = HistorySortOrder.RECENT,
    val isLoading: Boolean = false
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val playbackRepository: PlaybackRepository,
    sourceRepository: SourceRepository,
    private val videoRepository: VideoRepository,
    private val playbackManager: PlaybackManager,
    private val settingsRepository: com.mcj130101.randplayer.data.repository.SettingsRepository
) : ViewModel() {

    /** List / grid layout, shared by Liked and History and remembered across launches. */
    val gridView: StateFlow<Boolean> = settingsRepository.settingsFlow
        .map { it.libraryGridView }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun toggleGridView() {
        viewModelScope.launch { settingsRepository.updateLibraryGridView(!gridView.value) }
    }

    private val _searchQuery = MutableStateFlow("")
    private val _sortOrder = MutableStateFlow(HistorySortOrder.RECENT)
    private val _filter = MutableStateFlow(HistoryFilter.ALL)

    val uiState: StateFlow<HistoryUiState> = combine(
        playbackRepository.getHistoryItems(HISTORY_LIMIT),
        _searchQuery,
        _sortOrder,
        _filter,
        sourceRepository.getUnavailableSources()
    ) { items, query, sort, filter, unavailable ->
        val filtered = items.filter {
            it.fileName.contains(query.trim(), ignoreCase = true) && when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.UNFINISHED -> it.resumePositionMs > 0
                HistoryFilter.LIKED -> it.isFavorite
            }
        }

        val sorted = when (sort) {
            HistorySortOrder.RECENT -> filtered // Already sorted by date from DAO
            HistorySortOrder.NAME -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.fileName })
            HistorySortOrder.PLAY_COUNT -> filtered.sortedByDescending { it.playCount }
        }

        HistoryUiState(
            recentItems = sorted,
            total = items.size,
            filter = filter,
            unavailable = unavailable,
            searchQuery = query,
            sortOrder = sort
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HistoryUiState(isLoading = true))

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOrder(order: HistorySortOrder) {
        _sortOrder.value = order
    }

    fun setFilter(filter: HistoryFilter) {
        _filter.value = filter
    }

    fun clearHistory() {
        viewModelScope.launch {
            playbackRepository.clearHistory()
        }
    }

    /** Removes a video from the history; [onRemoved] gets what to pass to [restore] to undo it. */
    fun removeItem(videoId: String, onRemoved: (List<PlaybackHistoryEntity>) -> Unit) {
        viewModelScope.launch { onRemoved(playbackRepository.deleteHistoryForVideo(videoId)) }
    }

    fun restore(entries: List<PlaybackHistoryEntity>) {
        viewModelScope.launch { playbackRepository.restoreHistory(entries) }
    }

    private companion object {
        const val HISTORY_LIMIT = 500
    }

    fun playVideo(videoId: String) {
        viewModelScope.launch {
            playbackManager.playVideo(videoId)
        }
    }

    fun toggleFavorite(videoId: String, currentFavorite: Boolean) {
        viewModelScope.launch {
            videoRepository.setFavorite(videoId, !currentFavorite)
        }
    }
}
