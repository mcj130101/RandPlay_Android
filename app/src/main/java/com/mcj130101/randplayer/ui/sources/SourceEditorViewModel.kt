package com.mcj130101.randplayer.ui.sources

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcj130101.randplayer.data.local.SecureCredentialStore
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.SyncStatus
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.data.scanner.DiscoveredServer
import com.mcj130101.randplayer.data.scanner.SmbBrowser
import com.mcj130101.randplayer.data.scanner.SmbDiscoveryManager
import com.mcj130101.randplayer.data.scanner.SmbFileItem
import com.mcj130101.randplayer.sync.SyncCoordinator
import com.mcj130101.randplayer.data.smb.SmbAuth
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.ui.access.smbErrorText
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.update
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

sealed class SmbAddState {
    object Discovering : SmbAddState()
    data class Authenticating(val server: String, val isConnecting: Boolean = false) : SmbAddState()
    data class PickingShare(
        val server: String,
        val shares: List<String>,
        val auth: SmbAuth?,
        val customName: String? = null
    ) : SmbAddState()
    data class PickingFolder(
        val server: String,
        val share: String,
        val currentPath: String,
        val folders: List<SmbFileItem>,
        val auth: SmbAuth?,
        val customName: String? = null
    ) : SmbAddState()
    data class Error(val message: String, val server: String? = null) : SmbAddState()
}

