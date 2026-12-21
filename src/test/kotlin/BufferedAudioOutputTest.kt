package com.alananasss.kittytune.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.Control
import javax.sound.sampled.Line
import javax.sound.sampled.LineListener
import javax.sound.sampled.SourceDataLine

class BufferedAudioOutputTest {

    private class FakeSourceDataLine(
        private val capacityBytes: Int,
        private val onWriteChunk: (chunkIndex: Int, writtenBytes: Int) -> Unit = { _, _ -> },
    ) : SourceDataLine {
        private val format = AudioFormat(44100f, 16, 2, true, false)
        val captured = ByteArrayOutputStream()
        @Volatile private var running = true
        @Volatile private var open = true
        @Volatile var drained = false
        @Volatile var flushed = false
        @Volatile var closed = false
        private var chunkCount = 0

        override fun write(b: ByteArray, off: Int, len: Int): Int {
            synchronized(captured) {
                captured.write(b, off, len)
                chunkCount++
                onWriteChunk(chunkCount, len)
            }
            return len
        }

        override fun open(format: AudioFormat?, bufferSize: Int) { open = true }
        override fun open(format: AudioFormat?) { open = true }
        override fun open() { open = true }
        override fun close() { open = false; closed = true }
        override fun start() { running = true }
        override fun stop() { running = false }
        override fun drain() { drained = true }
        override fun flush() { flushed = true }
        override fun isRunning(): Boolean = running
        override fun isActive(): Boolean = running
        override fun isOpen(): Boolean = open
        override fun getFormat(): AudioFormat = format
        override fun getBufferSize(): Int = capacityBytes
        override fun available(): Int = capacityBytes
        override fun getFramePosition(): Int = 0
        override fun getLongFramePosition(): Long = 0L
        override fun getMicrosecondPosition(): Long = 0L
        override fun getLevel(): Float = 0f
        override fun getLineInfo(): Line.Info = Line.Info(SourceDataLine::class.java)
        override fun getControls(): Array<Control> = emptyArray()
        override fun isControlSupported(control: Control.Type?): Boolean = false
        override fun getControl(control: Control.Type?): Control = throw IllegalArgumentException()
        override fun addLineListener(listener: LineListener?) {}
        override fun removeLineListener(listener: LineListener?) {}
    }

    private fun decodeShorts(bytes: ByteArray): ShortArray {
        val out = ShortArray(bytes.size / 2)
        for (i in out.indices) {
            val lo = bytes[i * 2].toInt() and 0xFF
            val hi = bytes[i * 2 + 1].toInt()
            out[i] = ((hi shl 8) or lo).toShort()
        }
        return out
    }

    @Test
    fun hardwareBufferOutlastsAWriterPauseWhileRingKeeps400msCushion() {
        val hardwareMs = BufferedAudioOutput.HARDWARE_BUFFER_FRAMES * 1000.0 / 44100.0
        val ringMs = BufferedAudioOutput.DEFAULT_RING_FRAMES * 1000.0 / 44100.0
        // 46 ms was shorter than a native-image GC pause: the line ran dry and the music cut out.
        assertTrue("Hardware buffer ($hardwareMs ms) must outlast a GC pause of the writer", hardwareMs >= 150.0)
        assertTrue("Hardware buffer ($hardwareMs ms) should stay well under the old 400 ms", hardwareMs <= 250.0)
        assertTrue("Pre-gain ring buffer ($ringMs ms) must preserve the 400 ms jitter cushion", ringMs >= 399.0)
    }

