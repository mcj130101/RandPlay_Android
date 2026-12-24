package com.mcj130101.randplayer.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.domain.model.AppSettings
import com.mcj130101.randplayer.playback.PlaybackSource

// How a library video is handed to the player, shared by the player screen and MiniPlayerAutoNext.

internal fun PlaybackSource.toMediaItem(subtitles: List<FoundSubtitle>): MediaItem {
    val uri = when (this) {
        is PlaybackSource.Local -> uri
        is PlaybackSource.Smb -> Uri.parse(smbUrl)
    }
    return MediaItem.Builder()
        .setUri(uri)
        .setMediaId(video.id)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(video.fileName).setDisplayTitle(video.fileName).build())
        .setSubtitleConfigurations(subtitles.map { it.toConfig() })
        .build()
}

internal fun FoundSubtitle.toConfig(select: Boolean = false): MediaItem.SubtitleConfiguration =
    MediaItem.SubtitleConfiguration.Builder(uri)
        .setMimeType(mimeType)
        .setLabel(label)
        .setSelectionFlags(if (select) C.SELECTION_FLAG_DEFAULT else 0)
        .build()

/** Where to start [video], or null for the beginning. */
internal fun AppSettings.resumePositionOf(video: VideoEntity): Long? =
    video.resumePositionMs.takeIf { resumePlayback && it > 5_000 }

/** Turns off (or back on) every track drawn over the video: subtitles, closed captions,
 *  forced subtitles and image overlay tracks. Burned-in watermarks aren't tracks and stay. */
internal fun Player.setOverlaysHidden(hide: Boolean) {
    trackSelectionParameters = trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, hide)
        .setTrackTypeDisabled(C.TRACK_TYPE_IMAGE, hide)
        .build()
}
