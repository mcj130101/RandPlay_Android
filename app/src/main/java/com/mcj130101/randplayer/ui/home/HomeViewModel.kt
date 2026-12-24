package com.mcj130101.randplayer.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.data.repository.VideoRepository
import com.mcj130101.randplayer.playback.PlaybackManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val videoCount: Int = 0,
    val sourceCount: Int = 0,
    val isRolling: Boolean = false,
    val lastPlayedVideo: VideoEntity? = null,
    /** "Continue watching": videos with a saved resume point. */
    val inProgress: List<VideoEntity> = emptyList(),
    /** Reasons by source id, for sources that can't play right now. */
    val unavailable: Map<String, String> = emptyMap(),
    val isLoading: Boolean = true
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val videoRepository: VideoRepository,
    sourceRepository: SourceRepository,
    private val playbackManager: PlaybackManager
) : ViewModel() {

    private val _isRolling = MutableStateFlow(false)

    private val library = combine(
        videoRepository.getVideoCount(),
        sourceRepository.getSourceCount(),
        videoRepository.getLastPlayedVideo(),
        videoRepository.getInProgressVideos(),
        sourceRepository.getUnavailableSources()
    ) { videoCount, sourceCount, lastPlayed, inProgress, unavailable ->
        HomeUiState(videoCount, sourceCount, lastPlayedVideo = lastPlayed, inProgress = inProgress, unavailable = unavailable, isLoading = false)
    }

    val uiState: StateFlow<HomeUiState> = combine(library, _isRolling) { base, isRolling ->
        base.copy(isRolling = isRolling)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    fun rollDice() {
        if (_isRolling.value) return
        viewModelScope.launch {
            _isRolling.value = true
            // Pick in parallel with the dice animation instead of after it.
            val pick = async { playbackManager.rollRandom() }
            delay(900)
            // Failures are shown by MainScreen, like those of every other screen.
            playbackManager.dispatch(pick.await())
            _isRolling.value = false
        }
    }

    fun toggleFavorite(videoId: String, currentFavorite: Boolean) {
        viewModelScope.launch { videoRepository.setFavorite(videoId, !currentFavorite) }
    }

    /** "Continue watching": resumes without inflating the play count. */
    fun playVideo(videoId: String, recordHistory: Boolean = true) {
        viewModelScope.launch { playbackManager.playVideo(videoId, recordHistory) }
    }
}