    @Test
    fun liveGainToggleAppliesToAlreadyBufferedPreGainSamplesWithoutSkipping() {
        val gain = AtomicReference(1f)
        val chunksPerPhase = 4
        val chunkFrames = BufferedAudioOutput.DEFAULT_CHUNK_FRAMES
        val totalFrames = chunkFrames * chunksPerPhase * 3 // loud -> muted -> loud
        val input = ShortArray(totalFrames * 2) { 10_000 }

        val line = FakeSourceDataLine(capacityBytes = chunkFrames * 4 * 4) { chunkIdx, _ ->
            if (chunkIdx == chunksPerPhase) gain.set(0f)
            if (chunkIdx == chunksPerPhase * 2) gain.set(1f)
        }
        val output = BufferedAudioOutput(
            line = line,
            channels = 2,
            outputGain = OutputGainStage(44100, 2),
            gainProvider = { gain.get() },
            ringFrames = totalFrames,
            chunkFrames = chunkFrames,
        )
        // Pause while pre-filling the entire 3-phase buffer so every sample is already queued pre-gain.
        output.setPaused(true)
        output.write(input, input.size)
        assertEquals(input.size, output.queuedSamples())

        // Drain end-to-end: gain flips mid-drain must affect the already-queued samples.
        output.close(drain = true)
        assertTrue("Line should drain on clean close", line.drained)
        assertTrue("Line should close on clean close", line.closed)

        // What the hardware line held at the old gain is flushed so mute/unmute are instant;
        // the pre-gain ring itself loses nothing.
        assertTrue("Mute and unmute should flush the line", line.flushed)
        val rendered = decodeShorts(line.captured.toByteArray())
        assertEquals("No samples may be dropped from the ring during mute/unmute toggles", input.size, rendered.size)

        val phase1End = chunkFrames * chunksPerPhase * 2
        val phase2End = chunkFrames * chunksPerPhase * 2 * 2
        // First chunk is full volume.
        assertEquals(10_000, rendered[0].toInt())
        // After the 10 ms ramp completes inside phase 2, samples are exact silence.
        assertEquals(0, rendered[phase2End - 1].toInt())
        // After unmuting at phase 3, samples return to full volume.
        assertEquals(10_000, rendered.last().toInt())
        // And the phase 1 -> phase 2 transition happened at the exact boundary (first sample of phase 2 < 10_000).
        assertTrue(rendered[phase1End].toInt() < 10_000)
    }

    @Test
    fun brokenOutputUnblocksProducerAndReportsOriginalFailure() {
        val attemptedWrite = CountDownLatch(1)
        val mayFail = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val cause = IllegalStateException("Output device disconnected")
        val caught = AtomicReference<Throwable?>()
        val line = FakeSourceDataLine(capacityBytes = 32) { _, _ ->
            attemptedWrite.countDown()
            check(mayFail.await(2, TimeUnit.SECONDS))
            throw cause
        }
        val output = BufferedAudioOutput(line, 2, OutputGainStage(44100, 2), { 1f }, ringFrames = 16, chunkFrames = 8)
        val block = ShortArray(1024) { 1234 }
        val producer = Thread {
            try {
                output.write(block, block.size)
            } catch (t: Throwable) {
                caught.set(t)
            } finally {
                finished.countDown()
            }
        }.apply { isDaemon = true; start() }
        try {
            assertTrue("Fake line must receive audio", attemptedWrite.await(2, TimeUnit.SECONDS))
            mayFail.countDown()
            assertTrue("Producer must not wait on a ring with no writer", finished.await(1, TimeUnit.SECONDS))
            assertEquals(cause, caught.get()?.cause)
            org.junit.Assert.assertThrows(java.io.IOException::class.java) { output.write(block, block.size) }
        } finally {
            mayFail.countDown()
            output.close(drain = false)
            producer.join(500)
        }
    }

    @Test
    fun flushClearsQueuedAudioAndUnblocksFullWriter() {
        val started = CountDownLatch(1)
        val line = FakeSourceDataLine(capacityBytes = 4096)
        val output = BufferedAudioOutput(
            line = line,
            channels = 2,
            outputGain = OutputGainStage(44100, 2),
            gainProvider = { 1f },
            ringFrames = 256,
            chunkFrames = 128,
        )
        output.setPaused(true)
        val block = ShortArray(256 * 2) { 1234 }
        output.write(block, block.size)
        assertEquals(block.size, output.queuedSamples())

        val writerDone = CountDownLatch(1)
        val producer = Thread {
            started.countDown()
            output.write(block, block.size)
            writerDone.countDown()
        }.apply { isDaemon = true; start() }

        assertTrue(started.await(1, TimeUnit.SECONDS))
        Thread.sleep(25)
        output.flush()
        assertTrue("flush() must unblock a producer waiting on a full ring", writerDone.await(1, TimeUnit.SECONDS))
        assertTrue(line.flushed)
        producer.join(500)
        output.close(drain = false)
        assertTrue(line.closed)
    }
}
