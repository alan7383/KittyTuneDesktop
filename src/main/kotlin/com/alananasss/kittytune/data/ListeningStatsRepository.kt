package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.BoundedCache
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.ListeningStatsEvent
import com.alananasss.kittytune.data.local.StatsMonth
import com.alananasss.kittytune.data.local.StatsSnapshot
import com.alananasss.kittytune.data.local.TopArtistResult
import com.alananasss.kittytune.data.local.TopTrackResult
import com.alananasss.kittytune.data.sync.ListenPayload
import com.alananasss.kittytune.data.sync.SyncKinds
import com.alananasss.kittytune.data.sync.SyncLog
import com.alananasss.kittytune.data.sync.SyncScheduler
import com.alananasss.kittytune.domain.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Listening statistics: recording them, reading them back, and keeping the two devices' numbers equal.
 *
 * Two things here are load-bearing beyond the obvious.
 *
 * **A listen is written to the sync log first, and the log's event id becomes the row's identity.** The
 * log is the record of what happened; the table is what this device shows. Numbering the row with the
 * event means the same listen can never appear twice, whichever device it reaches and however many
 * times: the insert is `INSERT OR IGNORE` on a unique id (issue #33).
 *
 * **Reads are memoised against [revision].** Every aggregate is a pure function of the table, so a
 * repeat of the same question between two writes has one answer, and the statistics screen asks the
 * same questions every time it opens. Nothing is invalidated by a timer — only by a write — so the cache
 * cannot go stale, and a screen that was slow enough to look broken now opens instantly the second time.
 */
object ListeningStatsRepository {
    private val dao get() = AppDatabase.downloadDao
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Bumped whenever the table changes, by a listen here or a listen merged from another device.
     *
     * Screens collect it instead of polling, which is what makes a sync that lands while the statistics
     * are open show up rather than waiting for the next visit.
     */
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision

    /**
     * Bounded, because one of the callers keys on "a week ago" computed from the clock — a key that is
     * different every time it is asked. Unbounded, the map would hold an entry per recomposition between
     * two writes; forty is far more than the screens ask for at once.
     */
    private val cache = BoundedCache<String, Cached>(40)

    private data class Cached(val revision: Long, val value: Any?)

    fun init() {
        // Database initialized globally.
    }

    /** Called after anything that changes the table, from either side. */
    fun onStatsChanged() {
        cache.clear()
        _revision.update { it + 1 }
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> memo(key: String, compute: suspend () -> T): T {
        val current = _revision.value
        cache[key]?.let { if (it.revision == current) return it.value as T }
        val value = compute()
        // Recorded against the revision the work started from: a write that landed while we were
        // computing must not have its result attributed to the newer state.
        cache[key] = Cached(current, value)
        return value
    }

    /**
     * Records a finished listen, on this device and in the log the other devices read.
     *
     * @param furthestPositionMs how far playback reached, which is what completion is judged on.
     * @param blocking wait for the write instead of launching it. Only for the shutdown hook, which
     *   must not return before the row is on disk — the process is about to end (issue #33).
     */
    fun recordEvent(
        track: Track,
        eventType: String,
        listenDurationMs: Long = 0,
        furthestPositionMs: Long = 0,
        blocking: Boolean = false,
    ) {
        val write: suspend () -> Unit = {
            val timestamp = System.currentTimeMillis()
            val effectiveArtist = track.displayArtist.ifBlank { track.user?.username.orEmpty() }.ifBlank { "Unknown" }
            val primaryArtist = track.artists?.firstOrNull()
            val payload = ListenPayload(
                trackId = track.id,
                trackTitle = track.title ?: "Unknown",
                artistName = effectiveArtist,
                artistId = track.user?.id,
                artistPermalink = primaryArtist?.id ?: track.user?.permalinkUrl,
                artistAvatarUrl = primaryArtist?.avatarUrl ?: track.user?.avatarUrl,
                artworkUrl = track.fullResArtwork,
                source = track.source ?: "soundcloud",
                eventType = eventType,
                listenDurationMs = listenDurationMs,
                trackDurationMs = track.durationMs ?: 0L,
                furthestPositionMs = furthestPositionMs,
                genre = track.genre?.trim()?.takeIf { it.isNotEmpty() },
            )

            // The log first, so the row can carry the event's id and be immune to being applied twice.
            // A log that cannot be written is not a reason to lose the listen, so the id is simply
            // absent in that case and the row goes in unnumbered.
            val shareListens = com.alananasss.kittytune.data.local.PlayerPreferences().getSyncListensEnabled()
            val eventId = if (!shareListens) null else runCatching {
                SyncLog.append(kind = SyncKinds.LISTEN, payload = payload, timestampMs = timestamp).id
            }.getOrNull()

            dao.insertStatsEvent(
                ListeningStatsEvent(
                    trackId = payload.trackId,
                    trackTitle = payload.trackTitle,
                    artistName = payload.artistName,
                    artistId = payload.artistId,
                    artistPermalink = payload.artistPermalink,
                    artistAvatarUrl = payload.artistAvatarUrl,
                    artworkUrl = payload.artworkUrl.orEmpty(),
                    source = payload.source,
                    eventType = payload.eventType,
                    listenDurationMs = payload.listenDurationMs,
                    trackDurationMs = payload.trackDurationMs,
                    timestamp = timestamp,
                    furthestPositionMs = payload.furthestPositionMs,
                    syncEventId = eventId,
                    genre = payload.genre,
                )
            )
            onStatsChanged()
            // The other devices should not have to wait for the next heartbeat to hear about this.
            // Debounced and coalesced inside the scheduler, so a shuffled album does not become
            // fifteen exchanges (issue #33).
            if (!blocking && shareListens) SyncScheduler.requestSync("listen recorded")
        }

        if (blocking) {
            kotlinx.coroutines.runBlocking { write() }
        } else {
            scope.launch { write() }
        }
    }

    /** Every headline number for a span, in one query and cached until the table changes. */
    suspend fun getSnapshot(since: Long, until: Long? = null): StatsSnapshot =
        memo("snapshot:$since:$until") { dao.getStatsSnapshot(since, until) }

    /** Which calendar months hold listens, newest first. */
    suspend fun getMonths(): List<StatsMonth> = memo("months") { dao.getStatsMonths() }

    suspend fun getTopTracks(since: Long, limit: Int = 10): List<TopTrackResult> =
        memo("topTracks:$since:$limit") { dao.getTopTracksAfter(since, limit) }

    suspend fun getTopArtists(since: Long, limit: Int = 10): List<TopArtistResult> =
        memo("topArtists:$since:$limit") { dao.getTopArtistsAfter(since, limit) }

    suspend fun getTopTracksBetween(since: Long, until: Long, limit: Int = 1): List<TopTrackResult> =
        memo("topTracksIn:$since:$until:$limit") { dao.getTopTracksBetween(since, until, limit) }

    suspend fun getTopArtistsBetween(since: Long, until: Long, limit: Int = 1): List<TopArtistResult> =
        memo("topArtistsIn:$since:$until:$limit") { dao.getTopArtistsBetween(since, until, limit) }

    suspend fun getTotalListenTime(since: Long): Long = getSnapshot(since).totalListenMs
    /** Listening time inside a closed range, for comparing a span against the one before it. */
    suspend fun getTotalListenTime(since: Long, until: Long): Long =
        memo("totalBetween:$since:$until") { dao.getTotalListenTimeBetween(since, until) }
    /** Rows between [since] and [until], newest first, capped at [limit]. */
    suspend fun getRecentEventsBetween(since: Long, until: Long, limit: Int): List<com.alananasss.kittytune.data.local.ListeningStatsEvent> =
        dao.getRecentEventsBetween(since, until, limit)
    suspend fun getTotalEvents(since: Long): Int = getSnapshot(since).rows
    suspend fun getUniqueTracks(since: Long): Int = getSnapshot(since).uniqueTracks
    suspend fun getUniqueArtists(since: Long): Int = getSnapshot(since).uniqueArtists
    suspend fun getEventCount(type: String, since: Long): Int = dao.getEventCountByType(type, since)

    /** (times played through, times skipped early) for one track over the last 90 days, for the pet's hints. */
    suspend fun trackHabit(trackId: Long): Pair<Int, Int> =
        dao.getTrackHabit(trackId, System.currentTimeMillis() - 90L * 24 * 3_600_000)
    suspend fun getEvents(since: Long): List<ListeningStatsEvent> = dao.getEventsAfter(since)

    /** Artists heard before [before], lower-cased and split, for the recaps' "new this period" counts. */
    suspend fun getArtistNamesBefore(before: Long): Set<String> = memo("artistsBefore:$before") {
        dao.getArtistNamesBefore(before)
            .flatMap { raw -> com.alananasss.kittytune.data.local.DownloadDao.splitArtistNames(raw).ifEmpty { listOf(raw) } }
            .mapTo(HashSet()) { it.lowercase() }
    }

    /** Track ids heard before [before]. */
    suspend fun getTrackIdsBefore(before: Long): Set<Long> = memo("tracksBefore:$before") {
        dao.getTrackIdsBefore(before).toHashSet()
    }

    /** When the first listen was recorded, or null with none. */
    suspend fun getOldestEventAt(): Long? = memo("oldest") { dao.getOldestEventTimestamp() }

    /**
     * Fills in the genre of listens recorded before genres were kept.
     *
     * Only the tracks a recap is about are asked for, through [fetch] (track id → genre), so opening
     * a recap costs one request rather than one per listen. Tracks the service has no genre for are
     * simply left as they were.
     */
    suspend fun backfillGenres(trackIds: Collection<Long>, fetch: suspend (List<Long>) -> Map<Long, String>): Boolean {
        if (trackIds.isEmpty()) return false
        val found = runCatching { fetch(trackIds.distinct()) }.getOrDefault(emptyMap())
            .filterValues { it.isNotBlank() }
        if (found.isEmpty()) return false
        found.forEach { (id, genre) -> dao.setGenreForTrack(id, genre.trim()) }
        onStatsChanged()
        return true
    }

    fun clearStats() {
        scope.launch {
            com.alananasss.kittytune.data.sync.SyncApply.withListenGate {
                com.alananasss.kittytune.data.sync.SyncLog.clearListens()
                dao.clearStats()
            }
            onStatsChanged()
        }
    }
}
