package com.alananasss.kittytune.data.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import com.alananasss.kittytune.data.downloadFileUsable
import java.sql.ResultSet

/**
 * Desktop DownloadDao — same method signatures and SQL as the Room DAO,
 * implemented over the JDBC AppDatabase.
 */
class DownloadDao(private val db: AppDatabase) {

    // --- row mappers -----------------------------------------------------------------------
    private fun track(rs: ResultSet) = LocalTrack(
        id = rs.getLong("id"),
        title = rs.getString("title"),
        artist = rs.getString("artist"),
        artworkUrl = rs.getString("artworkUrl"),
        duration = rs.getLong("duration"),
        localAudioPath = rs.getString("localAudioPath"),
        localArtworkPath = rs.getString("localArtworkPath"),
        downloadedAt = rs.getLong("downloadedAt"),
        source = rs.getString("source"),
        permalinkUrl = rs.getString("permalinkUrl"),
    )

    private fun playlist(rs: ResultSet) = LocalPlaylist(
        id = rs.getLong("id"),
        title = rs.getString("title"),
        artist = rs.getString("artist"),
        artworkUrl = rs.getString("artworkUrl"),
        trackCount = rs.getInt("trackCount"),
        isUserCreated = rs.getInt("isUserCreated") == 1,
        localCoverPath = rs.getString("localCoverPath"),
        permalinkUrl = rs.getString("permalinkUrl"),
        isAlbum = rs.getInt("isAlbum") == 1,
        addedAt = rs.getLong("addedAt"),
        isDownloaded = runCatching { rs.getInt("isDownloaded") == 1 }.getOrDefault(false)
    )

    private fun ref(rs: ResultSet) = PlaylistTrackCrossRef(
        playlistId = rs.getLong("playlistId"),
        trackId = rs.getLong("trackId"),
        addedAt = rs.getLong("addedAt"),
    )

    private fun artist(rs: ResultSet) = LocalArtist(
        id = rs.getLong("id"),
        username = rs.getString("username"),
        avatarUrl = rs.getString("avatarUrl"),
        trackCount = rs.getInt("trackCount"),
        savedAt = rs.getLong("savedAt"),
    )

    private fun history(rs: ResultSet) = HistoryItem(
        id = rs.getString("id"),
        numericId = rs.getLong("numericId"),
        title = rs.getString("title"),
        subtitle = rs.getString("subtitle"),
        imageUrl = rs.getString("imageUrl"),
        type = rs.getString("type"),
        timestamp = rs.getLong("timestamp"),
        isVerified = rs.getInt("isVerified") == 1,
        source = rs.getString("source"),
        originalUrl = rs.getString("originalUrl"),
    )

    private fun topTrack(rs: ResultSet) = TopTrackResult(
        trackId = rs.getLong("trackId"),
        trackTitle = rs.getString("trackTitle"),
        artistName = rs.getString("artistName"),
        artworkUrl = rs.getString("artworkUrl"),
        source = rs.getString("source"),
        playCount = rs.getInt("playCount"),
        totalListenMs = rs.getLong("totalListenMs"),
    )

    private fun topArtist(rs: ResultSet) = TopArtistResult(
        artistName = rs.getString("artistName"),
        artworkUrl = rs.getString("artworkUrl"),
        artistId = rs.getLong("artistId").let { if (rs.wasNull()) null else it },
        artistPermalink = rs.getString("artistPermalink"),
        source = rs.getString("source"),
        playCount = rs.getInt("playCount"),
        totalListenMs = rs.getLong("totalListenMs"),
    )

    private fun statsEvent(rs: ResultSet) = ListeningStatsEvent(
        id = rs.getLong("id"),
        trackId = rs.getLong("trackId"),
        trackTitle = rs.getString("trackTitle"),
        artistName = rs.getString("artistName"),
        artistId = rs.getLong("artistId").let { if (rs.wasNull()) null else it },
        artistPermalink = rs.getString("artistPermalink"),
        artistAvatarUrl = rs.getString("artistAvatarUrl"),
        artworkUrl = rs.getString("artworkUrl"),
        source = rs.getString("source"),
        eventType = rs.getString("eventType"),
        listenDurationMs = rs.getLong("listenDurationMs"),
        trackDurationMs = rs.getLong("trackDurationMs"),
        timestamp = rs.getLong("timestamp"),
        furthestPositionMs = rs.getLong("furthestPositionMs"),
        syncEventId = rs.getString("syncEventId"),
        genre = rs.getString("genre"),
    )

    private fun trackTrim(rs: ResultSet) = TrackTrimRow(
        trackId = rs.getLong("trackId"),
        mode = rs.getString("mode"),
        segments = rs.getString("segments"),
        updatedAt = rs.getLong("updatedAt"),
    )

    private fun lyricsScrollSpeed(rs: ResultSet) = LyricsScrollSpeedRow(
        trackId = rs.getLong("trackId"),
        speed = rs.getFloat("speed"),
        updatedAt = rs.getLong("updatedAt"),
    )

    private fun lyricsOffset(rs: ResultSet) = LyricsOffsetRow(
        trackId = rs.getLong("trackId"),
        offsetMs = rs.getLong("offsetMs"),
        updatedAt = rs.getLong("updatedAt"),
        anchorMs = rs.getLong("anchorMs"),
        endAtMs = rs.getLong("endAtMs").takeUnless { rs.wasNull() },
        endOffsetMs = rs.getLong("endOffsetMs").takeUnless { rs.wasNull() },
    )

    private fun statsSnapshot(rs: ResultSet) = StatsSnapshot(
        totalListenMs = rs.getLong("totalListenMs"),
        rows = rs.getInt("rowCount"),
        plays = rs.getInt("plays"),
        completed = rs.getInt("completed"),
        skips = rs.getInt("skips"),
        uniqueTracks = rs.getInt("uniqueTracks"),
        uniqueArtists = rs.getInt("uniqueArtists"),
        replays = rs.getInt("replays"),
        loops = rs.getInt("loops"),
        firstAtMs = rs.getLong("firstAtMs").let { if (rs.wasNull()) null else it },
        lastAtMs = rs.getLong("lastAtMs").let { if (rs.wasNull()) null else it },
    )

    private fun statsMonth(rs: ResultSet) = StatsMonth(
        year = rs.getInt("y"),
        month = rs.getInt("m"),
        plays = rs.getInt("plays"),
    )

    // --- tracks ----------------------------------------------------------------------------
    suspend fun insertTrack(t: LocalTrack) = db.exec(
        "INSERT OR IGNORE INTO downloaded_tracks(id,title,artist,artworkUrl,duration,localAudioPath,localArtworkPath,downloadedAt,source,permalinkUrl) VALUES(?,?,?,?,?,?,?,?,?,?)",
        t.id, t.title, t.artist, t.artworkUrl, t.duration, t.localAudioPath, t.localArtworkPath, t.downloadedAt, t.source, t.permalinkUrl,
    )

    /**
     * One transaction for a whole batch of tracks, e.g. a local-library scan that found
     * hundreds of files. The per-track loop previously issued one commit per file (each
     * `exec` its own transaction and its own invalidation), so a 500-file scan was 500
     * commits and 500 invalidations waking every screen watching the database. `execBatch`
     * is one commit and one invalidation (issue #5-DB).
     */
    suspend fun insertTracks(tracks: List<LocalTrack>) {
        if (tracks.isEmpty()) return
        db.execBatch(
            "INSERT OR IGNORE INTO downloaded_tracks(id,title,artist,artworkUrl,duration,localAudioPath,localArtworkPath,downloadedAt,source,permalinkUrl) VALUES(?,?,?,?,?,?,?,?,?,?)",
            tracks.map {
                arrayOf<Any?>(it.id, it.title, it.artist, it.artworkUrl, it.duration, it.localAudioPath, it.localArtworkPath, it.downloadedAt, it.source, it.permalinkUrl)
            },
        )
    }

