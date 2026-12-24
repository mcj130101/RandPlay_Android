package com.mcj130101.randplayer.ui.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.sync.SyncCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SourcesUiState(
    val sources: List<VideoSourceEntity> = emptyList(),
    val isLoading: Boolean = false
)

@HiltViewModel
class SourcesViewModel @Inject constructor(
    private val sourceRepository: SourceRepository,
    private val syncCoordinator: SyncCoordinator
) : ViewModel() {

    val uiState: StateFlow<SourcesUiState> = sourceRepository.getAllSources()
        .map { SourcesUiState(sources = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SourcesUiState(isLoading = true))

    fun syncSource(sourceId: String) {
        syncCoordinator.syncInBackground(sourceId)
    }

    fun deleteSource(sourceId: String) {
        viewModelScope.launch {
            sourceRepository.deleteSource(sourceId)
        }
    }

    fun toggleSourceEnabled(sourceId: String, enabled: Boolean) {
        viewModelScope.launch {
            val source = sourceRepository.getSourceById(sourceId) ?: return@launch
            sourceRepository.updateSource(source.copy(enabled = enabled))
        }
    }
    
    /** Suspends for as long as the status should be kept current. */
    suspend fun watchSources() = syncCoordinator.watchSources()
}
