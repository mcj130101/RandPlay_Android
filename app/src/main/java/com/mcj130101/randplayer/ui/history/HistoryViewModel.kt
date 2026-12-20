package com.mcj130101.randplayer.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcj130101.randplayer.data.local.dao.VideoHistoryItem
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

enum class HistorySortOrder {
    RECENT, NAME, PLAY_COUNT
}

data class HistoryUiState(
    val recentItems: List<VideoHistoryItem> = emptyList(),
    val searchQuery: String = "",
    val sortOrder: HistorySortOrder = HistorySortOrder.RECENT,
    val isLoading: Boolean = false
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val playbackRepository: PlaybackRepository,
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

    val uiState: StateFlow<HistoryUiState> = combine(
        playbackRepository.getHistoryItems(100),
        _searchQuery,
        _sortOrder
    ) { items, query, sort ->
        val filtered = if (query.isBlank()) {
            items
        } else {
            items.filter { it.fileName.contains(query, ignoreCase = true) }
        }

        val sorted = when (sort) {
            HistorySortOrder.RECENT -> filtered // Already sorted by date from DAO
            HistorySortOrder.NAME -> filtered.sortedBy { it.fileName }
            HistorySortOrder.PLAY_COUNT -> filtered.sortedByDescending { it.playCount }
        }

        HistoryUiState(
            recentItems = sorted,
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

    fun clearHistory() {
        viewModelScope.launch {
            playbackRepository.clearHistory()
        }
    }

    fun removeItem(videoId: String) {
        viewModelScope.launch {
            playbackRepository.deleteHistoryForVideo(videoId)
        }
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