data class SmbEditState(
    val username: String = "",
    val hasPassword: Boolean = false,
    val checking: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class SourceEditorViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val smbContextProvider: SmbContextProvider,
    private val sourceRepository: SourceRepository,
    private val credentialStore: SecureCredentialStore,
    private val discoveryManager: SmbDiscoveryManager,
    private val smbBrowser: SmbBrowser,
    private val syncCoordinator: SyncCoordinator
) : ViewModel() {

    /**
     * Scans the network only while something collects this (the SMB screen). Scanning makes
     * Android 17 show a local network prompt, which must not appear when adding a phone folder.
     */
    val discoveredServers: StateFlow<List<DiscoveredServer>> = discoveryManager.discoverServers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _smbAddState = MutableStateFlow<SmbAddState>(SmbAddState.Discovering)
    val smbAddState: StateFlow<SmbAddState> = _smbAddState.asStateFlow()

    private val _editingSource = MutableStateFlow<VideoSourceEntity?>(null)
    val editingSource: StateFlow<VideoSourceEntity?> = _editingSource.asStateFlow()

    private val _smbEdit = MutableStateFlow(SmbEditState())
    val smbEdit: StateFlow<SmbEditState> = _smbEdit.asStateFlow()

    private val _sourceType = MutableStateFlow<SourceType>(SourceType.LOCAL)
    val sourceType: StateFlow<SourceType> = _sourceType.asStateFlow()

    fun setType(type: SourceType) {
        _sourceType.value = type
    }

    fun loadSource(sourceId: String) {
        viewModelScope.launch {
            val source = sourceRepository.getSourceById(sourceId)
            _editingSource.value = source
            val saved = source?.credentialId?.let { credentialStore.getCredential(it) }
            _smbEdit.value = SmbEditState(username = saved?.username.orEmpty(), hasPassword = saved != null)
        }
    }

    fun updateLocalSource(id: String, name: String, uri: String, recursive: Boolean) {
        viewModelScope.launch {
            val existing = sourceRepository.getSourceById(id) ?: return@launch
            val updated = existing.copy(
                name = name,
                location = uri,
                recursive = recursive
            )
            sourceRepository.updateSource(updated)
            syncCoordinator.syncInBackground(id)
        }
    }

    /**
     * Saves an edited network source, but only once the server accepts the details; saving them
     * unchecked left people with a source that "couldn't be reached" and no hint why.
     * [force] saves anyway, e.g. while the server is switched off.
     */
    fun saveSmbSource(
        id: String, name: String, server: String, share: String,
        username: String, password: String, force: Boolean, onSaved: () -> Unit
    ) {
        if (_smbEdit.value.checking) return
        viewModelScope.launch {
            val existing = sourceRepository.getSourceById(id) ?: return@launch
            _smbEdit.update { it.copy(checking = true, error = null) }
            val saved = existing.credentialId?.let { credentialStore.getCredential(it) }
            val auth = when {
                username.isBlank() -> SmbAuth.anonymous()
                // An empty password field means "keep the saved one".
                password.isEmpty() && saved != null && username.trim() == saved.username ->
                    SmbAuth(saved.username, saved.password.toCharArray(), saved.domain)
                else -> SmbAuth.of(username, password)
            }
            val updated = existing.copy(name = name.trim(), location = "${server.trim().trim('/')}/${share.trim().trim('/')}")
            if (!force) {
                val result = smbBrowser.check(smbContextProvider.rootUrl(updated), auth)
                val error = result.exceptionOrNull()
                if (error != null) {
                    _smbEdit.update {
                        it.copy(checking = false, error = context.smbErrorText(error, server.trim(), auth.isAnonymous))
                    }
                    return@launch
                }
            }
            sourceRepository.updateSource(updated)
            sourceRepository.saveSignIn(id, auth)
            if (!force) sourceRepository.updateSyncStatus(id, SyncStatus.IDLE)
            _smbEdit.update { it.copy(checking = false) }
            onSaved()
            syncCoordinator.syncInBackground(id)
        }
    }

    fun showEditError(message: String) = _smbEdit.update { it.copy(error = message) }

    fun onServerSelected(server: DiscoveredServer) {
        _smbAddState.value = SmbAddState.Authenticating(server.ip ?: server.host)
    }

    fun onManualServerEntry(host: String) {
        _smbAddState.value = SmbAddState.Authenticating(host)
    }

    fun authenticateAndListShares(server: String, user: String?, pass: String?, domain: String?, customName: String? = null) {
        _smbAddState.value = SmbAddState.Authenticating(server, isConnecting = true)
        viewModelScope.launch {
            val isGuest = user == "Guest" || user.isNullOrEmpty()
            val auth = when {
                user == "Guest" && pass.isNullOrEmpty() -> {
                    // Specific Guest auth often works better than pure anonymous for some servers
                    SmbAuth.guest()
                }
                !user.isNullOrEmpty() && pass != null -> {
                    SmbAuth.of(user, pass)
                }
                else -> {
                    SmbAuth.anonymous()
                }
            }

            smbBrowser.listShares(server, auth).fold(
                onSuccess = { shares ->
                    if (shares.isNotEmpty()) {
                        _smbAddState.value = SmbAddState.PickingShare(server, shares, auth, customName)
                    } else {
                        _smbAddState.value = SmbAddState.Error(
                            message = "Connected to $server, but no public shares were found. Ensure sharing is enabled on the server.",
                            server = server
                        )
                    }
                },
                onFailure = { error ->
                    val humanReadable = context.smbErrorText(error, server, isGuest)
                    _smbAddState.value = SmbAddState.Error(
                        message = humanReadable,
                        server = server
                    )
                }
            )
        }
    }

    fun addSmbSourceManual(name: String, server: String, shareAndPath: String, auth: SmbAuth?) {
        addSmbSource(name, server, shareAndPath, auth, true)
    }

    fun onShareSelected(server: String, share: String, auth: SmbAuth?, customName: String? = null) {
        viewModelScope.launch {
            _smbAddState.value = SmbAddState.PickingFolder(server, share, "", emptyList(), auth, customName)
            browseFolders(server, share, "", auth, customName)
        }
    }

    fun browseFolders(server: String, share: String, path: String, auth: SmbAuth?, customName: String? = null) {
        viewModelScope.launch {
            val actualAuth = auth ?: SmbAuth.anonymous()
            smbBrowser.listFolders(server, share, path, actualAuth).fold(
                onSuccess = { folders ->
                    _smbAddState.value = SmbAddState.PickingFolder(server, share, path, folders, auth, customName)
                },
                onFailure = { error ->
                    val isGuest = auth?.isAnonymous == true || auth?.username == "Guest"
                    val humanReadable = context.smbErrorText(error, server, isGuest)
                    _smbAddState.value = SmbAddState.Error(
                        message = humanReadable,
                        server = server
                    )
                }
            )
        }
    }

    fun onFolderSelected(folder: SmbFileItem) {
        val currentState = _smbAddState.value as? SmbAddState.PickingFolder ?: return
        browseFolders(currentState.server, currentState.share, folder.path, currentState.auth, currentState.customName)
    }

    fun onBackFromFolder() {
        val currentState = _smbAddState.value as? SmbAddState.PickingFolder ?: return
        if (currentState.currentPath.isEmpty()) {
            // Go back to share picking - need to re-list shares or keep them in state
            // For simplicity, re-list shares
            authenticateAndListShares(currentState.server, 
                if (currentState.auth?.isAnonymous == false) currentState.auth.username else null,
                if (currentState.auth?.isAnonymous == false) String(currentState.auth.password) else null,
                currentState.auth?.domain,
                currentState.customName
            )
        } else {
            val parts = currentState.currentPath.split('/')
            val newPath = if (parts.size <= 1) "" else parts.dropLast(1).joinToString("/")
            browseFolders(currentState.server, currentState.share, newPath, currentState.auth, currentState.customName)
        }
    }

    fun resetSmbState() {
        _smbAddState.value = SmbAddState.Discovering
    }

    fun addSmbSource(
        name: String,
        server: String,
        share: String,
        auth: SmbAuth?,
        recursive: Boolean
    ) {
        viewModelScope.launch {
            var credentialId: String? = null
            if (auth != null && !auth.isAnonymous) {
                credentialId = UUID.randomUUID().toString()
                credentialStore.saveCredential(
                    credentialId,
                    auth.username,
                    String(auth.password),
                    auth.domain
                )
            }

            val source = VideoSourceEntity(
                id = UUID.randomUUID().toString(),
                name = name,
                type = SourceType.SMB,
                location = "$server/$share",
                credentialId = credentialId,
                recursive = recursive,
                enabled = true,
                createdAt = System.currentTimeMillis(),
                lastSyncAt = null,
                lastSyncStatus = SyncStatus.IDLE,
                lastSyncError = null
            )
            sourceRepository.insertSource(source)
            syncCoordinator.syncInBackground(source.id)
        }
    }

    fun addLocalSource(name: String, uri: String, recursive: Boolean) {
        viewModelScope.launch {
            val source = VideoSourceEntity(
                id = UUID.randomUUID().toString(),
                name = name,
                type = SourceType.LOCAL,
                location = uri,
                credentialId = null,
                recursive = recursive,
                enabled = true,
                createdAt = System.currentTimeMillis(),
                lastSyncAt = null,
                lastSyncStatus = SyncStatus.IDLE,
                lastSyncError = null
            )
            sourceRepository.insertSource(source)
            syncCoordinator.syncInBackground(source.id)
        }
    }
}
