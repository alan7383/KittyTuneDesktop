package com.alananasss.kittytune.ui.player.cover

import com.alananasss.kittytune.data.YoutubeAudioResolver
import com.alananasss.kittytune.data.network.ProxyManager
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException

/**
 * A YouTube file read in bounded pieces. An open-ended request is slowed to about the pace of the video, which leaves
 * nothing to catch up with after a seek; a bounded one comes at full speed.
 *
 * The next piece is asked for ahead of time, and the latest ones are kept, so a looped excerpt is downloaded once.
 * Seeking is free: FFmpeg goes back to the start mark and skips, and neither touches the network.
 */
internal class PiecewiseStream(private val fetch: (range: LongRange, done: (Result<Piece>) -> Unit) -> () -> Unit) : InputStream() {
    class Piece(val bytes: ByteArray, val totalBytes: Long)

    private class Pending(val result: CompletableFuture<Piece>, val cancel: () -> Unit)

    private val pieces = LinkedHashMap<Long, Pending>(16, 0.75f, true)
    private var position = 0L
    private var total = -1L
    private var closed = false

    private fun request(index: Long): CompletableFuture<Piece> = synchronized(pieces) {
        if (closed) throw IOException("Closed")
        pieces[index]?.let { return it.result }
        val result = CompletableFuture<Piece>()
        val start = index * PIECE_BYTES
        val cancel = fetch(start until start + PIECE_BYTES) { piece ->
            piece.fold(result::complete, result::completeExceptionally)
        }
        pieces[index] = Pending(result, cancel)
        while (pieces.size > KEPT_PIECES) pieces.remove(pieces.keys.first())?.cancel?.invoke()
        result
    }

    private fun piece(index: Long): Piece = try {
        request(index).get().also { if (total < 0) total = it.totalBytes }
    } catch (e: ExecutionException) {
        synchronized(pieces) { pieces.remove(index) }
        throw IOException("Could not read the video", e.cause)
    }

    private fun length(): Long {
        if (total < 0) piece(0)
        return total
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (position >= length()) return -1
        val index = position / PIECE_BYTES
        val bytes = piece(index).bytes
        if ((index + 1) * PIECE_BYTES < total) request(index + 1)
        val from = (position % PIECE_BYTES).toInt()
        val count = minOf(len, bytes.size - from)
        if (count <= 0) throw IOException("The video came back shorter than announced")
        bytes.copyInto(b, off, from, from + count)
        position += count
        return count
    }

    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
    }

    override fun skip(n: Long): Long {
        val skipped = n.coerceIn(0L, (length() - position).coerceAtLeast(0L))
        position += skipped
        return skipped
    }

    override fun available(): Int = (length() - position).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    override fun markSupported() = true

    /** The only mark is the start of the file, which is where FFmpeg puts it. */
    override fun mark(readlimit: Int) = Unit

    override fun reset() {
        position = 0L
    }

    /** Left open: a grabber closes what it reads from, and one file is read by two in turn. See [shutdown]. */
    override fun close() = Unit

    /** Ends the downloads and frees a read that is waiting for one, whichever thread it is on. */
    fun shutdown() = synchronized(pieces) {
        closed = true
        pieces.values.forEach {
            it.cancel()
            it.result.completeExceptionally(IOException("Closed"))
        }
        pieces.clear()
    }

    companion object {
        const val PIECE_BYTES = 512 * 1024L
        const val KEPT_PIECES = 16

        fun open(url: String): PiecewiseStream = PiecewiseStream { range, done ->
            val request = Request.Builder().url(url)
            YoutubeAudioResolver.requestHeaders(url).forEach { (name, value) -> request.header(name, value) }
            request.header("Range", "bytes=${range.first}-${range.last}")
            val call = ProxyManager.getOkHttpClient().newCall(request.build())
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = done(Result.failure(e))

                override fun onResponse(call: Call, response: Response) = done(
                    runCatching {
                        response.use {
                            if (it.code != 206) throw IOException("HTTP ${it.code}")
                            val total = it.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                                ?: throw IOException("No length")
                            Piece(it.body.bytes(), total)
                        }
                    }
                )
            })
            call::cancel
        }
    }
}
