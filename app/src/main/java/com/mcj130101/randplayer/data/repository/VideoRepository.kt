package com.mcj130101.randplayer.data.repository

import com.mcj130101.randplayer.data.local.dao.VideoDao
import com.mcj130101.randplayer.data.local.dao.VideoFlags
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VideoRepository @Inject constructor(
    private val videoDao: VideoDao
) {
    suspend fun getVideoById(id: String): VideoEntity? = videoDao.getVideoById(id)

    fun getVideoByIdFlow(id: String): Flow<VideoEntity?> = videoDao.getVideoByIdFlow(id)

    fun getFavoriteVideos(): Flow<List<VideoEntity>> = videoDao.getFavoriteVideos()

    fun getLastPlayedVideo(): Flow<VideoEntity?> = videoDao.getLastPlayedVideo()

    fun getInProgressVideos(): Flow<List<VideoEntity>> = videoDao.getInProgressVideos()

    fun getVideoFlagsBySource(sourceId: String): Flow<List<VideoFlags>> = videoDao.getVideoFlagsBySource(sourceId)

    suspend fun searchInSource(sourceId: String, query: String): List<VideoEntity> {
        val escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return videoDao.searchInSource(sourceId, escaped)
    }

    /** Inserts new rows / refreshes metadata of known ones, preserving user data. Returns # added. */
    suspend fun upsertScanned(videos: List<VideoEntity>): Int = videoDao.upsertScanned(videos)

    suspend fun deleteStale(sourceId: String, scanStartedAt: Long): Int = videoDao.deleteStale(sourceId, scanStartedAt)

    suspend fun deleteVideo(id: String) = videoDao.deleteVideo(id)

    suspend fun setFavorite(id: String, isFavorite: Boolean) = videoDao.setFavorite(id, isFavorite)

    suspend fun setExcluded(id: String, isExcluded: Boolean) = videoDao.setExcluded(id, isExcluded)

    suspend fun recordPlay(id: String) = videoDao.recordPlay(id, System.currentTimeMillis())

    suspend fun updatePlaybackPosition(id: String, positionMs: Long, durationMs: Long?) =
        videoDao.updatePlaybackPosition(id, positionMs, durationMs)

    suspend fun setDurationIfMissing(id: String, durationMs: Long) = videoDao.setDurationIfMissing(id, durationMs)

    fun getVideoCount(): Flow<Int> = videoDao.getVideoCount()

    fun getSourceSummary(sourceId: String) = videoDao.getSourceSummary(sourceId)
}
