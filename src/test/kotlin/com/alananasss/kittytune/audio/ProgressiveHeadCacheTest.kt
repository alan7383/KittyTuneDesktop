package com.alananasss.kittytune.audio

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class ProgressiveHeadCacheTest {

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val payload = ByteArray(ProgressiveHeadCache.HEAD_BYTES * 2 + 4321) { i -> ((i * 31 + 7) and 0xFF).toByte() }
    private val rangesSeen = CopyOnWriteArrayList<String>()
    private val requestCount = AtomicInteger(0)

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/ranged.mp3") { ex ->
            requestCount.incrementAndGet()
            val range = ex.requestHeaders.getFirst("Range")
            if (range != null) rangesSeen += range
            val m = range?.let { Regex("""bytes=(\d+)-(\d*)""").matchEntire(it) }
            if (m != null) {
                val start = m.groupValues[1].toInt()
                val end = m.groupValues[2].toIntOrNull()?.coerceAtMost(payload.lastIndex) ?: payload.lastIndex
                val slice = payload.copyOfRange(start, end + 1)
                ex.responseHeaders.add("Content-Range", "bytes $start-$end/${payload.size}")
                ex.responseHeaders.add("Content-Type", "audio/mpeg")
                ex.sendResponseHeaders(206, slice.size.toLong())
                ex.responseBody.use { it.write(slice) }
            } else {
                ex.responseHeaders.add("Content-Type", "audio/mpeg")
                ex.sendResponseHeaders(200, payload.size.toLong())
                ex.responseBody.use { it.write(payload) }
            }
        }
        server.createContext("/no-range.mp3") { ex ->
            requestCount.incrementAndGet()
            val range = ex.requestHeaders.getFirst("Range")
            if (range != null) rangesSeen += range
            ex.responseHeaders.add("Content-Type", "audio/mpeg")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { runCatching { it.write(payload) } }
        }
        server.createContext("/no-hit.mp3") { ex ->
            requestCount.incrementAndGet()
            ex.sendResponseHeaders(404, -1)
            ex.close()
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun awaitWarm(url: String, @Suppress("UNUSED_PARAMETER") expectedRequests: Int = 1) {
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            if (ProgressiveHeadCache.hasCached(url)) return
            Thread.sleep(10)
        }
        error("Timed out waiting for ProgressiveHeadCache.warm($url)")
    }

    @Test
    fun isEligibleFiltersBySchemeExtensionAndExpiry() {
        assertTrue(ProgressiveHeadCache.isEligible("https://cf-media.sndcdn.com/foo.128.mp3?Expires=4102444800"))
        assertTrue(ProgressiveHeadCache.isEligible("http://127.0.0.1:8080/track.MP3"))
        assertFalse(ProgressiveHeadCache.isEligible("https://cf-hls-media.sndcdn.com/playlist.m3u8"))
        assertFalse(ProgressiveHeadCache.isEligible("https://example.com/manifest.mpd"))
        assertFalse(ProgressiveHeadCache.isEligible("C:/music/song.mp3"))
        assertFalse(ProgressiveHeadCache.isEligible("/tmp/song.mp3"))
        assertFalse(ProgressiveHeadCache.isEligible("https://cf-media.sndcdn.com/foo.128.mp3?Expires=1000"))
    }

    @Test
    fun warmThenOpenSplicesHeadAndTailWithTotalLength() {
        val url = "$baseUrl/ranged.mp3?case=1"
        ProgressiveHeadCache.warm(url, emptyMap())
        awaitWarm(url, expectedRequests = 1)

        val opened = ProgressiveHeadCache.open(url, emptyMap())
        assertEquals(payload.size.toLong(), opened.totalLengthBytes)
        val actual = opened.stream.use { it.readBytes() }
        assertArrayEquals(payload, actual)
        assertTrue(rangesSeen.any { it == "bytes=0-${ProgressiveHeadCache.HEAD_BYTES - 1}" })
        assertTrue(rangesSeen.any { it == "bytes=${ProgressiveHeadCache.HEAD_BYTES}-" })
    }

    @Test
    fun coldOpenReturnsExactBytesAndTotalLength() {
        val url = "$baseUrl/ranged.mp3?case=cold"
        val opened = ProgressiveHeadCache.open(url, emptyMap())
        assertEquals(payload.size.toLong(), opened.totalLengthBytes)
        val actual = opened.stream.use { it.readBytes() }
        assertArrayEquals(payload, actual)
        assertTrue(rangesSeen.isEmpty())
    }

    @Test
    fun tailHttp200SkipsPrefixWithoutDuplicatingBytes() {
        val url = "$baseUrl/no-range.mp3?case=200"
        ProgressiveHeadCache.warm(url, emptyMap())
        awaitWarm(url, expectedRequests = 1)

        val opened = ProgressiveHeadCache.open(url, emptyMap())
        assertEquals(payload.size.toLong(), opened.totalLengthBytes)
        val actual = opened.stream.use { it.readBytes() }
        assertArrayEquals(payload, actual)
    }

    @Test
    fun closingBeforeReadingTailDoesNotHang() {
        val url = "$baseUrl/ranged.mp3?case=close-early"
        ProgressiveHeadCache.warm(url, emptyMap())
        awaitWarm(url, expectedRequests = 1)

        val opened = ProgressiveHeadCache.open(url, emptyMap())
        val firstChunk = ByteArray(1024)
        val n = opened.stream.read(firstChunk)
        assertEquals(1024, n)
        assertArrayEquals(payload.copyOfRange(0, 1024), firstChunk)
        opened.stream.close()
        assertEquals(-1, opened.stream.read())
    }

    @Test
    fun setMediaItemDoesNotPerformNetworkIoBeforePrepare() {
        val engine = AudioEngine(isolated = true)
        try {
            engine.setMediaItem("$baseUrl/no-hit.mp3")
            Thread.sleep(100)
            assertEquals(0, requestCount.get())
        } finally {
            engine.release()
        }
    }
}
