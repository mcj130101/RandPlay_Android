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
 * Sequential reader over an SMB file starting at [start], backed by [lanes] worker threads that
 * fetch consecutive [CHUNK]-sized pieces in parallel.
 *
 * jcifs-ng caps each SMB READ at 64 KiB and a single thread waits for every reply before sending
 * the next request, so one thread is limited to 64 KiB per network round-trip (~13 MB/s at 5 ms
 * Wi-Fi latency). With several lanes there are several requests in flight at once over the same
 * shared SMB session, which hides that latency.
 *
 * Lane `k` reads chunks `k, k + lanes, k + 2*lanes, ...` and puts them, in order, on its own
 * bounded queue. The consumer takes chunk `i` from lane `i % lanes`, so data comes out in file
 * order without any reordering buffer.
 *
 * Opening is O(1) for any offset (SMB READs carry an explicit offset), which is what makes
 * seeking fast: we never read-and-discard to reach a position.
 */
class SmbReadAhead(
    private val context: CIFSContext,
    private val url: String,
    private val start: Long,
    private val lanes: Int = DEFAULT_LANES,
    depthPerLane: Int = DEFAULT_DEPTH
) : AutoCloseable {

    private class Chunk(val data: ByteArray, val length: Int)

    private val queues = Array(lanes) { ArrayBlockingQueue<Any>(depthPerLane) }
    @Volatile private var closed = false

    private var nextChunk = 0L
    private var current: Chunk? = null
    private var currentPos = 0
    private var finished = false

    init {
        for (lane in 0 until lanes) {
            Thread({ produce(lane) }, "smb-readahead-$lane").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun produce(lane: Int) {
        val queue = queues[lane]
        var file: SmbFile? = null
        var raf: SmbRandomAccessFile? = null
        try {
            file = SmbFile(url, context)
            raf = SmbRandomAccessFile(file, "r")
            var index = lane.toLong()
            while (!closed) {
                raf.seek(start + index * CHUNK)
                val buf = ByteArray(CHUNK)
                var filled = 0
                while (filled < CHUNK && !closed) {
                    val n = raf.read(buf, filled, CHUNK - filled)
                    if (n <= 0) break
                    filled += n
                }
                if (closed) return
                if (filled > 0) put(queue, Chunk(buf, filled))
                // A short chunk is the last one in the file; nothing after it to fetch.
                if (filled < CHUNK) { put(queue, EOF); return }
                index += lanes
            }
        } catch (e: Throwable) {
            if (!closed) put(queue, e)
        } finally {
            try { raf?.close() } catch (_: Exception) {}
            try { file?.close() } catch (_: Exception) {}
        }
    }

    private fun put(queue: ArrayBlockingQueue<Any>, item: Any) {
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
            val queue = queues[(nextChunk % lanes).toInt()]
            val next = try {
                queue.poll(READ_TIMEOUT_S, TimeUnit.SECONDS)
            } catch (e: InterruptedException) {
                throw InterruptedIOException()
            } ?: throw IOException("SMB read timed out")
            if (next === EOF) { finished = true; return -1 }
            if (next is Throwable) throw (next as? IOException ?: IOException(next))
            nextChunk++
            (next as Chunk).also { current = it; currentPos = 0 }
        }
        val n = minOf(len, chunk.length - currentPos)
        System.arraycopy(chunk.data, currentPos, dst, off, n)
        currentPos += n
        return n
    }

    override fun close() {
        closed = true
        queues.forEach { it.clear() }
        // No Thread.interrupt(): interrupting a thread inside a jcifs request leaks the SMB credit
        // it acquired and can break the shared transport. Each lane sees [closed] after its
        // current 64 KiB read (bounded by the response timeout) and exits, closing its handle.
    }

    companion object {
        private val EOF = Any()

        /** 128 KiB = two SMB READs: small enough for a fast first byte after a seek. */
        private const val CHUNK = 128 * 1024
        private const val DEFAULT_LANES = 4
        /** Chunks buffered per lane: 4 lanes x 4 x 128 KiB = 2 MiB read ahead. */
        private const val DEFAULT_DEPTH = 4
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
