package com.alananasss.kittytune.data.ambient

import com.alananasss.kittytune.audio.OutputGainStage
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.sound.sampled.SourceDataLine

internal interface AmbientPlayback : AutoCloseable {
    fun start()
    fun setVolume(volume: Float)
}

internal class StreamingAmbientPlayback(
    private val openSource: () -> AmbientPcm,
    private val openLine: () -> SourceDataLine,
    initialVolume: Float,
    private val onReady: () -> Unit = {},
) : AmbientPlayback {
    private val stopped = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val output = AtomicReference<SourceDataLine?>()
    @Volatile private var volume = initialVolume.coerceIn(0f, 1f)
    private val worker = Thread(::run, "ambient-audio").apply { isDaemon = true }

    override fun start() {
        if (!stopped.get() && started.compareAndSet(false, true)) worker.start()
    }

    @Synchronized override fun setVolume(volume: Float) {
        this.volume = volume.coerceIn(0f, 1f)
    }

    private fun run() {
        var line: SourceDataLine? = null
        try {
            if (stopped.get()) return
            val active = openLine()
            line = active
            output.set(active)
            if (stopped.get()) return
            // Scale PCM in software rather than via MASTER_GAIN: OpenJDK's DirectAudioDevice.nWrite
            // streams uninitialized/stale memory for gains in (0.99, 1.01) \ {1.0} on GraalVM Native Image.
            val gainStage = OutputGainStage(sampleRate = 44100, channels = 2)
            val buffer = ByteArray(8192)
            val scaled = ByteArray(OutputGainStage.CHUNK_FRAMES * 4)
            var ready = false
            while (!stopped.get()) {
                var loopBytes = 0L
                openSource().use { source ->
                    while (!stopped.get()) {
                        val size = source.read(buffer)
                        if (size < 0) break
                        check(size > 0 && size <= buffer.size && size % 4 == 0)
                        if (stopped.get()) break
                        if (!ready) {
                            runCatching(onReady)
                            if (stopped.get()) break
                            active.start()
                            ready = true
                        }
                        var pos = 0
                        while (pos < size && !stopped.get()) {
                            val chunkSize = minOf(scaled.size, size - pos)
                            val targetGain = OutputGainStage.linearGainFor(volume, 0f)
                            val bytes = gainStage.renderPcmBytes(buffer, pos, chunkSize, targetGain, scaled)
                            var offset = 0
                            while (offset < bytes && !stopped.get()) {
                                val count = active.write(scaled, offset, bytes - offset)
                                check(count > 0 || stopped.get()) { "Ambient output stopped accepting audio" }
                                offset += count
                            }
                            pos += chunkSize
                            loopBytes += offset
                        }
                    }
                }
                if (loopBytes == 0L) break
            }
        } catch (failure: Exception) {
            if (!stopped.get()) failure.printStackTrace()
        } finally {
            line?.let { active ->
                output.compareAndSet(active, null)
                runCatching { active.close() }
            }
        }
    }

    override fun close() {
        stopped.set(true)
        runCatching { output.getAndSet(null)?.close() }
        worker.interrupt()
    }
}
