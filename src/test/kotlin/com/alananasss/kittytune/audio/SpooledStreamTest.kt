package com.alananasss.kittytune.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.random.Random

class SpooledStreamTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** [size] bytes in pieces of any length, then the end, or [failure]. */
    private class Source(val size: Long, val failure: IOException? = null) : InputStream() {
        val given = AtomicLong()
        val closes = AtomicInteger()
        private val random = Random(1)
        override fun read(): Int = throw UnsupportedOperationException()
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (closes.get() > 0) throw IOException("closed")
            val at = given.get()
            if (at == size) { failure?.let { throw it }; return -1 }
            val count = minOf(size - at, random.nextInt(1, len + 1).toLong()).toInt()
            repeat(count) { b[off + it] = byteAt(at + it) }
            given.addAndGet(count.toLong())
            return count
        }
        override fun close() { closes.incrementAndGet() }
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!condition()) {
            assertTrue("timed out: $what", System.nanoTime() < end)
            Thread.sleep(2)
        }
    }

    @Test
    fun givesTheSameBytesHoweverOftenTheFileWrapsRound() {
        val source = Source(1_000_003)
        val stream = SpooledStream.over(source, folder.root, capacity = 70_001) {}
        val random = Random(2)
        val buffer = ByteArray(50_000)
        var at = 0L
        while (true) {
            if (random.nextInt(8) == 0) Thread.sleep(1)
            val count = stream.read(buffer, 3, random.nextInt(1, 49_000))
            if (count < 0) break
            repeat(count) { assertEquals(byteAt(at + it), buffer[3 + it]) }
            at += count
        }
        assertEquals(source.size, at)
        assertEquals(-1, stream.read())
        stream.close()
        waitUntil("source closed") { source.closes.get() == 1 }
        assertEquals(0, folder.root.listFiles()!!.size)
    }

    @Test
    fun staysWithinItsCapacityWhileNobodyReads() {
        val source = Source(1_000_000)
        val stream = SpooledStream.over(source, folder.root, capacity = 100_000) {}
        waitUntil("read ahead") { source.given.get() == 100_000L }
        Thread.sleep(50)
        assertEquals(100_000L, source.given.get())
        stream.close()
        waitUntil("source closed") { source.closes.get() == 1 }
    }

    @Test
    fun anErrorComesAfterEverythingReceivedBeforeIt() {
        val stream = SpooledStream.over(Source(90_000, IOException("lost")), folder.root) {}
        assertArrayEquals(ByteArray(90_000) { byteAt(it.toLong()) }, stream.readNBytes(90_000))
        assertEquals("lost", runCatching { stream.read() }.exceptionOrNull()?.message)
        stream.close()
    }

    @Test
    fun closingWakesAReadWaitingForTheNetwork() {
        val cancelled = CountDownLatch(1)
        val stuck = object : InputStream() {
            override fun read(): Int = -1
            override fun read(b: ByteArray, off: Int, len: Int): Int { cancelled.await(); throw IOException("cancelled") }
        }
        val stream = SpooledStream.over(stuck, folder.root) { cancelled.countDown() }
        val result = AtomicInteger(42)
        val reader = thread { result.set(stream.read()) }
        Thread.sleep(50)
        stream.close()
        reader.join(5_000)
        assertEquals(-1, result.get())
        assertEquals(0L, cancelled.count)
    }

    @Test
    fun aDiskThatFillsUpLosesNothing() {
        val source = Source(300_000)
        val full = { file: File ->
            object : RandomAccessFile(file, "rw") {
                override fun write(b: ByteArray, off: Int, len: Int) {
                    if (filePointer + len > 100_000) throw IOException("No space left on device")
                    super.write(b, off, len)
                }
            }
        }
        val stream = SpooledStream.over(source, folder.root, openOutput = full) {}
        assertArrayEquals(ByteArray(300_000) { byteAt(it.toLong()) }, stream.readAllBytes())
        stream.close()
        assertEquals(1, source.closes.get())
    }

    @Test
    fun withoutAFolderTheSourceIsUsedAsItIs() {
        val source = Source(10)
        assertSame(source, SpooledStream.over(source, File(folder.newFile(), "below-a-file")) {})
    }

    private companion object {
        fun byteAt(position: Long): Byte = (position * 31 + position / 251).toByte()
    }
}
