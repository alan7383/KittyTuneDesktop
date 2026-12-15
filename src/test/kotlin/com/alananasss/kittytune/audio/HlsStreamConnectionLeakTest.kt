package com.alananasss.kittytune.audio

import com.alananasss.kittytune.data.network.ProxyManager
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.javacv.FFmpegFrameRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.nio.ShortBuffer
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger

class HlsStreamConnectionLeakTest {

    private fun generateFragmentedMp4(): ByteArray {
        val out = ByteArrayOutputStream()
        FFmpegFrameRecorder(out, 1).apply {
            format = "mp4"
            audioCodec = avcodec.AV_CODEC_ID_AAC
            sampleRate = 44100
            audioBitrate = 64000
            setOption("movflags", "frag_keyframe+empty_moov+default_base_moof")
        }.use { recorder ->
            recorder.start()
            val silence = ShortArray(1024)
            repeat(120) {
                recorder.recordSamples(44100, 1, ShortBuffer.wrap(silence))
            }
        }
        return out.toByteArray()
    }

    private fun recordOkHttpLeaks(block: () -> Unit): List<String> {
        val logger = Logger.getLogger(OkHttpClient::class.java.name)
        val leaks = CopyOnWriteArrayList<String>()
        val handler = object : Handler() {
            override fun publish(record: LogRecord?) {
                val msg = record?.message ?: return
                if (msg.contains("leaked", ignoreCase = true) || msg.contains("forget to close", ignoreCase = true)) {
                    leaks += msg
                }
            }

            override fun flush() {}
            override fun close() {}
        }
        logger.addHandler(handler)
        return try {
            block()
            repeat(3) {
                System.gc()
                Thread.sleep(60)
            }
            // Trigger one light pooled request so OkHttp sweeps finalized connection allocations synchronously.
            runCatching { ProxyManager.getOkHttpClient().connectionPool.evictAll() }
            leaks.toList()
        } finally {
            logger.removeHandler(handler)
        }
    }

    @Test
    fun grabberFromStreamClosesHlsInputStreamAndOkHttpResponseOnEarlyRelease() {
        val mp4 = generateFragmentedMp4()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val fragmentServed = CountDownLatch(1)

        server.createContext("/track.m3u8") { exchange ->
            val m3u8 = "#EXTM3U\n#EXTINF:3.0,\nsegment.mp4\n#EXT-X-ENDLIST\n".toByteArray()
            exchange.sendResponseHeaders(200, m3u8.size.toLong())
            exchange.responseBody.use { it.write(m3u8) }
        }
        server.createContext("/segment.mp4") { exchange ->
            // Report a much larger body than needed for probe/first frame so release happens mid-response.
            val chunkedTail = ByteArray(512 * 1024)
            val combined = mp4 + chunkedTail
            exchange.sendResponseHeaders(200, combined.size.toLong())
            fragmentServed.countDown()
            runCatching {
                exchange.responseBody.use { body ->
                    body.write(mp4)
                    body.flush()
                    body.write(chunkedTail)
                }
            }
        }
        server.start()

        val leaks = try {
            recordOkHttpLeaks {
                val url = "http://127.0.0.1:${server.address.port}/track.m3u8"
                val adapter = HlsStreamAdapter(url, emptyMap())
                val closed = AtomicBoolean(false)
                val trackedStream: InputStream = object : FilterInputStream(adapter.getInputStream(0L)) {
                    override fun close() {
                        closed.set(true)
                        super.close()
                    }
                }
                val grabber = grabberFromStream(trackedStream, 0).apply {
                    setOption("probesize", "32768")
                    setOption("analyzeduration", "0")
                }
                try {
                    grabber.startUnlocked()
                    grabber.grabSamples()
                    assertTrue(fragmentServed.await(3, TimeUnit.SECONDS))
                } finally {
                    grabber.releaseUnlockedQuietly()
                }
                assertTrue("grabber.releaseUnlockedQuietly() must close the underlying HLS InputStream", closed.get())
                adapter.retire()
            }
        } finally {
            server.stop(0)
        }

        assertEquals("Unexpected OkHttp connection leaks: $leaks", emptyList<String>(), leaks)
    }

    @Test
    fun grabberFromStreamAlsoClosesInputWhenStartFails() {
        val closed = AtomicBoolean(false)
        val brokenStream = object : InputStream() {
            override fun read(): Int = -1
            override fun close() {
                closed.set(true)
            }
        }
        val grabber = grabberFromStream(brokenStream, 0)
        try {
            runCatching { grabber.startUnlocked() }
        } finally {
            grabber.releaseUnlockedQuietly()
        }
        assertTrue(closed.get())
    }
}
