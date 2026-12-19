package com.mcj130101.randplayer.data.smb

import jcifs.CIFSContext
import jcifs.smb.SmbFile
import jcifs.smb.SmbRandomAccessFile
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Sequential reader over an SMB file starting at [start], with a background thread that keeps
 * up to [depth] chunks fetched ahead of the consumer. This overlaps network latency with
 * consumption, so throughput is bounded by bandwidth rather than by round-trips.
 *
 * Opening is O(1) for any offset (SMB READs carry an explicit offset), which is what makes
 * seeking fast: we never read-and-discard to reach a position.
 */
class SmbReadAhead(
    context: CIFSContext,
    url: String,
    private val start: Long,
    private val depth: Int = 4
) : AutoCloseable {

    private class Chunk(val data: ByteArray, val length: Int)

    private val queue = ArrayBlockingQueue<Any>(depth + 1)
    private val file = SmbFile(url, context)
    @Volatile private var closed = false
    private var current: Chunk? = null
    private var currentPos = 0
    private var finished = false

    private val worker = Thread({ produce() }, "smb-readahead").apply {
        isDaemon = true
        start()
    }

    private fun produce() {
        var raf: SmbRandomAccessFile? = null
        try {
            raf = SmbRandomAccessFile(file, "r")
            raf.seek(start)
            // Small first chunk -> fast first byte after a seek; then grow to full size.
            var size = FIRST_CHUNK
            while (!closed) {
                val buf = ByteArray(size)
                var filled = 0
                while (filled < size) {
                    val n = raf.read(buf, filled, size - filled)
                    if (n <= 0) break
                    filled += n
                }
                if (filled > 0) put(Chunk(buf, filled))
                if (filled < size) { put(EOF); return }
                size = (size * 4).coerceAtMost(SmbContextProvider.IO_CHUNK)
            }
        } catch (e: Throwable) {
            if (!closed) put(e)
        } finally {
            try { raf?.close() } catch (_: Exception) {}
        }
    }

    private fun put(item: Any) {
        while (!closed) {
            if (queue.offer(item, 200, TimeUnit.MILLISECONDS)) return
        }
    }

    /** Reads up to [len] bytes. Returns -1 at end of file. */
    fun read(dst: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (finished) return -1
        val existing = current
        val chunk: Chunk = if (existing != null && currentPos < existing.length) {
            existing
        } else {
            val next = try {
                queue.poll(READ_TIMEOUT_S, TimeUnit.SECONDS)
            } catch (e: InterruptedException) {
                throw InterruptedIOException()
            } ?: throw IOException("SMB read timed out")
            if (next === EOF) { finished = true; return -1 }
            if (next is Throwable) throw (next as? IOException ?: IOException(next))
            (next as Chunk).also { current = it; currentPos = 0 }
        }
        val n = minOf(len, chunk.length - currentPos)
        System.arraycopy(chunk.data, currentPos, dst, off, n)
        currentPos += n
        return n
    }

    override fun close() {
        closed = true
        queue.clear()
        worker.interrupt()
        try { file.close() } catch (_: Exception) {}
    }

    companion object {
        private val EOF = Any()
        private const val FIRST_CHUNK = 128 * 1024
        private const val READ_TIMEOUT_S = 30L

        private val lengths = ConcurrentHashMap<String, Long>()

        /** File size, cached: players issue many range requests while seeking. */
        fun length(context: CIFSContext, url: String): Long =
            lengths[url] ?: SmbFile(url, context).use { it.length() }.also {
                if (lengths.size > 512) lengths.clear()
                lengths[url] = it
            }
    }
}
