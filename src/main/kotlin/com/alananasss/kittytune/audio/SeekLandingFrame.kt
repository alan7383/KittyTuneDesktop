package com.alananasss.kittytune.audio

/**
 * One decoder thread owns this slot. A seek may read its target frame ahead of playback.
 * Keep it without touching its samples until the old DSP/output timeline has been flushed,
 * the seek has won, and playback actually wants the next frame. Never grab again first:
 * JavaCV can reuse the previous frame and its native sample buffers.
 */
internal class SeekLandingFrame<T : Any> {
    private var frame: T? = null

    fun clear() { frame = null }

    inline fun commit(candidate: T?, isCurrent: () -> Boolean): Boolean {
        frame = null
        if (!isCurrent()) return false
        frame = candidate
        return true
    }

    inline fun next(read: () -> T?): T? {
        val pending = frame ?: return read()
        frame = null
        return pending
    }
}
