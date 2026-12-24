package com.mcj130101.randplayer.ui.liked

import com.mcj130101.randplayer.data.repository.SourceRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.repository.VideoRepository
import com.mcj130101.randplayer.playback.PlaybackManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SortOrder(val label: String) {
    LAST_PLAYED("Recent"), NAME("Name"), PLAY_COUNT("Most played"), LONGEST("Longest first")
}

data class LikedUiState(
    val videos: List<VideoEntity> = emptyList(),
    /** All liked videos, before search. */
    val total: Int = 0,
    val totalDurationMs: Long = 0,
    /** Reasons by source id, for sources that can't play right now. */
    val unavailable: Map<String, String> = emptyMap(),
    val searchQuery: String = "",
    val sortOrder: SortOrder = SortOrder.LAST_PLAYED,
    val isLoading: Boolean = false
)

@HiltViewModel
class LikedViewModel @Inject constructor(
    private val videoRepository: VideoRepository,
    sourceRepository: SourceRepository,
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
    private val _sortOrder = MutableStateFlow(SortOrder.LAST_PLAYED)

    val uiState: StateFlow<LikedUiState> = combine(
        videoRepository.getFavoriteVideos(),
        _searchQuery,
        _sortOrder,
        sourceRepository.getUnavailableSources()
    ) { videos, query, sort, unavailable ->
        val filtered = if (query.isBlank()) {
            videos
        } else {
            videos.filter { it.fileName.contains(query.trim(), ignoreCase = true) }
        }

        val sorted = when (sort) {
            SortOrder.NAME -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.fileName })
            SortOrder.LAST_PLAYED -> filtered.sortedByDescending { it.lastPlayedAt ?: 0L }
            SortOrder.PLAY_COUNT -> filtered.sortedByDescending { it.playCount }
            SortOrder.LONGEST -> filtered.sortedByDescending { it.durationMs ?: 0L }
        }

        LikedUiState(
            videos = sorted,
            unavailable = unavailable,
            total = videos.size,
            totalDurationMs = videos.sumOf { it.durationMs ?: 0L },
            searchQuery = query,
            sortOrder = sort
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LikedUiState(isLoading = true))

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun setLiked(videoId: String, liked: Boolean) {
        viewModelScope.launch { videoRepository.setFavorite(videoId, liked) }
    }

    /** Plays a random one of the videos on screen. */
    fun shuffle() {
        uiState.value.videos.randomOrNull()?.let { playVideo(it.id) }
    }

    fun playVideo(videoId: String) {
        viewModelScope.launch {
            playbackManager.playVideo(videoId)
        }
    }
}
