package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.NamedPrefs
import com.alananasss.kittytune.data.local.ExternalPlaylists
import com.alananasss.kittytune.data.network.PlaylistLikeItem
import com.alananasss.kittytune.data.network.PlaylistLikeRequest
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.getMePreferMobile
import com.alananasss.kittytune.data.network.SoundCloudApi
import com.alananasss.kittytune.data.network.TrackLikeItem
import com.alananasss.kittytune.data.network.TrackLikeRequest
import com.alananasss.kittytune.domain.Track
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.lang.reflect.Type

/**
 * Desktop port of the Android LikeRepository.
 * SharedPreferences("soundtune_likes_v3") -> NamedPrefs; StringSet stored as a
 * separator-joined string. Same keys, same optimistic + blacklist sync semantics.
 *
 * The tracks themselves moved to the [com.alananasss.kittytune.data.local.LikeDao] table: the
 * old single JSON string of the whole library sat resident in the preferences map for the
 * process lifetime and was rebuilt on every save (RAM, issue #33). What stays in prefs is small
 * by nature — playlist ids and the unlike blacklist — and is migrated away on first launch.
 */
object LikeRepository {
    private val initialization = com.alananasss.kittytune.core.ProcessInitializer()
    /** Legacy: the whole library as one JSON string, before it moved to the [com.alananasss.kittytune.data.local.LikeDao] table. Kept only to migrate it away. */
    private const val KEY_LIKED_TRACKS = "liked_tracks_full"
    private const val JUST_LIKED_MS = 2 * 60_000L
    private const val KEY_LIKED_PLAYLISTS = "liked_playlists_ids"
    private const val KEY_LOCALLY_UNLIKED_IDS = "locally_unliked_ids"
    private val SET_SEP = 31.toChar().toString()

    private val prefs = NamedPrefs("soundtune_likes_v3")
    private val api: SoundCloudApi by lazy { RetrofitClient.create() }
    private val gson = Gson()
    private var cachedUserId: Long? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _likedTracks = MutableStateFlow<List<Track>>(emptyList())
    val likedTracks = _likedTracks.asStateFlow()

    /** True once the library has been read from disk (an empty list before that means "unknown", not "none"). */
    @Volatile
    var isReady = false
        private set

    @Volatile
    private var loadStarted = false
    private val readySignal = kotlinx.coroutines.CompletableDeferred<Unit>()

    /** Waits until initial DB hydration completes if [init] has been started. */
    suspend fun awaitReady() {
        if (isReady || !loadStarted) return
        kotlinx.coroutines.withTimeoutOrNull(5_000L) {
            readySignal.await()
        }
    }

    /** Whether SoundCloud's whole list has been read since the app started or the account changed. */
    @Volatile
    internal var isInStepWithSoundCloud = false
        private set

    /** Brings the likes up to date without the library being open. False if that did not work, or is being done already. */
    internal suspend fun refreshFromSoundCloud(): Boolean {
        if (tokenManager.isGuestMode() || tokenManager.getAccessToken().isNullOrEmpty() || _isSyncing.value) return false
        awaitReady()
        _isSyncing.value = true
        return try {
            val userId = getUserId() ?: return false
            val slimmer = LibraryTrackSlimmer()
            val outcome = LikesDeltaSync.sync(
                api = api,
                localTracks = likedTracks.value,
                blacklist = snapshotBlacklist(),
                previousSyncedUserId = lastSyncedUserId(),
                currentUserId = userId,
                onSlimTrack = slimmer::slim,
            )
            applyDeltaLikes(outcome, currentUserId = userId)
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            com.alananasss.kittytune.utils.Logger.w("LikeRepository", "Could not refresh the likes: ${e.message}")
            false
        } finally {
            _isSyncing.value = false
        }
    }

    internal fun lastSyncedUserId(): Long? =
        prefs.getLong("last_synced_user_id", -1L).takeIf { it > 0L }

    internal fun snapshotBlacklist(): Set<Long> = getBlacklist()

    private val _likedPlaylists = MutableStateFlow<Set<Long>>(emptySet())
    val likedPlaylists = _likedPlaylists.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing = _isSyncing.asStateFlow()

    private val tokenManager = TokenManager
    private val playerPrefs = com.alananasss.kittytune.data.local.PlayerPreferences()
    private val likeDao get() = com.alananasss.kittytune.data.local.AppDatabase.likeDao

    private fun getStringSet(key: String): Set<String> =
        prefs.getString(key, null)?.split(SET_SEP)?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()

    private fun putStringSet(key: String, value: Set<String>) =
        prefs.putString(key, value.joinToString(SET_SEP))

    /**
     * How long an id unliked here keeps overriding what the server says (issue #33).
     *
     * The blacklist covers one narrow window: between unliking on this machine and the server
     * agreeing. It used to have no end, so an entry written once suppressed that track for good —
     * and a track unliked here and then liked again from the phone was filtered out of every sync
     * from then on. Dozens of likes can disappear that way over months with nothing looking broken,
     * which is the report. Entries carry the time they were written now and stop counting after
     * this; a confirmed unlike drops its entry immediately, since from then on the server does not
     * report the track as liked at all and there is nothing left to suppress.
     */
    private const val UNLIKE_BLACKLIST_TTL_MS = 7L * 24 * 60 * 60 * 1000

