package com.mcj130101.randplayer.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Update
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import kotlinx.coroutines.flow.Flow

/** Scanner-owned columns. Updating through this keeps user data (favorites, play counts, resume). */
data class VideoScanUpdate(
    val id: String,
    val path: String,
    val fileName: String,
    val folderPath: String,
    val extension: String,
    val sizeBytes: Long?,
    val modifiedTimestamp: Long?,
    val indexedAt: Long
)

data class WeightCandidate(val id: String, val playCount: Int, val isFavorite: Boolean)

data class FolderKey(val sourceId: String, val folderPath: String)

data class TopVideo(val id: String, val fileName: String, val playCount: Int, val isFavorite: Boolean)

data class SourceVideoCount(val sourceId: String, val name: String, val count: Int)

/** Optional restrictions applied to every random pick. */
data class DiceFilter(
    val favoritesOnly: Boolean = false,
    val unwatchedOnly: Boolean = false,
    val sourceIds: Set<String> = emptySet()
)

@Dao
interface VideoDao {

    @Query("SELECT * FROM videos WHERE id = :id")
    fun getVideoByIdFlow(id: String): Flow<VideoEntity?>

    @Query("SELECT * FROM videos WHERE id = :id")
    suspend fun getVideoById(id: String): VideoEntity?

