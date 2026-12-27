package com.alananasss.kittytune.data.local

import com.alananasss.kittytune.domain.Track
import com.google.gson.Gson
import java.sql.ResultSet

/**
 * The liked-tracks library, one row per like (RAM, issue #33).
 *
 * The library used to be persisted as a single JSON string of the whole [List] of tracks, stored
 * inside the preferences map. That map is resident for the process lifetime, so the string was
 * too — several megabytes for a few thousand likes, on top of the [Track] objects the UI state
 * already holds, and every save rebuilt it from scratch and re-encoded the whole preferences file
 * around it. Here each like is one row: the write is a transaction over rows, the read is a scan
 * of rows, and the only full-size copy of the library in RAM is the one the UI needs.
 *
 * [Track.likedAt] lives in the JSON as part of the track, and again as a column purely so the
 * library comes back out newest-first — the order every reader of the state flow has always been
 * given. The two are written together and only the JSON is ever read back into a [Track], so
 * there is no second source of truth to drift.
 */
class LikeDao(private val db: AppDatabase) {

    private val gson = com.alananasss.kittytune.core.SharedStrings.gson

    /**
     * The whole library, newest like first.
     *
     * A row that will not parse costs that row, not the library: the same rule the sync log and
     * every other table here follow, because one unreadable entry is never a reason to drop the
     * user's favourites on the floor.
     */
    suspend fun loadAll(): List<Track> {
        // Each row is parsed and shared as it is read: collecting every JSON text first, then every track with its
        // own copy of everything, made the start of the app peak at several times what the library weighs.
        val pool = com.alananasss.kittytune.domain.TrackCompaction.Pool()
        val rows = db.query(
            "SELECT trackJson FROM liked_tracks ORDER BY likedAt DESC",
            mapper = { rs: ResultSet ->
                runCatching { gson.fromJson(rs.getString("trackJson"), Track::class.java)?.let(pool::share) }.getOrNull()
            },
        )
        val tracks = rows.filterNotNull()
        // An unreadable row is not in the list, so it is only certain to go with a complete rewrite.
        stored = tracks.takeIf { it.size == rows.size }
        return tracks
    }

    /** What the table holds, as the tracks it was read into or written from; null when that is not known. */
    @Volatile
    private var stored: List<Track>? = null

    /**
     * Whether [track] says nothing new about what is stored as [before].
     *
     * Play, like and follower counts are left out: they move by themselves on most tracks every day, the server
     * sends them again at every start, and counting them rewrote the whole library each time for a number.
     */
    private fun isStored(before: Track?, track: Track): Boolean =
        before === track || before != null && before.withoutCounts() == track.withoutCounts()

    private fun Track.withoutCounts() = copy(
        playbackCount = 0, likesCount = 0, repostsCount = 0, commentCount = 0,
        user = user?.copy(followersCount = 0, followingsCount = 0, trackCount = 0, playlistCount = 0),
    )

    /**
     * Makes the table hold exactly [tracks], atomically, writing only the rows that differ.
     *
     * A DELETE and the inserts share one transaction, so a crash mid-save leaves the previous
     * library in place rather than an empty table — the library is a projection of the UI state,
     * and the state is what it is at save time, all of it or none of it.
     */
    suspend fun replaceAll(tracks: List<Track>) {
        val before = stored?.associateBy { it.id }
        val changed = if (before == null) tracks else tracks.filterNot { isStored(before[it.id], it) }
        val removed = before?.let { known -> known.keys - tracks.mapTo(HashSet()) { it.id } }.orEmpty()
        if (before != null && changed.isEmpty() && removed.isEmpty()) {
            stored = tracks
            return
        }
        stored = null // Unknown until the transaction is through: a failed one rewrites everything next time.
        db.execTransaction {
            val conn = db.raw()
            if (before == null) {
                conn.createStatement().use { it.executeUpdate("DELETE FROM liked_tracks") }
            } else if (removed.isNotEmpty()) {
                conn.prepareStatement("DELETE FROM liked_tracks WHERE trackId = ?").use { ps ->
                    for (id in removed) { ps.setLong(1, id); ps.addBatch() }
                    ps.executeBatch()
                }
            }
            if (changed.isEmpty()) return@execTransaction
            conn.prepareStatement(
                "INSERT OR REPLACE INTO liked_tracks(trackId, likedAt, trackJson) VALUES(?,?,?)"
            ).use { ps ->
                for (track in changed) {
                    ps.setLong(1, track.id)
                    ps.setLong(2, track.likedAt ?: 0L)
                    ps.setString(3, gson.toJson(track))
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
        stored = tracks
    }

    /** Logout: the table goes with the session, so the next login starts clean. */
    suspend fun clear() {
        stored = null
        db.exec("DELETE FROM liked_tracks")
    }
}
