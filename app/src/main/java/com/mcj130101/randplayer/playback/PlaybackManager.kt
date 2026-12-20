package com.mcj130101.randplayer.playback

import com.mcj130101.randplayer.data.local.entity.PlaybackHistoryEntity
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.SyncLogEntity
import com.mcj130101.randplayer.data.local.entity.SyncStatus
import com.mcj130101.randplayer.data.repository.PlaybackRepository
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.data.repository.VideoRepository
import com.mcj130101.randplayer.domain.random.RandomVideoPicker
import com.mcj130101.randplayer.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import kotlinx.coroutines.flow.first
import java.io.FileNotFoundException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The only place that decides *what* to play. Launching (built-in vs external player) is
 * done by [PlayerLauncher] in whichever UI receives [events].
 */
@Singleton
class PlaybackManager @Inject constructor(
    private val videoRepository: VideoRepository,
    private val sourceRepository: SourceRepository,
    private val playbackRepository: PlaybackRepository,
    private val settingsRepository: SettingsRepository,
    private val picker: RandomVideoPicker,
    private val syncScheduler: SyncScheduler,
    private val localPlaybackProvider: LocalPlaybackProvider,
    private val smbPlaybackProvider: SmbPlaybackProvider
) {
    // SharedFlow (not StateFlow) so playing the same video twice in a row emits twice.
    private val _events = MutableSharedFlow<PlaybackSource>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<PlaybackSource> = _events.asSharedFlow()

    private val _errors = MutableSharedFlow<PlayError>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val errors: SharedFlow<PlayError> = _errors.asSharedFlow()

    suspend fun preparePlayback(videoId: String, recordHistory: Boolean = true): PrepareResult {
        val video = videoRepository.getVideoById(videoId) ?: return PrepareResult.Failed(PlayError.VIDEO_NOT_FOUND)
        val source = sourceRepository.getSourceById(video.sourceId)
            ?: return PrepareResult.Failed(PlayError.VIDEO_NOT_FOUND)
        if (!source.enabled) return PrepareResult.Failed(PlayError.SOURCE_DISABLED, source.name)

        val provider: VideoPlaybackProvider =
            if (source.type == SourceType.SMB) smbPlaybackProvider else localPlaybackProvider

        return try {
            val playbackSource = provider.prepare(video, source)
            if (source.lastSyncStatus == SyncStatus.OFFLINE) {
                sourceRepository.updateSyncStatus(source.id, SyncStatus.IDLE)
            }
            if (recordHistory) recordPlay(videoId)
            PrepareResult.Ready(playbackSource)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            PrepareResult.Failed(PlayError.FILE_UNAVAILABLE, video.fileName)
        } catch (e: Exception) {
            val errorMsg = e.localizedMessage ?: "Source offline"
            sourceRepository.updateSyncStatus(source.id, SyncStatus.OFFLINE, errorMsg)
            sourceRepository.addSyncLog(
                SyncLogEntity(sourceId = source.id, timestamp = System.currentTimeMillis(),
                    isError = true, message = "Playback check failed: $errorMsg")
            )
            PrepareResult.Failed(PlayError.SOURCE_OFFLINE, source.name)
        }
    }

    suspend fun recordPlay(videoId: String) {
        playbackRepository.addHistory(
            PlaybackHistoryEntity(videoId = videoId, playedAt = System.currentTimeMillis(), completionStatus = null)
        )
        videoRepository.recordPlay(videoId)
    }

    /**
     * Picks random videos until one is reachable (max 5 attempts).
     * @param avoid ids not to pick (e.g. the video currently playing)
     */
    suspend fun rollRandom(avoid: Set<String> = emptySet(), recordHistory: Boolean = true): PrepareResult {
        val settings = settingsRepository.settingsFlow.first()
        if (settings.syncBeforePlayback) syncScheduler.syncNow(settings)
        if (sourceRepository.getSourceCount().first() == 0) return PrepareResult.Failed(PlayError.NO_SOURCES)

        val tried = avoid.toMutableSet()
        var lastFailure: PrepareResult.Failed? = null
        repeat(5) {
            val video = picker.pick(settings, tried) ?: return lastFailure ?: PrepareResult.Failed(PlayError.NO_VIDEOS)
            tried += video.id
            when (val result = preparePlayback(video.id, recordHistory)) {
                is PrepareResult.Ready -> return result
                is PrepareResult.Failed -> lastFailure = result
            }
        }
        return lastFailure ?: PrepareResult.Failed(PlayError.NO_VIDEOS)
    }

    /** Picks up to [count] random library videos (no duplicates, none of [avoid]) without preparing them. */
    suspend fun pickRandom(count: Int, avoid: Set<String> = emptySet()): List<VideoEntity> {
        val settings = settingsRepository.settingsFlow.first()
        val taken = avoid.toMutableSet()
        val out = ArrayList<VideoEntity>(count)
        repeat(count) {
            val v = picker.pick(settings, taken) ?: return out
            taken += v.id
            out += v
        }
        return out
    }

    /** Prepares and asks the UI to play. Errors are emitted on [errors]. */
    suspend fun playVideo(videoId: String, recordHistory: Boolean = true): PrepareResult {
        val result = preparePlayback(videoId, recordHistory)
        dispatch(result)
        return result
    }

    suspend fun playRandom(): PrepareResult {
        val result = rollRandom()
        dispatch(result)
        return result
    }

    fun dispatch(result: PrepareResult) {
        when (result) {
            is PrepareResult.Ready -> _events.tryEmit(result.source)
            is PrepareResult.Failed -> _errors.tryEmit(result.error)
        }
    }

    fun reportError(error: PlayError) {
        _errors.tryEmit(error)
    }
}