    @Query("SELECT * FROM videos WHERE isFavorite = 1 ORDER BY fileName COLLATE NOCASE")
    fun getFavoriteVideos(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE lastPlayedAt IS NOT NULL ORDER BY lastPlayedAt DESC LIMIT 1")
    fun getLastPlayedVideo(): Flow<VideoEntity?>

    /** Started but not finished (a resume point is saved), most recent first. */
    @Query("SELECT * FROM videos WHERE resumePositionMs > 0 AND isExcluded = 0 ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun getInProgressVideos(limit: Int = 12): Flow<List<VideoEntity>>

    /** Lightweight id/path pairs for de-duplicating explorer listings against the index. */
    @Query("SELECT id, isFavorite, isExcluded FROM videos WHERE sourceId = :sourceId")
    fun getVideoFlagsBySource(sourceId: String): Flow<List<VideoFlags>>

    @Query(
        """SELECT * FROM videos WHERE sourceId = :sourceId
           AND (fileName LIKE '%' || :query || '%' ESCAPE '\' OR path LIKE '%' || :query || '%' ESCAPE '\')
           ORDER BY fileName COLLATE NOCASE LIMIT :limit"""
    )
    suspend fun searchInSource(sourceId: String, query: String, limit: Int = 300): List<VideoEntity>

    @Query("SELECT COUNT(*) FROM videos")
    fun getVideoCount(): Flow<Int>

    @Query("SELECT COUNT(*) AS count, COALESCE(SUM(sizeBytes), 0) AS totalBytes FROM videos WHERE sourceId = :sourceId")
    fun getSourceSummary(sourceId: String): Flow<SourceSummary>

    @Query("SELECT COUNT(*) FROM videos WHERE sourceId = :sourceId")
    suspend fun getVideoCountForSource(sourceId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(videos: List<VideoEntity>): List<Long>

    @Update(entity = VideoEntity::class)
    suspend fun updateScanned(updates: List<VideoScanUpdate>)

    /**
     * Inserts new videos and refreshes file metadata of existing ones without touching
     * user data. (REPLACE would delete+insert, wiping favorites and cascading history.)
     * @return number of newly inserted rows
     */
    @Transaction
    suspend fun upsertScanned(videos: List<VideoEntity>): Int {
        if (videos.isEmpty()) return 0
        val results = insertIgnore(videos)
        val existing = videos.filterIndexed { i, _ -> results[i] == -1L }
        if (existing.isNotEmpty()) {
            updateScanned(existing.map {
                VideoScanUpdate(it.id, it.path, it.fileName, it.folderPath, it.extension,
                    it.sizeBytes, it.modifiedTimestamp, it.indexedAt)
            })
        }
        return videos.size - existing.size
    }

    /** Removes videos of a source that were not seen by the scan that started at [scanStartedAt]. */
    @Query("DELETE FROM videos WHERE sourceId = :sourceId AND indexedAt < :scanStartedAt")
    suspend fun deleteStale(sourceId: String, scanStartedAt: Long): Int

    @Query("DELETE FROM videos WHERE id = :id")
    suspend fun deleteVideo(id: String)

    @Query("UPDATE videos SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean)

    @Query("UPDATE videos SET isExcluded = :isExcluded WHERE id = :id")
    suspend fun setExcluded(id: String, isExcluded: Boolean)

    @Query("UPDATE videos SET playCount = playCount + 1, lastPlayedAt = :timestamp WHERE id = :id")
    suspend fun recordPlay(id: String, timestamp: Long)

    @Query("UPDATE videos SET resumePositionMs = :positionMs, durationMs = COALESCE(:durationMs, durationMs) WHERE id = :id")
    suspend fun updatePlaybackPosition(id: String, positionMs: Long, durationMs: Long?)

    @Query("UPDATE videos SET durationMs = :durationMs WHERE id = :id AND durationMs IS NULL")
    suspend fun setDurationIfMissing(id: String, durationMs: Long)

    // ---- Random selection -------------------------------------------------------------

    @RawQuery
    suspend fun rawVideo(query: SupportSQLiteQuery): VideoEntity?

    @RawQuery
    suspend fun rawCount(query: SupportSQLiteQuery): Int

    @RawQuery
    suspend fun rawCandidates(query: SupportSQLiteQuery): List<WeightCandidate>

    @RawQuery
    suspend fun rawFolder(query: SupportSQLiteQuery): FolderKey?

    // ---- Stats -----------------------------------------------------------------------

    @Query("SELECT COUNT(*) FROM videos WHERE playCount > 0")
    fun getWatchedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM videos WHERE isFavorite = 1")
    fun getFavoriteCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(playCount), 0) FROM videos")
    fun getTotalPlays(): Flow<Int>

    @Query("SELECT id, fileName, playCount, isFavorite FROM videos WHERE playCount > 0 ORDER BY playCount DESC, lastPlayedAt DESC LIMIT :limit")
    fun getTopPlayed(limit: Int): Flow<List<TopVideo>>

    @Query("SELECT s.id AS sourceId, s.name AS name, COUNT(v.id) AS count FROM video_sources s LEFT JOIN videos v ON v.sourceId = s.id GROUP BY s.id ORDER BY count DESC")
    fun getCountsPerSource(): Flow<List<SourceVideoCount>>

    // ---- Backup ----------------------------------------------------------------------

    @Query("SELECT * FROM videos WHERE isFavorite = 1 OR isExcluded = 1 OR playCount > 0 OR resumePositionMs > 0")
    suspend fun getVideosWithUserData(): List<VideoEntity>

    /** Merges: likes from either side stay, and the side that played the video last sets the position. */
    @Query("UPDATE videos SET isFavorite = MAX(isFavorite, :isFavorite), isExcluded = MAX(isExcluded, :isExcluded), playCount = MAX(playCount, :playCount), lastPlayedAt = NULLIF(MAX(COALESCE(lastPlayedAt, 0), COALESCE(:lastPlayedAt, 0)), 0), resumePositionMs = CASE WHEN COALESCE(lastPlayedAt, 0) > COALESCE(:lastPlayedAt, 0) THEN resumePositionMs ELSE :resumePositionMs END WHERE id = :id")
    suspend fun restoreUserData(id: String, isFavorite: Boolean, isExcluded: Boolean, playCount: Int, lastPlayedAt: Long?, resumePositionMs: Long): Int
}

data class SourceSummary(val count: Int, val totalBytes: Long)

data class VideoFlags(val id: String, val isFavorite: Boolean, val isExcluded: Boolean)

/** Builds the SQL used by the random selectors. Kept here so the SQL lives next to the DAO. */
object RandomQueries {
    private const val ELIGIBLE_SOURCES =
        "sourceId IN (SELECT id FROM video_sources WHERE enabled = 1 AND lastSyncStatus NOT IN ('OFFLINE', 'ERROR'))"

    fun where(filter: DiceFilter, args: MutableList<Any>, excludeRecent: Int = 0): String {
        val sb = StringBuilder("isExcluded = 0 AND ").append(ELIGIBLE_SOURCES)
        if (filter.favoritesOnly) sb.append(" AND isFavorite = 1")
        if (filter.unwatchedOnly) sb.append(" AND playCount = 0")
        if (filter.sourceIds.isNotEmpty()) {
            sb.append(" AND sourceId IN (").append(filter.sourceIds.joinToString(",") { "?" }).append(")")
            args.addAll(filter.sourceIds)
        }
        if (excludeRecent > 0) {
            sb.append(" AND id NOT IN (SELECT videoId FROM playback_history ORDER BY playedAt DESC LIMIT ?)")
            args.add(excludeRecent)
        }
        return sb.toString()
    }

    fun count(filter: DiceFilter, excludeRecent: Int = 0): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val w = where(filter, args, excludeRecent)
        return SimpleSQLiteQuery("SELECT COUNT(*) FROM videos WHERE $w", args.toTypedArray())
    }

    /** OFFSET-based pick avoids sorting the whole table like ORDER BY RANDOM() does. */
    fun atOffset(filter: DiceFilter, offset: Int, excludeRecent: Int = 0): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val w = where(filter, args, excludeRecent)
        args.add(offset)
        return SimpleSQLiteQuery("SELECT * FROM videos WHERE $w LIMIT 1 OFFSET ?", args.toTypedArray())
    }

    fun candidates(filter: DiceFilter): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val w = where(filter, args)
        return SimpleSQLiteQuery("SELECT id, playCount, isFavorite FROM videos WHERE $w", args.toTypedArray())
    }

    fun randomFolder(filter: DiceFilter): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val w = where(filter, args)
        return SimpleSQLiteQuery(
            "SELECT sourceId, folderPath FROM videos WHERE $w GROUP BY sourceId, folderPath ORDER BY RANDOM() LIMIT 1",
            args.toTypedArray()
        )
    }

    fun randomInFolder(filter: DiceFilter, folder: FolderKey): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val w = where(filter, args)
        args.add(folder.sourceId); args.add(folder.folderPath)
        return SimpleSQLiteQuery(
            "SELECT * FROM videos WHERE $w AND sourceId = ? AND folderPath = ? ORDER BY RANDOM() LIMIT 1",
            args.toTypedArray()
        )
    }
}
