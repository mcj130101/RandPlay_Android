package com.mcj130101.randplayer.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import com.mcj130101.randplayer.data.smb.SmbContextProvider
import com.mcj130101.randplayer.data.smb.SmbReadAhead
import java.io.IOException

/**
 * Reads smb:// URIs straight from the share for the built-in player: no HTTP proxy, no
 * credentials in URLs, and read-ahead so ExoPlayer's small reads don't each cost a round-trip.
 */
@OptIn(UnstableApi::class)
class SmbDataSource(private val contextProvider: SmbContextProvider) : BaseDataSource(true) {

    private var uri: Uri? = null
    private var reader: SmbReadAhead? = null
    private var bytesRemaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        val url = dataSpec.uri.toString()
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val ctx = contextProvider.contextForUrl(url)
            ?: throw DataSourceException(PlaybackException.ERROR_CODE_IO_NO_PERMISSION)
        try {
            val length = SmbReadAhead.length(ctx, url)
            if (dataSpec.position > length) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length
            else length - dataSpec.position
            // Bounded requests (e.g. the gaps between cached spans) only prefetch what was asked for.
            val limit = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.position + dataSpec.length else Long.MAX_VALUE
            reader = SmbReadAhead(ctx, url, dataSpec.position, limit)
        } catch (e: DataSourceException) {
            throw e
        } catch (e: IOException) {
            throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val toRead = minOf(length.toLong(), bytesRemaining).toInt()
        val n = try {
            reader!!.read(buffer, offset, toRead)
        } catch (e: IOException) {
            throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        }
        if (n == -1) return C.RESULT_END_OF_INPUT
        bytesRemaining -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        reader?.close()
        reader = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    /** Routes smb:// to [SmbDataSource] and everything else (content://, file://) to the default. */
    class Factory(
        private val context: android.content.Context,
        private val contextProvider: SmbContextProvider,
        /** Disk cache to read share videos through, asked per data source; null = read directly. */
        private val cache: () -> Cache? = { null },
        private val cacheListener: CacheDataSource.EventListener? = null
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            val direct = DataSource.Factory { SmbDataSource(contextProvider) }
            val smb = cache()?.let { c ->
                CacheDataSource.Factory()
                    .setCache(c)
                    .setUpstreamDataSourceFactory(direct)
                    // A broken cache must never stop playback: fall back to reading the share.
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                    .setEventListener(cacheListener)
                    .createDataSource()
            } ?: direct.createDataSource()
            return RoutingDataSource(smb = smb, fallback = DefaultDataSource.Factory(context).createDataSource())
        }
    }

    private class RoutingDataSource(
        private val smb: DataSource,
        private val fallback: DataSource
    ) : DataSource {
        private var active: DataSource? = null
        override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
            smb.addTransferListener(transferListener)
            fallback.addTransferListener(transferListener)
        }
        override fun open(dataSpec: DataSpec): Long {
            val ds = if (dataSpec.uri.scheme.equals("smb", ignoreCase = true)) smb else fallback
            active = ds
            return ds.open(dataSpec)
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int) = active!!.read(buffer, offset, length)
        override fun getUri(): Uri? = active?.uri
        override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()
        override fun close() { try { active?.close() } finally { active = null } }
    }
}