    suspend fun updateTrack(t: LocalTrack) = db.exec(
        "UPDATE downloaded_tracks SET title=?,artist=?,artworkUrl=?,duration=?,localAudioPath=?,localArtworkPath=?,downloadedAt=?,source=?,permalinkUrl=? WHERE id=?",
        t.title, t.artist, t.artworkUrl, t.duration, t.localAudioPath, t.localArtworkPath, t.downloadedAt, t.source, t.permalinkUrl, t.id,
    )

    suspend fun refreshImportedMetadata(tracks: List<LocalTrack>) {
        if (tracks.isEmpty()) return
        db.execTransactionInvalidating {
            val conn = db.raw()
            conn.prepareStatement(
                "UPDATE downloaded_tracks SET title=?,artist=?,duration=?,artworkUrl=?,localArtworkPath=? WHERE id=? AND localAudioPath=?",
            ).use { ps ->
                for (t in tracks) {
                    db.bind(ps, arrayOf<Any?>(t.title, t.artist, t.duration, t.artworkUrl, t.localArtworkPath, t.id, t.localAudioPath))
                    ps.addBatch()
                }
                ps.executeBatch()
            }
            conn.prepareStatement("DELETE FROM track_loudness WHERE trackId=?").use { ps ->
                for (t in tracks) {
                    db.bind(ps, arrayOf<Any?>(t.id))
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }

    suspend fun getTrack(trackId: Long): LocalTrack? =
        db.queryOne("SELECT * FROM downloaded_tracks WHERE id = ?", trackId, mapper = ::track)

    suspend fun deleteTrack(trackId: Long) =
        db.exec("DELETE FROM downloaded_tracks WHERE id = ?", trackId)

    suspend fun deleteAll() {
        db.exec("DELETE FROM downloaded_tracks")
        db.exec("DELETE FROM downloaded_playlists")
        db.exec("DELETE FROM playlist_track_cross_ref")
    }

    fun getAllTracks(): Flow<List<LocalTrack>> = db.observe {
        db.query("SELECT * FROM downloaded_tracks WHERE localAudioPath != '' ORDER BY downloadedAt DESC", mapper = ::track)
    }

    // Do not stat the whole library on unrelated DB invalidations. downloadedAt changes when a
    // missing file is downloaded again under the same name.
    fun getDownloadedTrackIds(): Flow<List<Long>> = flow {
        var previous: Map<Triple<Long, String, Long>, Boolean> = emptyMap()
        db.observe {
            db.query("SELECT id,localAudioPath,downloadedAt FROM downloaded_tracks WHERE localAudioPath != '' ORDER BY id") {
                Triple(it.getLong(1), it.getString(2), it.getLong(3))
            }
        }.distinctUntilChanged().collect { rows ->
            val next = HashMap<Triple<Long, String, Long>, Boolean>(rows.size)
            val available = ArrayList<Long>()
            for (row in rows) {
                val present = previous[row] ?: downloadFileUsable(row.second)
                next[row] = present
                if (present) available += row.first
            }
            previous = next
            emit(available)
        }
    }

    suspend fun availableDownloadIds(ids: Set<Long>): Set<Long> {
        val present = HashSet<Long>()
        for (chunk in ids.chunked(400)) {
            val marks = chunk.joinToString(",") { "?" }
            val rows = db.query("SELECT id,localAudioPath FROM downloaded_tracks WHERE id IN ($marks)", *chunk.toTypedArray()) {
                it.getLong(1) to it.getString(2)
            }
            rows.forEach { (id, path) -> if (downloadFileUsable(path)) present.add(id) }
        }
        return present
    }

    suspend fun getAllTracksList(): List<LocalTrack> =
        db.query("SELECT * FROM downloaded_tracks WHERE localAudioPath != '' ORDER BY downloadedAt DESC", mapper = ::track)

    suspend fun coverCandidates(after: Long): List<LocalTrack> = db.query(
        "SELECT * FROM downloaded_tracks WHERE id > ? AND substr(artworkUrl,1,4) <> 'http' ORDER BY id LIMIT 150",
        after, mapper = ::track,
    )

    suspend fun repairCover(t: LocalTrack, url: String) = db.exec(
        """UPDATE downloaded_tracks SET artworkUrl=? WHERE id=? AND artworkUrl=?
           AND localAudioPath=? AND localArtworkPath=? AND downloadedAt=?""",
        url, t.id, t.artworkUrl, t.localAudioPath, t.localArtworkPath, t.downloadedAt,
    )

    suspend fun getAllStoredTracksList(): List<LocalTrack> =
        db.query("SELECT * FROM downloaded_tracks", mapper = ::track)

    // --- playlists -------------------------------------------------------------------------
    suspend fun insertPlaylist(p: LocalPlaylist) = db.exec(
        "INSERT OR REPLACE INTO downloaded_playlists(id,title,artist,artworkUrl,trackCount,isUserCreated,localCoverPath,permalinkUrl,isAlbum,addedAt,isDownloaded) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
        p.id, p.title, p.artist, p.artworkUrl, p.trackCount, p.isUserCreated, p.localCoverPath, p.permalinkUrl, p.isAlbum, p.addedAt, if (p.isDownloaded) 1 else 0
    )

    suspend fun insertSyncedPlaylistIfMissing(p: LocalPlaylist) = db.exec(
        "INSERT OR IGNORE INTO downloaded_playlists(id,title,artist,artworkUrl,trackCount,isUserCreated,localCoverPath,permalinkUrl,isAlbum,addedAt,isDownloaded) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
        p.id, p.title, p.artist, p.artworkUrl, p.trackCount, p.isUserCreated, p.localCoverPath, p.permalinkUrl, p.isAlbum, p.addedAt, if (p.isDownloaded) 1 else 0
    )

    suspend fun cacheOnlinePlaylist(p: LocalPlaylist) = insertSyncedPlaylistIfMissing(p)

    suspend fun markPlaylistCreated(id: Long) = db.exec(
        "UPDATE downloaded_playlists SET isUserCreated = 1 WHERE id = ? AND isUserCreated = 0",
        id,
    )

    suspend fun getAllPlaylistIdsSync(): List<Long> =
        db.query("SELECT id FROM downloaded_playlists") { rs -> rs.getLong(1) }

    suspend fun hasDownloadedPlaylistTrack(playlistId: Long): Boolean = db.query(
        """SELECT 1 FROM playlist_track_cross_ref R
           INNER JOIN downloaded_tracks T ON T.id = R.trackId
           WHERE R.playlistId = ? AND T.localAudioPath != '' LIMIT 1""",
        playlistId,
    ) { _ -> true }.isNotEmpty()

    /** Batch-inserts playlists in one transaction (audit Phase 5 — used by BackupManager.restore). */
    suspend fun insertPlaylists(playlists: List<LocalPlaylist>) {
        if (playlists.isEmpty()) return
        db.execBatch(
            "INSERT OR REPLACE INTO downloaded_playlists(id,title,artist,artworkUrl,trackCount,isUserCreated,localCoverPath,permalinkUrl,isAlbum,addedAt,isDownloaded) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
            playlists.map { arrayOf<Any?>(it.id, it.title, it.artist, it.artworkUrl, it.trackCount, it.isUserCreated, it.localCoverPath, it.permalinkUrl, it.isAlbum, it.addedAt, if (it.isDownloaded) 1 else 0) },
        )
    }

    suspend fun updatePlaylist(p: LocalPlaylist) = db.exec(
        "UPDATE downloaded_playlists SET title=?,artist=?,artworkUrl=?,trackCount=?,isUserCreated=?,localCoverPath=?,permalinkUrl=?,isAlbum=?,addedAt=?,isDownloaded=? WHERE id=?",
        p.title, p.artist, p.artworkUrl, p.trackCount, p.isUserCreated, p.localCoverPath, p.permalinkUrl, p.isAlbum, p.addedAt, if (p.isDownloaded) 1 else 0, p.id
    )

    suspend fun addMembers(playlistId: Long, tracks: List<LocalTrack>, start: Long): List<Long> =
        db.execTransactionInvalidating {
            val inserted = ArrayList<Long>()
            val conn = db.raw()
            conn.prepareStatement(
                """INSERT OR IGNORE INTO downloaded_tracks
                   (id,title,artist,artworkUrl,duration,localAudioPath,localArtworkPath,downloadedAt,source,permalinkUrl)
                   VALUES(?,?,?,?,?,?,?,?,?,?)"""
            ).use { row ->
                conn.prepareStatement(
                    "INSERT OR IGNORE INTO playlist_track_cross_ref(playlistId,trackId,addedAt) VALUES(?,?,?)"
                ).use { ref ->
                    tracks.forEachIndexed { index, t ->
                        row.setLong(1, t.id)
                        row.setString(2, t.title)
                        row.setString(3, t.artist)
                        row.setString(4, t.artworkUrl)
                        row.setLong(5, t.duration)
                        row.setString(6, t.localAudioPath)
                        row.setString(7, t.localArtworkPath)
                        row.setLong(8, t.downloadedAt)
                        row.setString(9, t.source)
                        row.setString(10, t.permalinkUrl)
                        row.executeUpdate()
                        ref.setLong(1, playlistId)
                        ref.setLong(2, t.id)
                        ref.setLong(3, start + index)
                        if (ref.executeUpdate() == 1) inserted.add(t.id)
                    }
                }
            }
            inserted
        }

    suspend fun reorderMembers(playlistId: Long, ids: List<Long>, start: Long) {
        if (ids.isNotEmpty()) db.execBatch(
            "UPDATE playlist_track_cross_ref SET addedAt=? WHERE playlistId=? AND trackId=?",
            ids.mapIndexed { i, id -> arrayOf<Any?>(start + i, playlistId, id) },
        )
    }

    suspend fun playlistSize(playlistId: Long): Int = db.queryOne(
        "SELECT COUNT(*) FROM downloaded_tracks t JOIN playlist_track_cross_ref r ON r.trackId=t.id WHERE r.playlistId=?",
        playlistId,
    ) { it.getInt(1) } ?: 0

    suspend fun playlistIds(playlistId: Long): List<Long> = db.query(
        "SELECT t.id FROM downloaded_tracks t JOIN playlist_track_cross_ref r ON r.trackId=t.id WHERE r.playlistId=?",
        playlistId,
    ) { it.getLong(1) }

    suspend fun insertPlaylistTrackRef(r: PlaylistTrackCrossRef) = db.exec(
        "INSERT OR IGNORE INTO playlist_track_cross_ref(playlistId,trackId,addedAt) VALUES(?,?,?)",
        r.playlistId, r.trackId, r.addedAt,
    )

    /** Batch-inserts cross-refs in one transaction (audit Phase 5 — used by BackupManager.restore). */
    suspend fun insertPlaylistTrackRefs(refs: List<PlaylistTrackCrossRef>) {
        if (refs.isEmpty()) return
        db.execBatch(
            "INSERT OR IGNORE INTO playlist_track_cross_ref(playlistId,trackId,addedAt) VALUES(?,?,?)",
            refs.map { arrayOf<Any?>(it.playlistId, it.trackId, it.addedAt) },
        )
    }

    /** All cross-refs in one query — replaces the N+1+M pattern in BackupManager.createBackup (audit Phase 5). */
    suspend fun getAllRefs(): List<PlaylistTrackCrossRef> =
        db.query("SELECT * FROM playlist_track_cross_ref", mapper = ::ref)

    suspend fun updatePlaylistTrackRef(r: PlaylistTrackCrossRef) = db.exec(
        "UPDATE playlist_track_cross_ref SET addedAt=? WHERE playlistId=? AND trackId=?",
        r.addedAt, r.playlistId, r.trackId,
    )

    suspend fun getRef(playlistId: Long, trackId: Long): PlaylistTrackCrossRef? =
        db.queryOne("SELECT * FROM playlist_track_cross_ref WHERE playlistId = ? AND trackId = ?", playlistId, trackId, mapper = ::ref)

    suspend fun playlistsWithTrack(trackId: Long): List<Long> =
        db.query("SELECT playlistId FROM playlist_track_cross_ref WHERE trackId = ?", trackId) { it.getLong(1) }

    suspend fun deletePlaylist(playlistId: Long) =
        db.exec("DELETE FROM downloaded_playlists WHERE id = ?", playlistId)

    /** Checked in the statement itself: a download started meanwhile keeps its playlist. */
    suspend fun deleteLikedPlaylistCopy(playlistId: Long) = db.execTogether(
        """DELETE FROM downloaded_playlists WHERE id = ? AND id > 0 AND isUserCreated = 0 AND isDownloaded = 0
           AND (localCoverPath IS NULL OR localCoverPath = '')
           AND NOT EXISTS (SELECT 1 FROM playlist_track_cross_ref R INNER JOIN downloaded_tracks T ON T.id = R.trackId
                           WHERE R.playlistId = downloaded_playlists.id AND T.localAudioPath != '')""" to arrayOf<Any?>(playlistId),
        """DELETE FROM playlist_track_cross_ref WHERE playlistId = ?
           AND NOT EXISTS (SELECT 1 FROM downloaded_playlists P WHERE P.id = playlistId)""" to arrayOf<Any?>(playlistId),
    )

    suspend fun deletePlaylistRefs(playlistId: Long) =
        db.exec("DELETE FROM playlist_track_cross_ref WHERE playlistId = ?", playlistId)

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) =
        db.exec("DELETE FROM playlist_track_cross_ref WHERE playlistId = ? AND trackId = ?", playlistId, trackId)

    fun getAllPlaylists(): Flow<List<LocalPlaylist>> = db.observe {
        db.query("SELECT * FROM downloaded_playlists", mapper = ::playlist)
    }

    /** Local overrides for a library refresh, without loading every field of each playlist. */
    suspend fun getPlaylistCoverPaths(playlistIds: Collection<Long>): Map<Long, String?> = buildMap {
        for (batch in playlistIds.distinct().chunked(900)) {
            val placeholders = batch.joinToString(",") { "?" }
            val rows = db.query(
                "SELECT id, localCoverPath FROM downloaded_playlists WHERE id IN ($placeholders)",
                *batch.toTypedArray(),
            ) { row -> row.getLong(1) to row.getString(2) }
            putAll(rows)
        }
    }

    suspend fun setPlaylistDownloaded(playlistId: Long, isDownloaded: Boolean) =
        db.exec("UPDATE downloaded_playlists SET isDownloaded = ? WHERE id = ?", if (isDownloaded) 1 else 0, playlistId)

    fun getDownloadedPlaylists(): Flow<List<LocalPlaylist>> = db.observe {
        db.query("""
            SELECT * FROM downloaded_playlists P
            WHERE P.isDownloaded = 1 OR EXISTS (
                SELECT 1 FROM playlist_track_cross_ref R
                INNER JOIN downloaded_tracks T ON T.id = R.trackId
                WHERE R.playlistId = P.id AND T.localAudioPath != ''
            )
            ORDER BY P.addedAt DESC
        """, mapper = ::playlist)
    }

    suspend fun cleanEmptyDownloadedPlaylists() = db.exec("""
        UPDATE downloaded_playlists
        SET isDownloaded = 0
        WHERE isDownloaded = 1
          AND id NOT IN (
            SELECT DISTINCT R.playlistId
            FROM playlist_track_cross_ref R
            INNER JOIN downloaded_tracks T ON T.id = R.trackId
            WHERE T.localAudioPath != ''
          )
    """)

    suspend fun getDownloadedPlaylistRefCount(trackId: Long, excludePlaylistId: Long): Int =
        db.queryOne(
            """SELECT COUNT(*) FROM playlist_track_cross_ref R
               INNER JOIN downloaded_playlists P ON R.playlistId = P.id
               WHERE R.trackId = ? AND P.id != ? AND P.isDownloaded = 1""",
            trackId, excludePlaylistId
        ) { rs -> rs.getInt(1) } ?: 0

    fun getUserPlaylists(): Flow<List<LocalPlaylist>> = db.observe {
        db.query("SELECT * FROM downloaded_playlists WHERE isUserCreated = 1 OR id < 0", mapper = ::playlist)
    }

    suspend fun fixNegativeIdPlaylistsUserCreated() =
        db.exec("UPDATE downloaded_playlists SET isUserCreated = 1 WHERE id < 0")

    suspend fun updateHistoryItemImageUrl(itemId: String, newImageUrl: String) =
        db.exec("UPDATE play_history SET imageUrl = ? WHERE id = ?", newImageUrl, itemId)

    suspend fun getPlaylist(playlistId: Long): LocalPlaylist? =
        db.queryOne("SELECT * FROM downloaded_playlists WHERE id = ?", playlistId, mapper = ::playlist)

    fun getPlaylistFlow(playlistId: Long): Flow<LocalPlaylist?> = db.observe {
        db.queryOne("SELECT * FROM downloaded_playlists WHERE id = ?", playlistId, mapper = ::playlist)
    }

    suspend fun updatePlaylistTitle(playlistId: Long, newTitle: String) =
        db.exec("UPDATE downloaded_playlists SET title = ? WHERE id = ?", newTitle, playlistId)

    suspend fun getOrphanTracksList(): List<LocalTrack> = db.query(
        "SELECT * FROM downloaded_tracks WHERE localAudioPath != '' AND id NOT IN (SELECT trackId FROM playlist_track_cross_ref) ORDER BY downloadedAt DESC",
        mapper = ::track,
    )

    suspend fun cleanUnreferencedEmptyTracks() =
        db.exec("DELETE FROM downloaded_tracks WHERE localAudioPath = '' AND id NOT IN (SELECT trackId FROM playlist_track_cross_ref)")

    suspend fun deleteNonDownloadedOnlinePlaylists() =
        db.exec("DELETE FROM downloaded_playlists WHERE id > 0 AND isDownloaded = 0 AND (permalinkUrl IS NULL OR permalinkUrl NOT LIKE '%spotify%')")

    suspend fun getPlaylistRefCount(trackId: Long): Int =
        db.queryOne("SELECT COUNT(*) FROM playlist_track_cross_ref WHERE trackId = ?", trackId) { rs -> rs.getInt(1) } ?: 0

    fun getTracksForPlaylist(playlistId: Long): Flow<List<LocalTrack>> = db.observe {
        getTracksForPlaylistSync(playlistId)
    }

    suspend fun getTracksForPlaylistSync(playlistId: Long): List<LocalTrack> = db.query(
        """SELECT downloaded_tracks.* FROM downloaded_tracks
           INNER JOIN playlist_track_cross_ref ON downloaded_tracks.id = playlist_track_cross_ref.trackId
           WHERE playlist_track_cross_ref.playlistId = ?
           ORDER BY playlist_track_cross_ref.addedAt ASC""",
        playlistId, mapper = ::track,
    )

    /** playlistId -> when a song was last added to it or moved in it. */
    suspend fun getLastSongAddedAt(): Map<Long, Long> = db.query(
        "SELECT playlistId, MAX(addedAt) AS addedAt FROM playlist_track_cross_ref GROUP BY playlistId",
    ) { rs -> rs.getLong("playlistId") to rs.getLong("addedAt") }.toMap()

    /** trackId -> when it was added to the playlist (cross-ref timestamps). */
    suspend fun getAddedAtForPlaylist(playlistId: Long): Map<Long, Long> = db.query(
        "SELECT trackId, addedAt FROM playlist_track_cross_ref WHERE playlistId = ?",
        playlistId,
    ) { rs -> rs.getLong("trackId") to rs.getLong("addedAt") }.toMap()

    // --- artists ---------------------------------------------------------------------------
    suspend fun insertArtist(a: LocalArtist) = db.exec(
        "INSERT OR REPLACE INTO saved_artists(id,username,avatarUrl,trackCount,savedAt) VALUES(?,?,?,?,?)",
        a.id, a.username, a.avatarUrl, a.trackCount, a.savedAt,
    )

    suspend fun insertArtists(artists: List<LocalArtist>) {
        if (artists.isEmpty()) return
        // One transaction for the whole batch instead of one commit per row — the loop
        // previously issued N separate execs (N-1 silent + 1 invalidating), each its own
        // transaction and its own fsync. On a first sync that brought back a saved-artists
        // list of dozens of rows, that was dozens of commits and dozens of invalidations
        // waking every screen watching the database. execBatch is one commit, one
        // invalidation (issue #5-DB).
        db.execBatch(
            "INSERT OR REPLACE INTO saved_artists(id,username,avatarUrl,trackCount,savedAt) VALUES(?,?,?,?,?)",
            artists.map { arrayOf<Any?>(it.id, it.username, it.avatarUrl, it.trackCount, it.savedAt) },
        )
    }

    suspend fun deleteArtist(artistId: Long) =
        db.exec("DELETE FROM saved_artists WHERE id = ?", artistId)

    suspend fun getArtist(artistId: Long): LocalArtist? =
        db.queryOne("SELECT * FROM saved_artists WHERE id = ?", artistId, mapper = ::artist)

    fun getArtistFlow(artistId: Long): Flow<LocalArtist?> = db.observe {
        db.queryOne("SELECT * FROM saved_artists WHERE id = ?", artistId, mapper = ::artist)
    }

    fun getAllSavedArtists(): Flow<List<LocalArtist>> = db.observe {
        db.query("SELECT * FROM saved_artists ORDER BY savedAt DESC", mapper = ::artist)
    }

    // --- history ---------------------------------------------------------------------------
    /**
     * One insert + the cap that keeps play_history bounded, in one transaction.
     *
     * Without the cap the table grew unbounded — every screen that reads newest-first
     * (getHistory, getHistoryUnlimited) eventually dragged every old row out of disk on
     * every invalidate. The cap keeps the most recent 500 rows; older history is dropped
     * the moment row 501 lands. [execTogether] runs both statements as one commit so a
     * crash between them can't leave the table over the cap, and only one invalidation
     * fires, so observers recompute once instead of twice (issue #5-DB).
     */
    suspend fun insertHistory(item: HistoryItem) = db.execTogether(
        "INSERT OR REPLACE INTO play_history(id,numericId,title,subtitle,imageUrl,type,timestamp,isVerified,source,originalUrl) VALUES(?,?,?,?,?,?,?,?,?,?)" to
            arrayOf<Any?>(item.id, item.numericId, item.title, item.subtitle, item.imageUrl, item.type, item.timestamp, item.isVerified, item.source, item.originalUrl),
        // Cap at 500 rows: keep only the most recent. Without an ORDER BY the cap query would
        // still scan the whole table; the idx_play_history_ts index makes this an index range.
        "DELETE FROM play_history WHERE id NOT IN (SELECT id FROM play_history ORDER BY timestamp DESC LIMIT 500)" to emptyArray(),
    )

    fun getHistory(): Flow<List<HistoryItem>> = db.observe {
        db.query("SELECT * FROM play_history ORDER BY timestamp DESC LIMIT 20", mapper = ::history)
    }

    suspend fun getHistoryItemById(numericId: Long, id: String): HistoryItem? =
        db.queryOne("SELECT * FROM play_history WHERE numericId = ? OR id = ? LIMIT 1", numericId, id, mapper = ::history)

    suspend fun deleteHistoryItem(itemId: String) =
        db.exec("DELETE FROM play_history WHERE id = ?", itemId)

    suspend fun clearHistory() = db.exec("DELETE FROM play_history")

    suspend fun clearTracksHistory() = db.exec("DELETE FROM play_history WHERE type = 'TRACK'")

    suspend fun clearContextsHistory() = db.exec("DELETE FROM play_history WHERE type != 'TRACK'")

    suspend fun insertHistoryList(items: List<HistoryItem>) {
        if (items.isEmpty()) return
        // The loop previously called insertHistory(item) per row, and after the 500-row cap
        // landed each call was its own transaction that also re-ran the DELETE — N commits,
        // N cap scans, 2N invalidations. One execBatch is one commit, one invalidation, and
        // the cap is applied once at the end (issue #5-DB).
        db.execBatch(
            "INSERT OR REPLACE INTO play_history(id,numericId,title,subtitle,imageUrl,type,timestamp,isVerified,source,originalUrl) VALUES(?,?,?,?,?,?,?,?,?,?)",
            items.map {
                arrayOf<Any?>(it.id, it.numericId, it.title, it.subtitle, it.imageUrl, it.type, it.timestamp, it.isVerified, it.source, it.originalUrl)
            },
        )
        // Trim once for the whole batch: keeps the most recent 500 rows.
        db.exec("DELETE FROM play_history WHERE id NOT IN (SELECT id FROM play_history ORDER BY timestamp DESC LIMIT 500)")
    }

    fun getHistoryUnlimited(): Flow<List<HistoryItem>> = db.observe {
        db.query("SELECT * FROM play_history ORDER BY timestamp DESC", mapper = ::history)
    }

    // --- listening stats -------------------------------------------------------------------
    /**
     * Every listening aggregate asks the same question — was enough of this track heard? — instead of
     * asking how it ended (issue #33).
     *
     * The filter used to be `eventType IN ('PLAY_COMPLETE', 'MANUAL_REPLAY', 'REPEAT_ONE_LOOP')`, so a
     * track played to its last ten seconds and then skipped counted for nothing while one that ran out
     * on its own counted fully. Same listening, different statistics, depending on which button was
     * pressed: that is the "sometimes tracks just don't appear" report. The rule now lives in exactly
     * one place, [StatsSql], and is shared with the phone so both report the same numbers from the same
     * rows.
     */
    private val playRule = com.alananasss.kittytune.data.stats.StatsSql.COUNTS_AS_PLAY

    /**
     * `INSERT OR IGNORE`, keyed on the sync event id.
     *
     * Applying a synced listen twice is not merely unlikely, it is impossible: the id is unique, so the
     * second attempt is dropped by the database rather than by whatever bookkeeping happened to be
     * intact. Rows recorded on this device carry an id as well, which is what makes replaying our own
     * log safe too (issue #33).
     */
    suspend fun insertStatsEvent(e: ListeningStatsEvent) = db.exec(INSERT_STATS_EVENT, *statsRow(e))

    /** The sync events already in the statistics, by id. */
    suspend fun syncedStatsEventIds(): Set<String> =
        db.query(
            "SELECT syncEventId FROM listening_stats WHERE syncEventId IS NOT NULL",
            mapper = { it.getString(1) },
        ).toHashSet()

    /**
     * A whole batch in one transaction, for what arrives from another device.
     *
     * @return how many rows were actually new. The `OR IGNORE` means the answer is not the size of the
     *   batch, and the screen reports what it received rather than what it was offered (issue #33).
     */
    suspend fun insertStatsEvents(events: List<ListeningStatsEvent>): Int {
        if (events.isEmpty()) return 0
        return db.execBatch(INSERT_STATS_EVENT, events.map { statsRow(it) })
    }

    private fun statsRow(e: ListeningStatsEvent): Array<out Any?> = arrayOf<Any?>(
        e.trackId, e.trackTitle, e.artistName, e.artistId, e.artistPermalink, e.artistAvatarUrl,
        e.artworkUrl, e.source, e.eventType, e.listenDurationMs, e.trackDurationMs, e.timestamp,
        e.furthestPositionMs, e.syncEventId, e.genre,
    )

    /** Fills in a track's genre on the rows that lack one; rows that already have one keep it. */
    suspend fun setGenreForTrack(trackId: Long, genre: String) =
        db.exec("UPDATE listening_stats SET genre = ? WHERE trackId = ? AND genre IS NULL", genre, trackId)

    /** Artist names heard before [before], for the recaps' "new this period" counts. */
    suspend fun getArtistNamesBefore(before: Long): List<String> =
        db.query("SELECT DISTINCT artistName FROM listening_stats WHERE timestamp < ?", before) { it.getString(1) }

    /** Track ids heard before [before]. */
    suspend fun getTrackIdsBefore(before: Long): List<Long> =
        db.query("SELECT DISTINCT trackId FROM listening_stats WHERE timestamp < ?", before) { it.getLong(1) }

    /**
     * Every number the statistics header shows, in one query (issue #33).
     *
     * This replaces nine separate scalar queries. Nine round trips each rescanning the same rows is
     * what made the screen take seconds to open, and it got worse with every listen — and worse again
     * once a second device's history started landing in the same table. One pass over one index range
     * produces all of it, because every one of those numbers is a different `SUM` over the same rows.
     *
     * @param until exclusive upper bound, or null for "up to now".
     */
    suspend fun getStatsSnapshot(since: Long, until: Long? = null): StatsSnapshot {
        val complete = com.alananasss.kittytune.data.stats.StatsSql.IS_COMPLETE
        val bound = if (until == null) "" else " AND timestamp < ?"
        val sql = """
            SELECT
              COALESCE(SUM(listenDurationMs), 0) AS totalListenMs,
              COUNT(*) AS rowCount,
              COALESCE(SUM(CASE WHEN $playRule THEN 1 ELSE 0 END), 0) AS plays,
              COALESCE(SUM(CASE WHEN $complete THEN 1 ELSE 0 END), 0) AS completed,
              COALESCE(SUM(CASE WHEN NOT $complete AND NOT $playRule THEN 1 ELSE 0 END), 0) AS skips,
              COUNT(DISTINCT CASE WHEN $playRule THEN trackId END) AS uniqueTracks,
              COUNT(DISTINCT CASE WHEN $playRule THEN artistName END) AS uniqueArtists,
              COALESCE(SUM(CASE WHEN eventType = 'MANUAL_REPLAY' THEN 1 ELSE 0 END), 0) AS replays,
              COALESCE(SUM(CASE WHEN eventType = 'REPEAT_ONE_LOOP' THEN 1 ELSE 0 END), 0) AS loops,
              MIN(timestamp) AS firstAtMs,
              MAX(timestamp) AS lastAtMs
            FROM listening_stats WHERE timestamp >= ?$bound
        """.trimIndent()
        val args: Array<Any?> = if (until == null) arrayOf(since) else arrayOf(since, until)
        val snapshot = db.queryOne(sql, *args, mapper = ::statsSnapshot) ?: StatsSnapshot()

        val distinctArtistsRaw: List<String> = db.query(
            "SELECT DISTINCT artistName FROM listening_stats WHERE timestamp >= ?$bound AND $playRule",
            *args,
            mapper = { rs -> rs.getString(1) }
        )
        val calculatedUniqueArtists = distinctArtistsRaw
            .flatMap { splitArtistNames(it) }
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .size

        return snapshot.copy(uniqueArtists = calculatedUniqueArtists)
    }

    /**
     * Which months hold anything, newest first, and how much.
     *
     * The timeline used to discover this by walking a month at a time and counting the *whole table*
     * twice per step to guess whether to keep going — and when a month turned up empty it called itself
     * again, so a gap in the history could spin. One grouped query answers it exactly, and the timeline
     * then only asks about months it already knows have something in them (issue #33).
     */
    suspend fun getStatsMonths(): List<StatsMonth> = db.query(
        """
        SELECT
          CAST(strftime('%Y', timestamp / 1000, 'unixepoch', 'localtime') AS INTEGER) AS y,
          CAST(strftime('%m', timestamp / 1000, 'unixepoch', 'localtime') AS INTEGER) AS m,
          COUNT(*) AS plays
        FROM listening_stats
        WHERE $playRule
        GROUP BY y, m
        ORDER BY y DESC, m DESC
        """.trimIndent(),
        mapper = ::statsMonth,
    )

    suspend fun getTrackHabit(trackId: Long, since: Long): Pair<Int, Int> =
        db.query(
            """SELECT SUM(CASE WHEN eventType IN ('PLAY_COMPLETE', 'REPEAT_ONE_LOOP', 'MANUAL_REPLAY') THEN 1 ELSE 0 END) AS plays,
                      SUM(CASE WHEN eventType = 'SKIP_NEXT' AND listenDurationMs < 30000 THEN 1 ELSE 0 END) AS skips
               FROM listening_stats WHERE trackId = ? AND timestamp >= ?""",
            trackId, since,
            mapper = { it.getInt("plays") to it.getInt("skips") },
        ).firstOrNull() ?: (0 to 0)

    suspend fun getEventsAfter(since: Long): List<ListeningStatsEvent> =
        db.query("SELECT * FROM listening_stats WHERE timestamp >= ? ORDER BY timestamp DESC", since, mapper = ::statsEvent)

    /** Rows between [since] (inclusive) and [until] (exclusive), newest first, capped at [limit]. */
    suspend fun getRecentEventsBetween(since: Long, until: Long, limit: Int): List<ListeningStatsEvent> =
        db.query(
            "SELECT * FROM listening_stats WHERE timestamp >= ? AND timestamp < ? ORDER BY timestamp DESC LIMIT ?",
            since, until, limit, mapper = ::statsEvent,
        )

    /** Listening time inside a closed range, for comparing a span against the one before it. */
    suspend fun getTotalListenTimeBetween(since: Long, until: Long): Long =
        db.scalarLong("SELECT COALESCE(SUM(listenDurationMs), 0) FROM listening_stats WHERE timestamp >= ? AND timestamp < ?", since, until)

    /** The oldest listen's timestamp, or null when the table is empty. */
    suspend fun getOldestEventTimestamp(): Long? =
        db.query("SELECT MIN(timestamp) AS t FROM listening_stats", mapper = { it.getLong("t").let { v -> if (it.wasNull()) null else v } }).firstOrNull()

    suspend fun getTopTracksAfter(since: Long, limit: Int = 10): List<TopTrackResult> = db.query(
        "SELECT trackId, trackTitle, artistName, MAX(artworkUrl) as artworkUrl, MAX(source) as source, COUNT(*) as playCount, SUM(listenDurationMs) as totalListenMs FROM listening_stats WHERE timestamp >= ? AND $playRule GROUP BY trackId ORDER BY totalListenMs DESC LIMIT ?",
        since, limit, mapper = ::topTrack,
    )

    suspend fun getTopArtistsAfter(since: Long, limit: Int = 10): List<TopArtistResult> {
        val raw = db.query(
            "SELECT artistName, MAX(artistAvatarUrl) as artworkUrl, MAX(artistId) as artistId, MAX(artistPermalink) as artistPermalink, MAX(source) as source, COUNT(*) as playCount, SUM(listenDurationMs) as totalListenMs FROM listening_stats WHERE timestamp >= ? AND $playRule GROUP BY artistName",
            since, mapper = ::topArtist,
        )
        return aggregateAndSplitTopArtists(raw, limit)
    }

    suspend fun getTopTracksBetween(since: Long, until: Long, limit: Int = 1): List<TopTrackResult> = db.query(
        "SELECT trackId, trackTitle, artistName, MAX(artworkUrl) as artworkUrl, MAX(source) as source, COUNT(*) as playCount, SUM(listenDurationMs) as totalListenMs FROM listening_stats WHERE timestamp >= ? AND timestamp < ? AND $playRule GROUP BY trackId ORDER BY totalListenMs DESC LIMIT ?",
        since, until, limit, mapper = ::topTrack,
    )

    suspend fun getTopArtistsBetween(since: Long, until: Long, limit: Int = 1): List<TopArtistResult> {
        val raw = db.query(
            "SELECT artistName, MAX(artistAvatarUrl) as artworkUrl, MAX(artistId) as artistId, MAX(artistPermalink) as artistPermalink, MAX(source) as source, COUNT(*) as playCount, SUM(listenDurationMs) as totalListenMs FROM listening_stats WHERE timestamp >= ? AND timestamp < ? AND $playRule GROUP BY artistName",
            since, until, mapper = ::topArtist,
        )
        return aggregateAndSplitTopArtists(raw, limit)
    }

    suspend fun getTotalListenTimeAfter(since: Long): Long =
        db.scalarLong("SELECT COALESCE(SUM(listenDurationMs), 0) FROM listening_stats WHERE timestamp >= ?", since)

    suspend fun getEventCountByType(type: String, since: Long): Int =
        db.scalarInt("SELECT COUNT(*) FROM listening_stats WHERE eventType = ? AND timestamp >= ?", type, since)

    suspend fun getTotalEventsAfter(since: Long): Int =
        db.scalarInt("SELECT COUNT(*) FROM listening_stats WHERE timestamp >= ?", since)

    suspend fun getUniqueTracksAfter(since: Long): Int =
        db.scalarInt("SELECT COUNT(DISTINCT trackId) FROM listening_stats WHERE timestamp >= ? AND $playRule", since)

    suspend fun getUniqueArtistsAfter(since: Long): Int =
        db.scalarInt("SELECT COUNT(DISTINCT artistName) FROM listening_stats WHERE timestamp >= ? AND $playRule", since)

    suspend fun clearStats() = db.exec("DELETE FROM listening_stats")

    // --- trim / smart skip -----------------------------------------------------------------------
    /**
     * One row per trimmed track, the spans held as JSON.
     *
     * A column rather than a second table because the spans are only ever read and written together, for one
     * track, as a set. A join to fetch two or three timestamps would be work for nothing (issue #33).
     */
    suspend fun getTrackTrim(trackId: Long): TrackTrimRow? = db.queryOne(
        "SELECT * FROM track_trim WHERE trackId = ?", trackId, mapper = ::trackTrim,
    )

    suspend fun getTrimmedTrackIds(): List<Long> =
        db.query("SELECT trackId FROM track_trim", mapper = { it.getLong("trackId") })

    suspend fun putTrackTrim(row: TrackTrimRow) = db.exec(
        "INSERT OR REPLACE INTO track_trim(trackId,mode,segments,updatedAt) VALUES(?,?,?,?)",
        row.trackId, row.mode, row.segments, row.updatedAt,
    )

    suspend fun deleteTrackTrim(trackId: Long) =
        db.exec("DELETE FROM track_trim WHERE trackId = ?", trackId)

    suspend fun getLyricsScrollSpeed(trackId: Long): LyricsScrollSpeedRow? = db.queryOne(
        "SELECT * FROM lyrics_scroll_speed WHERE trackId = ?", trackId, mapper = ::lyricsScrollSpeed,
    )

    suspend fun putLyricsScrollSpeed(row: LyricsScrollSpeedRow) = db.exec(
        "INSERT OR REPLACE INTO lyrics_scroll_speed(trackId,speed,updatedAt) VALUES(?,?,?)",
        row.trackId, row.speed, row.updatedAt,
    )

    suspend fun deleteLyricsScrollSpeed(trackId: Long) =
        db.exec("DELETE FROM lyrics_scroll_speed WHERE trackId = ?", trackId)

    suspend fun getLyricsOffset(trackId: Long): LyricsOffsetRow? = db.queryOne(
        "SELECT * FROM lyrics_offset WHERE trackId = ?", trackId, mapper = ::lyricsOffset,
    )

    suspend fun putLyricsOffset(row: LyricsOffsetRow) = db.exec(
        "INSERT OR REPLACE INTO lyrics_offset(trackId,offsetMs,updatedAt,anchorMs,endAtMs,endOffsetMs) VALUES(?,?,?,?,?,?)",
        row.trackId, row.offsetMs, row.updatedAt, row.anchorMs, row.endAtMs, row.endOffsetMs,
    )

    suspend fun deleteLyricsOffset(trackId: Long) =
        db.exec("DELETE FROM lyrics_offset WHERE trackId = ?", trackId)

    suspend fun getAllTrackTrims(): List<TrackTrimRow> =
        db.query("SELECT * FROM track_trim", mapper = ::trackTrim)

    suspend fun getAllLyricsOffsets(): List<LyricsOffsetRow> =
        db.query("SELECT * FROM lyrics_offset", mapper = ::lyricsOffset)

    suspend fun restoreBackup(
        tracks: List<LocalTrack>,
        playlists: List<LocalPlaylist>,
        refs: List<PlaylistTrackCrossRef>,
        artists: List<LocalArtist>,
        history: List<HistoryItem>,
        stats: List<ListeningStatsEvent>,
        folders: List<LibraryFolder>,
        itemMetas: List<LibraryItemMeta>,
        trims: List<TrackTrimRow>,
        lyricsOffsets: List<LyricsOffsetRow>,
    ): Boolean = db.execTransactionInvalidating {
        val conn = db.raw()
        fun batch(sql: String, rows: List<Array<out Any?>>) {
            if (rows.isEmpty()) return
            conn.prepareStatement(sql).use { ps ->
                for (row in rows) {
                    db.bind(ps, row)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
        batch(
            "INSERT OR IGNORE INTO downloaded_tracks(id,title,artist,artworkUrl,duration,localAudioPath,localArtworkPath,downloadedAt,source,permalinkUrl) VALUES(?,?,?,?,?,?,?,?,?,?)",
            tracks.map { arrayOf<Any?>(it.id, it.title, it.artist, it.artworkUrl, it.duration, it.localAudioPath, it.localArtworkPath, it.downloadedAt, it.source, it.permalinkUrl) },
        )
        batch(
            "INSERT OR REPLACE INTO downloaded_playlists(id,title,artist,artworkUrl,trackCount,isUserCreated,localCoverPath,permalinkUrl,isAlbum,addedAt,isDownloaded) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
            playlists.map { arrayOf<Any?>(it.id, it.title, it.artist, it.artworkUrl, it.trackCount, it.isUserCreated, it.localCoverPath, it.permalinkUrl, it.isAlbum, it.addedAt, if (it.isDownloaded) 1 else 0) },
        )
        batch(
            "INSERT OR IGNORE INTO playlist_track_cross_ref(playlistId,trackId,addedAt) VALUES(?,?,?)",
            refs.map { arrayOf<Any?>(it.playlistId, it.trackId, it.addedAt) },
        )
        batch(
            "INSERT OR REPLACE INTO saved_artists(id,username,avatarUrl,trackCount,savedAt) VALUES(?,?,?,?,?)",
            artists.map { arrayOf<Any?>(it.id, it.username, it.avatarUrl, it.trackCount, it.savedAt) },
        )
        if (history.isNotEmpty()) {
            batch(
                "INSERT OR REPLACE INTO play_history(id,numericId,title,subtitle,imageUrl,type,timestamp,isVerified,source,originalUrl) VALUES(?,?,?,?,?,?,?,?,?,?)",
                history.map { arrayOf<Any?>(it.id, it.numericId, it.title, it.subtitle, it.imageUrl, it.type, it.timestamp, it.isVerified, it.source, it.originalUrl) },
            )
            conn.prepareStatement("DELETE FROM play_history WHERE id NOT IN (SELECT id FROM play_history ORDER BY timestamp DESC LIMIT 500)").use { it.executeUpdate() }
        }
        val statsInserted = if (stats.isEmpty()) 0 else {
            // Legacy/unsynced rows have no portable event ID. Match exact contents as a multiset:
            // two genuinely identical observations in one backup must remain two, not one or four.
            val needed = stats.asSequence().filter { it.syncEventId == null }.map { it.copy(id = 0) }.toHashSet()
            val found = HashMap<ListeningStatsEvent, Int>()
            if (needed.isNotEmpty()) {
                conn.prepareStatement("SELECT * FROM listening_stats WHERE syncEventId IS NULL AND timestamp BETWEEN ? AND ?").use { ps ->
                    ps.setLong(1, needed.minOf { it.timestamp })
                    ps.setLong(2, needed.maxOf { it.timestamp })
                    ps.executeQuery().use { rs ->
                        while (rs.next()) {
                            val key = statsEvent(rs).copy(id = 0)
                            if (key in needed) found[key] = (found[key] ?: 0) + 1
                        }
                    }
                }
            }
            conn.prepareStatement(
                "INSERT OR IGNORE INTO listening_stats(trackId,trackTitle,artistName,artistId," +
                    "artistPermalink,artistAvatarUrl,artworkUrl,source,eventType,listenDurationMs," +
                    "trackDurationMs,timestamp,furthestPositionMs,syncEventId,genre) " +
                    "SELECT ?,?,?,?,?,?,?,?,?,?,?,?,?,?,? " +
                    "WHERE ? IS NULL OR NOT EXISTS (SELECT 1 FROM listening_stats WHERE syncEventId = ?)",
            ).use { ps ->
                for (e in stats) {
                    val clean = e.copy(id = 0)
                    val matches = found[clean] ?: 0
                    if (matches > 0) {
                        found[clean] = matches - 1
                        continue
                    }
                    db.bind(
                        ps,
                        arrayOf<Any?>(
                            clean.trackId, clean.trackTitle, clean.artistName, clean.artistId, clean.artistPermalink,
                            clean.artistAvatarUrl, clean.artworkUrl, clean.source, clean.eventType, clean.listenDurationMs,
                            clean.trackDurationMs, clean.timestamp, clean.furthestPositionMs, clean.syncEventId, clean.genre,
                            clean.syncEventId, clean.syncEventId,
                        ),
                    )
                    ps.addBatch()
                }
                ps.executeBatch().sumOf { if (it < 0) if (it == java.sql.Statement.SUCCESS_NO_INFO) 1 else 0 else it }
            }
        }
        val remapped = mutableMapOf<Long, Long>()
        val remaining = folders.toMutableList()
        // Distinct siblings may share a name; pair equal snapshots one-to-one, under the mapped
        // parent. Never overwrite an unrelated local folder just because a backup reuses its ID.
        val existingFolders = HashMap<LibraryFolder, ArrayDeque<Long>>()
        if (folders.isNotEmpty()) {
            conn.prepareStatement("SELECT * FROM library_folders ORDER BY id").use { ps ->
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        val parent = rs.getLong("parentFolderId").let { if (rs.wasNull()) null else it }
                        val key = LibraryFolder(0, rs.getString("name"), parent, rs.getInt("isPinned") != 0,
                            rs.getLong("createdAt"), rs.getString("localCoverPath"))
                        existingFolders.getOrPut(key) { ArrayDeque() }.addLast(rs.getLong("id"))
                    }
                }
            }
        }
        conn.prepareStatement("INSERT INTO library_folders(name, parentFolderId, isPinned, createdAt, localCoverPath) VALUES(?, ?, ?, ?, ?)").use { insertFolderPs ->
            while (remaining.isNotEmpty()) {
                val ready = remaining.filter { it.parentFolderId == null || remapped.containsKey(it.parentFolderId) }
                require(ready.isNotEmpty()) { "Invalid backup folder hierarchy" }
                for (folder in ready) {
                    val mappedParent = folder.parentFolderId?.let { remapped.getValue(it) }
                    val prior = existingFolders[folder.copy(id = 0, parentFolderId = mappedParent)]?.removeFirstOrNull()
                    if (prior != null) {
                        remapped[folder.id] = prior
                        remaining.remove(folder)
                        continue
                    }
                    db.bind(insertFolderPs, arrayOf<Any?>(folder.name, mappedParent, folder.isPinned, folder.createdAt, folder.localCoverPath))
                    insertFolderPs.executeUpdate()
                    val newId = conn.prepareStatement("SELECT last_insert_rowid()").use { idPs ->
                        idPs.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 0L }
                    }
                    remapped[folder.id] = newId
                    remaining.remove(folder)
                }
            }
        }
        batch(
            "INSERT OR REPLACE INTO library_item_meta(itemKey, folderId, isPinned, addedAt) VALUES(?, ?, ?, ?)",
            itemMetas.map { meta -> arrayOf<Any?>(meta.itemKey, meta.folderId?.let { remapped[it] }, meta.isPinned, meta.addedAt) },
        )
        batch(
            "INSERT OR REPLACE INTO track_trim(trackId,mode,segments,updatedAt) VALUES(?,?,?,?)",
            trims.map { arrayOf<Any?>(it.trackId, it.mode, it.segments, it.updatedAt) },
        )
        batch(
            "INSERT OR REPLACE INTO lyrics_offset(trackId,offsetMs,updatedAt,anchorMs,endAtMs,endOffsetMs) VALUES(?,?,?,?,?,?)",
            lyricsOffsets.map { arrayOf<Any?>(it.trackId, it.offsetMs, it.updatedAt, it.anchorMs, it.endAtMs, it.endOffsetMs) },
        )
        statsInserted > 0
    }

    companion object {
        private val PRESERVED_ARTISTS_WITH_COMMA = listOf(
            "Tyler, The Creator",
            "Crosby, Stills, Nash & Young",
            "Crosby, Stills & Nash",
            "Emerson, Lake & Palmer",
            "Blood, Sweat & Tears"
        )

        private val PRESERVED_ARTISTS_WITH_AMP = setOf(
            "earth, wind & fire",
            "crosby, stills, nash & young",
            "crosby, stills & nash",
            "emerson, lake & palmer",
            "blood, sweat & tears",
            "simon & garfunkel",
            "hall & oates",
            "brooks & dunn",
            "above & beyond",
            "iron & wine",
            "florence + the machine",
            "florence and the machine",
            "tom petty and the heartbreakers",
            "bob marley & the wailers",
            "joan jett & the blackhearts",
            "kc and the sunshine band",
            "huey lewis & the news"
        )

        fun splitArtistNames(raw: String): List<String> {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return emptyList()

            val lower = trimmed.lowercase()
            if (PRESERVED_ARTISTS_WITH_AMP.contains(lower)) {
                return listOf(trimmed)
            }

            var protectedStr = trimmed
            val replacements = mutableListOf<Pair<String, String>>()
            for (preserved in PRESERVED_ARTISTS_WITH_COMMA) {
                if (protectedStr.contains(preserved, ignoreCase = true)) {
                    val placeholder = "__PRESERVED_${replacements.size}__"
                    replacements.add(placeholder to preserved)
                    protectedStr = protectedStr.replace(Regex(Regex.escape(preserved), RegexOption.IGNORE_CASE), placeholder)
                }
            }

            val parts = protectedStr.split(Regex(""",\s*|\s+&\s+|\s+(?:feat\.?|ft\.?)\s+""", RegexOption.IGNORE_CASE))
            return parts.mapNotNull { part ->
                var restored = part.trim()
                for ((ph, original) in replacements) {
                    restored = restored.replace(ph, original)
                }
                restored.takeIf { it.isNotBlank() }
            }
        }

        fun aggregateAndSplitTopArtists(raw: List<TopArtistResult>, limit: Int): List<TopArtistResult> {
            if (raw.isEmpty()) return emptyList()

            class ArtistAcc(
                var displayName: String,
                var artworkUrl: String? = null,
                var artistId: Long? = null,
                var artistPermalink: String? = null,
                var source: String? = null,
                var playCount: Int = 0,
                var totalListenMs: Long = 0L,
            )

            val accMap = linkedMapOf<String, ArtistAcc>()

            for (item in raw) {
                val names = splitArtistNames(item.artistName)
                val isMulti = names.size > 1
                for (name in names) {
                    val key = name.lowercase()
                    val acc = accMap.getOrPut(key) {
                        ArtistAcc(displayName = name)
                    }
                    acc.playCount += item.playCount
                    acc.totalListenMs += item.totalListenMs

                    if (!isMulti) {
                        if (!item.artworkUrl.isNullOrBlank()) acc.artworkUrl = item.artworkUrl
                        if (item.artistId != null && item.artistId > 0) acc.artistId = item.artistId
                        if (!item.artistPermalink.isNullOrBlank()) acc.artistPermalink = item.artistPermalink
                        if (!item.source.isNullOrBlank()) acc.source = item.source
                        acc.displayName = name
                    } else {
                        if (acc.artworkUrl == null && !item.artworkUrl.isNullOrBlank()) acc.artworkUrl = item.artworkUrl
                        if (acc.artistId == null && item.artistId != null && item.artistId > 0) acc.artistId = item.artistId
                        if (acc.artistPermalink == null && !item.artistPermalink.isNullOrBlank()) acc.artistPermalink = item.artistPermalink
                        if (acc.source == null && !item.source.isNullOrBlank()) acc.source = item.source
                    }
                }
            }

            return accMap.values
                .sortedWith(compareByDescending<ArtistAcc> { it.totalListenMs }.thenByDescending { it.playCount })
                .take(limit)
                .map {
                    TopArtistResult(
                        artistName = it.displayName,
                        artworkUrl = it.artworkUrl,
                        artistId = it.artistId,
                        artistPermalink = it.artistPermalink,
                        source = it.source,
                        playCount = it.playCount,
                        totalListenMs = it.totalListenMs
                    )
                }
        }

        const val INSERT_STATS_EVENT =
            "INSERT OR IGNORE INTO listening_stats(trackId,trackTitle,artistName,artistId," +
                "artistPermalink,artistAvatarUrl,artworkUrl,source,eventType,listenDurationMs," +
                "trackDurationMs,timestamp,furthestPositionMs,syncEventId,genre) " +
                "SELECT ?,?,?,?,?,?,?,?,?,?,?,?,?,:eventId,? " +
                "WHERE :eventId IS NULL OR NOT EXISTS (SELECT 1 FROM listening_stats WHERE syncEventId = :eventId)"
    }
}

/** Desktop RecognitionHistoryDao — same signatures & SQL as the Room DAO. */
class RecognitionHistoryDao(private val db: AppDatabase) {

    private fun item(rs: ResultSet) = RecognitionHistoryItem(
        id = rs.getLong("id"),
        trackId = rs.getLong("trackId").let { if (rs.wasNull()) null else it },
        title = rs.getString("title"),
        artist = rs.getString("artist"),
        artworkUrl = rs.getString("artworkUrl"),
        timestamp = rs.getLong("timestamp"),
    )

    suspend fun insertItem(i: RecognitionHistoryItem) = db.exec(
        "INSERT OR REPLACE INTO recognition_history(trackId,title,artist,artworkUrl,timestamp) VALUES(?,?,?,?,?)",
        i.trackId, i.title, i.artist, i.artworkUrl, i.timestamp,
    )

    fun getAllItems(): Flow<List<RecognitionHistoryItem>> = db.observe {
        db.query("SELECT * FROM recognition_history ORDER BY timestamp DESC", mapper = ::item)
    }

    suspend fun clearHistory() = db.exec("DELETE FROM recognition_history")

    suspend fun deleteItem(itemId: Long) =
        db.exec("DELETE FROM recognition_history WHERE id = ?", itemId)
}
