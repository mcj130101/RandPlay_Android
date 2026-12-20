package com.mcj130101.randplayer.data.smb

import jcifs.CIFSContext
import jcifs.smb.SmbFile
import jcifs.smb.SmbRandomAccessFile
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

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
 * seeking fast: we never read-and-discard to reach a position. Open file handles are pooled
 * ([HandlePool]), so a seek doesn't pay an SMB CREATE + CLOSE round-trip per lane either.
 */
class SmbReadAhead(
    private val context: CIFSContext,
    private val url: String,
    private val start: Long,
    /** Absolute offset to stop at (exclusive), when the caller only wants a bounded range. */
    private val limit: Long = Long.MAX_VALUE,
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
        var handle: Handle? = null
        var healthy = false
        try {
            var pooled = true
            handle = HandlePool.take(url) ?: run { pooled = false; Handle.open(url, context) }
            var index = lane.toLong()
            while (!closed) {
                val offset = start + index * CHUNK
                if (offset >= limit) { put(queue, EOF); break }
                val want = minOf(CHUNK.toLong(), limit - offset).toInt()
                val buf = ByteArray(want)
                val filled = try {
                    readChunk(handle!!, offset, buf)
                } catch (e: IOException) {
                    // A pooled handle may have gone stale (server timeout, reconnect): retry once fresh.
                    if (!pooled || closed) throw e
                    handle?.closeQuietly()
                    pooled = false
                    handle = Handle.open(url, context)
                    readChunk(handle, offset, buf)
                }
                pooled = false
                if (closed) break
                if (filled > 0) put(queue, Chunk(buf, filled))
                // A short chunk is the last one in the file (or range); nothing after it to fetch.
                if (filled < CHUNK) { put(queue, EOF); break }
                index += lanes
            }
            healthy = true
        } catch (e: Throwable) {
            if (!closed) put(queue, e)
        } finally {
            val h = handle
            if (h != null) { if (healthy) HandlePool.give(url, h) else h.closeQuietly() }
        }
    }

    private fun readChunk(handle: Handle, offset: Long, buf: ByteArray): Int {
        handle.raf.seek(offset)
        var filled = 0
        while (filled < buf.size && !closed) {
            Stats.readRequests.incrementAndGet()
            val n = handle.raf.read(buf, filled, buf.size - filled)
            if (n <= 0) break
            filled += n
        }
        Stats.bytesRead.addAndGet(filled.toLong())
        return filled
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
        // current 64 KiB read (bounded by the response timeout) and exits, returning its handle.
    }

    /** One open read handle on a share file. The position is client-side, so it is reusable. */
    private class Handle(val file: SmbFile, val raf: SmbRandomAccessFile) {
        @Volatile var idleSince = 0L
        fun closeQuietly() {
            try { raf.close() } catch (_: Exception) {}
            try { file.close() } catch (_: Exception) {}
        }
        companion object {
            fun open(url: String, context: CIFSContext): Handle {
                Stats.handlesOpened.incrementAndGet()
                val f = SmbFile(url, context)
                return try { Handle(f, SmbRandomAccessFile(f, "r")) } catch (e: Exception) {
                    try { f.close() } catch (_: Exception) {}
                    throw e
                }
            }
        }
    }

    /**
     * Idle handles for the file being played (one file at a time: switching videos closes the old
     * file's handles). Seeking re-creates the reader, and its lanes pick handles up from here
     * instead of opening new ones. Handles idle for [IDLE_MS] are closed in the background.
     */
    private object HandlePool {
        private const val MAX_IDLE = 8
        private const val IDLE_MS = 45_000L
        private val lock = Any()
        private var poolUrl: String? = null
        private val idle = ArrayDeque<Handle>()
        private val janitor = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "smb-handle-janitor").apply { isDaemon = true }
        }.also { it.scheduleWithFixedDelay(::evictStale, 15, 15, TimeUnit.SECONDS) }

        fun take(url: String): Handle? = synchronized(lock) {
            if (pooling && url == poolUrl) idle.removeLastOrNull() else null
        }?.also { Stats.handlesReused.incrementAndGet() }

        fun give(url: String, handle: Handle) {
            val toClose = ArrayList<Handle>()
            synchronized(lock) {
                if (pooling) {
                    if (url != poolUrl) {
                        toClose += idle; idle.clear(); poolUrl = url
                    }
                    if (idle.size < MAX_IDLE) {
                        handle.idleSince = System.currentTimeMillis()
                        idle.addLast(handle)
                    } else toClose += handle
                } else toClose += handle
            }
            if (toClose.isNotEmpty()) janitor.execute { toClose.forEach { it.closeQuietly() } }
        }

        fun releaseAll() {
            val all = synchronized(lock) { idle.toList().also { idle.clear(); poolUrl = null } }
            if (all.isNotEmpty()) janitor.execute { all.forEach { it.closeQuietly() } }
        }

        private fun evictStale() {
            val cutoff = System.currentTimeMillis() - IDLE_MS
            val stale = synchronized(lock) {
                idle.filter { it.idleSince < cutoff }.also { idle.removeAll(it.toSet()) }
            }
            stale.forEach { it.closeQuietly() }
        }
    }

    /** Counters for the player's performance panel; [reset] starts a new measurement. */
    object Stats {
        val readRequests = AtomicLong()
        val bytesRead = AtomicLong()
        val handlesOpened = AtomicLong()
        val handlesReused = AtomicLong()
        fun reset() = listOf(readRequests, bytesRead, handlesOpened, handlesReused).forEach { it.set(0) }
    }

    companion object {
        private val EOF = Any()

        /**
         * Reuse open file handles across readers (on by default). Switchable only so the gain can
         * be measured against the old open-per-seek behaviour.
         */
        @Volatile var pooling = true
            set(value) { field = value; if (!value) HandlePool.releaseAll() }

        /** Closes idle pooled handles now, e.g. when the player is released. */
        fun releaseIdleHandles() = HandlePool.releaseAll()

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
