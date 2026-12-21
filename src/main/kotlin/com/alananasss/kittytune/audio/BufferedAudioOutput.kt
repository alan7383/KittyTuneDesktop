package com.alananasss.kittytune.audio

import java.io.IOException
import javax.sound.sampled.SourceDataLine

/**
 * Decouples the decode/DSP jitter cushion from the hardware [SourceDataLine] buffer so
 * [OutputGainStage] runs just milliseconds before audio reaches the speakers.
 *
 * The decode worker pushes pre-gain 16-bit PCM into a ~400 ms ring buffer (the cushion for a slow
 * CDN read or HLS segment), while a dedicated writer thread pulls small chunks, applies live
 * [gainProvider] via [outputGain], and feeds a ~186 ms [SourceDataLine].
 *
 * The line has to outlast any pause of the writer thread itself. In the Windows native image the
 * garbage collector stops every thread, and the line used to hold only ~46 ms: a longer pause
 * emptied it and played as a short gap every so often, whatever the format. Mute and unmute stay
 * instant anyway: when the gain goes between silent and audible, the line is flushed, so what it
 * held at the old gain is dropped instead of played (at most ~186 ms, which falls inside the
 * silence). Other volume changes reach the speakers with the line's delay.
 * Muting, unmuting, and volume changes therefore take effect within tens of milliseconds
 * without discarding or skipping samples, and without touching `FloatControl.Type.MASTER_GAIN`.
 */
