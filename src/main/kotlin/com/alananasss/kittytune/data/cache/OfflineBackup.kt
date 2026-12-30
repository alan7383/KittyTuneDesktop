package com.alananasss.kittytune.data.cache

import com.alananasss.kittytune.core.AtomicFiles
import com.alananasss.kittytune.data.BlockManager
import com.alananasss.kittytune.data.HistoryRepository
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.StreamResolver
import com.alananasss.kittytune.data.local.HistoryItem
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.utils.Logger
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Which songs the audio cache still holds, for the home page when the network is down.
 *
 * The cache names its files after a hash, so the songs behind them are written beside it as they are stored.
 * Files kept before this list existed are recognised from the likes and the history.
 */
object OfflineBackup {
    private val gson = Gson()
    private val listType = object : TypeToken<Map<String, Track>>() {}.type
    private val file: File get() = File(AudioCache.dir.parentFile, "heard.json")

    @Synchronized
    internal fun remember(track: Track) {
        val name = AudioCache.nameOf(track)
        val known = read()
        if (known[name]?.title == track.title && known[name]?.artworkUrl == track.artworkUrl) return
        val held = AudioCache.held()
        // The stream addresses expire and the text is long: neither is of use here.
        val kept = known.filterKeys { it in held } + (name to track.copy(media = null, description = null))
        val partial = File(file.path + ".part")
        runCatching {
            partial.writeText(gson.toJson(kept, listType))
            AtomicFiles.replace(partial, file)
        }.onFailure { Logger.w("OfflineBackup", "Could not write the list of cached songs: ${it.message}") }
    }

    @Synchronized
    private fun read(): Map<String, Track> =
        runCatching { gson.fromJson<Map<String, Track>>(file.readText(), listType) }.getOrNull().orEmpty()

    /** The songs that play without a network though they were never downloaded, last heard first. */
    suspend fun tracks(): List<Track> = withContext(Dispatchers.IO) {
        if (!AudioCache.isEnabled) return@withContext emptyList()
        val held = AudioCache.held()
        if (held.isEmpty()) return@withContext emptyList()
        val history = runCatching { HistoryRepository.getHistory().first() }.getOrNull().orEmpty()
            .filter { it.type == "TRACK" }.map { it.asTrack() }
        BlockManager.filterBlocked(match(held, read(), LikeRepository.likedTracks.value + history))
    }

    internal fun match(held: Map<String, File>, known: Map<String, Track>, others: List<Track>): List<Track> {
        val byName = HashMap<String, Track>()
        others.forEach { byName.putIfAbsent(AudioCache.nameOf(it), it) }
        return held.entries.sortedByDescending { it.value.lastModified() }.mapNotNull { (name, file) ->
            (known[name] ?: byName[name])?.takeUnless { StreamResolver.isRestricted(it) && file.length() < 1_000_000L }
        }
    }

    private fun HistoryItem.asTrack() = Track(
        id = numericId, title = title, artworkUrl = imageUrl, durationMs = null,
        user = User(0L, subtitle, null), source = source, permalinkUrl = originalUrl,
    )
}
