package com.mcj130101.randplayer.player

import androidx.media3.common.Player
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.playback.PlaybackManager
import com.mcj130101.randplayer.playback.PlaybackSource
import com.mcj130101.randplayer.playback.PrepareResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Auto-play next" while no player screen is open: in the mini player and in background playback.
 * With the screen open, [PlayerViewModel] does this.
 */
@Singleton
class MiniPlayerAutoNext @Inject constructor(
    private val playerHolder: PlayerHolder,
    private val playbackManager: PlaybackManager,
    private val settingsRepository: SettingsRepository,
    private val sourceRepository: SourceRepository,
    private val subtitleFinder: SubtitleFinder
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    fun start() {
        playerHolder.onEndedWithoutScreen = ::playNext
    }

    private fun playNext() {
        if (playerHolder.stopAtEnd) {
            playerHolder.stopAtEnd = false
            return
        }
        if (job?.isActive == true) return
        job = scope.launch {
            val player = playerHolder.current ?: return@launch
            // Files opened from another app have no id and aren't followed by library videos.
            val endedId = player.currentMediaItem?.mediaId?.takeIf { it.isNotEmpty() } ?: return@launch
            val settings = settingsRepository.settingsFlow.first()
            if (!settings.autoPlayNextRandom) return@launch

            val result = pickNext(endedId)
            val subtitles = if (result is PrepareResult.Ready) findSubtitles(result.source) else emptyList()

            // Meanwhile the user may have closed the player, opened it full screen or left the app.
            val stillWaiting = playerHolder.current === player && playerHolder.openScreens == 0 &&
                player.playbackState == Player.STATE_ENDED && player.playWhenReady
            if (!stillWaiting) return@launch

            when (result) {
                is PrepareResult.Failed -> playbackManager.reportError(result.error)
                is PrepareResult.Ready -> {
                    val video = result.source.video
                    player.setOverlaysHidden(settings.hideOverlays)
                    player.setMediaItem(result.source.toMediaItem(subtitles), settings.resumePositionOf(video) ?: 0L)
                    player.prepare()
                    playerHolder.previousIds.addLast(endedId)
                    playerHolder.upNext.value = playerHolder.upNext.value.filter { it.id != video.id }
                    if (playerHolder.miniPlayer.value != null) {
                        playerHolder.miniPlayer.value = MiniPlayerInfo(video.id, video.fileName)
                    }
                }
            }
        }
    }

    /** The first queued pick if it opens, otherwise a new random one. */
    private suspend fun pickNext(endedId: String): PrepareResult {
        playerHolder.upNext.value.firstOrNull()?.let { queued ->
            playerHolder.upNext.value = playerHolder.upNext.value.drop(1)
            val result = playbackManager.preparePlayback(queued.id)
            if (result is PrepareResult.Ready) return result
        }
        return playbackManager.rollRandom(avoid = setOf(endedId))
    }

    private suspend fun findSubtitles(source: PlaybackSource): List<FoundSubtitle> = withTimeoutOrNull(SUBTITLE_WAIT_MS) {
        subtitleFinder.find(source.video, sourceRepository.getSourceById(source.video.sourceId))
    }.orEmpty()

    private companion object {
        const val SUBTITLE_WAIT_MS = 1_000L
    }
}
