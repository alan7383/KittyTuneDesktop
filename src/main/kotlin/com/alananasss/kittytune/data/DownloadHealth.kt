package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.local.LocalTrack
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Which downloads cannot be played, so that playback stops insisting on them.
 *
 * A damaged file used to be tried again and again and then stopped the queue, although the same song plays
 * from its service. Once a download fails it is left aside for this session: the song is streamed, and the file
 * is downloaded again behind it.
 */
internal object DownloadHealth {
    private val broken = ConcurrentHashMap.newKeySet<Long>()
    private val repairs = ConcurrentHashMap.newKeySet<Long>()

    fun markBroken(trackId: Long) { broken.add(trackId) }

    fun isBroken(trackId: Long): Boolean = trackId in broken

    fun onDownloaded(trackId: Long) { broken.remove(trackId) }

    /** True the first time only: a download that comes out damaged twice is not fetched in a loop. */
    fun claimRepair(trackId: Long): Boolean = repairs.add(trackId)

    /** The saved audio of [track] when it can be played, else null: the song is then streamed. */
    fun playablePath(track: LocalTrack): String? {
        val path = track.localAudioPath
        if (path.isEmpty()) return null
        if (!track.isUserLocalMedia && isBroken(track.id)) return null
        if (path.startsWith("exo_cache://")) return path
        // Missing may only mean a disconnected drive: nothing is marked, the file can come back.
        return path.takeIf { File(it).let { file -> file.isFile && file.length() > 0L } }
    }
}
