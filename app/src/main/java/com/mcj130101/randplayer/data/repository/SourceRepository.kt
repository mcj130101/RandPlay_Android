package com.mcj130101.randplayer.data.repository

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.mcj130101.randplayer.data.smb.unavailableLabel
import com.mcj130101.randplayer.data.local.SecureCredentialStore
import com.mcj130101.randplayer.data.local.dao.SyncLogDao
import com.mcj130101.randplayer.data.local.dao.VideoSourceDao
import com.mcj130101.randplayer.data.local.entity.SyncLogEntity
import com.mcj130101.randplayer.data.local.entity.SyncStatus
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.smb.SmbAuth
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SourceRepository @Inject constructor(
    private val sourceDao: VideoSourceDao,
    private val syncLogDao: SyncLogDao,
    private val credentialStore: Lazy<SecureCredentialStore>
) {
    fun getAllSources(): Flow<List<VideoSourceEntity>> = sourceDao.getAllSources()

    /** Sources whose videos can't play right now, by id, with a short reason. */
    fun getUnavailableSources(): Flow<Map<String, String>> = sourceDao.getAllSources()
        .map { list -> list.mapNotNull { s -> s.unavailableLabel()?.let { s.id to it } }.toMap() }
        .distinctUntilChanged()
    
    fun observeSourceById(id: String): Flow<VideoSourceEntity?> = sourceDao.observeSourceById(id)
    
    suspend fun getSourceById(id: String): VideoSourceEntity? = sourceDao.getSourceById(id)
    
    suspend fun insertSource(source: VideoSourceEntity) = sourceDao.insertSource(source)
    
    suspend fun updateSource(source: VideoSourceEntity) = sourceDao.updateSource(source)
    
    /** Saves sign-in details that were checked to work, replacing any the source had. */
    suspend fun saveSignIn(sourceId: String, auth: SmbAuth) {
        val source = sourceDao.getSourceById(sourceId) ?: return
        val credentialId = source.credentialId ?: UUID.randomUUID().toString()
        withContext(Dispatchers.IO) {
            if (auth.isAnonymous) credentialStore.get().deleteCredential(credentialId)
            else credentialStore.get().saveCredential(credentialId, auth.username, String(auth.password), auth.domain)
        }
        sourceDao.updateSource(
            source.copy(
                credentialId = if (auth.isAnonymous) null else credentialId,
                lastSyncStatus = SyncStatus.IDLE,
                lastSyncError = null
            )
        )
    }

    /** Removes the source and its saved sign-in details, so no password outlives it on the device. */
    suspend fun deleteSource(id: String) {
        val credentialId = sourceDao.getSourceById(id)?.credentialId
        sourceDao.deleteSource(id)
        if (credentialId != null) {
            withContext(Dispatchers.IO) { credentialStore.get().deleteCredential(credentialId) }
        }
    }
    
    suspend fun updateSyncStatus(id: String, status: SyncStatus, error: String? = null) {
        sourceDao.updateStatus(id, status, error)
    }

    /** A sync finished; the next automatic one is counted from now. */
    suspend fun markSynced(id: String) =
        sourceDao.updateSyncStatus(id, System.currentTimeMillis(), SyncStatus.IDLE, null)

    suspend fun addSyncLog(log: SyncLogEntity) = syncLogDao.insertLog(log)

    fun getLogsBySource(sourceId: String): Flow<List<SyncLogEntity>> = syncLogDao.getLogsBySource(sourceId)
    
    suspend fun clearLogsForSource(sourceId: String) = syncLogDao.deleteLogsBySource(sourceId)
    
    fun getSourceCount(): Flow<Int> = sourceDao.getSourceCount()
}
