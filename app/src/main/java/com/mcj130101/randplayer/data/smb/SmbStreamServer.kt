package com.mcj130101.randplayer.data.smb

import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import jcifs.CIFSContext
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Minimal HTTP/1.1 server on 127.0.0.1 that streams SMB files to external players, so the
 * SMB password never leaves the app.
 *
 * Built for speed:
 *  - one shared, already-authenticated SMB session (no handshake per request)
 *  - Range requests open the file directly at the requested offset (instant seeks)
 *  - 1 MiB SMB reads with a 4-chunk read-ahead thread per connection
 *  - cached file sizes, keep-alive, TCP_NODELAY and a large socket send buffer
 *
 * Each registered video gets an unguessable token; the URL is useless without it.
 */
@Singleton
class SmbStreamServer @Inject constructor() {

    private class Entry(val url: String, val context: CIFSContext, val mime: String)

    private val entries = ConcurrentHashMap<String, Entry>()
    private val random = SecureRandom()
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "smb-http").apply { isDaemon = true } }
    private val active = AtomicInteger(0)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile var lastActivityAt: Long = System.currentTimeMillis()
        private set

    val activeConnections: Int get() = active.get()
    val isRunning: Boolean get() = serverSocket?.isClosed == false

    /** Returns an http://127.0.0.1 URL that streams [smbUrl]. Starts the server if needed. */
    @Synchronized
    fun register(smbUrl: String, context: CIFSContext, fileName: String): String {
        val socket = ensureStarted()
        val token = ByteArray(16).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        if (entries.size > 64) entries.clear()
        entries[token] = Entry(smbUrl, context, mimeFor(fileName))
        lastActivityAt = System.currentTimeMillis()
        return "http://127.0.0.1:${socket.localPort}/v/$token/${Uri.encode(fileName)}"
    }

    @Synchronized
    fun stop() {
        try { serverSocket?.close() } catch (_: IOException) {}
        serverSocket = null
        entries.clear()
    }

    private fun ensureStarted(): ServerSocket {
        serverSocket?.takeIf { !it.isClosed }?.let { return it }
        val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        pool.execute {
            while (!ss.isClosed) {
                val client = try { ss.accept() } catch (_: IOException) { break }
                pool.execute { handle(client) }
            }
        }
        return ss
    }

    private fun handle(socket: Socket) {
        active.incrementAndGet()
        try {
            socket.tcpNoDelay = true
            socket.sendBufferSize = 1 shl 20
            socket.soTimeout = 60_000
            val input = BufferedInputStream(socket.getInputStream(), 8192)
            val output = socket.getOutputStream()
            // Keep-alive loop: players often reuse one connection for several range requests.
            while (!socket.isClosed) {
                val request = readRequest(input) ?: break
                lastActivityAt = System.currentTimeMillis()
                val keepAlive = serve(request, output)
                if (!keepAlive) break
            }
        } catch (_: SocketException) {
            // Client went away (normal when the player seeks or stops).
        } catch (e: IOException) {
            Log.d(TAG, "Stream connection ended: ${e.message}")
        } finally {
            active.decrementAndGet()
            lastActivityAt = System.currentTimeMillis()
            try { socket.close() } catch (_: IOException) {}
        }
    }

    private class Request(val method: String, val path: String, val headers: Map<String, String>)

    private fun readRequest(input: InputStream): Request? {
        val requestLine = readLine(input) ?: return null
        val parts = requestLine.split(' ')
        if (parts.size < 2) return null
        val headers = HashMap<String, String>()
        var total = 0
        while (true) {
            val line = readLine(input) ?: return null
            if (line.isEmpty()) break
            total += line.length
            if (total > 16_384) return null
            val idx = line.indexOf(':')
            if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
        }
        return Request(parts[0].uppercase(), parts[1], headers)
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c == -1) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            if (sb.length > 8192) return null
            sb.append(c.toChar())
        }
    }

    /** @return whether the connection may be reused. */
    private fun serve(req: Request, out: OutputStream): Boolean {
        val token = req.path.removePrefix("/v/").substringBefore('/')
        val entry = entries[token]
        if (entry == null || (req.method != "GET" && req.method != "HEAD")) {
            writeHead(out, "404 Not Found", mapOf("Content-Length" to "0"))
            return false
        }

        val length = try {
            SmbReadAhead.length(entry.context, entry.url)
        } catch (e: IOException) {
            writeHead(out, "502 Bad Gateway", mapOf("Content-Length" to "0"))
            return false
        }

        var start = 0L
        var end = length - 1
        val range = req.headers["range"]
        val partial = range != null && range.startsWith("bytes=")
        if (partial) {
            val spec = range!!.removePrefix("bytes=").substringBefore(',').trim()
            val dash = spec.indexOf('-')
            val a = spec.substring(0, dash.coerceAtLeast(0)).trim()
            val b = if (dash >= 0) spec.substring(dash + 1).trim() else ""
            if (a.isEmpty()) {
                // Suffix range: last N bytes (players use this to read the MP4 moov/MKV cues).
                val n = b.toLongOrNull() ?: 0
                start = (length - n).coerceAtLeast(0)
            } else {
                start = a.toLongOrNull() ?: 0
                if (b.isNotEmpty()) end = (b.toLongOrNull() ?: end).coerceAtMost(length - 1)
            }
            if (start >= length || start > end) {
                writeHead(out, "416 Range Not Satisfiable", mapOf("Content-Range" to "bytes */$length", "Content-Length" to "0"))
                return true
            }
        }
        val count = end - start + 1

        val headers = linkedMapOf(
            "Content-Type" to entry.mime,
            "Accept-Ranges" to "bytes",
            "Content-Length" to count.toString(),
            "Connection" to "keep-alive",
            "Cache-Control" to "no-store"
        )
        if (partial) headers["Content-Range"] = "bytes $start-$end/$length"
        writeHead(out, if (partial) "206 Partial Content" else "200 OK", headers)
        if (req.method == "HEAD") return true

        SmbReadAhead(entry.context, entry.url, start).use { reader ->
            val buf = ByteArray(256 * 1024)
            var remaining = count
            while (remaining > 0) {
                val n = reader.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                if (n <= 0) break
                out.write(buf, 0, n)
                remaining -= n
                lastActivityAt = System.currentTimeMillis()
            }
            out.flush()
            return remaining == 0L
        }
    }

    private fun writeHead(out: OutputStream, status: String, headers: Map<String, String>) {
        val sb = StringBuilder("HTTP/1.1 ").append(status).append("\r\n")
        headers.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    private fun mimeFor(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mkv" -> "video/x-matroska"
            "ts", "m2ts" -> "video/mp2t"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "video/*"
        }
    }

    private companion object {
        const val TAG = "SmbStreamServer"
    }
}
