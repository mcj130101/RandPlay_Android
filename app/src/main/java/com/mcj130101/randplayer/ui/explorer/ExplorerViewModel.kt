package com.mcj130101.randplayer.ui.explorer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcj130101.randplayer.data.browser.LocalFileBrowser
import com.mcj130101.randplayer.data.local.dao.VideoFlags
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.data.repository.VideoRepository
import com.mcj130101.randplayer.data.scanner.SmbBrowser
import com.mcj130101.randplayer.data.smb.SmbAuth
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.domain.browser.BrowserFileItem
import com.mcj130101.randplayer.playback.PlaybackManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExplorerUiState(
    val source: VideoSourceEntity? = null,
    val currentPath: String = "",
    val breadcrumbs: List<Pair<String, String>> = emptyList(),
    val files: List<BrowserFileItem> = emptyList(),
    /** What the list shows: the sorted folder listing, or search results when searching. */
    val displayFiles: List<BrowserFileItem> = emptyList(),
    /** Favourite/excluded flags of indexed videos, by id. */
    val flags: Map<String, VideoFlags> = emptyMap(),
    val isLoading: Boolean = false,
    val isSearching: Boolean = false,
    val error: String? = null,
    val searchQuery: String = "",
    val sortOrder: SortOrder = SortOrder.NAME_ASC
)

enum class SortOrder {
    NAME_ASC, NAME_DESC, DATE_ASC, DATE_DESC, SIZE_ASC, SIZE_DESC
}

