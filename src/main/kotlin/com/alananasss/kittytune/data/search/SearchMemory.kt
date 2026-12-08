package com.alananasss.kittytune.data.search

import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.domain.Track
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What was opened from search, so the search page can offer the artist or the track itself next time instead of
 * the words typed to find it (issue #66): typing "kai angel" and opening the artist leaves the artist in the
 * recent list, one click from their page.
 */
object RecentVisits {

    enum class Kind { ARTIST, TRACK, PLAYLIST }

    /**
     * @param destination where an artist or a playlist opens, as `navigateToPlaylistId` takes it.
     * @param track the track itself, for a track, played straight from the list.
     */
    data class Visit(
        val kind: Kind,
        val key: String,
        val title: String,
        val subtitle: String?,
        val imageUrl: String?,
        val destination: String?,
        val track: Track?,
        val isVerified: Boolean,
        val at: Long,
    )

    private const val KEY = "recent_search_visits"
    private const val MAX_VISITS = 12

    private val gson = Gson()
    private val _visits = MutableStateFlow(load())
    val visits: StateFlow<List<Visit>> = _visits.asStateFlow()

    fun record(visit: Visit) {
        val updated = (listOf(visit) + _visits.value.filterNot { it.kind == visit.kind && it.key == visit.key })
            .take(MAX_VISITS)
        save(updated)
    }

    fun forget(visit: Visit) = save(_visits.value.filterNot { it.kind == visit.kind && it.key == visit.key })

    fun clear() = save(emptyList())

    private fun save(list: List<Visit>) {
        _visits.value = list
        Prefs.putString(KEY, gson.toJson(list))
    }

    private fun load(): List<Visit> = runCatching {
        val raw = Prefs.getString(KEY, null) ?: return emptyList()
        gson.fromJson<List<Visit>>(raw, object : TypeToken<List<Visit>>() {}.type).orEmpty()
    }.getOrDefault(emptyList())
}

/**
 * Which artist the listener picked for a query, to put them first next time (issue #66). When the best result
 * for "kai angel" is a copy and the listener keeps opening the real one, the real one becomes the best result.
 */
object SearchPicks {

    private const val KEY = "search_artist_picks"
    private const val MAX_QUERIES = 200

    private val gson = Gson()
    private var picks: LinkedHashMap<String, MutableMap<String, Int>> = load()

    @Synchronized
    fun record(query: String, artistId: Long) {
        if (artistId == 0L) return
        recordKey(query, artistId.toString())
    }

    /** Records that the listener picked an entity (artist, track, album or playlist) for [query]. */
    @Synchronized
    fun recordKey(query: String, entityKey: String) {
        val key = normalize(query)
        val cleanEntity = entityKey.trim()
        if (key.isEmpty() || cleanEntity.isEmpty()) return
        val counts = picks.remove(key) ?: mutableMapOf()
        counts[cleanEntity] = (counts[cleanEntity] ?: 0) + 1
        picks[key] = counts
        while (picks.size > MAX_QUERIES) picks.remove(picks.keys.first())
        Prefs.putString(KEY, gson.toJson(picks))
    }

    /** How many times [artistId] was picked for [query]. */
    @Synchronized
    fun timesPicked(query: String, artistId: Long): Int =
        timesPickedKey(query, artistId.toString())

    /** How many times [entityKey] was picked for [query]. */
    @Synchronized
    fun timesPickedKey(query: String, entityKey: String): Int =
        picks[normalize(query)]?.get(entityKey.trim()) ?: 0

    private fun normalize(query: String) = query.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun load(): LinkedHashMap<String, MutableMap<String, Int>> = runCatching {
        val raw = Prefs.getString(KEY, null) ?: return LinkedHashMap()
        gson.fromJson<LinkedHashMap<String, MutableMap<String, Int>>>(
            raw,
            object : TypeToken<LinkedHashMap<String, MutableMap<String, Int>>>() {}.type,
        ) ?: LinkedHashMap()
    }.getOrDefault(LinkedHashMap())
}
