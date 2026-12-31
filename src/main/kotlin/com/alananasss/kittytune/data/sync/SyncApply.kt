package com.alananasss.kittytune.data.sync

import com.alananasss.kittytune.data.ListeningStatsRepository
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.ListeningStatsEvent
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Projects durable sync events into the local statistics and library. */
object SyncApply {
    private val gson = Gson()
    private val gate = Mutex()

    internal suspend fun <T> withListenGate(block: suspend () -> T): T = gate.withLock { block() }

    // Retry from the journal if the process stopped or an insert failed after the events landed.
    private var needsListenReplay = true
    private val likesReplay = SyncProjectionReplay()
    private val playlistsReplay = SyncProjectionReplay()

    suspend fun mergeAndApply(incoming: List<SyncEvent>): List<SyncEvent> = gate.withLock {
        check(!SyncLog.sessionPaused) { "Sync session is suspended" }
        val events = SyncLog.merge(incoming)
        projectListens(if (needsListenReplay) missingListens() else events)
        if (events.any { it.kind == SyncKinds.LIKE || it.kind == SyncKinds.PLAYLIST_LIKE }) likesReplay.invalidate()
        // Failure must reach the caller; a duplicate retry still replays the durable journal.
        // Keep the journal and its receipt ranges durable even when this device has
        // paused favorite projection. Do not acknowledge a pending projection as done.
        likesReplay.apply(enabled = PlayerPreferences().getSyncLikesEnabled()) { SyncLikes.reconcile() }
        if (events.any { it.kind == SyncKinds.PLAYLIST }) playlistsReplay.invalidate()
        playlistsReplay.apply(enabled = SyncPlaylists.enabled) { SyncPlaylists.project() }
        events
    }

    /** Apply already-received favorite changes on opt-in even if the next exchange is empty. */
    suspend fun replayFavorites() = withContext(Dispatchers.IO) {
        gate.withLock {
            if (SyncLog.sessionPaused || SyncPeers.isEmpty() || !PlayerPreferences().getSyncLikesEnabled()) return@withLock
            likesReplay.invalidate()
            likesReplay.apply { SyncLikes.reconcile() }
        }
    }

    /** Same for the playlists, and for a device that has just signed in: what it must show may have changed. */
    suspend fun replayPlaylists() = withContext(Dispatchers.IO) {
        gate.withLock {
            if (SyncLog.sessionPaused || SyncPeers.isEmpty() || !SyncPlaylists.enabled) return@withLock
            playlistsReplay.invalidate()
            playlistsReplay.apply { SyncPlaylists.project() }
        }
    }

    /** Rebuilds missing rows. Replaying an existing event leaves its statistics unchanged. */
    suspend fun reconcile(): Int = withContext(Dispatchers.IO) {
        if (SyncLog.sessionPaused) return@withContext 0
        val restored = gate.withLock {
            needsListenReplay = true
            projectListens(missingListens())
        }
        val likes = gate.withLock {
            if (SyncPeers.isEmpty() || !PlayerPreferences().getSyncLikesEnabled()) 0
            else runCatching { SyncLikes.reconcile() }.getOrDefault(0)
        }
        runCatching { replayPlaylists() }
        restored + likes
    }

    /**
     * The logged listens the statistics lack. Decoding the whole listening history, only to have every row refused
     * as a duplicate, was the normal case at each start.
     */
    private suspend fun missingListens(): List<SyncEvent> {
        val known = runCatching { AppDatabase.downloadDao.syncedStatsEventIds() }.getOrDefault(emptySet())
        return SyncLog.ofKindExcept(SyncKinds.LISTEN, known)
    }

    private suspend fun projectListens(events: List<SyncEvent>): Int {
        needsListenReplay = true
        val shareListens = PlayerPreferences().getSyncListensEnabled()
        val rows = events.asSequence()
            .filter { it.kind == SyncKinds.LISTEN && (shareListens || it.deviceId == SyncLog.deviceId) }
            .mapNotNull(::toRow)
            .toList()
        val inserted = if (rows.isEmpty()) 0 else withContext(NonCancellable) {
            val count = AppDatabase.downloadDao.insertStatsEvents(rows)
            if (count > 0) ListeningStatsRepository.onStatsChanged()
            count
        }
        needsListenReplay = false
        return inserted
    }

    private fun toRow(event: SyncEvent): ListeningStatsEvent? {
        val payload = runCatching {
            gson.fromJson(event.payload, ListenPayload::class.java)
        }.getOrNull() ?: return null
        if (payload.eventType.isNullOrEmpty() || payload.listenDurationMs < 0) return null

        return ListeningStatsEvent(
            trackId = payload.trackId,
            trackTitle = payload.trackTitle.orEmpty(),
            artistName = payload.artistName.orEmpty(),
            artistId = payload.artistId,
            artistPermalink = payload.artistPermalink,
            artistAvatarUrl = payload.artistAvatarUrl,
            // The table requires an artwork URL; a peer may have had none.
            artworkUrl = payload.artworkUrl.orEmpty(),
            source = payload.source.orEmpty(),
            eventType = payload.eventType,
            listenDurationMs = payload.listenDurationMs,
            trackDurationMs = payload.trackDurationMs,
            // The peer's clock, not ours: a listen belongs to the moment it happened, which is what puts
            // it in the right week on both devices.
            timestamp = event.timestampMs,
            furthestPositionMs = payload.furthestPositionMs,
            // What makes this insert idempotent at the database level rather than at ours.
            syncEventId = event.id,
            genre = payload.genre,
        )
    }
}