    private data class UnlikeMark(val trackId: Long, val atMs: Long)

    private fun readUnlikeMarks(): List<UnlikeMark> =
        getStringSet(KEY_LOCALLY_UNLIKED_IDS).mapNotNull { raw ->
            val id = raw.substringBefore(':').toLongOrNull() ?: return@mapNotNull null
            // Entries written before there was an expiry carry no timestamp. Dropping them is the
            // repair rather than a side effect: they are exactly the ones that may be hiding a
            // track the server still calls liked, and an unlike done while online is already
            // reflected server-side, so nothing comes back that should not.
            val at = raw.substringAfter(':', "").toLongOrNull() ?: return@mapNotNull null
            UnlikeMark(id, at)
        }

    private val blacklistLock = Any()

    private fun writeUnlikeMarks(marks: Collection<UnlikeMark>) =
        putStringSet(KEY_LOCALLY_UNLIKED_IDS, marks.map { "${it.trackId}:${it.atMs}" }.toSet())

    private fun addToBlacklist(trackId: Long) = addToBlacklist(listOf(trackId))

    private fun addToBlacklist(trackIds: Collection<Long>) {
        synchronized(blacklistLock) {
            if (trackIds.isEmpty()) return
            val ids = trackIds.toSet()
            val kept = readUnlikeMarks().filterNot { it.trackId in ids }
            val now = System.currentTimeMillis()
            writeUnlikeMarks(kept + ids.map { UnlikeMark(it, now) })
        }
    }

    private fun removeFromBlacklist(trackId: Long) = removeFromBlacklist(listOf(trackId))

    private fun removeFromBlacklist(trackIds: Collection<Long>) {
        synchronized(blacklistLock) {
            if (trackIds.isEmpty()) return
            val ids = trackIds.toSet()
            writeUnlikeMarks(readUnlikeMarks().filterNot { it.trackId in ids })
        }
    }

    private fun getBlacklist(): Set<Long> = synchronized(blacklistLock) {
        val cutoff = System.currentTimeMillis() - UNLIKE_BLACKLIST_TTL_MS
        readUnlikeMarks().filter { it.atMs >= cutoff }.map { it.trackId }.toSet()
    }

    /**
     * Drops the entries that no longer suppress anything — expired ones and the untimestamped
     * legacy ones — so the stored set cannot grow without bound and cannot keep hiding a like.
     */
    private fun pruneBlacklist() {
        synchronized(blacklistLock) {
            val stored = getStringSet(KEY_LOCALLY_UNLIKED_IDS)
            if (stored.isEmpty()) return
            val cutoff = System.currentTimeMillis() - UNLIKE_BLACKLIST_TTL_MS
            val kept = readUnlikeMarks().filter { it.atMs >= cutoff }
            if (kept.size != stored.size) {
                com.alananasss.kittytune.utils.Logger.e(
                    "LikeRepository",
                    "Pruned ${stored.size - kept.size} stale locally-unliked ids (${kept.size} left)."
                )
                writeUnlikeMarks(kept)
            }
        }
    }

    fun init() = initialization.initialize {
        loadStarted = true
        pruneBlacklist()
        loadFromDb()

        scope.launch {
            com.alananasss.kittytune.data.sync.SyncLikes.seedAllMissing()
        }

        // Closes the coalescing window: a burst of likes still in the 1 s delay would otherwise
        // be lost to process exit. The database commit is already durable, so there is no
        // second store left to flush behind this hook.
        Runtime.getRuntime().addShutdownHook(
            Thread {
                if (pendingSave?.isActive == true) {
                    pendingSave?.cancel()
                    kotlinx.coroutines.runBlocking { saveToDb() }
                }
            }
        )
    }

    private suspend fun getUserId(): Long? {
        if (cachedUserId != null) return cachedUserId
        return try {
            val me = api.getMePreferMobile()
            cachedUserId = me.id
            me.id
        } catch (e: Exception) {
            null
        }
    }

