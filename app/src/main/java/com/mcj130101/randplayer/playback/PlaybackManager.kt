package com.mcj130101.randplayer.playback

import com.mcj130101.randplayer.sync.SyncCoordinator
import com.mcj130101.randplayer.data.smb.isFailing
import com.mcj130101.randplayer.data.local.entity.PlaybackHistoryEntity
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.local.entity.SyncLogEntity
import com.mcj130101.randplayer.data.local.entity.SyncStatus
import com.mcj130101.randplayer.data.repository.PlaybackRepository
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.data.repository.VideoRepository
import com.mcj130101.randplayer.data.smb.SourceAccess
import com.mcj130101.randplayer.data.smb.SourceProblem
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
    private val smbPlaybackProvider: SmbPlaybackProvider,
    private val sourceAccess: SourceAccess,
    private val syncCoordinator: SyncCoordinator
) {
    // SharedFlow (not StateFlow) so playing the same video twice in a row emits twice.
    private val _events = MutableSharedFlow<PlaybackSource>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<PlaybackSource> = _events.asSharedFlow()

    private val _errors = MutableSharedFlow<PlayError>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val errors: SharedFlow<PlayError> = _errors.asSharedFlow()

    /** Sources that need the user (password, permission) before the requested video can play. */
    private val _accessRequests = MutableSharedFlow<AccessRequest>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val accessRequests: SharedFlow<AccessRequest> = _accessRequests.asSharedFlow()

    suspend fun preparePlayback(videoId: String, recordHistory: Boolean = true): PrepareResult {
        val video = videoRepository.getVideoById(videoId) ?: return PrepareResult.Failed(PlayError.VIDEO_NOT_FOUND)
        val source = sourceRepository.getSourceById(video.sourceId)
            ?: return PrepareResult.Failed(PlayError.VIDEO_NOT_FOUND)
        if (!source.enabled) return PrepareResult.Failed(PlayError.SOURCE_DISABLED, source.name)

        if (source.isFailing) {
            // Ask the server again: details of a video seen before are cached, and would make a
            // source that is still away look fine.
            syncCoordinator.check(listOf(source.id))
            val now = sourceRepository.getSourceById(source.id) ?: source
            SourceProblem.fromCode(now.lastSyncError)?.let {
                return accessFailure(AccessRequest(source.id, it, videoId, recordHistory))
            }
            if (now.lastSyncStatus == SyncStatus.OFFLINE) return PrepareResult.Failed(PlayError.SOURCE_OFFLINE, source.name)
        }

        val provider: VideoPlaybackProvider =
            if (source.type == SourceType.SMB) smbPlaybackProvider else localPlaybackProvider

        return try {
            sourceAccess.requireAccess(source)
            val playbackSource = provider.prepare(video, source)
            if (source.isFailing) {
                sourceRepository.updateSyncStatus(source.id, SyncStatus.IDLE)
            }
            if (recordHistory) recordPlay(videoId)
            PrepareResult.Ready(playbackSource)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            PrepareResult.Failed(PlayError.FILE_UNAVAILABLE, video.fileName)
        } catch (e: Exception) {
            sourceAccess.problemOf(source, e)?.let { problem ->
                sourceRepository.updateSyncStatus(source.id, SyncStatus.ERROR, problem.code)
                return accessFailure(AccessRequest(source.id, problem, videoId, recordHistory))
            }
            val errorMsg = e.localizedMessage ?: "Source offline"
            sourceRepository.updateSyncStatus(source.id, SyncStatus.OFFLINE, errorMsg)
            syncCoordinator.recheckSoon(source.id)
            sourceRepository.addSyncLog(
                SyncLogEntity(sourceId = source.id, timestamp = System.currentTimeMillis(),
                    isError = true, message = "Playback check failed: $errorMsg")
            )
            PrepareResult.Failed(PlayError.SOURCE_OFFLINE, source.name)
        }
    }

    private fun accessFailure(request: AccessRequest) =
        PrepareResult.Failed(request.problem.toPlayError(), access = request)

    /** The dice skips sources that failed, so with nothing left to pick, name the one the user can fix. */
    private suspend fun nothingToPick(diceSourceIds: Set<String>): PrepareResult.Failed {
        sourceRepository.getAllSources().first()
            .filter { it.enabled && (diceSourceIds.isEmpty() || it.id in diceSourceIds) }
            .forEach { source ->
                val problem = sourceAccess.problemOf(source)
                    ?: SourceProblem.fromCode(source.lastSyncError)?.takeIf { it == SourceProblem.SIGN_IN }
                if (problem != null) return accessFailure(AccessRequest(source.id, problem))
            }
        return PrepareResult.Failed(PlayError.NO_VIDEOS)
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

        // The dice leaves out sources that failed last time. Look at them again while it rolls.
        val skipped = sourceRepository.getAllSources().first()
            .filter { it.enabled && it.isFailing && (settings.diceSourceIds.isEmpty() || it.id in settings.diceSourceIds) }
            .map { it.id }
        skipped.forEach { syncCoordinator.checkInBackground(it) }
        var waited = skipped.isEmpty()

        val tried = avoid.toMutableSet()
        var lastFailure: PrepareResult.Failed? = null
        var attempts = 0
        while (attempts < 5) {
            val video = picker.pick(settings, tried)
            if (video == null) {
                if (waited) return lastFailure ?: nothingToPick(settings.diceSourceIds)
                waited = true
                syncCoordinator.check(skipped)
                continue
            }
            attempts++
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
            is PrepareResult.Failed ->
                if (result.access != null) _accessRequests.tryEmit(result.access) else _errors.tryEmit(result.error)
        }
    }

    fun reportError(error: PlayError) {
        _errors.tryEmit(error)
    }
}
