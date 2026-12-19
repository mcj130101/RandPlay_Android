package com.mcj130101.randplayer.data.thumbnail

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import com.mcj130101.randplayer.data.local.dao.VideoDao
import com.mcj130101.randplayer.data.local.dao.VideoSourceDao
import com.mcj130101.randplayer.data.local.entity.SourceType
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import jcifs.CIFSContext
import jcifs.smb.SmbFile
import jcifs.smb.SmbRandomAccessFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Coil model: thumbnail of a video in our library. */
data class VideoThumb(val videoId: String)

class VideoThumbKeyer : Keyer<VideoThumb> {
    override fun key(data: VideoThumb, options: Options): String = "thumb:${data.videoId}"
}

/**
 * Extracts a frame with MediaMetadataRetriever. SMB files are read with random-access reads
 * (only the container index and one keyframe are fetched, not the whole file). Results are
 * stored as JPEGs in Coil's disk cache. As a side effect, fills in the video's duration.
 */
class VideoThumbnailFetcher(
    private val data: VideoThumb,
    private val options: Options,
    private val imageLoader: ImageLoader,
    private val deps: Factory
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val key = "thumb:${data.videoId}"
        val diskCache = imageLoader.diskCache

        diskCache?.openSnapshot(key)?.let { snapshot ->
            return@withContext SourceFetchResult(
                ImageSource(file = snapshot.data, fileSystem = diskCache.fileSystem, diskCacheKey = key, closeable = snapshot),
                mimeType = "image/jpeg",
                dataSource = DataSource.DISK
            )
        }

        val bitmap = deps.permits.withPermit { extract() } ?: return@withContext null
        val bytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            out.toByteArray()
        }
        bitmap.recycle()

        if (diskCache != null) {
            diskCache.openEditor(key)?.let { editor ->
                try {
                    diskCache.fileSystem.write(editor.data) { write(bytes) }
                    editor.commitAndOpenSnapshot()?.let { snapshot ->
                        return@withContext SourceFetchResult(
                            ImageSource(file = snapshot.data, fileSystem = diskCache.fileSystem, diskCacheKey = key, closeable = snapshot),
                            mimeType = "image/jpeg",
                            dataSource = DataSource.NETWORK
                        )
                    }
                } catch (e: Exception) {
                    editor.abort()
                }
            }
        }
        SourceFetchResult(
            ImageSource(source = okio.Buffer().write(bytes), fileSystem = okio.FileSystem.SYSTEM),
            mimeType = "image/jpeg",
            dataSource = DataSource.NETWORK
        )
    }

    private suspend fun extract(): Bitmap? {
        val video = deps.videoDao.getVideoById(data.videoId) ?: return null
        val source = deps.sourceDao.getSourceById(video.sourceId) ?: return null
        val retriever = MediaMetadataRetriever()
        var smbSource: SmbMediaDataSource? = null
        return try {
            if (source.type == SourceType.SMB) {
                smbSource = SmbMediaDataSource(deps.smbContextProvider.contextForSource(source), video.id)
                retriever.setDataSource(smbSource)
            } else {
                retriever.setDataSource(deps.context, Uri.parse(video.path))
            }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            if (durationMs != null && durationMs > 0 && video.durationMs == null) {
                deps.videoDao.setDurationIfMissing(video.id, durationMs)
            }
            // 10 % in avoids black intro frames; capped so long videos don't seek far over the network.
            val atUs = ((durationMs ?: 30_000) * 100L).coerceIn(1_000_000L, 120_000_000L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, THUMB_WIDTH, THUMB_WIDTH * 9 / 16)
            } else {
                retriever.getFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let {
                    Bitmap.createScaledBitmap(it, THUMB_WIDTH, THUMB_WIDTH * it.height / it.width.coerceAtLeast(1), true)
                }
            }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
            runCatching { smbSource?.close() }
        }
    }

    @Singleton
    class Factory @Inject constructor(
        @param:ApplicationContext val context: Context,
        val videoDao: VideoDao,
        val sourceDao: VideoSourceDao,
        val smbContextProvider: SmbContextProvider
    ) : Fetcher.Factory<VideoThumb> {
        /** Limit parallel extractions so scrolling a list doesn't flood the network share. */
        val permits = Semaphore(2)

        override fun create(data: VideoThumb, options: Options, imageLoader: ImageLoader): Fetcher =
            VideoThumbnailFetcher(data, options, imageLoader, this)
    }

    private companion object {
        const val THUMB_WIDTH = 384
    }
}

/** Random-access MediaDataSource over SMB for MediaMetadataRetriever. */
private class SmbMediaDataSource(context: CIFSContext, url: String) : MediaDataSource() {
    private val file = SmbFile(url, context)
    private val raf = SmbRandomAccessFile(file, "r")
    private val size = file.length()

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= this.size) return -1
        raf.seek(position)
        return raf.read(buffer, offset, size)
    }

    override fun getSize(): Long = size

    override fun close() {
        runCatching { raf.close() }
        runCatching { file.close() }
    }
}
