package com.mcj130101.randplayer.playback

import com.mcj130101.randplayer.data.local.entity.VideoEntity
import com.mcj130101.randplayer.data.local.entity.VideoSourceEntity
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.data.smb.SmbReadAhead
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmbPlaybackProvider @Inject constructor(
    private val contextProvider: SmbContextProvider
) : VideoPlaybackProvider {

    override suspend fun prepare(video: VideoEntity, source: VideoSourceEntity): PlaybackSource =
        withContext(Dispatchers.IO) {
            val ctx = contextProvider.contextForSource(source)
            // Reading the size both verifies the file is reachable and warms the size cache
            // used by the player / proxy, saving a round-trip when playback starts.
            val size = SmbReadAhead.length(ctx, video.id)
            if (size <= 0L) throw FileNotFoundException("SMB file unavailable: ${video.fileName}")
            contextProvider.registerUrl(video.id, source)
            PlaybackSource.Smb(video, video.id, source)
        }
}
