package com.mcj130101.randplayer.player

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.repository.SettingsRepository
import com.mcj130101.randplayer.data.repository.SourceRepository
import com.mcj130101.randplayer.data.repository.VideoRepository
import com.mcj130101.randplayer.domain.model.AppSettings
import com.mcj130101.randplayer.playback.PlayError
import com.mcj130101.randplayer.playback.PlaybackManager
import com.mcj130101.randplayer.playback.PlaybackSource
import com.mcj130101.randplayer.playback.PrepareResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PlayerUiState(
    val video: VideoEntity? = null,
    val title: String = "",
    val isFavorite: Boolean = false,
    /** Position we jumped to on open, so the UI can offer "start over". */
    val resumedFromMs: Long? = null,
    val loading: Boolean = false,
    val error: PlayError? = null,
    val hasPrevious: Boolean = false,
    val canRollNext: Boolean = false,
    val externalSubtitles: List<FoundSubtitle> = emptyList()
)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val playerHolder: PlayerHolder,
    private val playbackManager: PlaybackManager,
    private val videoRepository: VideoRepository,
    private val sourceRepository: SourceRepository,
    private val settingsRepository: SettingsRepository,
    private val subtitleFinder: SubtitleFinder,
    private val seekPreviewFactory: SeekPreview.Factory,
    private val orientationStore: OrientationStore
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    val player: Player get() = playerHolder.get()

    private val previous get() = playerHolder.previousIds

    /** Random picks lined up to play next (library videos only). */
    val upNext: StateFlow<List<VideoEntity>> = playerHolder.upNext
    private var refillJob: Job? = null
    private var loadJob: Job? = null
    private var startedVideoId: String? = null
    private var seekPreview: SeekPreview? = null
    /** Repeats the last load (open / roll) after a failure such as an unreachable share. */
    private var lastLoad: (() -> Unit)? = null

    /**
     * Retry after an error. A failed load is repeated; a playback error (e.g. the network dropped
     * mid-stream) re-prepares the player, which resumes at the same position.
     */
    fun retry() {
        if (_state.value.error != null) {
            _state.update { it.copy(error = null) }
            lastLoad?.invoke()
        } else {
            player.prepare()
            player.playWhenReady = true
        }
    }

    /** Small frame for the seek-bar preview while scrubbing; null if unavailable. */
    suspend fun previewFrame(positionMs: Long): android.graphics.Bitmap? = seekPreview?.frameAt(positionMs)

    val canPreviewFrames: Boolean get() = seekPreview?.usable == true

    private fun replaceSeekPreview(new: SeekPreview?) {
        seekPreview?.close()
        seekPreview = new
    }

    override fun onCleared() {
        replaceSeekPreview(null)
        super.onCleared()
    }

    /** Opens a video from our library. History was already recorded by whoever launched us. */
    fun openVideo(videoId: String) {
        playerHolder.miniPlayer.value = null
        if (startedVideoId == videoId) return
        startedVideoId = videoId
        lastLoad = { startedVideoId = null; openVideo(videoId) }
        // Already loaded (e.g. expanded from the mini player): carry on without reloading.
        val adopt = player.currentMediaItem?.mediaId == videoId && player.playbackState != Player.STATE_IDLE
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loading = !adopt, error = null) }
            when (val r = playbackManager.preparePlayback(videoId, recordHistory = false)) {
                is PrepareResult.Ready -> play(r.source, adopt)
                is PrepareResult.Failed -> _state.update { it.copy(loading = false, error = r.error) }
            }
        }
    }

    /** Opens an arbitrary URI (another app sent us a video). */
    fun openUri(uri: Uri, title: String?) {
        playerHolder.miniPlayer.value = null
        if (startedVideoId == uri.toString()) return
        startedVideoId = uri.toString()
        val name = title ?: uri.lastPathSegment?.substringAfterLast('/') ?: uri.toString()
        _state.update { PlayerUiState(title = name, canRollNext = false) }
        replaceSeekPreview(seekPreviewFactory.forUri(uri))
        val current = player.currentMediaItem?.localConfiguration?.uri
        if (current == uri && player.playbackState != Player.STATE_IDLE) return
        player.setMediaItem(
            MediaItem.Builder().setUri(uri).setMediaMetadata(MediaMetadata.Builder().setTitle(name).build()).build()
        )
        player.prepare()
        player.playWhenReady = true
    }

    fun rollNext() {
        lastLoad = ::rollNext
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            saveProgressNow()
            _state.update { it.copy(loading = true, error = null) }
            val currentId = _state.value.video?.id
            // The first queued pick, if it can be opened; otherwise a fresh random one.
            val queued = upNext.value.firstOrNull()
            if (queued != null) {
                playerHolder.upNext.value = upNext.value.drop(1)
                val r = playbackManager.preparePlayback(queued.id, recordHistory = true)
                if (r is PrepareResult.Ready) {
                    currentId?.let { previous.addLast(it) }
                    play(r.source)
                    return@launch
                }
            }
            when (val r = playbackManager.rollRandom(avoid = setOfNotNull(currentId))) {
                is PrepareResult.Ready -> {
                    currentId?.let { previous.addLast(it) }
                    play(r.source)
                }
                is PrepareResult.Failed -> _state.update { it.copy(loading = false, error = r.error) }
            }
        }
    }

    fun playPrevious() {
        val prevId = previous.lastOrNull() ?: run {
            player.seekTo(0); return
        }
        lastLoad = ::playPrevious
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            saveProgressNow()
            when (val r = playbackManager.preparePlayback(prevId, recordHistory = false)) {
                is PrepareResult.Ready -> { previous.removeLastOrNull(); play(r.source) }
                is PrepareResult.Failed -> _state.update { it.copy(error = r.error) }
            }
        }
    }

    /** Plays the queued pick at [index] now. */
    fun playQueued(index: Int) {
        val list = upNext.value
        if (index !in list.indices) return
        playerHolder.upNext.value = listOf(list[index]) + list.filterIndexed { i, _ -> i != index }
        rollNext()
    }

    /** Moves the queued pick at [index] to the front, so it plays next. */
    fun moveQueuedToFront(index: Int) {
        val list = upNext.value
        if (index !in list.indices || index == 0) return
        playerHolder.upNext.value = listOf(list[index]) + list.filterIndexed { i, _ -> i != index }
    }

    /** Replaces the queued pick at [index] with a new random one. */
    fun rerollQueued(index: Int) {
        val list = upNext.value
        if (index !in list.indices) return
        viewModelScope.launch {
            val fresh = playbackManager.pickRandom(1, avoidForQueue()).firstOrNull() ?: return@launch
            val now = upNext.value.toMutableList()
            val i = now.indexOfFirst { it.id == list[index].id }
            if (i >= 0) { now[i] = fresh; playerHolder.upNext.value = now }
        }
    }

    /** Throws away the whole queue and picks new videos. */
    fun rerollQueue() {
        playerHolder.upNext.value = emptyList()
        refillQueue()
    }

    private fun avoidForQueue(): Set<String> =
        setOfNotNull(_state.value.video?.id) + upNext.value.map { it.id } + previous.takeLast(20)

    /** Keeps [QUEUE_SIZE] random picks lined up while a library video plays. */
    private fun refillQueue() {
        if (!_state.value.canRollNext || refillJob?.isActive == true) return
        val missing = QUEUE_SIZE - upNext.value.size
        if (missing <= 0) return
        refillJob = viewModelScope.launch {
            val picks = playbackManager.pickRandom(missing, avoidForQueue())
            playerHolder.upNext.value = (upNext.value + picks).distinctBy { it.id }.take(QUEUE_SIZE)
        }
    }

    /** Keeps the current video out of random picks from now on, and moves on to the next one. */
    fun excludeCurrent() {
        val video = _state.value.video ?: return
        viewModelScope.launch {
            videoRepository.setExcluded(video.id, true)
            playerHolder.upNext.value = upNext.value.filter { it.id != video.id }
            if (_state.value.canRollNext) rollNext()
        }
    }

    /**
     * Hands the playing video over to the in-app mini player, if that is turned on and something
     * is playing. Returns true when the player screen may close without stopping playback.
     */
    fun enterMiniPlayer(): Boolean {
        if (!settings.value.playerMiniPlayer) return false
        val p = playerHolder.current ?: return false
        if (p.currentMediaItem == null || p.playbackState == Player.STATE_ENDED || p.playbackState == Player.STATE_IDLE) return false
        if (_state.value.error != null || p.playerError != null) return false
        saveProgress()
        playerHolder.miniPlayer.value = MiniPlayerInfo(
            videoId = _state.value.video?.id,
            title = _state.value.title,
            uri = if (_state.value.video == null) p.currentMediaItem?.localConfiguration?.uri?.toString() else null
        )
        return true
    }

    // ---- Per-video orientation ------------------------------------------------------------

    fun orientationFor(videoId: String?): OrientationMode = orientationStore.get(videoId)

    fun saveOrientation(mode: OrientationMode) = orientationStore.set(_state.value.video?.id, mode)

    // ---- Player preferences ---------------------------------------------------------------

    fun updatePlayerSetting(block: suspend SettingsRepository.() -> Unit) {
        viewModelScope.launch { settingsRepository.block() }
    }

    private suspend fun play(source: PlaybackSource, adopt: Boolean = false) {
        val video = source.video
        val settings = settings.value
        val sourceEntity = (source as? PlaybackSource.Smb)?.source ?: sourceRepository.getSourceById(video.sourceId)
        // Don't hold up playback on the subtitle folder lookup: wait briefly, and if it's slower
        // than that, start without subtitles and attach them once found.
        // A video taken over from the mini player already has them.
        val subtitleLookup = viewModelScope.async { if (adopt) emptyList() else subtitleFinder.find(video, sourceEntity) }
        val subtitles = withTimeoutOrNull(SUBTITLE_WAIT_MS) { subtitleLookup.await() }
        if (subtitles == null) {
            viewModelScope.launch {
                val late = subtitleLookup.await()
                if (late.isNotEmpty()) attachSubtitles(video.id, late)
            }
        }

        val uri = when (source) {
            is PlaybackSource.Local -> source.uri
            is PlaybackSource.Smb -> Uri.parse(source.smbUrl)
        }
        val item = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(video.id)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(video.fileName).setDisplayTitle(video.fileName).build())
            .setSubtitleConfigurations(subtitles.orEmpty().map { it.toConfig() })
            .build()

        val resumeAt = if (adopt) null else video.resumePositionMs.takeIf { settings.resumePlayback && it > 5_000 }
        if (!adopt) {
            // Re-apply per video, so a subtitle picked by hand for one video doesn't stick to the next.
            applyHideOverlays(settings.hideOverlays)
            player.setMediaItem(item, resumeAt ?: 0L)
            player.prepare()
            player.playWhenReady = true
        }
        replaceSeekPreview(seekPreviewFactory.forSource(source))

        startedVideoId = video.id
        _state.value = PlayerUiState(
            video = video,
            title = video.fileName,
            isFavorite = video.isFavorite,
            resumedFromMs = resumeAt,
            loading = false,
            hasPrevious = previous.isNotEmpty(),
            canRollNext = true,
            externalSubtitles = subtitles.orEmpty()
        )
        // Queued picks that are now played (or were just picked by hand) leave the queue.
        playerHolder.upNext.value = upNext.value.filter { it.id != video.id }
        refillQueue()
    }

    /** Adds subtitles found after playback started, if the same video is still playing. */
    private fun attachSubtitles(videoId: String, subs: List<FoundSubtitle>) {
        val current = player.currentMediaItem ?: return
        if (current.mediaId != videoId) return
        val configs = (current.localConfiguration?.subtitleConfigurations ?: emptyList()) + subs.map { it.toConfig() }
        val position = player.currentPosition
        val playWhenReady = player.playWhenReady
        player.setMediaItem(current.buildUpon().setSubtitleConfigurations(configs).build(), position)
        player.prepare()
        player.playWhenReady = playWhenReady
        _state.update { if (it.video?.id == videoId) it.copy(externalSubtitles = it.externalSubtitles + subs) else it }
    }

    /** Adds a subtitle file picked by the user and keeps the current position. */
    fun addExternalSubtitle(uri: Uri, displayName: String?) {
        val current = player.currentMediaItem ?: return
        val name = displayName ?: uri.lastPathSegment ?: "Subtitle"
        val mime = when (name.substringAfterLast('.', "").lowercase()) {
            "vtt" -> MimeTypes.TEXT_VTT
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "ttml", "dfxp" -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        val sub = FoundSubtitle(uri, mime, name)
        val configs = (current.localConfiguration?.subtitleConfigurations ?: emptyList()) + sub.toConfig(select = true)
        // Subtitles may be off; picking a file means the user wants to see it.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .build()
        val position = player.currentPosition
        val playWhenReady = player.playWhenReady
        player.setMediaItem(current.buildUpon().setSubtitleConfigurations(configs).build(), position)
        player.prepare()
        player.playWhenReady = playWhenReady
        _state.update { it.copy(externalSubtitles = it.externalSubtitles + sub) }
    }

    fun toggleFavorite() {
        val video = _state.value.video ?: return
        val newValue = !_state.value.isFavorite
        _state.update { it.copy(isFavorite = newValue) }
        viewModelScope.launch { videoRepository.setFavorite(video.id, newValue) }
    }

    fun clearResumeHint() = _state.update { it.copy(resumedFromMs = null) }

    fun clearError() = _state.update { it.copy(error = null) }

    /** Saves the resume position. Near the end counts as finished (resume from start next time). */
    fun saveProgress() {
        viewModelScope.launch { saveProgressNow() }
    }

    private suspend fun saveProgressNow() = withContext(NonCancellable) {
        val video = _state.value.video ?: return@withContext
        val p = playerHolder.current ?: return@withContext
        if (p.currentMediaItem?.mediaId != video.id) return@withContext
        val duration = p.duration.takeIf { it > 0 }
        val pos = p.currentPosition
        val finished = duration != null && pos > duration - 15_000
        videoRepository.updatePlaybackPosition(video.id, if (finished) 0 else pos, duration)
    }

    /** Sleep timer set to "end of video": close instead of playing the next one. */
    var stopAtEnd = false

    /** @param close invoked when the "close player when video ends" setting applies. */
    fun onPlaybackEnded(close: () -> Unit) {
        viewModelScope.launch {
            saveProgressNow()
            val s = settings.value
            when {
                stopAtEnd -> { stopAtEnd = false; close() }
                s.autoPlayNextRandom && _state.value.canRollNext -> rollNext()
                s.closePlayerOnEnd -> close()
            }
        }
    }

    fun setPreferSoftwareDecoding(enabled: Boolean) {
        if (playerHolder.preferSoftwareDecoding == enabled) return
        playerHolder.preferSoftwareDecoding = enabled
        // Re-prepare at the same position so the new decoder order is used.
        val p = player
        val item = p.currentMediaItem ?: return
        val pos = p.currentPosition
        val pwr = p.playWhenReady
        p.setMediaItem(item, pos)
        p.prepare()
        p.playWhenReady = pwr
        viewModelScope.launch { settingsRepository.updateHardwareDecoding(!enabled) }
    }

    fun setBackgroundPlayback(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateBackgroundPlayback(enabled) }
    }

    fun setHideOverlays(enabled: Boolean) {
        applyHideOverlays(enabled)
        viewModelScope.launch { settingsRepository.updateHideOverlays(enabled) }
    }

    /** Turns off (or back on) every track drawn over the video: subtitles, closed captions,
     *  forced subtitles and image overlay tracks. Burned-in watermarks aren't tracks and stay. */
    private fun applyHideOverlays(hide: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, hide)
            .setTrackTypeDisabled(C.TRACK_TYPE_IMAGE, hide)
            .build()
    }

    /** Settings as stored (the [settings] StateFlow starts with defaults until loaded). */
    suspend fun loadedSettings(): AppSettings = settingsRepository.settingsFlow.first()

    suspend fun initialSettings(): AppSettings = settingsRepository.settingsFlow.first().also {
        playerHolder.preferSoftwareDecoding = !it.hardwareDecoding
        playerHolder.setDownloadWhilePlaying(it.downloadWhilePlaying)
        playerHolder.setCacheLimitMb(it.networkCacheMb)
    }

    fun setDownloadWhilePlaying(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateDownloadWhilePlaying(enabled) }
    }

    /** Downloaded parts of the current network video, as file fractions, for the seek bar. */
    suspend fun cachedRanges(): List<Pair<Float, Float>> {
        val uri = player.currentMediaItem?.localConfiguration?.uri ?: return emptyList()
        if (!uri.scheme.equals("smb", ignoreCase = true)) return emptyList()
        return withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { playerHolder.cachedRanges(uri.toString()) }.getOrDefault(emptyList())
        }
    }

    fun cacheUsedBytes(): Long = playerHolder.cacheUsedBytes()

    init {
        // Cache size changes apply while playing (shrinking evicts right away).
        viewModelScope.launch {
            settings.collect {
                playerHolder.setDownloadWhilePlaying(it.downloadWhilePlaying)
                playerHolder.setCacheLimitMb(it.networkCacheMb)
            }
        }
    }

    private fun FoundSubtitle.toConfig(select: Boolean = false) =
        MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(mimeType)
            .setLabel(label)
            .setSelectionFlags(if (select) androidx.media3.common.C.SELECTION_FLAG_DEFAULT else 0)
            .build()

    private companion object {
        /** How long playback start may wait for the subtitle lookup. */
        const val SUBTITLE_WAIT_MS = 300L
        /** Random picks kept lined up in the "up next" queue. */
        const val QUEUE_SIZE = 6
    }
}
