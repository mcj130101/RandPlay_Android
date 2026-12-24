package com.mcj130101.randplayer.data.backup

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.room.withTransaction
import com.mcj130101.randplayer.data.local.AppDatabase
import com.mcj130101.randplayer.data.local.entity.PlaybackHistoryEntity
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.SyncStatus
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class RestoreSummary(val sources: Int, val videos: Int, val history: Int)

/**
 * Exports/imports user data (favourites, exclusions, play counts, resume positions, history,
 * sources and settings) as JSON. Passwords are never exported: SMB sources must be
 * re-authenticated after a restore.
 */
@Singleton
class BackupManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val settingsRepository: SettingsRepository
) {
    suspend fun export(uri: Uri): Int = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val sources = JSONArray()
        db.videoSourceDao().getAllSourcesList().forEach { s ->
            sources.put(JSONObject().apply {
                put("id", s.id); put("name", s.name); put("type", s.type.name)
                put("location", s.location); put("recursive", s.recursive); put("enabled", s.enabled)
                put("createdAt", s.createdAt)
                // Only the fact that there was a password, so a restore knows to ask for it.
                put("requiresSignIn", s.credentialId != null)
            })
        }
        root.put("sources", sources)

        val videos = JSONArray()
        val withData = db.videoDao().getVideosWithUserData()
        withData.forEach { v ->
            videos.put(JSONObject().apply {
                put("id", v.id); put("sourceId", v.sourceId); put("path", v.path)
                put("fileName", v.fileName); put("folderPath", v.folderPath); put("extension", v.extension)
                v.sizeBytes?.let { put("sizeBytes", it) }
                v.durationMs?.let { put("durationMs", it) }
                put("isFavorite", v.isFavorite); put("isExcluded", v.isExcluded)
                put("playCount", v.playCount); v.lastPlayedAt?.let { put("lastPlayedAt", it) }
                put("resumePositionMs", v.resumePositionMs)
            })
        }
        root.put("videos", videos)

        val history = JSONArray()
        db.playbackHistoryDao().getAllHistory().forEach { h ->
            history.put(JSONObject().apply { put("videoId", h.videoId); put("playedAt", h.playedAt) })
        }
        root.put("history", history)

        val prefs = JSONObject()
        settingsRepository.snapshot().asMap().forEach { (key, value) ->
            when (value) {
                is Set<*> -> prefs.put(key.name, JSONArray(value.map { it.toString() }))
                else -> prefs.put(key.name, value)
            }
        }
        root.put("settings", prefs)

        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(root.toString(2).toByteArray(Charsets.UTF_8))
        } ?: error("Cannot write to selected file")
        withData.size
    }

    suspend fun import(uri: Uri): RestoreSummary = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: error("Cannot read selected file")
        val root = JSONObject(text)
        require(root.optString("format") == FORMAT) { "Not a RandPlayer backup" }

        var sourceCount = 0
        var videoCount = 0
        var historyCount = 0
        val now = System.currentTimeMillis()

        db.withTransaction {
            val sourceDao = db.videoSourceDao()
            val sources = root.optJSONArray("sources") ?: JSONArray()
            for (i in 0 until sources.length()) {
                val o = sources.getJSONObject(i)
                val id = o.getString("id")
                if (sourceDao.getSourceById(id) != null) continue
                sourceDao.insertSource(
                    VideoSourceEntity(
                        id = id,
                        name = o.getString("name"),
                        type = SourceType.valueOf(o.getString("type")),
                        location = o.getString("location"),
                        // Credentials are never exported. An id without a stored password marks
                        // the source as "sign-in needed" (see SourceAccess).
                        credentialId = if (o.optBoolean("requiresSignIn")) UUID.randomUUID().toString() else null,
                        recursive = o.optBoolean("recursive", true),
                        enabled = o.optBoolean("enabled", true),
                        createdAt = o.optLong("createdAt", now),
                        lastSyncAt = null,
                        lastSyncStatus = SyncStatus.IDLE,
                        lastSyncError = null
                    )
                )
                sourceCount++
            }

            val videoDao = db.videoDao()
            val videos = root.optJSONArray("videos") ?: JSONArray()
            for (i in 0 until videos.length()) {
                val o = videos.getJSONObject(i)
                val id = o.getString("id")
                val sourceId = o.getString("sourceId")
                if (sourceDao.getSourceById(sourceId) == null) continue
                val lastPlayed = if (o.has("lastPlayedAt")) o.getLong("lastPlayedAt") else null
                val updated = videoDao.restoreUserData(
                    id, o.optBoolean("isFavorite"), o.optBoolean("isExcluded"),
                    o.optInt("playCount"), lastPlayed, o.optLong("resumePositionMs")
                )
                if (updated == 0) {
                    // Not indexed yet on this device: insert it so the data survives the next sync.
                    videoDao.insertIgnore(
                        listOf(
                            VideoEntity(
                                id = id, sourceId = sourceId, path = o.getString("path"),
                                fileName = o.getString("fileName"), folderPath = o.optString("folderPath"),
                                extension = o.optString("extension"),
                                sizeBytes = if (o.has("sizeBytes")) o.getLong("sizeBytes") else null,
                                modifiedTimestamp = null,
                                durationMs = if (o.has("durationMs")) o.getLong("durationMs") else null,
                                isFavorite = o.optBoolean("isFavorite"), isExcluded = o.optBoolean("isExcluded"),
                                playCount = o.optInt("playCount"), lastPlayedAt = lastPlayed,
                                // If the file is gone, the next complete sync prunes this row as stale.
                                indexedAt = now, resumePositionMs = o.optLong("resumePositionMs")
                            )
                        )
                    )
                }
                videoCount++
            }

            val historyDao = db.playbackHistoryDao()
            val history = root.optJSONArray("history") ?: JSONArray()
            val toInsert = ArrayList<PlaybackHistoryEntity>()
            for (i in 0 until history.length()) {
                val o = history.getJSONObject(i)
                val videoId = o.getString("videoId")
                val playedAt = o.getLong("playedAt")
                if (videoDao.getVideoById(videoId) == null) continue
                if (historyDao.countAt(videoId, playedAt) > 0) continue
                toInsert += PlaybackHistoryEntity(videoId = videoId, playedAt = playedAt, completionStatus = null)
            }
            historyDao.insertAll(toInsert)
            historyCount = toInsert.size
        }

        root.optJSONObject("settings")?.let { prefs ->
            settingsRepository.restore { mutable ->
                prefs.keys().forEach { key ->
                    val value = prefs.get(key)
                    // JSON writes 1.0 as 1, so the value alone can't tell a float from an int.
                    if (key in SettingsRepository.FLOAT_KEYS) {
                        if (value is Number) mutable[floatPreferencesKey(key)] = value.toFloat()
                        return@forEach
                    }
                    when (val v = value) {
                        is Boolean -> mutable[booleanPreferencesKey(key)] = v
                        is Int -> mutable[intPreferencesKey(key)] = v
                        is String -> mutable[stringPreferencesKey(key)] = v
                        is JSONArray -> mutable[stringSetPreferencesKey(key)] = (0 until v.length()).map { v.getString(it) }.toSet()
                    }
                }
            }
        }

        RestoreSummary(sourceCount, videoCount, historyCount)
    }

    private companion object {
        const val FORMAT = "randplayer-backup"
        const val VERSION = 1
    }
}
