package com.mcj130101.randplayer.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the single ExoPlayer shared by [PlayerActivity] and [PlaybackService] (background
 * playback / media notification).
 */
@OptIn(UnstableApi::class)
@Singleton
class PlayerHolder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val smbContextProvider: SmbContextProvider
) {
    /** When true, software decoders are tried before hardware ones (takes effect on re-prepare). */
    @Volatile var preferSoftwareDecoding = false

    private var player: ExoPlayer? = null

    val current: ExoPlayer? get() = player

    fun get(): ExoPlayer = player ?: create().also { player = it }

    private fun create(): ExoPlayer {
        val codecSelector = MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
            val infos = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
            if (preferSoftwareDecoding) infos.sortedBy { !it.softwareOnly } else infos
        }
        val renderers = DefaultRenderersFactory(context)
            .setMediaCodecSelector(codecSelector)
            // If the preferred decoder fails to initialise, try the next one instead of erroring.
            .setEnableDecoderFallback(true)

        // Network shares: start quickly (1 s buffered), but keep up to 60 s ahead to ride out Wi-Fi dips.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(20_000, 60_000, 1_000, 2_500)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        return ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(SmbDataSource.Factory(context, smbContextProvider)))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }

    fun release() {
        player?.release()
        player = null
    }
}
