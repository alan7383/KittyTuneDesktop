package com.alananasss.kittytune.audio

import javax.sound.sampled.SourceDataLine

/**
 * Decouples the decode/DSP jitter cushion from the hardware [SourceDataLine] buffer so
 * [OutputGainStage] runs just milliseconds before audio reaches the speakers.
 *
 * The decode worker pushes pre-gain 16-bit PCM into a ~400 ms ring buffer (preserving full
 * tolerance for slow CDN/FFmpeg bursts), while a dedicated writer thread pulls small chunks,
 * applies live [gainProvider] via [outputGain], and feeds a short (~46 ms) [SourceDataLine].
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
     * ring buffer is full. Returns early if closed/aborted or [shouldCancel] turns true.
     */
    fun write(samples: ShortArray, count: Int, shouldCancel: () -> Boolean = { false }) {
        val alignedCount = (count / channels) * channels
        var offset = 0
        while (offset < alignedCount) {
            if (shouldCancel()) return
            synchronized(lock) {
                if (aborted || draining || closed || shouldCancel()) return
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
            runCatching { writerThread.join(if (drain) 1_500L else 100L) }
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
                val bytes = outputGain.renderChunk(
                    samples = scratchShorts,
                    sampleOffset = 0,
                    frames = frames,
                    targetGain = gainProvider(),
                    outBytes = scratchBytes,
                )
                if (aborted || gen != flushGeneration) continue
                try {
                    line.write(scratchBytes, 0, bytes)
                } catch (_: Exception) {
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
        /** Pre-gain software ring buffer (~400 ms at 44.1 kHz) preserving the CDN jitter cushion. */
        const val DEFAULT_RING_FRAMES = 44100 * 400 / 1000

        /** Hardware line buffer (~46 ms at 44.1 kHz): short enough for snappy mute/volume, safe against timer ticks. */
        const val HARDWARE_BUFFER_FRAMES = OutputGainStage.CHUNK_FRAMES * 4

        /** Chunk size fed through [OutputGainStage] per write (~5.8 ms at 44.1 kHz). */
        const val DEFAULT_CHUNK_FRAMES = 256
    }
}