@OptIn(FlowPreview::class)
@HiltViewModel
class ExplorerViewModel @Inject constructor(
    private val sourceRepository: SourceRepository,
    private val videoRepository: VideoRepository,
    private val localBrowser: LocalFileBrowser,
    private val smbBrowser: SmbBrowser,
    private val smbContextProvider: SmbContextProvider,
    private val playbackManager: PlaybackManager,
    private val settingsRepository: com.mcj130101.randplayer.data.repository.SettingsRepository
) : ViewModel() {

    /** List / grid layout (same setting as Liked and History). */
    val gridView: StateFlow<Boolean> = settingsRepository.settingsFlow
        .map { it.libraryGridView }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

    fun toggleGridView() {
        viewModelScope.launch { settingsRepository.updateLibraryGridView(!gridView.value) }
    }

    private val _uiState = MutableStateFlow(ExplorerUiState())
    val uiState: StateFlow<ExplorerUiState> = _uiState.asStateFlow()

    private var auth: SmbAuth = SmbAuth.anonymous()
    private var initializedFor: String? = null
    private var listJob: Job? = null

    init {
        // Search runs as a SQL query, debounced, instead of filtering every indexed video
        // in the UI on each keystroke.
        viewModelScope.launch {
            _uiState.map { it.searchQuery.trim() }
                .distinctUntilChanged()
                .debounce(250)
                .collect { runSearch(it) }
        }
    }

    /** @param folder a video's folderPath to start in (opened from the player), or null for the source root. */
    fun initialize(sourceId: String, folder: String? = null) {
        val key = "$sourceId|$folder"
        if (initializedFor == key) return
        initializedFor = key
        viewModelScope.launch {
            val source = sourceRepository.getSourceById(sourceId)
            if (source == null) {
                _uiState.update { it.copy(error = "Source not found") }
                return@launch
            }
            if (source.type == SourceType.SMB) auth = smbContextProvider.authForSource(source)
            val start = when {
                folder.isNullOrEmpty() -> source.location
                source.type == SourceType.SMB -> smbContextProvider.rootUrl(source) + folder.trim('/') + "/"
                else -> folder
            }
            _uiState.update { it.copy(source = source, currentPath = start) }

            launch {
                videoRepository.getVideoFlagsBySource(sourceId).collect { list ->
                    _uiState.update { it.copy(flags = list.associateBy { f -> f.id }) }
                }
            }
            refreshFiles()
            updateBreadcrumbs(start)
        }
    }

    fun navigateTo(path: String) {
        _uiState.update { it.copy(currentPath = path, searchQuery = "") }
        refreshFiles()
        updateBreadcrumbs(path)
    }

    fun refreshFiles() {
        val state = _uiState.value
        val source = state.source ?: return
        val path = state.currentPath
        listJob?.cancel()
        listJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val result = if (source.type == SourceType.LOCAL) {
                localBrowser.listFiles(path)
            } else {
                val smbUrl = if (path.startsWith("smb://")) path else "smb://${path.trim('/')}/"
                smbBrowser.listFiles(smbUrl, auth)
            }
            result.onSuccess { files ->
                _uiState.update {
                    val sorted = sort(files, it.sortOrder)
                    it.copy(files = sorted, displayFiles = if (it.searchQuery.isBlank()) sorted else it.displayFiles, isLoading = false)
                }
            }.onFailure { e ->
                _uiState.update { it.copy(error = e.message ?: e.toString(), isLoading = false) }
            }
        }
    }

    private suspend fun runSearch(query: String) {
        val state = _uiState.value
        if (query.isEmpty()) {
            _uiState.update { it.copy(displayFiles = it.files, isSearching = false) }
            return
        }
        val source = state.source ?: return
        _uiState.update { it.copy(isSearching = true) }
        val direct = state.files.filter { it.name.contains(query, ignoreCase = true) }
        val directIds = direct.mapTo(HashSet()) { it.id }
        val indexed = videoRepository.searchInSource(source.id, query)
            .filter { it.id !in directIds }
            .map { it.toBrowserItem() }
        _uiState.update { it.copy(displayFiles = direct + indexed, isSearching = false) }
    }

    private fun VideoEntity.toBrowserItem() = BrowserFileItem(
        id = id, name = fileName, isDirectory = false, size = sizeBytes ?: 0L,
        lastModified = modifiedTimestamp ?: 0L,
        // SMB: id is the full URL (path is relative to the share); local: both are the URI.
        path = id, mimeType = null
    )

    fun playFile(file: BrowserFileItem) {
        val state = _uiState.value
        val source = state.source ?: return
        viewModelScope.launch {
            // Make sure it's indexed so history/favourites work for files the scan hasn't seen yet.
            if (videoRepository.getVideoById(file.id) == null) {
                val ext = file.name.substringAfterLast('.', "").lowercase()
                val isSmb = source.type == SourceType.SMB
                val relative = if (isSmb) file.id.removePrefix(smbContextProvider.rootUrl(source)) else file.path
                videoRepository.upsertScanned(
                    listOf(
                        VideoEntity(
                            id = file.id,
                            sourceId = source.id,
                            path = relative,
                            fileName = file.name,
                            folderPath = if (isSmb) relative.substringBeforeLast('/', "") else state.currentPath,
                            extension = ext,
                            sizeBytes = file.size,
                            modifiedTimestamp = file.lastModified,
                            durationMs = null,
                            isFavorite = false,
                            isExcluded = false,
                            playCount = 0,
                            lastPlayedAt = null,
                            indexedAt = System.currentTimeMillis()
                        )
                    )
                )
            }
            playbackManager.playVideo(file.id, recordHistory = true)
        }
    }

    fun toggleFavorite(file: BrowserFileItem) {
        viewModelScope.launch {
            val video = videoRepository.getVideoById(file.id) ?: return@launch
            videoRepository.setFavorite(video.id, !video.isFavorite)
        }
    }

    fun toggleExclude(file: BrowserFileItem) {
        viewModelScope.launch {
            val video = videoRepository.getVideoById(file.id) ?: return@launch
            videoRepository.setExcluded(video.id, !video.isExcluded)
        }
    }

    fun deleteFile(file: BrowserFileItem) {
        val source = _uiState.value.source ?: return
        viewModelScope.launch {
            val result = if (source.type == SourceType.LOCAL) localBrowser.delete(file.path)
            else smbBrowser.delete(file.path, auth)
            result.onSuccess { refreshFiles() }
                .onFailure { e -> _uiState.update { it.copy(error = "Delete failed: ${e.message}") } }
        }
    }

    fun renameFile(file: BrowserFileItem, newName: String) {
        val source = _uiState.value.source ?: return
        viewModelScope.launch {
            val result = if (source.type == SourceType.LOCAL) localBrowser.rename(file.path, newName)
            else smbBrowser.rename(file.path, newName, auth)
            result.onSuccess { refreshFiles() }
                .onFailure { e -> _uiState.update { it.copy(error = "Rename failed: ${e.message}") } }
        }
    }

    fun createDirectory(name: String) {
        val state = _uiState.value
        val source = state.source ?: return
        viewModelScope.launch {
            val result = if (source.type == SourceType.LOCAL) {
                localBrowser.createDirectory(state.currentPath, name)
            } else {
                val smbUrl = if (state.currentPath.endsWith("/")) state.currentPath + name else "${state.currentPath}/$name"
                smbBrowser.createDirectory(smbUrl, auth)
            }
            result.onSuccess { refreshFiles() }
                .onFailure { e -> _uiState.update { it.copy(error = "Create folder failed: ${e.message}") } }
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setSortOrder(order: SortOrder) {
        _uiState.update {
            val sorted = sort(it.files, order)
            it.copy(sortOrder = order, files = sorted, displayFiles = if (it.searchQuery.isBlank()) sorted else sort(it.displayFiles, order))
        }
    }

    private fun sort(files: List<BrowserFileItem>, order: SortOrder): List<BrowserFileItem> {
        val cmp: Comparator<BrowserFileItem> = when (order) {
            SortOrder.NAME_ASC -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortOrder.NAME_DESC -> compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortOrder.DATE_ASC -> compareBy { it.lastModified }
            SortOrder.DATE_DESC -> compareByDescending { it.lastModified }
            SortOrder.SIZE_ASC -> compareBy { it.size }
            SortOrder.SIZE_DESC -> compareByDescending { it.size }
        }
        // Folders always first.
        return files.sortedWith(compareBy<BrowserFileItem> { !it.isDirectory }.then(cmp))
    }

    private fun updateBreadcrumbs(currentPath: String) {
        val source = _uiState.value.source ?: return
        val breadcrumbs = mutableListOf<Pair<String, String>>()
        if (source.type == SourceType.LOCAL) {
            breadcrumbs.add(source.name to source.location)
            if (currentPath != source.location) {
                val name = android.net.Uri.decode(currentPath).substringAfterLast('/').substringAfterLast(':')
                breadcrumbs.add(name to currentPath)
            }
        } else {
            val parts = currentPath.substringAfter("smb://").trim('/').split('/').filter { it.isNotEmpty() }
            var runningPath = "smb://"
            parts.forEach { part ->
                runningPath += "$part/"
                breadcrumbs.add(part to runningPath)
            }
        }
        _uiState.update { it.copy(breadcrumbs = breadcrumbs) }
    }
}
