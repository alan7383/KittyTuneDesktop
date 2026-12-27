package com.alananasss.kittytune.audio

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.data.network.ProxyManager
import com.alananasss.kittytune.utils.Logger
import com.alananasss.kittytune.utils.SignedUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.Callable
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pooled OkHttp opener and opening-byte prefetch cache for progressive MP3 HTTP streams.
 *
 * Mirrors [HlsHeadCache] for progressive MP3 tracks:
 * - [warm] fetches the first [HEAD_BYTES] (128 KB, ~8 s of 128 kbps MP3) for the upcoming track
 *   so skipping to it begins decoding with zero network wait.
 * - [open] uses OkHttp's shared connection pool instead of letting FFmpeg's own HTTP stack pay a
 *   cold DNS + TCP + TLS handshake on every track, splicing a warmed head seamlessly into a
 *   background range continuation.
 */
object ProgressiveHeadCache {

    internal const val HEAD_BYTES = 131_072
    private const val MAX_STREAMS = 2
    private const val KEPT_IN_MEMORY_BYTES = 1024L * 1024

    private val client by lazy {
        ProxyManager.getOkHttpClient().newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val continuationExecutor = com.alananasss.kittytune.core.newBoundedDaemonExecutor(
        name = "progressive-head-tail",
        maxThreads = 2,
    )

    internal data class Head(
        val bytes: ByteArray,
        val totalLengthBytes: Long?,
    )

    data class OpenedStream(
        val stream: InputStream,
        val totalLengthBytes: Long?,
    )

    private val ready = LinkedHashMap<String, Head>()
    private val warming = mutableSetOf<String>()

    fun isEligible(url: String): Boolean {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        val path = url.substringBefore('?').substringBefore('#')
        if (!path.endsWith(".mp3", ignoreCase = true)) return false
        return !SignedUrl.isExpired(url)
    }

    /** Prefetches the first [HEAD_BYTES] of [url] in the background, unless already cached/warming. */
    fun warm(url: String, headers: Map<String, String>) {
        if (!isEligible(url)) return
        synchronized(this) {
            if (url in ready || !warming.add(url)) return
        }
        scope.launch {
            val head = runCatching { fetchHead(url, headers) }
                .onFailure { Logger.w("ProgressiveHeadCache", "Could not prefetch ahead: ${it.message}") }
                .getOrNull()
            synchronized(this@ProgressiveHeadCache) {
                warming.remove(url)
                if (head == null || head.bytes.isEmpty()) return@launch
                ready[url] = head
                while (ready.size > MAX_STREAMS) ready.remove(ready.keys.first())
            }
        }
    }

    @Synchronized
    internal fun hasCached(url: String): Boolean = url in ready

    @Synchronized
    internal fun take(url: String): Head? {
        val head = ready.remove(url) ?: return null
        return head.takeUnless { SignedUrl.isExpired(url) }
    }

    /**
     * Opens [url] from offset 0 through the shared OkHttp pool, consuming a prefetched head when one
     * is ready. Always called on a background thread (never on the UI thread).
     */
    @Throws(IOException::class)
    fun open(url: String, headers: Map<String, String>): OpenedStream {
        val head = take(url)
        if (head != null) {
            val complete = head.totalLengthBytes != null && head.bytes.size.toLong() >= head.totalLengthBytes
            val closed = AtomicBoolean(false)
            val stream = HeadAndTailInputStream(
                head = head.bytes,
                closed = closed,
                tailFuture = if (complete) null else continuationExecutor.submit(Callable {
                    if (closed.get()) return@Callable InputStream.nullInputStream()
                    val opened = openTail(url, headers, head.bytes.size.toLong())
                    if (closed.get()) {
                        runCatching { opened.close() }
                        InputStream.nullInputStream()
                    } else {
                        opened
                    }
                }),
            )
            return OpenedStream(stream, head.totalLengthBytes)
        }
        val req = buildRequest(url, headers, rangeHeader = null)
        val call = client.newCall(req)
        val response = call.execute()
        try {
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} opening progressive stream")
            }
            val body = response.body ?: throw IOException("Empty progressive stream body")
            val total = body.contentLength().takeIf { it > 0L }
            return OpenedStream(offHeap(ClosingResponseStream(body.byteStream(), response), total, call), total)
        } catch (t: Throwable) {
            runCatching { response.close() }
            throw t
        }
    }

    private fun fetchHead(url: String, headers: Map<String, String>): Head? {
        val req = buildRequest(url, headers, rangeHeader = "bytes=0-${HEAD_BYTES - 1}")
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body ?: return null
            val total = parseContentRangeTotal(response.header("Content-Range"))
                ?: response.header("Content-Length")?.toLongOrNull()?.takeIf { response.code == 200 && it > 0L }
            val buf = ByteArray(HEAD_BYTES)
            var offset = 0
            body.byteStream().use { input ->
                while (offset < buf.size) {
                    val read = input.read(buf, offset, buf.size - offset)
                    if (read <= 0) break
                    offset += read
                }
            }
            if (offset == 0) return null
            val bytes = if (offset == buf.size) buf else buf.copyOf(offset)
            return Head(bytes, total)
        }
    }

    private fun openTail(url: String, headers: Map<String, String>, offset: Long): InputStream {
        val req = buildRequest(url, headers, rangeHeader = "bytes=$offset-")
        val call = client.newCall(req)
        val response = call.execute()
        try {
            if (response.code == 416) {
                response.close()
                return InputStream.nullInputStream()
            }
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} opening progressive tail at $offset")
            }
            val body = response.body ?: throw IOException("Empty progressive tail body")
            val raw = ClosingResponseStream(body.byteStream(), response)
            if (response.code == 200 && offset > 0L) {
                // Server ignored the Range header; discard the prefix already emitted from the head.
                skipFully(raw, offset)
            }
            return offHeap(raw, body.contentLength().takeIf { it > 0L }, call)
        } catch (t: Throwable) {
            runCatching { response.close() }
            throw t
        }
    }

    /** What is received ahead of playback goes to a file, unless there is little of it: see [SpooledStream]. */
    private fun offHeap(stream: InputStream, length: Long?, call: Call): InputStream =
        if (length != null && length <= KEPT_IN_MEMORY_BYTES) stream
        else SpooledStream.over(stream, File(AppDirs.cacheDir, "streams"), cancel = call::cancel)

    private fun skipFully(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val scratch = ByteArray(8192)
        while (remaining > 0L) {
            val read = input.read(scratch, 0, minOf(scratch.size.toLong(), remaining).toInt())
            if (read <= 0) break
            remaining -= read
        }
    }

    private fun buildRequest(url: String, headers: Map<String, String>, rangeHeader: String?): Request =
        Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> header(k, v) }
            if (rangeHeader != null) header("Range", rangeHeader)
        }.build()

    internal fun parseContentRangeTotal(header: String?): Long? {
        val slash = header?.indexOf('/') ?: return null
        if (slash < 0) return null
        val tail = header.substring(slash + 1).trim()
        return tail.toLongOrNull()?.takeIf { it > 0L }
    }
}

