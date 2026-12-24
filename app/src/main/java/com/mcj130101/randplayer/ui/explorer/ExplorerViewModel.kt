package com.mcj130101.randplayer.ui.explorer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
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
import com.mcj130101.randplayer.data.smb.LocalHosts
import com.mcj130101.randplayer.data.smb.SmbAuth
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.data.smb.SourceAccess
import com.mcj130101.randplayer.data.smb.SourceProblem
import com.mcj130101.randplayer.domain.browser.BrowserFileItem
import com.mcj130101.randplayer.playback.PlaybackManager
import com.mcj130101.randplayer.sync.SyncCoordinator
import com.mcj130101.randplayer.ui.access.smbErrorText
import com.mcj130101.randplayer.util.SourceLocation
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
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
    val breadcrumbs: List<PathStep> = emptyList(),
    val files: List<BrowserFileItem> = emptyList(),
    /** What the list shows: the sorted folder listing, or search results when searching. */
    val displayFiles: List<BrowserFileItem> = emptyList(),
    /** Favourite/excluded flags of indexed videos, by id. */
    val flags: Map<String, VideoFlags> = emptyMap(),
    val isLoading: Boolean = false,
    val isSearching: Boolean = false,
    val error: String? = null,
    /** Set instead of [error] when the user can fix it: sign in, allow network access, pick the folder. */
    val problem: SourceProblem? = null,
    val videoExtensions: Set<String> = emptySet(),
    val searchQuery: String = "",
    val sortOrder: SortOrder = SortOrder.NAME_ASC
) {
    fun isVideo(file: BrowserFileItem) =
        !file.isDirectory && file.name.substringAfterLast('.', "").lowercase() in videoExtensions
}

enum class SortOrder(val label: String) {
    NAME_ASC("Name A–Z"), NAME_DESC("Name Z–A"),
    DATE_DESC("Newest"), DATE_ASC("Oldest"),
    SIZE_DESC("Largest"), SIZE_ASC("Smallest")
}

