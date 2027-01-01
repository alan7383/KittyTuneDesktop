package com.alananasss.kittytune.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem

/** A song on repeat must not start again over its own last half second, as if crossfade were on. */
class RepeatOneTailTest {
    private fun openLines() = Thread.getAllStackTraces().keys.count { it.name == "KittyTune-AudioWriter" && it.isAlive }

    @Test fun repeatingWaitsForTheEndToBeHeard() {
        val format = AudioFormat(44100f, 16, 2, true, false)
        assumeTrue("no audio output here", runCatching { openPlaybackLine(format, 32768).close() }.isSuccess)
        val before = openLines()
        val file = File.createTempFile("repeat-one", ".wav")
        val frames = 44100 * 3 / 2
        AudioSystem.write(
            AudioInputStream(ByteArrayInputStream(ByteArray(frames * 4)), format, frames.toLong()),
            AudioFileFormat.Type.WAVE, file,
        )
        val engine = AudioEngine(isolated = true)
        val loops = AtomicInteger()
        var most = 0
        try {
            engine.onStateChanged = { state ->
                if (state == AudioEngine.State.ENDED) {
                    loops.incrementAndGet()
                    engine.seekTo(0)
                    engine.play()
                }
            }
            engine.setMediaItem(file.toURI().toString())
            engine.prepare()
            engine.play()
            val deadline = System.currentTimeMillis() + 10_000
            while (loops.get() < 3 && System.currentTimeMillis() < deadline) {
                most = maxOf(most, openLines() - before)
                Thread.sleep(2)
            }
        } finally {
            engine.release()
            file.delete()
        }
        assertTrue("the song did not repeat", loops.get() >= 3)
        assertEquals("the start played over the end", 1, most)
    }
}