private class HeadAndTailInputStream(
    private val head: ByteArray,
    private val closed: AtomicBoolean,
    private val tailFuture: Future<InputStream>?,
) : InputStream() {
    private var headPos = 0
    @Volatile
    private var tail: InputStream? = null
    private val oneByte = ByteArray(1)

    override fun read(): Int = if (read(oneByte, 0, 1) == -1) -1 else (oneByte[0].toInt() and 0xFF)

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (closed.get()) return -1
        if (len == 0) return 0
        if (headPos < head.size) {
            val count = minOf(len, head.size - headPos)
            System.arraycopy(head, headPos, b, off, count)
            headPos += count
            return count
        }
        val activeTail = ensureTail() ?: return -1
        return activeTail.read(b, off, len)
    }

    private fun ensureTail(): InputStream? {
        tail?.let { return it }
        val future = tailFuture ?: return null
        val resolved = try {
            future.get()
        } catch (ie: InterruptedException) {
            Thread.currentThread().interrupt()
            throw java.io.InterruptedIOException("Interrupted waiting for progressive tail").apply { initCause(ie) }
        } catch (e: Exception) {
            val cause = e.cause
            if (cause is IOException) throw cause
            throw IOException("Failed to open progressive stream continuation", cause ?: e)
        }
        if (closed.get()) {
            runCatching { resolved.close() }
            return null
        }
        tail = resolved
        return resolved
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        val existing = tail
        tail = null
        val future = tailFuture
        if (existing != null) {
            runCatching { existing.close() }
        } else if (future != null) {
            if (!future.cancel(true) || future.isDone) {
                runCatching { if (!future.isCancelled) future.get().close() }
            }
        }
    }
}

private class ClosingResponseStream(inner: InputStream, private val response: Response) : FilterInputStream(inner) {
    override fun close() {
        try {
            super.close()
        } finally {
            response.close()
        }
    }
}
