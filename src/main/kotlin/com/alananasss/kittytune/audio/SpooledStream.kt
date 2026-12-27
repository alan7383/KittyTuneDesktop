package com.alananasss.kittytune.audio

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/**
 * [source] read ahead into a file rather than into memory.
 *
 * A track served as one file is read at the speed it plays, and OkHttp holds what the server sends in the meantime: up
 * to 16 MB of heap (its HTTP/2 window, which it does not let us set) for as long as the track plays. Here a thread
 * takes the data as it comes, as far ahead ([capacity], the same 16 MB), and the file is used as a ring, so that it
 * never grows past that. Errors come out where they would have: after everything received before them.
 *
 * [cancel] must unblock a read of [source] from another thread; [source] itself is closed by the thread that reads it.
 */
internal class SpooledStream private constructor(
    private val source: InputStream,
    private val cancel: () -> Unit,
    private val capacity: Long,
    private val file: File,
    openOutput: (File) -> RandomAccessFile,
) : InputStream() {
    private val lock = ReentrantLock()
    private val changed = lock.newCondition()
    private val output = openOutput(file)
    private val input = try {
        RandomAccessFile(file, "r")
    } catch (e: IOException) {
        output.close()
        file.delete()
        throw e
    }

    // Guarded by lock.
    private var written = 0L
    private var consumed = 0L
    private var ended = false
    private var failure: IOException? = null
    private var closed = false

    /** What could not be written: from there on the reader goes to [source] itself. */
    private var unwritten: ByteArray? = null
    private var unwrittenPos = 0

    private val oneByte = ByteArray(1)

    init {
        file.delete() // Gone from the folder, there until both are closed. Windows refuses: close() does it then.
        thread(name = "progressive-spool", isDaemon = true) { fill() }
    }

    private fun fill() {
        val chunk = ByteArray(CHUNK_BYTES)
        var handedOver = false
        try {
            while (true) {
                val room = lock.withLock {
                    while (!closed && written - consumed >= capacity) changed.await()
                    if (closed) return
                    capacity - (written - consumed)
                }
                val count = source.read(chunk, 0, minOf(chunk.size.toLong(), room).toInt())
                if (count < 0) break
                try {
                    write(chunk, count)
                } catch (_: IOException) {
                    lock.withLock {
                        if (closed) return
                        unwritten = chunk.copyOf(count)
                        handedOver = true
                    }
                    return
                }
                lock.withLock {
                    written += count
                    changed.signalAll()
                }
            }
        } catch (e: IOException) {
            lock.withLock { failure = e }
        } catch (e: Throwable) {
            lock.withLock { failure = IOException("Reading ahead failed", e) }
        } finally {
            if (!handedOver) runCatching { source.close() }
            runCatching { output.close() }
            lock.withLock {
                ended = true
                changed.signalAll()
            }
        }
    }

    private fun write(chunk: ByteArray, count: Int) {
        val at = written % capacity // only this thread changes it
        val first = minOf(count.toLong(), capacity - at).toInt()
        output.seek(at)
        output.write(chunk, 0, first)
        if (first < count) {
            output.seek(0)
            output.write(chunk, first, count - first)
        }
    }

    override fun read(): Int = if (read(oneByte, 0, 1) == -1) -1 else oneByte[0].toInt() and 0xFF

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        val ready = lock.withLock {
            try {
                while (!closed && consumed == written && !ended) changed.await()
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException("Interrupted waiting for the stream").apply { initCause(e) }
            }
            if (closed) return -1
            written - consumed
        }
        if (ready == 0L) return readPastFile(b, off, len)
        val at = consumed % capacity // only this thread changes it
        val count = minOf(len.toLong(), ready, capacity - at).toInt()
        input.seek(at)
        input.readFully(b, off, count)
        lock.withLock {
            consumed += count
            changed.signalAll()
        }
        return count
    }

    private fun readPastFile(b: ByteArray, off: Int, len: Int): Int {
        failure?.let { throw it }
        val rest = unwritten ?: return -1
        if (unwrittenPos == rest.size) return source.read(b, off, len)
        val count = minOf(len, rest.size - unwrittenPos)
        rest.copyInto(b, off, unwrittenPos, unwrittenPos + count)
        unwrittenPos += count
        return count
    }

    override fun available(): Int = lock.withLock { (written - consumed).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }

    override fun close() {
        val handedOver = lock.withLock {
            if (closed) return
            closed = true
            changed.signalAll()
            unwritten != null
        }
        runCatching(cancel)
        if (handedOver) runCatching { source.close() }
        runCatching { input.close() }
        file.delete()
    }

    companion object {
        /** OkHttp's own window: what it would have held. */
        const val CAPACITY_BYTES = 16L * 1024 * 1024
        private const val CHUNK_BYTES = 32 * 1024
        private const val PREFIX = "stream-"
        private const val SUFFIX = ".part"

        private val leftoversRemoved = java.util.concurrent.atomic.AtomicBoolean()

        /** [source] unchanged when [folder] cannot hold the file. */
        fun over(
            source: InputStream,
            folder: File,
            capacity: Long = CAPACITY_BYTES,
            openOutput: (File) -> RandomAccessFile = { RandomAccessFile(it, "rw") },
            cancel: () -> Unit,
        ): InputStream = try {
            folder.mkdirs()
            if (leftoversRemoved.compareAndSet(false, true)) {
                // From a crash, on Windows. One still in use there cannot be deleted.
                folder.listFiles { f -> f.name.startsWith(PREFIX) && f.name.endsWith(SUFFIX) }?.forEach { it.delete() }
            }
            SpooledStream(source, cancel, capacity, File.createTempFile(PREFIX, SUFFIX, folder), openOutput)
        } catch (_: IOException) {
            source
        }
    }
}
