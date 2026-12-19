package com.mcj130101.randplayer.playback

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import javax.inject.Inject

class LocalPlaybackProvider @Inject constructor(
    @param:ApplicationContext private val context: Context
) : VideoPlaybackProvider {
    override suspend fun prepare(video: VideoEntity, source: VideoSourceEntity): PlaybackSource =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(video.path)
            val exists = try {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { it.moveToFirst() } ?: false
            } catch (e: Exception) {
                false
            }
            if (!exists) throw FileNotFoundException("Local file unavailable: ${video.fileName}")
            PlaybackSource.Local(video, uri)
        }
}
