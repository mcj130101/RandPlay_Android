package com.mcj130101.randplayer.playback

import android.net.Uri
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.smb.SourceProblem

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
    NO_PLAYER_APP,
    SIGN_IN_NEEDED,
    LOCAL_NETWORK_NEEDED,
    FOLDER_NEEDED
}

/** Playback stopped at something the user must fix in the source first; [videoId] is what to play afterwards. */
data class AccessRequest(
    val sourceId: String,
    val problem: SourceProblem,
    val videoId: String? = null,
    val recordHistory: Boolean = true
)

fun SourceProblem.toPlayError(): PlayError = when (this) {
    SourceProblem.SIGN_IN -> PlayError.SIGN_IN_NEEDED
    SourceProblem.LOCAL_NETWORK -> PlayError.LOCAL_NETWORK_NEEDED
    SourceProblem.FOLDER -> PlayError.FOLDER_NEEDED
}

sealed interface PrepareResult {
    data class Ready(val source: PlaybackSource) : PrepareResult
    data class Failed(val error: PlayError, val detail: String? = null, val access: AccessRequest? = null) : PrepareResult
}

interface VideoPlaybackProvider {
    suspend fun prepare(video: VideoEntity, source: VideoSourceEntity): PlaybackSource
}