@OptIn(FlowPreview::class)
@HiltViewModel
class ExplorerViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val sourceRepository: SourceRepository,
    private val videoRepository: VideoRepository,
    private val localBrowser: LocalFileBrowser,
    private val smbBrowser: SmbBrowser,
    private val smbContextProvider: SmbContextProvider,
    private val playbackManager: PlaybackManager,
    private val sourceAccess: SourceAccess,
    private val syncCoordinator: SyncCoordinator,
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

    /** One-off notices (a failed rename, a file that isn't a video). They must not replace the listing. */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var auth: SmbAuth = SmbAuth.anonymous()
    private var rootPath = ""
    /** Where the explorer was opened. Going back from here leaves the screen. */
    private var entryPath = ""
    private var initializedFor: String? = null
    private var listJob: Job? = null

    init {
        // Search runs as a SQL query, debounced, instead of filtering every indexed video
        // in the UI on each keystroke.
        viewModelScope.launch {
            _uiState.map { it.searchQuery.trim() }
                .distinctUntilChanged()
                .debounce(250)
                .collectLatest { runSearch(it) }
        }
        viewModelScope.launch {
            settingsRepository.settingsFlow.map { it.supportedExtensions.toSet() }.distinctUntilChanged()
                .collect { ext -> _uiState.update { it.copy(videoExtensions = ext) } }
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
            rootPath = if (source.type == SourceType.SMB) smbContextProvider.rootUrl(source) else source.location
            val start = when {
                folder.isNullOrEmpty() -> rootPath
                source.type == SourceType.SMB -> rootPath + folder.trim('/') + "/"
                else -> folder
            }
            entryPath = start
            _uiState.update { it.copy(source = source) }

            launch {
                videoRepository.getVideoFlagsBySource(sourceId).collect { list ->
                    _uiState.update { it.copy(flags = list.associateBy { f -> f.id }) }
                }
            }
            navigateTo(start)
        }
    }

    /** Up one folder. Returns false when there is nowhere to go but out of the explorer. */
    fun goUp(): Boolean {
        val state = _uiState.value
        if (state.currentPath == entryPath || state.breadcrumbs.size < 2) return false
        navigateTo(state.breadcrumbs[state.breadcrumbs.lastIndex - 1].id)
        return true
    }

    /** The user signed in, allowed network access or picked the folder again. */
    fun onAccessRestored() {
        val id = _uiState.value.source?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(source = sourceRepository.getSourceById(id), problem = null) }
            refreshFiles()
        }
    }

    fun navigateTo(path: String) {
        _uiState.update {
            it.copy(
                currentPath = path, breadcrumbs = breadcrumbsFor(path), searchQuery = "",
                files = emptyList(), displayFiles = emptyList()
            )
        }
        refreshFiles()
    }

    fun refreshFiles() {
        val state = _uiState.value
        val source = state.source ?: return
        val path = state.currentPath
        listJob?.cancel()
        listJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, problem = null) }
            sourceAccess.problemOf(source)?.let { problem ->
                _uiState.update { it.copy(problem = problem, isLoading = false) }
                return@launch
            }
            val result = if (source.type == SourceType.LOCAL) {
                localBrowser.listFiles(path)
            } else {
                auth = smbContextProvider.authForSource(source)
                smbBrowser.listFiles(path, auth)
            }
            result.onSuccess { files ->
                _uiState.update {
                    val sorted = sort(files, it.sortOrder)
                    it.copy(files = sorted, displayFiles = if (it.searchQuery.isBlank()) sorted else it.displayFiles, isLoading = false)
                }
                _uiState.value.searchQuery.trim().takeIf { it.isNotEmpty() }?.let { runSearch(it) }
            }.onFailure { e ->
                val problem = sourceAccess.problemOf(source, e)
                val message = if (source.type == SourceType.SMB) {
                    context.smbErrorText(e, LocalHosts.hostOf(source.location), auth.isAnonymous)
                } else e.message ?: e.toString()
                _uiState.update { it.copy(problem = problem, error = message.takeIf { problem == null }, isLoading = false) }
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
        _uiState.update { it.copy(displayFiles = sort(direct + indexed, it.sortOrder), isSearching = false) }
    }

    private fun VideoEntity.toBrowserItem() = BrowserFileItem(
        id = id, name = fileName, isDirectory = false, size = sizeBytes ?: 0L,
        lastModified = modifiedTimestamp ?: 0L,
        // SMB: id is the full URL (path is relative to the share); local: both are the URI.
        path = id, mimeType = null, folder = SourceLocation.folderName(folderPath)
    )

    /** Adds the file to the library if the scan hasn't seen it yet, so history and likes work for it. */
    private suspend fun ensureIndexed(file: BrowserFileItem): VideoEntity? {
        videoRepository.getVideoById(file.id)?.let { return it }
        val state = _uiState.value
        val source = state.source ?: return null
        val isSmb = source.type == SourceType.SMB
        val relative = if (isSmb) file.id.removePrefix(rootPath) else file.path
        videoRepository.upsertScanned(
            listOf(
                VideoEntity(
                    id = file.id,
                    sourceId = source.id,
                    path = relative,
                    fileName = file.name,
                    folderPath = if (isSmb) relative.substringBeforeLast('/', "") else state.currentPath,
                    extension = file.name.substringAfterLast('.', "").lowercase(),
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
        return videoRepository.getVideoById(file.id)
    }

    fun playFile(file: BrowserFileItem) {
        if (!_uiState.value.isVideo(file)) {
            _messages.tryEmit("“${file.name}” isn't a video RandPlayer can play")
            return
        }
        viewModelScope.launch {
            ensureIndexed(file)
            playbackManager.playVideo(file.id, recordHistory = true)
        }
    }

    fun toggleFavorite(file: BrowserFileItem) {
        viewModelScope.launch {
            val video = ensureIndexed(file) ?: return@launch
            videoRepository.setFavorite(video.id, !video.isFavorite)
        }
    }

    fun toggleExclude(file: BrowserFileItem) {
        viewModelScope.launch {
            val video = ensureIndexed(file) ?: return@launch
            videoRepository.setExcluded(video.id, !video.isExcluded)
            _messages.tryEmit(if (video.isExcluded) "The dice can pick this video again" else "The dice won't pick this video")
        }
    }

    fun deleteFile(file: BrowserFileItem) = changeFiles("delete “${file.name}”") { source ->
        val result = if (source.type == SourceType.LOCAL) localBrowser.delete(file.path) else smbBrowser.delete(file.path, auth)
        if (result.isSuccess) {
            // Take it out of the library too, or the dice could still pick it until the next sync.
            if (file.isDirectory) syncCoordinator.syncInBackground(source.id) else videoRepository.deleteVideo(file.id)
        }
        result
    }

    fun renameFile(file: BrowserFileItem, newName: String) = changeFiles("rename “${file.name}”") { source ->
        if (source.type == SourceType.LOCAL) localBrowser.rename(file.path, newName) else smbBrowser.rename(file.path, newName, auth)
    }

    fun createDirectory(name: String) = changeFiles("create “$name”") { source ->
        val parent = _uiState.value.currentPath
        if (source.type == SourceType.LOCAL) localBrowser.createDirectory(parent, name)
        else smbBrowser.createDirectory(parent.trimEnd('/') + "/$name/", auth)
    }

    private fun changeFiles(action: String, change: suspend (VideoSourceEntity) -> Result<Unit>) {
        val source = _uiState.value.source ?: return
        viewModelScope.launch {
            change(source).onSuccess { refreshFiles() }.onFailure { e ->
                val reason = if (e is SecurityException || SourceAccess.isAuthError(e)) "RandPlayer may only read this folder" else e.message
                _messages.tryEmit("Couldn't $action" + if (reason.isNullOrBlank()) "" else ": $reason")
            }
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

    private fun breadcrumbsFor(path: String): List<PathStep> {
        val source = _uiState.value.source ?: return emptyList()
        if (source.type == SourceType.SMB) return ExplorerPaths.smb(source.name, rootPath, path)
        val tree = Uri.parse(rootPath)
        val current = Uri.parse(path)
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val currentId = if (DocumentsContract.isDocumentUri(context, current)) DocumentsContract.getDocumentId(current) else rootId
        return ExplorerPaths.document(source.name, rootId, currentId).map { step ->
            val address = if (step.id == rootId) rootPath else DocumentsContract.buildDocumentUriUsingTree(tree, step.id).toString()
            step.copy(id = address)
        }
    }
}
