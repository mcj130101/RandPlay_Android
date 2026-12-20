package com.mcj130101.randplayer.data.smb

import android.media.MediaDataSource
import jcifs.CIFSContext
import jcifs.smb.SmbFile
import jcifs.smb.SmbRandomAccessFile

/**
 * Random-access MediaDataSource over SMB for MediaMetadataRetriever
 * (thumbnails and seek-bar previews).
 *
 * The retriever asks for many small, scattered pieces (container headers, index, one keyframe).
 * Sending each one as its own SMB request made thumbnails slow, so reads are served from a small
 * LRU cache of [BLOCK]-sized blocks: typically a handful of network reads per thumbnail.
 */
class SmbMediaDataSource(context: CIFSContext, url: String) : MediaDataSource() {
    private val file = SmbFile(url, context)
    private val raf = SmbRandomAccessFile(file, "r")
    private val size = file.length()

    private val blocks = object : LinkedHashMap<Long, ByteArray>(MAX_BLOCKS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ByteArray>?) = size > MAX_BLOCKS
    }

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= this.size) return -1
        if (size <= 0) return 0
        var pos = position
        var copied = 0
        while (copied < size && pos < this.size) {
            val index = pos / BLOCK
            val block = blocks[index] ?: loadBlock(index).also { blocks[index] = it }
            val inBlock = (pos - index * BLOCK).toInt()
            if (inBlock >= block.size) break
            val n = minOf(size - copied, block.size - inBlock)
            System.arraycopy(block, inBlock, buffer, offset + copied, n)
            copied += n
            pos += n
        }
        return if (copied == 0) -1 else copied
    }

    private fun loadBlock(index: Long): ByteArray {
        val start = index * BLOCK
        val length = minOf(BLOCK.toLong(), size - start).toInt()
        val data = ByteArray(length)
        raf.seek(start)
        var filled = 0
        while (filled < length) {
            val n = raf.read(data, filled, length - filled)
            if (n <= 0) break
            filled += n
        }
        return if (filled == length) data else data.copyOf(filled)
    }

    override fun getSize(): Long = size

    override fun close() {
        runCatching { raf.close() }
        runCatching { file.close() }
    }

    private companion object {
        const val BLOCK = 256 * 1024
        /** 24 x 256 KiB = 6 MiB per extraction (at most 2 run at once). */
        const val MAX_BLOCKS = 24
    }
}
