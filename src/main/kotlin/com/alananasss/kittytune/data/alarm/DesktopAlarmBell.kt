package com.alananasss.kittytune.data.alarm

import com.alananasss.kittytune.audio.openPlaybackLine
import com.alananasss.kittytune.utils.Logger
import javax.sound.sampled.AudioFormat
import kotlin.concurrent.thread

/** Loops [AlarmChime] on a line of its own, whatever state the player is in. */
internal class DesktopAlarmBell : AlarmBell {
    @Volatile private var ringing = false
    @Volatile private var level = 1f

    override fun setLevel(level: Float) { this.level = level.coerceIn(0f, 1f) }

    override fun start() {
        if (ringing) return
        ringing = true
        thread(name = "KittyTune Alarm", isDaemon = true) {
            // The output can vanish while it rings (headphones unplugged): open another one and go on.
            while (ringing) {
                runCatching { play() }.onFailure {
                    Logger.w("AlarmBell", "Alarm sound interrupted: $it")
                    Thread.sleep(1_000)
                }
            }
        }
    }

    override fun stop() { ringing = false }

    private fun play() {
        val pcm = AlarmChime.pcm
        val line = openPlaybackLine(AudioFormat(AlarmChime.SAMPLE_RATE.toFloat(), 16, 2, true, false), BUFFER_BYTES)
        try {
            val block = ByteArray(BLOCK_FRAMES * 4)
            var at = 0
            while (ringing) {
                val gain = level
                for (frame in 0 until BLOCK_FRAMES) {
                    val sample = (pcm[at] * gain).toInt()
                    at = (at + 1) % pcm.size
                    for (channel in 0..1) {
                        block[frame * 4 + channel * 2] = sample.toByte()
                        block[frame * 4 + channel * 2 + 1] = (sample shr 8).toByte()
                    }
                }
                check(line.write(block, 0, block.size) > 0) { "output closed" }
            }
            line.stop()
            line.flush()
        } finally {
            runCatching { line.close() }
        }
    }

    private companion object {
        const val BLOCK_FRAMES = 1_024
        const val BUFFER_BYTES = 32_768
    }
}
