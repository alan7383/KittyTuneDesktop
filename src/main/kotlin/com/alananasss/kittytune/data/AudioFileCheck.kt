package com.alananasss.kittytune.data

import java.io.File

/** Whether an audio file is whole and can be read. */
internal object AudioFileCheck {
    /** Opens [file] and decodes its first samples. */
    fun canPlay(file: File): Boolean = file.length() > 0L && runCatching {
        org.bytedeco.javacv.FFmpegFrameGrabber(file.absolutePath).use { grabber ->
            grabber.start()
            grabber.grabSamples() != null
        }
    }.getOrDefault(false)

    /** Whether audio that ended at [endedAtMs] stopped well before its [lengthMs]. An unknown length never says so. */
    fun isCutShort(endedAtMs: Long, lengthMs: Long): Boolean =
        lengthMs > 0L && lengthMs - endedAtMs > maxOf(5_000L, lengthMs / 10)

    /**
     * Whether a local file that ran out at [endedAtMs] is damaged rather than finished.
     *
     * The length in the file alone is not enough: for an MP3 without a header it is a guess from the bitrate, often
     * too long, and the song was then taken for a broken one at its very end. The length its service gives
     * ([expectedMs]) must agree. Null when there is none; negative for the user's own files, which end where they end.
     */
    fun endedTooEarly(endedAtMs: Long, fileLengthMs: Long, expectedMs: Long?): Boolean = when {
        expectedMs != null && expectedMs < 0L -> false
        !isCutShort(endedAtMs, fileLengthMs) -> false
        else -> expectedMs == null || expectedMs == 0L || isCutShort(endedAtMs, expectedMs)
    }
}
