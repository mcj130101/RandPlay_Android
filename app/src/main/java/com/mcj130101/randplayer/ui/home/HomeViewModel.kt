package com.mcj130101.randplayer.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.data.repository.VideoRepository
import com.mcj130101.randplayer.playback.PlayError
import com.mcj130101.randplayer.playback.PlaybackManager
import com.mcj130101.randplayer.playback.PrepareResult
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
    val error: PlayError? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val videoRepository: VideoRepository,
    sourceRepository: SourceRepository,
    private val playbackManager: PlaybackManager
) : ViewModel() {

    private val _isRolling = MutableStateFlow(false)
    private val _error = MutableStateFlow<PlayError?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        videoRepository.getVideoCount(),
        sourceRepository.getSourceCount(),
        videoRepository.getLastPlayedVideo(),
        _isRolling,
        _error
    ) { videoCount, sourceCount, lastPlayed, isRolling, error ->
        HomeUiState(videoCount, sourceCount, isRolling, lastPlayed, error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    fun rollDice() {
        if (_isRolling.value) return
        viewModelScope.launch {
            _isRolling.value = true
            _error.value = null
            // Pick in parallel with the dice animation instead of after it.
            val pick = async { playbackManager.rollRandom() }
            delay(900)
            val result = pick.await()
            playbackManager.dispatch(result)
            if (result is PrepareResult.Failed) _error.value = result.error
            _isRolling.value = false
        }
    }

    fun clearError() {
        _error.value = null
    }

    fun toggleFavorite(videoId: String, currentFavorite: Boolean) {
        viewModelScope.launch { videoRepository.setFavorite(videoId, !currentFavorite) }
    }

    /** "Continue watching": resumes without inflating the play count. */
    fun playVideo(videoId: String, recordHistory: Boolean = true) {
        viewModelScope.launch {
            val result = playbackManager.playVideo(videoId, recordHistory)
            if (result is PrepareResult.Failed) _error.value = result.error
        }
    }
}
