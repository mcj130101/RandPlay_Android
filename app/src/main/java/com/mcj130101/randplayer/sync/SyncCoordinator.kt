package com.mcj130101.randplayer.sync

import android.net.ConnectivityManager
import android.net.Network
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withTimeoutOrNull
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.SyncLogEntity
import com.mcj130101.randplayer.data.local.entity.SyncStatus
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.data.repository.VideoRepository
import com.mcj130101.randplayer.data.scanner.LocalVideoScanner
import com.mcj130101.randplayer.data.scanner.SmbVideoScanner
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.data.smb.SourceAccess
import com.mcj130101.randplayer.domain.scanner.ScanEvent
import com.mcj130101.randplayer.domain.scanner.VideoSourceScanner
import dagger.hilt.android.qualifiers.ApplicationContext
import jcifs.smb.SmbFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncCoordinator @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val sourceRepository: SourceRepository,
    private val videoRepository: VideoRepository,
    private val localScanner: LocalVideoScanner,
    private val smbScanner: SmbVideoScanner,
    private val smbContextProvider: SmbContextProvider,
    private val sourceAccess: SourceAccess
) {
    private val _activeSyncs = MutableStateFlow<Set<String>>(emptySet())
    /** Ids of sources currently syncing. */
    val activeSyncs: StateFlow<Set<String>> = _activeSyncs.asStateFlow()

    /** For syncs started from a screen, which must not stop halfway when that screen closes. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun syncInBackground(sourceId: String) {
        scope.launch { syncSource(sourceId) }
    }

    private val checks = HashMap<String, Job>()

    /** Checks whether a source can be reached, joining a check that is already running. */
    fun checkInBackground(sourceId: String): Job = synchronized(checks) {
        checks[sourceId]?.takeIf { it.isActive } ?: scope.launch { pingSource(sourceId) }.also { checks[sourceId] = it }
    }

    /** Checks [sourceIds] side by side; gives up waiting after a few seconds. */
    suspend fun check(sourceIds: Collection<String>) {
        withTimeoutOrNull(CHECK_WAIT_MS) { sourceIds.map(::checkInBackground).joinAll() }
    }

    /** After a failure that may have been a hiccup, so one bad moment doesn't keep the source out of the dice. */
    fun recheckSoon(sourceId: String) {
        scope.launch {
            delay(RECHECK_DELAY_MS)
            checkInBackground(sourceId)
        }
    }

    /** Keeps the status of all sources current while the app is on screen: now, on network changes, and regularly. */
    suspend fun watchSources() {
        val networkChanges = callbackFlow {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { trySend(Unit) }
                override fun onLost(network: Network) { trySend(Unit) }
            }
            manager.registerDefaultNetworkCallback(callback)
            awaitClose { manager.unregisterNetworkCallback(callback) }
        }
        val regularly = flow { while (true) { emit(Unit); delay(WATCH_INTERVAL_MS) } }
        merge(networkChanges, regularly).collectLatest {
            delay(SETTLE_MS) // several changes in a row when switching networks
            sourceRepository.getAllSources().first().filter { it.enabled }.forEach { checkInBackground(it.id) }
        }
    }

    suspend fun syncSource(sourceId: String) = withContext(Dispatchers.IO) {
        var claimed = false
        _activeSyncs.update { if (sourceId in it) it else { claimed = true; it + sourceId } }
        if (!claimed) return@withContext

        try {
            val source = sourceRepository.getSourceById(sourceId) ?: return@withContext
            if (!source.enabled) return@withContext

            sourceAccess.problemOf(source)?.let { problem ->
                sourceRepository.updateSyncStatus(sourceId, SyncStatus.ERROR, problem.code)
                sourceRepository.addSyncLog(
                    SyncLogEntity(sourceId = sourceId, timestamp = System.currentTimeMillis(),
                        isError = true, message = "Sync skipped: ${problem.code}")
                )
                return@withContext
            }

            sourceRepository.updateSyncStatus(sourceId, SyncStatus.SYNCING)
            val scanner: VideoSourceScanner = when (source.type) {
                SourceType.LOCAL -> localScanner
                SourceType.SMB -> smbScanner
            }

            val scanStartedAt = System.currentTimeMillis()
            val batch = ArrayList<VideoEntity>(BATCH_SIZE)
            var found = 0
            var added = 0
            var complete = false
            var error: String? = null
            var networkError = false

            try {
                scanner.scan(source).collect { event ->
                    when (event) {
                        is ScanEvent.FileFound -> {
                            batch.add(event.video)
                            found++
                            if (batch.size >= BATCH_SIZE) {
                                added += videoRepository.upsertScanned(batch)
                                batch.clear()
                            }
                        }
                        is ScanEvent.Completed -> complete = event.complete
                        is ScanEvent.Error -> error = event.message
                        else -> Unit
                    }
                }
                if (batch.isNotEmpty()) added += videoRepository.upsertScanned(batch)
            } catch (e: CancellationException) {
                // Otherwise the source would keep saying "Syncing" until the next app start.
                withContext(NonCancellable) { sourceRepository.updateSyncStatus(sourceId, SyncStatus.IDLE) }
                throw e
            } catch (e: Exception) {
                error = e.toString()
                networkError = isNetworkError(e)
            }

            if (error != null) {
                val status = if (networkError || looksLikeNetworkError(error)) SyncStatus.OFFLINE else SyncStatus.ERROR
                sourceRepository.updateSyncStatus(sourceId, status, error)
                sourceRepository.addSyncLog(
                    SyncLogEntity(sourceId = sourceId, timestamp = System.currentTimeMillis(),
                        isError = true, message = "Sync failed: $error")
                )
            } else {
                // Only prune when every folder was readable; otherwise a transient error on one
                // subfolder would wipe its videos (and their favourites/history).
                val deleted = if (complete) videoRepository.deleteStale(sourceId, scanStartedAt) else 0
                sourceRepository.markSynced(sourceId)
                val note = if (complete) "" else " Some folders could not be read; nothing was removed."
                sourceRepository.addSyncLog(
                    SyncLogEntity(
                        sourceId = sourceId,
                        timestamp = System.currentTimeMillis(),
                        isError = false,
                        message = "Sync completed. Found $found videos ($added new, $deleted removed).$note",
                        itemsAdded = added,
                        itemsUpdated = found - added,
                        itemsDeleted = deleted
                    )
                )
            }
        } finally {
            _activeSyncs.update { it - sourceId }
        }
    }

    suspend fun pingSource(sourceId: String) = withContext(Dispatchers.IO) {
        val source = sourceRepository.getSourceById(sourceId) ?: return@withContext
        if (sourceId in _activeSyncs.value) return@withContext
        sourceAccess.problemOf(source)?.let {
            sourceRepository.updateSyncStatus(sourceId, SyncStatus.ERROR, it.code)
            return@withContext
        }
        try {
            if (source.type == SourceType.LOCAL) {
                val treeUri = Uri.parse(source.location)
                val docUri = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri, DocumentsContract.getTreeDocumentId(treeUri)
                )
                val ok = context.contentResolver.query(docUri, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
                    ?.use { it.moveToFirst() } ?: false
                if (ok) sourceRepository.updateSyncStatus(sourceId, SyncStatus.IDLE)
                else sourceRepository.updateSyncStatus(sourceId, SyncStatus.OFFLINE, "Local storage unavailable")
                return@withContext
            }

            val ctx = smbContextProvider.contextForSource(source)
            SmbFile(smbContextProvider.rootUrl(source), ctx).use { folder ->
                if (folder.exists()) sourceRepository.updateSyncStatus(sourceId, SyncStatus.IDLE)
                else sourceRepository.updateSyncStatus(sourceId, SyncStatus.OFFLINE, "Share does not exist")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Ping failed for $sourceId", e)
            sourceAccess.problemOf(source, e)?.let {
                sourceRepository.updateSyncStatus(sourceId, SyncStatus.ERROR, it.code)
                return@withContext
            }
            val msg = e.localizedMessage ?: e.toString()
            val status = if (isNetworkError(e) || looksLikeNetworkError(msg)) SyncStatus.OFFLINE else SyncStatus.ERROR
            sourceRepository.updateSyncStatus(sourceId, status, msg)
        }
    }

    private fun isNetworkError(e: Throwable): Boolean {
        var t: Throwable? = e
        while (t != null) {
            if (t is SocketTimeoutException || t is UnknownHostException ||
                t is ConnectException || t is NoRouteToHostException ||
                t is jcifs.util.transport.ConnectionTimeoutException
            ) return true
            if (t is jcifs.smb.SmbException && t.cause is IOException && t.cause !is jcifs.smb.SmbException) return true
            t = t.cause
        }
        return false
    }

    /** Fallback for errors that only reach us as text (e.g. ScanEvent.Error). */
    private fun looksLikeNetworkError(msg: String): Boolean =
        listOf("Timeout", "UnknownHost", "Unreachable", "failed to connect", "ConnectException", "No route")
            .any { msg.contains(it, ignoreCase = true) }

    private companion object {
        const val CHECK_WAIT_MS = 8_000L
        const val RECHECK_DELAY_MS = 10_000L
        const val WATCH_INTERVAL_MS = 120_000L
        const val SETTLE_MS = 700L
        const val TAG = "SyncCoordinator"
        const val BATCH_SIZE = 250
    }
}
