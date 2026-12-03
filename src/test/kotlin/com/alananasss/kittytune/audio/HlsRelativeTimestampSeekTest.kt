package com.alananasss.kittytune.audio

import com.sun.net.httpserver.HttpServer
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.FFmpegFrameRecorder
import org.bytedeco.javacv.FrameGrabber
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.nio.ShortBuffer
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Verifies HLS seek & position tracking when container timestamps restart near 0 at each segment
 * (e.g. SoundCloud clear MP3/ADTS HLS without an `#EXT-X-MAP` init segment) alongside fMP4 `tfdt`.
 */
class HlsRelativeTimestampSeekTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `resolveHlsTimestampOffsetMs distinguishes segment-relative PTS from global fMP4 tfdt`() {
        // Non-fMP4 / segment-relative container starts at ~0 us even when opened at segStart = 60_000 ms
        assertEquals(60_000L, resolveHlsTimestampOffsetMs(isHls = true, originMs = 60_000L, firstFrameRawTsUs = 0L))
        assertEquals(60_000L, resolveHlsTimestampOffsetMs(isHls = true, originMs = 60_000L, firstFrameRawTsUs = 26_122L))

        // fMP4 with global tfdt already starts at ~60_000_000 us
        assertEquals(0L, resolveHlsTimestampOffsetMs(isHls = true, originMs = 60_000L, firstFrameRawTsUs = 60_023_000L))
        assertEquals(0L, resolveHlsTimestampOffsetMs(isHls = false, originMs = 60_000L, firstFrameRawTsUs = 0L))
    }

    @Test
    fun `seeking inside elementary ADTS HLS segments lands on target instead of skipping ahead`() {
        val segFiles = (0 until 4).map { idx ->
            temp.newFile("seg-$idx.aac").also { recordAdtsAac(it, seconds = 5) }
        }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        segFiles.forEachIndexed { idx, file ->
            val data = file.readBytes()
            server.createContext("/seg-$idx.aac") { exchange ->
                exchange.sendResponseHeaders(200, data.size.toLong())
                exchange.responseBody.use { it.write(data) }
            }
        }
        val playlist = buildString {
            appendLine("#EXTM3U")
            appendLine("#EXT-X-VERSION:3")
            appendLine("#EXT-X-TARGETDURATION:5")
            segFiles.indices.forEach { idx ->
                appendLine("#EXTINF:5.0,")
                appendLine("seg-$idx.aac")
            }
            appendLine("#EXT-X-ENDLIST")
        }.toByteArray()
        server.createContext("/track.m3u8") { exchange ->
            exchange.sendResponseHeaders(200, playlist.size.toLong())
            exchange.responseBody.use { it.write(playlist) }
        }
        server.start()
        try {
            val adapter = HlsStreamAdapter("http://127.0.0.1:${server.address.port}/track.m3u8", emptyMap())
            // Seek to 17_000 ms -> segment 3 starts at 15_000 ms (5s * 3)
            val seekMs = 17_000L
            val targetTsUs = seekMs * 1000L
            val originMs = adapter.segmentStartTimeMs(seekMs)
            assertEquals(15_000L, originMs)

            val grabber = FFmpegFrameGrabber(adapter.getInputStream(seekMs), 0).apply {
                sampleRate = 44_100
                audioChannels = 2
                sampleMode = FrameGrabber.SampleMode.FLOAT
            }
            try {
                grabber.start()
                var f = grabber.grabSamples()
                assertNotNull(f)

                val offsetMs = resolveHlsTimestampOffsetMs(true, originMs, grabber.timestamp)
                assertEquals(15_000L, offsetMs, "ADTS HLS should detect segment-relative timestamps starting at 0")

                var dropped = 0
                var lastTs = Long.MIN_VALUE
                while (f != null) {
                    val absTs = grabber.timestamp + offsetMs * 1000L
                    if (absTs >= targetTsUs - 25_000L || (lastTs != Long.MIN_VALUE && absTs <= lastTs)) {
                        break
                    }
                    lastTs = absTs
                    f = grabber.grabSamples()
                    dropped++
                    if (dropped > 1500) break
                }

                assertNotNull(f, "Seek should land inside segment 3 rather than exhausting remaining audio")
                val landedMs = grabber.timestamp / 1000L + offsetMs
                assertTrue(
                    abs(landedMs - seekMs) <= 60L,
                    "Landed position $landedMs ms should match target $seekMs ms",
                )
            } finally {
                grabber.release()
            }
        } finally {
            server.stop(0)
        }
    }

    private fun recordAdtsAac(file: File, seconds: Int) {
        val sampleRate = 44_100
        FFmpegFrameRecorder(file, 2).use { recorder ->
            recorder.format = "adts"
            recorder.sampleRate = sampleRate
            recorder.audioCodec = avcodec.AV_CODEC_ID_AAC
            recorder.audioBitrate = 160_000
            recorder.start()
            val pcm = ShortArray(1024 * 2)
            var sample = 0
            repeat(seconds * sampleRate / 1024) {
                for (i in 0 until 1024) {
                    pcm[i * 2] = (sin(sample * 0.08) * 16_000).toInt().toShort()
                    pcm[i * 2 + 1] = (sin(sample * 0.12) * 16_000).toInt().toShort()
                    sample++
                }
                recorder.recordSamples(sampleRate, 2, ShortBuffer.wrap(pcm))
            }
        }
    }
}
