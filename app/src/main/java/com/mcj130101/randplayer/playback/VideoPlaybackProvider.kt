package com.mcj130101.randplayer.playback

import android.net.Uri
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity

/** A video that was checked to be reachable and is ready to hand to a player. */
sealed interface PlaybackSource {
    val video: VideoEntity

    data class Local(override val video: VideoEntity, val uri: Uri) : PlaybackSource

    /** [smbUrl] is the credential-free smb:// URL; credentials stay inside the app. */
    data class Smb(override val video: VideoEntity, val smbUrl: String, val source: VideoSourceEntity) : PlaybackSource
}

enum class PlayError {
    NO_SOURCES,
    NO_VIDEOS,
    VIDEO_NOT_FOUND,
    SOURCE_DISABLED,
    SOURCE_OFFLINE,
    FILE_UNAVAILABLE,
    NO_PLAYER_APP
}

sealed interface PrepareResult {
    data class Ready(val source: PlaybackSource) : PrepareResult
    data class Failed(val error: PlayError, val detail: String? = null) : PrepareResult
}

interface VideoPlaybackProvider {
    suspend fun prepare(video: VideoEntity, source: VideoSourceEntity): PlaybackSource
}
