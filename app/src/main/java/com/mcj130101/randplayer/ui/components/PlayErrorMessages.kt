package com.mcj130101.randplayer.ui.components

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.mcj130101.randplayer.R
import com.mcj130101.randplayer.playback.PlayError

@StringRes
fun PlayError.messageRes(): Int = when (this) {
    PlayError.NO_SOURCES -> R.string.error_no_sources
    PlayError.NO_VIDEOS -> R.string.error_no_videos
    PlayError.VIDEO_NOT_FOUND -> R.string.error_video_not_found
    PlayError.SOURCE_DISABLED -> R.string.error_source_disabled
    PlayError.SOURCE_OFFLINE -> R.string.error_source_offline
    PlayError.FILE_UNAVAILABLE -> R.string.error_file_unavailable
    PlayError.NO_PLAYER_APP -> R.string.error_no_player_app
    PlayError.SIGN_IN_NEEDED -> R.string.error_sign_in_needed
    PlayError.LOCAL_NETWORK_NEEDED -> R.string.error_local_network_needed
    PlayError.FOLDER_NEEDED -> R.string.error_folder_needed
}

@Composable
fun playErrorMessage(error: PlayError): String = stringResource(error.messageRes())

fun Context.playErrorMessage(error: PlayError): String = getString(error.messageRes())