internal class BufferedAudioOutput(
    private val line: SourceDataLine,
    private val channels: Int,
    private val outputGain: OutputGainStage,
    private val gainProvider: () -> Float,
    ringFrames: Int = DEFAULT_RING_FRAMES,
    chunkFrames: Int = DEFAULT_CHUNK_FRAMES,
) {
    private val lock = Object()
    private val ring = ShortArray(ringFrames.coerceAtLeast(chunkFrames) * channels)
    private val chunkSamples = chunkFrames * channels
    private val scratchShorts = ShortArray(chunkSamples)
    private val scratchBytes = ByteArray(chunkSamples * 2)

    private var readPos = 0
    private var writePos = 0
    private var bufferedSamples = 0
    @Volatile
    private var paused = false
    @Volatile
    private var flushGeneration = 0
    private var draining = false
    @Volatile
    private var aborted = false
    private var closed = false
    private var lineClosed = false
    private var terminalWriteFailure: Exception? = null // guarded by lock

    private val writerThread = Thread(::runWriter, "KittyTune-AudioWriter").apply {
        isDaemon = true
        priority = Thread.MAX_PRIORITY
        start()
    }

    /** Total PCM samples currently queued ahead of the speaker (ring + hardware line). */
    fun queuedSamples(): Int {
        val inRing = synchronized(lock) { bufferedSamples }
        val inLineBytes = runCatching { (line.bufferSize - line.available()).coerceAtLeast(0) }.getOrDefault(0)
        return inRing + inLineBytes / 2
    }

    fun setPaused(pause: Boolean) {
        synchronized(lock) {
            if (aborted || closed || paused == pause) return
            paused = pause
            lock.notifyAll()
        }
    }

    /** Drops queued pre-gain and hardware audio (e.g. on seek) without closing the line. */
    fun flush() {
        synchronized(lock) {
            flushGeneration++
            readPos = 0
            writePos = 0
            bufferedSamples = 0
            outputGain.reset()
            runCatching { line.flush() }
            lock.notifyAll()
        }
    }

    /**
     * Appends [count] interleaved pre-gain PCM samples from [samples], blocking only while the
     * ring buffer is full. Returns early on intentional close/abort or [shouldCancel].
     * A failed hardware writer wakes producers and reports the failure to the decoder.
     */
    fun write(samples: ShortArray, count: Int, shouldCancel: () -> Boolean = { false }) {
        val alignedCount = (count / channels) * channels
        var offset = 0
        while (offset < alignedCount) {
            if (shouldCancel()) return
            synchronized(lock) {
                if (shouldCancel()) return
                terminalWriteFailure?.let { throw IOException("Audio output stopped accepting samples", it) }
                if (aborted || draining || closed) return
                val free = ring.size - bufferedSamples
                if (free < channels) {
                    try {
                        lock.wait(10)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return
                    }
                    return@synchronized
                }
                val toCopy = (minOf(free, alignedCount - offset) / channels) * channels
                val firstPart = minOf(toCopy, ring.size - writePos)
                samples.copyInto(ring, destinationOffset = writePos, startIndex = offset, endIndex = offset + firstPart)
                val secondPart = toCopy - firstPart
                if (secondPart > 0) {
                    samples.copyInto(ring, destinationOffset = 0, startIndex = offset + firstPart, endIndex = offset + toCopy)
                }
                writePos = (writePos + toCopy) % ring.size
                bufferedSamples += toCopy
                offset += toCopy
                lock.notifyAll()
            }
        }
    }

    /** Finishes playing buffered samples (or discards when [drain] is false) and closes the line. */
    fun close(drain: Boolean = true) {
        val shouldJoin = synchronized(lock) {
            if (closed) return
            closed = true
            if (drain && !aborted) {
                draining = true
                paused = false
            } else {
                aborted = true
                flushGeneration++
                readPos = 0
                writePos = 0
                bufferedSamples = 0
            }
            lock.notifyAll()
            Thread.currentThread() !== writerThread
        }
        if (!drain) {
            runCatching { line.flush() }
            runCatching { line.stop() }
        }
        if (shouldJoin) {
            // Draining plays out whatever the ring still holds, up to RING_MS, before the line closes.
            runCatching { writerThread.join(if (drain) RING_MS + 1_500L else 100L) }
        }
        closeLineOnce(drain = false)
    }

    /** Silences the line immediately and hands the blocking `line.close()` to [lineCloser]. */
    fun silenceAndCloseAsync(lineCloser: AudioLineCloser) {
        val handOff = synchronized(lock) {
            aborted = true
            closed = true
            flushGeneration++
            readPos = 0
            writePos = 0
            bufferedSamples = 0
            lock.notifyAll()
            if (lineClosed) false else {
                lineClosed = true
                true
            }
        }
        // Flush/stop even if the writer is already inside line.drain(), so it unblocks immediately.
        runCatching { line.flush() }
        runCatching { line.stop() }
        if (handOff) {
            lineCloser.closeLater(line)
        }
    }

    private fun runWriter() {
        var shouldDrainLine = false
        var lastAudible: Boolean? = null
        try {
            while (true) {
                var stopLine = false
                var toRead = 0
                var gen = 0
                synchronized(lock) {
                    while (!aborted && (paused || (bufferedSamples < channels && !draining))) {
                        if (paused && line.isRunning) {
                            stopLine = true
                            break
                        }
                        try {
                            lock.wait(50)
                        } catch (_: InterruptedException) {
                            return
                        }
                    }
                    if (!stopLine) {
                        if (aborted) return
                        if (bufferedSamples < channels && draining) {
                            shouldDrainLine = true
                            return
                        }
                        gen = flushGeneration
                        toRead = (minOf(bufferedSamples, chunkSamples) / channels) * channels
                        val firstPart = minOf(toRead, ring.size - readPos)
                        ring.copyInto(scratchShorts, destinationOffset = 0, startIndex = readPos, endIndex = readPos + firstPart)
                        val secondPart = toRead - firstPart
                        if (secondPart > 0) {
                            ring.copyInto(scratchShorts, destinationOffset = firstPart, startIndex = 0, endIndex = secondPart)
                        }
                        readPos = (readPos + toRead) % ring.size
                        bufferedSamples -= toRead
                        lock.notifyAll()
                    }
                }

                if (stopLine) {
                    if (paused) runCatching { if (line.isRunning) line.stop() }
                    continue
                }

                if (!line.isRunning) {
                    runCatching { line.start() }
                }

                val frames = toRead / channels
                val targetGain = gainProvider()
                val audible = targetGain > 0f
                if (lastAudible != null && audible != lastAudible) {
                    // Muted or unmuted: what the line holds was rendered at the old gain.
                    runCatching { line.flush() }
                }
                lastAudible = audible
                val bytes = outputGain.renderChunk(
                    samples = scratchShorts,
                    sampleOffset = 0,
                    frames = frames,
                    targetGain = targetGain,
                    outBytes = scratchBytes,
                )
                if (aborted || gen != flushGeneration) continue
                try {
                    line.write(scratchBytes, 0, bytes)
                } catch (failure: Exception) {
                    synchronized(lock) {
                        if (!aborted && !closed) {
                            terminalWriteFailure = failure
                            aborted = true
                            bufferedSamples = 0
                            lock.notifyAll()
                        }
                    }
                    return
                }
            }
        } finally {
            closeLineOnce(drain = shouldDrainLine && !aborted)
        }
    }

    private fun closeLineOnce(drain: Boolean) {
        val own = synchronized(lock) {
            if (lineClosed) false else {
                lineClosed = true
                true
            }
        }
        if (!own) return
        if (drain) runCatching { line.drain() } else runCatching { line.flush() }
        runCatching { line.stop() }
        runCatching { line.close() }
    }

    companion object {
        /** How much decoded audio waits ahead of the line: covers a slow CDN read. */
        const val RING_MS = 400

        /** Pre-gain software ring buffer (~400 ms at 44.1 kHz). */
        const val DEFAULT_RING_FRAMES = 44100 * RING_MS / 1000

        /** Hardware line buffer (~186 ms at 44.1 kHz): outlasts a native-image GC pause of the writer thread. */
        const val HARDWARE_BUFFER_FRAMES = OutputGainStage.CHUNK_FRAMES * 16

        /** Chunk size fed through [OutputGainStage] per write (~5.8 ms at 44.1 kHz). */
        const val DEFAULT_CHUNK_FRAMES = 256
    }
}