    fun addLike(track: Track) {
        removeFromBlacklist(track.id)

        _likedTracks.update { current ->
            val safeSource = (track.source as? String) ?: "soundcloud"
            if (current.any { it.id == track.id }) {
                current
            } else {
                val newTrack = track.copy(
                    isLiked = true,
                    source = safeSource,
                    likedAt = System.currentTimeMillis()
                )
                insertByLikeTime(current, newTrack)
            }
        }

        scheduleSave()
        com.alananasss.kittytune.data.sync.SyncLikes.record(track.id, liked = true, track = track)

        scope.launch {
            if (track.source == "spotify" || track.user?.urn?.startsWith("spotify") == true || (track.permalinkUrl != null && track.permalinkUrl!!.contains("spotify"))) return@launch
            if (!playerPrefs.getSyncLikesEnabled()) return@launch
            if (tokenManager.isGuestMode()) return@launch
            val token = tokenManager.getAccessToken()
            if (!token.isNullOrEmpty()) {
                try {
                    val payload = TrackLikeRequest(
                        likes = listOf(TrackLikeItem("soundcloud:tracks:${track.id}"))
                    )
                    val response = api.likeTrack(payload)
                    if (response.code() == 401) {
                        SessionManager.requestSessionRefresh(force = true)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    /**
     * Bulk-like passes run one after another. A pass that arrived while another was sending used to be
     * dropped outright — its tracks already showed as liked here but never reached SoundCloud.
     */
    private val bulkLikeMutex = kotlinx.coroutines.sync.Mutex()

    /** Same batch size and pacing the guest-transfer path has always used successfully. */
    private const val BULK_LIKE_BATCH_SIZE = 25
    private const val BULK_LIKE_BATCH_DELAY_MS = 350L
    private const val BULK_LIKE_RATE_LIMIT_WAIT_MS = 2_000L

    /**
     * Likes every track in [tracks] in one pass: a single local update and disk write, then the
     * SoundCloud call batched 25-per-POST with a pause between batches — never one request per
     * track, so a whole album cannot look like a burst. Returns how many tracks were newly liked.
     */
    fun addLikesBulk(tracks: List<Track>): Int {
        val toLike = tracks.filter { !isTrackLiked(it.id) }
        if (toLike.isEmpty()) return 0

        val now = System.currentTimeMillis()
        removeFromBlacklist(toLike.map { it.id })
        val likedCopies = toLike.map { track ->
            val safeSource = (track.source as? String) ?: "soundcloud"
            track.copy(isLiked = true, source = safeSource, likedAt = now)
        }
        _likedTracks.update { current ->
            val byId = current.associateBy { it.id }.toMutableMap()
            for (copied in likedCopies) {
                byId[copied.id] = copied
            }
            byId.values.sortedByDescending { it.likedAt ?: 0L }
        }
        scheduleSave()
        com.alananasss.kittytune.data.sync.SyncLikes.recordBulk(likedCopies, now)

        val soundCloudLikeable = toLike.filter { track ->
            track.id > 0 &&
                track.source != "spotify" &&
                track.user?.urn?.startsWith("spotify") != true &&
                track.permalinkUrl?.contains("spotify") != true
        }
        if (soundCloudLikeable.isEmpty()) return toLike.size

        scope.launch {
            if (!playerPrefs.getSyncLikesEnabled()) return@launch
            if (tokenManager.isGuestMode()) return@launch
            val token = tokenManager.getAccessToken()
            if (token.isNullOrEmpty()) return@launch
            bulkLikeMutex.withLock {
                for (batch in soundCloudLikeable.chunked(BULK_LIKE_BATCH_SIZE)) {
                    val payload = TrackLikeRequest(
                        likes = batch.map { TrackLikeItem("soundcloud:tracks:${it.id}") }
                    )
                    try {
                        var response = api.likeTrack(payload)
                        if (response.code() == 401) {
                            // Refreshing alone left this batch unsent; send it again on the new session.
                            SessionManager.requestSessionRefresh(force = true)
                            delay(BULK_LIKE_RATE_LIMIT_WAIT_MS)
                            response = api.likeTrack(payload)
                        }
                        if (response.code() == 429) {
                            delay(BULK_LIKE_RATE_LIMIT_WAIT_MS)
                            response = api.likeTrack(payload)
                            if (response.code() == 429) break
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    delay(BULK_LIKE_BATCH_DELAY_MS)
                }
            }
        }
        return toLike.size
    }

    fun removeLike(trackId: Long) {
        val targetTrack = _likedTracks.value.find { it.id == trackId }
        val isSpotify = targetTrack?.source == "spotify" || targetTrack?.user?.urn?.startsWith("spotify") == true
                || (targetTrack?.permalinkUrl != null && targetTrack.permalinkUrl!!.contains("spotify")) || trackId > 1000000000000000L

        addToBlacklist(trackId)

        _likedTracks.update { it.filterNot { t -> t.id == trackId } }

        // Was a synchronous whole-library serialisation on whichever thread unliked — the UI one,
        // when it came from a row in a list.
        scheduleSave()
        com.alananasss.kittytune.data.sync.SyncLikes.record(trackId, liked = false, track = targetTrack)

        if (isSpotify) return

        scope.launch {
            if (!playerPrefs.getSyncLikesEnabled()) return@launch
            if (tokenManager.isGuestMode()) return@launch
            val token = tokenManager.getAccessToken()
            if (!token.isNullOrEmpty()) {
                try {
                    val payload = TrackLikeRequest(
                        likes = listOf(TrackLikeItem("soundcloud:tracks:$trackId"))
                    )
                    val response = api.unlikeTrack(payload)
                    if (response.code() == 401) {
                        SessionManager.requestSessionRefresh(force = true)
                    }
                    // Once the server has taken the unlike, it stops reporting the track as liked
                    // and the local override has nothing left to do. Kept on failure so an unlike
                    // made offline still holds until the next attempt gets through.
                    if (response.isSuccessful) removeFromBlacklist(trackId)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    /**
     * Ids of [likedTracks], rebuilt only when that list is replaced.
     *
     * The likes are held as whole tracks, so answering "is this one liked?" from them is a linear
     * scan. That was fine while only the player bar asked; now every visible row does, and every
     * like replaces the list and invalidates all of them at once — O(rows × likes) per like
     * (issue #33). Memoising on the list's identity makes each row's question a set lookup, and
     * keeps it synchronous, so a row is never briefly wrong the way a derived flow would be.
     */
    private var cachedIdsSource: List<Track>? = null
    private var cachedIds: Set<Long> = emptySet()

    @Synchronized
    fun likedTrackIds(): Set<Long> {
        val current = _likedTracks.value
        if (cachedIdsSource !== current) {
            cachedIdsSource = current
            cachedIds = current.mapTo(HashSet(current.size)) { it.id }
        }
        return cachedIds
    }

    fun isTrackLiked(trackId: Long): Boolean = trackId in likedTrackIds()

    /** A playlist liked here, until the account's own list comes back with it. */
    data class RecentPlaylistLike(val playlist: com.alananasss.kittytune.domain.Playlist, val likedAt: Long)

    private val _recentPlaylistLikes = MutableStateFlow<List<RecentPlaylistLike>>(emptyList())

    /** What the library shows of a like at once, without a copy in the database (see [LocalPlaylistCopy]). */
    val recentPlaylistLikes: List<RecentPlaylistLike>
        get() = _recentPlaylistLikes.value.filter { it.playlist.id in _likedPlaylists.value }

    fun rememberPlaylistLike(playlist: com.alananasss.kittytune.domain.Playlist) {
        val like = RecentPlaylistLike(playlist.copy(tracks = null), System.currentTimeMillis())
        _recentPlaylistLikes.update { recent -> recent.filter { it.playlist.id != playlist.id } + like }
        DownloadManager.notifyLibraryUpdated()
    }

    fun isPlaylistLiked(playlistId: Long): Boolean = _likedPlaylists.value.contains(playlistId)

    fun setLikedPlaylists(ids: Set<Long>) {
        val currentLiked = _likedPlaylists.value
        // Optimistic update: apply the server's set immediately so the UI reflects the change
        // without waiting for a DB round-trip. The locally-preserved ids (downloaded / Spotify /
        // user-created) are merged in asynchronously — they were the source of a runBlocking on
        // the UI thread that froze playlist toggles (audit issue).
        // SoundCloud takes a moment to list a like: one made just now is not gone because it is missing there.
        val justLiked = System.currentTimeMillis() - JUST_LIKED_MS
        _recentPlaylistLikes.update { recent ->
            recent.filter { it.playlist.id !in ids && it.playlist.id in currentLiked && it.likedAt > justLiked }
        }
        _likedPlaylists.value = ids + _recentPlaylistLikes.value.map { it.playlist.id }
        scope.launch {
            val preservedLocalIds = try {
                val dao = com.alananasss.kittytune.data.local.AppDatabase.downloadDao
                val allLocal = dao.getAllPlaylists().first()
                allLocal.filter { local ->
                    currentLiked.contains(local.id) && (ExternalPlaylists.isExternalPermalink(local.permalinkUrl) || local.id < 0 || local.isDownloaded)
                }.map { it.id }.toSet()
            } catch (e: Exception) {
                emptySet()
            }
            // Merge: only add preserved ids that aren't already in the set (avoids clobbering
            // a concurrent change).
            _likedPlaylists.update { current -> (current + preservedLocalIds) }
            scheduleSave()
        }
    }

    fun togglePlaylistLike(playlistId: Long, isLiked: Boolean, permalink: String? = null, urn: String? = null) {
        val current = _likedPlaylists.value.toMutableSet()
        if (isLiked) {
            current.add(playlistId)
            DownloadManager.clearDeletedPlaylistId(playlistId)
        } else {
            current.remove(playlistId)
            // Optimistic: mark as deleted now, revert if the DB check reveals it's user-created.
            // The previous runBlocking here to read db.getPlaylist() froze the UI thread on every
            // playlist unlike (audit issue).
            DownloadManager.addDeletedPlaylistId(playlistId)
        }
        _likedPlaylists.value = current
        DownloadManager.notifyLibraryUpdated()
        scheduleSave()
        com.alananasss.kittytune.data.sync.SyncLikes.recordPlaylist(playlistId, isLiked, permalink, urn)

        scope.launch {
            if (!isLiked && playlistId > 0) {
                try {
                    val dao = com.alananasss.kittytune.data.local.AppDatabase.downloadDao
                    val p = dao.getPlaylist(playlistId)
                    if (p?.isUserCreated == true) {
                        // User-created playlists are not marked as deleted: revert the optimistic
                        // addDeletedPlaylistId above.
                        DownloadManager.clearDeletedPlaylistId(playlistId)
                    }
                    if (p != null && !p.isDownloaded && !p.isUserCreated) {
                        dao.deletePlaylist(playlistId)
                        dao.deletePlaylistRefs(playlistId)
                        dao.cleanUnreferencedEmptyTracks()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            val safePermalink = permalink ?: ""
            val isExternal = ExternalPlaylists.isExternalPermalink(safePermalink) ||
                urn?.startsWith("spotify:") == true || (urn != null && urn.contains("spotify")) ||
                playlistId == 0L
            if (isExternal) {
                return@launch
            }

            if (tokenManager.isGuestMode()) return@launch
            val token = tokenManager.getAccessToken()
            if (!token.isNullOrEmpty()) {
                try {
                    val targetUrn = urn ?: com.alananasss.kittytune.data.network.likeTargetUrn(playlistId, safePermalink)
                    val payload = PlaylistLikeRequest(likes = listOf(PlaylistLikeItem(targetUrn)))

                    val response = if (isLiked) api.likePlaylist(payload) else api.unlikePlaylist(payload)

                    if (response.code() == 401) {
                        SessionManager.requestSessionRefresh(force = true)
                    } else if (!response.isSuccessful) {
                        // Shown as done, it would only vanish at the next refresh.
                        com.alananasss.kittytune.utils.Logger.w("LikeRepository", "playlist like of $targetUrn refused: ${response.code()}")
                        _likedPlaylists.update { if (isLiked) it - playlistId else it + playlistId }
                        if (!isLiked) DownloadManager.clearDeletedPlaylistId(playlistId)
                        com.alananasss.kittytune.core.Toaster.show(com.alananasss.kittytune.core.str("playlist_like_refused"))
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            DownloadManager.notifyLibraryUpdated()
        }
    }

    /**
     * @param serverListComplete whether [serverTracks] is the whole of what the server holds.
     *   A complete list is authoritative and anything absent from it is genuinely no longer liked.
     *   A truncated one is not: a page that failed to load must not be read as "those likes are
     *   gone", which would drop them here and, on the next save, from disk too (issue #33).
     */
    fun replaceAllLikes(
        serverTracks: List<Track>,
        currentUserId: Long? = null,
        serverListComplete: Boolean = true,
    ) {
        syncUserBookkeeping(currentUserId)

        val maxAllowedTime = System.currentTimeMillis() + 86_400_000L

        _likedTracks.update { currentLocalList ->
            val blacklist = getBlacklist()

            val serverList = serverTracks
                .filter { !blacklist.contains(it.id) }
                .map { t ->
                    val validLikedAt = t.likedAt?.takeIf { it in 1..maxAllowedTime }
                    t.copy(isLiked = true, likedAt = validLikedAt)
                }

            val serverIds = serverList.map { it.id }.toSet()

            val keptLocal = currentLocalList.filter {
                // What SoundCloud never knew about in the first place — local files, Spotify —
                // always survives a replace. Its own tracks only survive one the server could not
                // finish, where their absence means "not seen yet" rather than "not liked".
                val foreignToServer = (it.source != null && it.source != "soundcloud") || it.id <= 0L
                (foreignToServer || !serverListComplete) &&
                    !blacklist.contains(it.id) &&
                    !serverIds.contains(it.id)
            }.map { t ->
                val validLikedAt = t.likedAt?.takeIf { it in 1..maxAllowedTime }
                t.copy(likedAt = validLikedAt)
            }

            // Shared like the stored library is, so that an unchanged like is seen as unchanged when saved.
            val combined = com.alananasss.kittytune.domain.TrackCompaction.compact(keptLocal + serverList)

            combined.sortedByDescending { it.likedAt ?: 0L }
        }

        scheduleSave()
        if (currentUserId != null) isInStepWithSoundCloud = serverListComplete
        _isSyncing.value = false
        scope.launch {
            com.alananasss.kittytune.data.sync.SyncLikes.seedAllMissing()
        }
    }

    /**
     * Applies a surgical delta from SoundCloud mobile `update_collections` + `tracks/fetch`.
     * When nothing changed, avoids touching [_likedTracks], SQLite, or the UI list.
     */
    internal fun applyDeltaLikes(
        outcome: LikesDeltaSync.Outcome,
        currentUserId: Long,
    ) {
        val switchedAccount = syncUserBookkeeping(currentUserId)
        val fullReplace = switchedAccount || !outcome.baselineMatchedUser
        if (!fullReplace && !outcome.hasChanges) {
            isInStepWithSoundCloud = true
            _isSyncing.value = false
            return
        }

        val maxAllowedTime = System.currentTimeMillis() + 86_400_000L
        _likedTracks.update { currentLocalList ->
            val blacklist = getBlacklist()
            val addedClean = outcome.addedTracks
                .filter { !blacklist.contains(it.id) }
                .map { t ->
                    val validLikedAt = t.likedAt?.takeIf { it in 1..maxAllowedTime }
                    t.copy(isLiked = true, likedAt = validLikedAt)
                }

            val merged = if (fullReplace) {
                val addedIds = addedClean.mapTo(HashSet(addedClean.size)) { it.id }
                val foreignKept = currentLocalList.filter {
                    ((it.source != null && it.source != "soundcloud") || it.id <= 0L) &&
                        !blacklist.contains(it.id) &&
                        it.id !in addedIds
                }.map { t ->
                    t.copy(likedAt = t.likedAt?.takeIf { it in 1..maxAllowedTime })
                }
                foreignKept + addedClean
            } else {
                val byId = LinkedHashMap<Long, Track>(currentLocalList.size + addedClean.size)
                for (existing in currentLocalList) {
                    val isForeign = (existing.source != null && existing.source != "soundcloud") || existing.id <= 0L
                    if (existing.id in blacklist) continue
                    if (!isForeign && outcome.canRemove(existing)) continue
                    val updatedTs = if (!isForeign) outcome.updatedTimestamps[existing.id] else null
                    val validTs = (updatedTs ?: existing.likedAt)?.takeIf { it in 1..maxAllowedTime }
                    byId[existing.id] = if (updatedTs != null) {
                        existing.copy(
                            isLiked = true,
                            source = if (!isForeign) (existing.source ?: "soundcloud") else existing.source,
                            likedAt = validTs,
                        )
                    } else if (validTs != existing.likedAt) {
                        existing.copy(likedAt = validTs)
                    } else {
                        existing
                    }
                }
                for (added in addedClean) {
                    byId[added.id] = added
                }
                byId.values.toList()
            }

            com.alananasss.kittytune.domain.TrackCompaction.compact(merged)
                .sortedByDescending { it.likedAt ?: 0L }
        }

        scheduleSave()
        isInStepWithSoundCloud = true
        _isSyncing.value = false
        if (fullReplace || outcome.addedTracks.isNotEmpty()) {
            scope.launch {
                com.alananasss.kittytune.data.sync.SyncLikes.seedAllMissing()
            }
        }
    }

    private fun syncUserBookkeeping(currentUserId: Long?): Boolean {
        if (currentUserId == null) return false
        val lastUserId = prefs.getLong("last_synced_user_id", -1L)
        val switched = lastUserId != -1L && lastUserId != currentUserId
        if (switched) {
            prefs.remove(KEY_LOCALLY_UNLIKED_IDS)
        }
        prefs.putLong("last_synced_user_id", currentUserId)
        cachedUserId = currentUserId
        return switched
    }

    /**
     * Applies a like merged from a paired device.
     * Does NOT emit a new SyncEvent to prevent feedback loops.
     */
    fun applyRemoteLike(track: Track, likedAtMs: Long) {
        removeFromBlacklist(track.id)
        _likedTracks.update { current ->
            val safeSource = (track.source as? String) ?: "soundcloud"
            if (current.any { it.id == track.id }) {
                current.map {
                    if (it.id == track.id) {
                        it.copy(
                            isLiked = true,
                            source = safeSource,
                            likedAt = likedAtMs.takeIf { t -> t > 0 } ?: it.likedAt ?: System.currentTimeMillis()
                        )
                    } else it
                }.sortedByDescending { it.likedAt ?: 0L }
            } else {
                val newTrack = track.copy(
                    isLiked = true,
                    source = safeSource,
                    likedAt = likedAtMs.takeIf { it > 0 } ?: System.currentTimeMillis()
                )
                insertByLikeTime(current, newTrack)
            }
        }
        scheduleSave()
    }

    /**
     * Applies a batch of likes merged from a paired device in a single atomic update.
     * Prevents UI thrashing and repeated sorting for large libraries.
     */
    fun applyRemoteLikesBatch(tracks: List<Pair<Track, Long>>) {
        if (tracks.isEmpty()) return
        // One prefs read+write for the whole batch: the per-track version rewrote the
        // entire preferences file once per id, which is the write storm a big first
        // sync showed in the profiler.
        removeFromBlacklist(tracks.map { it.first.id })
        _likedTracks.update { current ->
            val trackMap = current.associateBy { it.id }.toMutableMap()
            val now = System.currentTimeMillis()
            for ((track, likedAtMs) in tracks) {
                val safeSource = (track.source as? String) ?: "soundcloud"
                val existing = trackMap[track.id]
                if (existing != null) {
                    trackMap[track.id] = existing.copy(
                        isLiked = true,
                        title = track.title ?: existing.title,
                        artworkUrl = track.artworkUrl ?: existing.artworkUrl,
                        durationMs = track.durationMs ?: existing.durationMs,
                        user = track.user ?: existing.user,
                        publisherMetadata = track.publisherMetadata ?: existing.publisherMetadata,
                        artists = track.artists ?: existing.artists,
                        source = safeSource,
                        likedAt = likedAtMs.takeIf { t -> t > 0 } ?: existing.likedAt ?: now,
                    )
                } else {
                    trackMap[track.id] = track.copy(
                        isLiked = true,
                        source = safeSource,
                        likedAt = likedAtMs.takeIf { it > 0 } ?: now,
                    )
                }
            }
            trackMap.values.sortedByDescending { it.likedAt ?: 0L }
        }
        scheduleSave()
    }

    /**
     * Applies an unlike merged from a paired device.
     */
    fun applyRemoteUnlike(trackId: Long) {
        addToBlacklist(trackId)
        _likedTracks.update { it.filterNot { t -> t.id == trackId } }
        scheduleSave()
    }

    /**
     * Applies a batch of unlikes merged from a paired device in a single atomic update.
     */
    fun applyRemoteUnlikesBatch(trackIds: Set<Long>) {
        if (trackIds.isEmpty()) return
        addToBlacklist(trackIds)
        _likedTracks.update { it.filterNot { t -> t.id in trackIds } }
        scheduleSave()
    }

    /**
     * Applies a playlist like/unlike merged from a paired device.
     */
    fun applyRemotePlaylistLike(playlistId: Long, liked: Boolean, permalinkUrl: String? = null, urn: String? = null) {
        val current = _likedPlaylists.value.toMutableSet()
        if (liked) {
            current.add(playlistId)
            DownloadManager.clearDeletedPlaylistId(playlistId)
        } else {
            current.remove(playlistId)
            // Optimistic: mark as deleted, revert if the DB check reveals it's user-created.
            // The previous runBlocking here froze the sync apply path (audit issue).
            DownloadManager.addDeletedPlaylistId(playlistId)
            scope.launch {
                try {
                    val db = com.alananasss.kittytune.data.local.AppDatabase.downloadDao
                    val p = db.getPlaylist(playlistId)
                    if (p?.isUserCreated == true) {
                        DownloadManager.clearDeletedPlaylistId(playlistId)
                    }
                } catch (_: Exception) {}
            }
        }
        _likedPlaylists.value = current
        DownloadManager.notifyLibraryUpdated()
        scheduleSave()
    }

    internal fun restorePlaylistLikes(ids: Set<Long>) {
        _likedPlaylists.value = _likedPlaylists.value + ids
        putStringSet(KEY_LIKED_PLAYLISTS, _likedPlaylists.value.map { it.toString() }.toSet())
    }

    fun clear() {
        isInStepWithSoundCloud = false
        com.alananasss.kittytune.data.sync.SyncLikes.discardPendingLikes()
        cachedUserId = null
        _recentPlaylistLikes.value = emptyList()
        _likedTracks.value = emptyList()
        _likedPlaylists.value = emptySet()
        _isSyncing.value = false
        // The table goes with the session: a login that did not clear it would meet its likes
        // again on the next launch, from a store nobody had written to since.
        pendingSaves.request()
        pendingSave?.cancel()
        scope.launch(dbWrites) { runCatching { likeDao.clear() } }
        prefs.remove(KEY_LIKED_TRACKS)
        prefs.remove(KEY_LIKED_PLAYLISTS)
        prefs.remove(KEY_LOCALLY_UNLIKED_IDS)
        prefs.remove("last_synced_user_id")
    }

    fun setSyncing(isSync: Boolean) {
        _isSyncing.value = isSync
    }

    /**
     * Writes the liked list to disk, at most once per burst (issue #33).
     *
     * ## Why this is coalesced
     *
     * [saveToPrefs] serialises the entire list. For a library of several thousand tracks that is
     * megabytes of JSON built from nothing, handed to [com.alananasss.kittytune.core.Prefs] as one
     * string, which then re-encodes the whole preference object around it and writes the file. Every
     * like paid for all of that, and [removeLike] paid for it on the caller's thread — so unliking
     * from a list did a multi-megabyte serialisation on the UI thread.
     *
     * Liking half a dozen tracks in a row therefore allocated the same library over and over in a few
     * seconds. That is the shape of churn that turns into a collection pause, and a pause in the wrong
     * place is the audio drop-out that was reported alongside the memory figures. Coalescing collapses
     * a burst into one write of the final state, which is the only state anyone wanted written.
     *
     * The window is short and the shutdown hook closes it, so nothing is lost by waiting; a like is
     * also already on its way to the server, which is where the next launch reads it from anyway.
     */
    private var pendingSave: Job? = null
    private val pendingSaves = SaveGeneration()
    private val dbWrites = Dispatchers.IO.limitedParallelism(1)

    private fun scheduleSave() {
        val ticket = pendingSaves.request()
        pendingSave?.cancel()
        pendingSave = scope.launch {
            delay(SAVE_COALESCE_MS)
            saveToDb(ticket)
        }
    }

    /**
     * Writes the liked list to the database, at most once per burst (issue #33).
     *
     * ## Why this is coalesced
     *
     * The save is a whole-library transaction: DELETE plus one INSERT per track. For a library of
     * several thousand that is thousands of rows paid per burst, and [removeLike] used to pay for
     * the whole-library serialisation on the caller's thread — so unliking from a list did a
     * multi-megabyte write on the UI thread.
     *
     * Liking half a dozen tracks in a row therefore did the same library-sized write over and
     * over in a few seconds. That is the shape of churn that turns into a collection pause, and a
     * pause in the wrong place is the audio drop-out that was reported alongside the memory
     * figures. Coalescing collapses a burst into one write of the final state, which is the only
     * state anyone wanted written.
     *
     * The window is short and the shutdown hook closes it, so nothing is lost by waiting; a like is
     * also already on its way to the server, which is where the next launch reads it from anyway.
     */
    private suspend fun saveToDb(ticket: Long? = null) {
        withContext(dbWrites + NonCancellable) {
            if (ticket != null && !pendingSaves.isCurrent(ticket)) return@withContext
            runCatching { likeDao.replaceAll(_likedTracks.value) }
                .onFailure { e ->
                    e.printStackTrace()
                }
            putStringSet(KEY_LIKED_PLAYLISTS, _likedPlaylists.value.map { it.toString() }.toSet())
        }
    }

    /** Long enough to swallow a run of likes, short enough that nobody could close the app inside it. */
    private const val SAVE_COALESCE_MS = 1_000L

    private fun loadFromDb() {
        // One-time migration. The library used to be one JSON string in the preferences map; it
        // moves to the table here and the prefs key goes, because leaving it would keep the
        // several-megabyte string resident in that map for the whole process (RAM, issue #33).
        val legacyJson = prefs.getString(KEY_LIKED_TRACKS, null)
        if (legacyJson != null) {
            // Migration path: parse the legacy JSON synchronously (it's already in memory, same
            // cost as the old load), populate the StateFlow immediately so the UI paints, and
            // write to the DB asynchronously — the previous runBlocking here on likeDao.replaceAll
            // blocked the startup thread for thousands of inserts.
            val parsed: List<Track> = try {
                val type: Type = object : TypeToken<List<Track>>() {}.type
                gson.fromJson(legacyJson, type) ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
            prefs.remove(KEY_LIKED_TRACKS)
            scope.launch(dbWrites) { runCatching { likeDao.replaceAll(parsed) } }
            populateFromLoaded(parsed)
        } else {
            // Normal path: load from the DB asynchronously. The previous runBlocking here on
            // likeDao.loadAll() blocked the startup thread for the whole library read — the
            // single biggest startup freeze on large libraries (audit issue). The UI paints an
            // empty library first, then populates once the DB read completes (typically <50 ms).
            scope.launch {
                val loaded = runCatching { likeDao.loadAll() }.getOrDefault(emptyList())
                populateFromLoaded(loaded)
            }
        }
    }

    /** Applies the loaded list to [_likedTracks], normalising likedAt and filtering the blacklist. */
    private fun populateFromLoaded(loaded: List<Track>) {
        // Several thousand likes repeat their artists and a handful of strings: shared, not copied (RAM).
        val restored = prepareStoredLikes(
            com.alananasss.kittytune.domain.TrackCompaction.compact(loaded), getBlacklist(), System.currentTimeMillis(),
        )
        _likedTracks.value = restored.tracks
        isReady = true
        readySignal.complete(Unit)

        val savedPlaylistIds = getStringSet(KEY_LIKED_PLAYLISTS).mapNotNull { it.toLongOrNull() }.toSet()
        _likedPlaylists.value = savedPlaylistIds
    }

    /**
     * Replaces a preview/30s snippet duration on a liked track once playback discovers the
     * full stream length so future renders stop showing 0:30 (#85).
     */
    fun healSnippetDuration(trackId: Long, realDurationMs: Long) {
        if (realDurationMs <= 45_000L) return
        val current = _likedTracks.value
        val idx = current.indexOfFirst { it.id == trackId }
        if (idx == -1) return
        val existing = current[idx]
        val recorded = existing.effectiveFullDurationMs ?: existing.durationMs ?: 0L
        if (recorded in 1L..45_000L) {
            val updated = existing.copy(fullDurationMs = realDurationMs, durationMs = realDurationMs)
            _likedTracks.value = current.toMutableList().apply { set(idx, updated) }
            scheduleSave()
        }
    }
}


internal fun insertByLikeTime(current: List<Track>, added: Track): List<Track> {
    val time = added.likedAt ?: 0L
    var previous = Long.MAX_VALUE
    var index = 0
    for (track in current) {
        val date = track.likedAt ?: 0L
        if (date > previous) return (listOf(added) + current).sortedByDescending { it.likedAt ?: 0L }
        if (date > time) index++
        previous = date
    }
    return ArrayList<Track>(current.size + 1).apply {
        addAll(current.subList(0, index))
        add(added)
        addAll(current.subList(index, current.size))
    }
}
