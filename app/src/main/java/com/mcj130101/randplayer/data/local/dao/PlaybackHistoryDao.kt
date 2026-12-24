package com.mcj130101.randplayer.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.mcj130101.randplayer.data.local.entity.PlaybackHistoryEntity
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import kotlinx.coroutines.flow.Flow

data class VideoHistoryItem(
    val historyId: Long,
    val videoId: String,
    val sourceId: String,
    val fileName: String,
    val playedAt: Long,
    val folderPath: String,
    val playCount: Int,
    val isFavorite: Boolean,
    val durationMs: Long?,
    val resumePositionMs: Long
)

data class DayPlays(val day: String, val plays: Int)

@Dao
interface PlaybackHistoryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: PlaybackHistoryEntity)

    @Query("SELECT * FROM playback_history ORDER BY playedAt DESC LIMIT :limit")
    fun getRecentHistory(limit: Int): Flow<List<PlaybackHistoryEntity>>

    @Query("""
        SELECT MAX(h.id) as historyId, v.id as videoId, v.sourceId, v.fileName, MAX(h.playedAt) as playedAt, v.folderPath, v.playCount, v.isFavorite, v.durationMs, v.resumePositionMs
        FROM playback_history h
        INNER JOIN videos v ON h.videoId = v.id
        GROUP BY v.id
        ORDER BY playedAt DESC LIMIT :limit
    """)
    fun getRecentHistoryWithVideo(limit: Int): Flow<List<VideoHistoryItem>>

    @Query("""
        SELECT videos.* FROM videos 
        INNER JOIN playback_history ON videos.id = playback_history.videoId 
        ORDER BY playback_history.playedAt DESC LIMIT :limit
    """)
    fun getRecentVideos(limit: Int): Flow<List<VideoEntity>>

    @Query("SELECT * FROM playback_history WHERE videoId = :videoId")
    suspend fun getHistoryForVideo(videoId: String): List<PlaybackHistoryEntity>

    @Query("DELETE FROM playback_history")
    suspend fun clearHistory()

    @Query("DELETE FROM playback_history WHERE id = :historyId")
    suspend fun deleteHistoryEntry(historyId: Long)

    @Query("DELETE FROM playback_history WHERE videoId = :videoId")
    suspend fun deleteHistoryForVideo(videoId: String)

    @Query("SELECT COUNT(*) FROM playback_history")
    fun getHistoryCount(): Flow<Int>

    @Query("SELECT * FROM playback_history ORDER BY playedAt")
    suspend fun getAllHistory(): List<PlaybackHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(history: List<PlaybackHistoryEntity>)

    @Query("SELECT COUNT(*) FROM playback_history WHERE videoId = :videoId AND playedAt = :playedAt")
    suspend fun countAt(videoId: String, playedAt: Long): Int

    /** Plays per day for the last [days] days (local time), for the stats screen. */
    @Query("""
        SELECT strftime('%Y-%m-%d', playedAt / 1000, 'unixepoch', 'localtime') AS day, COUNT(*) AS plays
        FROM playback_history WHERE playedAt >= :since GROUP BY day ORDER BY day
    """)
    fun getPlaysPerDay(since: Long): Flow<List<DayPlays>>
}
