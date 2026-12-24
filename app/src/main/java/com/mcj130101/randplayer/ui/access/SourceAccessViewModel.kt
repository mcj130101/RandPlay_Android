package com.mcj130101.randplayer.ui.access

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.data.local.SecureCredentialStore
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.SyncStatus
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.data.scanner.SmbBrowser
import com.mcj130101.randplayer.data.smb.LocalHosts
import com.mcj130101.randplayer.data.smb.SmbAuth
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.data.smb.SourceAccess
import com.mcj130101.randplayer.data.smb.SourceProblem
import com.mcj130101.randplayer.sync.SyncCoordinator
import com.mcj130101.randplayer.util.SourceLocation
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SourceAccessUiState(
    val source: VideoSourceEntity? = null,
    val problem: SourceProblem? = null,
    val username: String = "",
    /** Other sources on the same server that are waiting for a password too. */
    val siblings: List<VideoSourceEntity> = emptyList(),
    val checking: Boolean = false,
    val error: String? = null,
    val resolved: Boolean = false
) {
    val server: String get() = source?.let { LocalHosts.hostOf(it.location) }.orEmpty()
}

/** Gets a source working again: local network permission, then sign-in, or a new folder grant. */
@HiltViewModel
class SourceAccessViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val sourceRepository: SourceRepository,
    private val credentialStore: SecureCredentialStore,
    private val sourceAccess: SourceAccess,
    private val smbBrowser: SmbBrowser,
    private val smbContextProvider: SmbContextProvider,
    private val syncCoordinator: SyncCoordinator
) : ViewModel() {

    private val _uiState = MutableStateFlow(SourceAccessUiState())
    val uiState: StateFlow<SourceAccessUiState> = _uiState.asStateFlow()

    /** @param reported what went wrong when the source was opened; missing permissions are asked for first. */
    fun load(sourceId: String, reported: SourceProblem) {
        _uiState.value = SourceAccessUiState()
        viewModelScope.launch {
            val source = sourceRepository.getSourceById(sourceId) ?: return@launch
            val siblings = if (source.type != SourceType.SMB) emptyList() else
                sourceRepository.getAllSources().first().filter {
                    it.id != source.id && it.type == SourceType.SMB && sourceAccess.isPasswordMissing(it) &&
                        LocalHosts.hostOf(it.location) == LocalHosts.hostOf(source.location)
                }
            _uiState.value = SourceAccessUiState(
                source = source,
                problem = sourceAccess.problemOf(source) ?: reported,
                username = source.credentialId?.let { credentialStore.getCredential(it) }?.username.orEmpty(),
                siblings = siblings
            )
        }
    }

    /** With the permission in place the saved details may already work, so try before asking for a password. */
    fun onLocalNetworkGranted() {
        val source = _uiState.value.source ?: return
        if (sourceAccess.isPasswordMissing(source)) {
            _uiState.update { it.copy(problem = SourceProblem.SIGN_IN, error = null) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(checking = true, error = null) }
            val auth = smbContextProvider.authForSource(source)
            smbBrowser.check(smbContextProvider.rootUrl(source), auth)
                .onSuccess {
                    sourceRepository.updateSyncStatus(source.id, SyncStatus.IDLE)
                    finish(listOf(source.id))
                }
                .onFailure { e ->
                    if (SourceAccess.isAuthError(e)) {
                        _uiState.update { it.copy(checking = false, problem = SourceProblem.SIGN_IN) }
                    } else fail(e, asGuest = false)
                }
        }
    }

    fun signIn(username: String, password: String, asGuest: Boolean, includeSiblings: Boolean) {
        val state = _uiState.value
        val source = state.source ?: return
        if (state.checking) return
        viewModelScope.launch {
            _uiState.update { it.copy(checking = true, error = null) }
            val url = smbContextProvider.rootUrl(source)
            val auth: SmbAuth
            val result: Result<Unit>
            if (asGuest) {
                val guest = smbBrowser.check(url, SmbAuth.guest())
                if (guest.isSuccess) {
                    auth = SmbAuth.guest(); result = guest
                } else {
                    auth = SmbAuth.anonymous(); result = smbBrowser.check(url, auth)
                }
            } else {
                auth = SmbAuth.of(username, password); result = smbBrowser.check(url, auth)
            }
            result.onSuccess {
                sourceRepository.saveSignIn(source.id, auth)
                sourceRepository.updateSyncStatus(source.id, SyncStatus.IDLE)
                val done = mutableListOf(source.id)
                if (includeSiblings) state.siblings.forEach { other ->
                    // Same server, but an account may not have access to every share.
                    if (smbBrowser.check(smbContextProvider.rootUrl(other), auth).isSuccess) {
                        sourceRepository.saveSignIn(other.id, auth)
                        sourceRepository.updateSyncStatus(other.id, SyncStatus.IDLE)
                        done += other.id
                    }
                }
                finish(done)
            }.onFailure { fail(it, asGuest) }
        }
    }

    fun onFolderPicked(uri: Uri) {
        val source = _uiState.value.source ?: return
        val picked = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        val expected = runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(source.location)) }.getOrNull()
        if (uri.toString() != source.location && (picked == null || picked != expected)) {
            _uiState.update {
                it.copy(error = context.getString(R.string.access_folder_wrong, SourceLocation.readable(source.location)))
            }
            return
        }
        viewModelScope.launch {
            context.persistFolderGrant(uri)
            sourceRepository.updateSyncStatus(source.id, SyncStatus.IDLE)
            finish(listOf(source.id))
        }
    }

    fun showError(message: String) = _uiState.update { it.copy(error = message) }

    private fun fail(error: Throwable, asGuest: Boolean) = _uiState.update {
        it.copy(checking = false, error = context.smbErrorText(error, it.server, asGuest))
    }

    private fun finish(sourceIds: List<String>) {
        _uiState.update { it.copy(checking = false, resolved = true) }
        sourceIds.forEach { syncCoordinator.syncInBackground(it) }
    }
}

/** Keeps access to a picked folder across restarts, including writing (rename, delete, new folder) if offered. */
fun Context.persistFolderGrant(uri: Uri) {
    val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
    try {
        contentResolver.takePersistableUriPermission(uri, read or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    } catch (_: SecurityException) {
        contentResolver.takePersistableUriPermission(uri, read)
    }
}
