package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.sync.SyncPlaylists
import com.alananasss.kittytune.audio.DrmStreamDownloader
import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.*
import com.alananasss.kittytune.data.network.PlaylistLikeItem
import com.alananasss.kittytune.data.network.PlaylistLikeRequest
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.SoundCloudApi
import com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository
import com.alananasss.kittytune.data.network.fetchTracksByIdsMobile
import com.alananasss.kittytune.data.network.getMePreferMobile
import com.alananasss.kittytune.data.network.getPlaylistMobile
import com.alananasss.kittytune.domain.*
import com.alananasss.kittytune.utils.Logger
import com.mpatric.mp3agic.ID3v24Tag
import com.mpatric.mp3agic.Mp3File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Desktop port of the Android DownloadManager.
 * Context/filesDir -> AppDirs; SAF DocumentFile output -> real java.io.File dirs;
 * getString -> str(). Widevine/HLS-DRM downloads are not portable to desktop, so DRM
 * streams are skipped by StreamResolver; plain HLS is remuxed to .m4a with FFmpeg.
 */
object DownloadManager {
    const val LIKES_BATCH_ID = -1L

    private const val CONCURRENT_DOWNLOAD_LIMIT = 4
    private val downloadSemaphore = Semaphore(CONCURRENT_DOWNLOAD_LIMIT)

    // Deliberately never purged: downloadBatch starts jobs without the activeJobs guard, so this map
    // is what actually serializes two downloads of the same track (they would otherwise interleave
    // writes into the same temp file). Entries are ~100 bytes per unique track id downloaded this
    // session — bounded by the library, not by time. Removing entries on completion has a race with
    // a queued waiter that makes parallel same-track downloads possible again, which is a worse
    // trade than a fixed few-KB map.
    private val trackMutexes = ConcurrentHashMap<Long, Mutex>()

    private val dao get() = AppDatabase.downloadDao
    private val prefs = PlayerPreferences()
    private val tokenManager = TokenManager

    private val initialization = com.alananasss.kittytune.core.ProcessInitializer()
    private val api: SoundCloudApi by lazy { RetrofitClient.create() }
    // Supervised: one failed launch used to cancel the scope's plain Job, and every download after
    // that silently did nothing for the rest of the session (no error, no queue movement).
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val maintenance = com.alananasss.kittytune.core.CoalescingTask(scope)
    private val client: OkHttpClient
        get() = com.alananasss.kittytune.data.network.ProxyManager.getOkHttpClient()

    private val pendingDeletes = PendingFileDeletes(
        scope,
        isUsed = { path -> dao.getAllTracksList().any { it.localAudioPath == path || it.localArtworkPath == path } },
    )

    private fun trackUrns(trackIds: List<Long>): List<String> =
        trackIds.filter { it > 0 }.map { "soundcloud:tracks:$it" }

    /** Only tracks SoundCloud holds are reordered there: the others live on this device only. */
    private fun mergeReorderedTrackIds(remoteTrackIds: List<Long>, reorderedTrackIds: List<Long>): List<Long> {
        val remoteSet = remoteTrackIds.toHashSet()
        val orderedIds = reorderedTrackIds.filter { it > 0 && it in remoteSet }.distinct()
        val orderedSet = orderedIds.toSet()
        return orderedIds + remoteTrackIds.filter { it > 0 && it !in orderedSet }
    }

    private fun playlistUpdateRequest(
        playlist: Playlist,
        trackIds: List<Long>,
        title: String = playlist.title.orEmpty(),
        description: String = playlist.description.orEmpty(),
        genre: String = playlist.genre.orEmpty(),
        tagList: String = playlist.tagList.orEmpty(),
        isPublic: Boolean = playlist.sharing == "public",
        setType: String? = playlist.setType,
        releaseDate: String? = playlist.releaseDate,
        permalink: String? = playlist.permalink
    ): PlaylistUpdateRequest = PlaylistUpdateRequest(
        trackUrns = trackUrns(trackIds),
        title = title, description = description, genre = genre, tagList = tagList, isPublic = isPublic,
        setType = setType, releaseDate = releaseDate, permalink = permalink
    )

    private suspend fun updateRemotePlaylist(playlistId: Long, request: PlaylistUpdateRequest) {
        val response = api.updatePlaylist(playlistId, request)
        if (!response.isSuccessful) {
            // DataDome captcha handling was dropped with the PKCE auth migration (same call
            // as Android): OAuth tokens no longer trip the bot detection, and the desktop
            // port never had the captcha browser anyway — fail fast with the server's body.
            val errorBody = runCatching { response.errorBody()?.string() }.getOrNull()
            throw Exception("SoundCloud playlist update failed (${response.code()}): ${errorBody ?: response.message()}")
        }
        SoundCloudPlaylistRepository.invalidate(playlistId)
        AutoDownloadLibrary.playlistChanged(playlistId)
        com.alananasss.kittytune.ui.library.PlaylistDetailCache.invalidate(playlistId.toString())
    }

    private val _downloadProgress = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val downloadProgress = _downloadProgress.asStateFlow()

    private val _batches = MutableStateFlow<Map<Long, DownloadBatch>>(emptyMap())

    /** The lists being downloaded, paused ones included, oldest first. */
    val batches = _batches.asStateFlow()

    private val _singleDownloads = MutableStateFlow<Map<Long, Track>>(emptyMap())

    /** The songs being downloaded on their own rather than from a list. */
    val singleDownloads = _singleDownloads.asStateFlow()

    private val _storageTrigger = MutableStateFlow(0)
    val storageTrigger = _storageTrigger.asStateFlow()

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    val debouncedStorageTrigger: Flow<Int> = _storageTrigger.asStateFlow().debounce(500L)

    private val _libraryUpdated = MutableSharedFlow<Unit>(replay = 0, extraBufferCapacity = 64)
    val libraryUpdated = _libraryUpdated.asSharedFlow()

    fun notifyLibraryUpdated() {
        _libraryUpdated.tryEmit(Unit)
    }

    private val _deletedPlaylistIds = MutableStateFlow<Set<Long>>(emptySet())
    val deletedPlaylistIds = _deletedPlaylistIds.asStateFlow()

    private val _trackRemovedFromPlaylist = MutableSharedFlow<Pair<Long, Long>>(extraBufferCapacity = 64)
    val trackRemovedFromPlaylist = _trackRemovedFromPlaylist.asSharedFlow()

    private val _trackPutBack = MutableSharedFlow<TrackPutBack>(extraBufferCapacity = 64)

    /** Tracks whose removal was undone. */
    val trackPutBack = _trackPutBack.asSharedFlow()

    fun addDeletedPlaylistId(playlistId: Long) {
        var changed = false
        _deletedPlaylistIds.update { current ->
            if (!current.contains(playlistId)) {
                changed = true
                current + playlistId
            } else current
        }
        if (changed) {
            _libraryUpdated.tryEmit(Unit)
        }
    }

    fun clearDeletedPlaylistId(playlistId: Long) {
        var changed = false
        _deletedPlaylistIds.update { current ->
            if (current.contains(playlistId)) {
                changed = true
                current - playlistId
            } else current
        }
        if (changed) {
            _libraryUpdated.tryEmit(Unit)
        }
    }

    fun clearDeletedPlaylistIds(ids: Set<Long>) {
        var changed = false
        _deletedPlaylistIds.update { current ->
            val next = current - ids
            if (next.size != current.size) {
                changed = true
                next
            } else current
        }
        if (changed) {
            _libraryUpdated.tryEmit(Unit)
        }
    }

    lateinit var downloadedIds: StateFlow<Set<Long>>

    private val activeJobs = DownloadJobs(scope)
    private val activePlaylistJobs = ConcurrentHashMap<Long, Job>()

    fun hasEnoughFreeStorage(minBytes: Long = 25L * 1024 * 1024): Boolean {
        return try {
            val freeSpace = AppDirs.audioCacheDir.usableSpace
            freeSpace > minBytes
        } catch (e: Exception) {
            true
        }
    }

    fun init() {
        initialization.initialize {
            downloadedIds = dao.getDownloadedTrackIds()
                .map { ids -> ids.toSet() }
                .distinctUntilChanged()
                .stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = emptySet())
        }
        refreshStoredLibrary()
        pendingDeletes.start()
    }

    private fun refreshStoredLibrary() {
        maintenance.launch {
            try {
                dao.fixNegativeIdPlaylistsUserCreated()

                var cursor = 0L
                while (true) {
                    val page = dao.coverCandidates(cursor)
                    if (page.isEmpty()) break
                    cursor = page.last().id
                    val broken = page.filter { it.localArtworkPath.isEmpty() || File(it.localArtworkPath).length() == 0L }
                    val online = trackBatches(broken.map { it.id }) { ids ->
                        api.fetchTracksByIdsMobile(ids.split(",").map(String::toLong))
                    }
                    for (track in broken) {
                        val url = online[track.id]?.fullResArtwork ?: continue
                        if (url.startsWith("http")) dao.repairCover(track, url)
                    }
                    if (online.isNotEmpty()) _libraryUpdated.tryEmit(Unit)
                }

                val allPlaylists = dao.getAllPlaylists().first()
                val currentLiked = LikeRepository.likedPlaylists.value
                allPlaylists.forEach { localPlaylist ->
                    val isExternal = ExternalPlaylists.isExternalPermalink(localPlaylist.permalinkUrl)
                    val isLiked = currentLiked.contains(localPlaylist.id)
                    if (LikeRepository.isReady && !localPlaylist.isUserCreated && localPlaylist.id > 0 && !isExternal && !isLiked) {
                        if (!dao.hasDownloadedPlaylistTrack(localPlaylist.id)) {
                            dao.deletePlaylist(localPlaylist.id)
                            dao.deletePlaylistRefs(localPlaylist.id)
                        }
                    }
                }

                // Missing files can belong to a temporarily disconnected drive.
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("DownloadManager", "Failed to cleanup legacy cached playlists or verify integrity", e)
            }
        }
    }

    private fun sanitizeFilename(name: String): String {
        var clean = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        val reserved = listOf("CON", "PRN", "AUX", "NUL", "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9", "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9")
        if (reserved.any { clean.equals(it, ignoreCase = true) }) clean = "sanitized_$clean"
        if (clean.length > 200) clean = clean.substring(0, 200)
        return clean
    }

    /** Resolve the output directory (custom download location or default Music\KittyTune). */
    private fun outputDirFor(subDir: String?): File {
        val custom = prefs.getDownloadLocation()
        val root = if (custom != null) File(custom) else AppDirs.defaultDownloadDir
        val dir = if (subDir != null) File(root, sanitizeFilename(subDir)) else root
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun deleteFileByPath(path: String) {
        if (path.isEmpty()) return
        if (path.startsWith("exo_cache://")) return // legacy Android DRM path, N/A on desktop
        pendingDeletes.delete(File(path))
    }

    suspend fun removeAllContent(includeAudio: Boolean, includeImages: Boolean) {
        if (includeAudio) AutoDownloadLibrary.turnOff()
        withContext(Dispatchers.IO) {
            val allTracks = dao.getAllTracks().first()
            allTracks.forEach { track ->
                if (track.isUserLocalMedia) return@forEach
                var updatedTrack = track
                var changed = false
                if (includeAudio && track.localAudioPath.isNotEmpty()) {
                    deleteFileByPath(track.localAudioPath)
                    updatedTrack = updatedTrack.copy(localAudioPath = "")
                    changed = true
                }
                if (includeImages && track.localArtworkPath.isNotEmpty()) {
                    deleteFileByPath(track.localArtworkPath)
                    updatedTrack = updatedTrack.copy(localArtworkPath = "")
                    changed = true
                }
                if (changed) dao.updateTrack(updatedTrack)
            }
            _storageTrigger.update { it + 1 }
        }
    }

    /** Why SoundCloud did not create a playlist; the library keeps nothing in that case. */
    class PlaylistCreateException(val blockedBySoundCloud: Boolean, message: String, cause: Throwable? = null) :
        Exception(message, cause)

    /**
     * Signed in, the playlist is made on SoundCloud first (`POST /playlists`, the body the official app sends)
     * and only then added to the library under SoundCloud's id; if SoundCloud does not make it, this throws
     * [PlaylistCreateException] and the library is left as it was, so no local-only copy pretends to be synced.
     * In guest mode the playlist is local.
     */
    suspend fun createUserPlaylist(name: String, isPublic: Boolean = true): Long {
        var serverId: Long? = null
        if (!tokenManager.isGuestMode()) {
            val response = try {
                api.createPlaylist(PlaylistCreateRequest(PlaylistCreatePayload(title = name, isPublic = isPublic)))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                throw PlaylistCreateException(false, "POST /playlists failed: ${e.message}", e)
            }
            if (!response.isSuccessful) {
                val error = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
                val blocked = response.code() == 403 && com.alananasss.kittytune.data.network.RetrofitClient.isDataDomeBody(error)
                throw PlaylistCreateException(blocked, "POST /playlists answered ${response.code()}: ${error.take(200)}")
            }
            serverId = createdPlaylistId(response.body())
                ?: throw PlaylistCreateException(false, "POST /playlists answered ${response.code()} without a playlist id")
        }
        val finalId = serverId ?: -(System.currentTimeMillis())
        val playlist = LocalPlaylist(
            id = finalId,
            title = name,
            artist = com.alananasss.kittytune.data.local.PlayerPreferences().getCachedUsername() ?: str("me_artist"),
            artworkUrl = "",
            trackCount = 0,
            isUserCreated = true
        )
        dao.insertPlaylist(playlist)
        _libraryUpdated.emit(Unit)
        return finalId
    }

    /**
     * Puts [trackIds], what a copy could not hold past SoundCloud's 500 songs, in parts of it (issue #128). They are made
     * straight away rather than appended: a copy with songs SoundCloud has since withdrawn reads back short, and nothing
     * is ever appended to a list read short (issue #171).
     *
     * @param always the original is in parts too, so its copy is, whatever the setting says of new ones.
     */
    internal suspend fun addPartsToCopy(copyId: Long, title: String, isPublic: Boolean, trackIds: List<Long>, always: Boolean) {
        if (trackIds.isEmpty()) return
        if (!always && !com.alananasss.kittytune.data.local.PlayerPreferences().getPlaylistOverflowPartsEnabled()) {
            _playlistEditEvents.tryEmit(PlaylistEditEvent.Full(copyId, trackIds.size))
            return
        }
        val head = Playlist(
            id = copyId, title = title, artworkUrl = null, calculatedArtworkUrl = null, trackCount = null, user = null,
            sharing = if (isPublic) "public" else "private",
        )
        // Not in the caller's scope: leaving the page must not stop halfway.
        scope.async {
            try {
                trackIds.chunked(PlaylistTrackEdits.MAX_TRACKS).forEachIndexed { i, chunk -> createPart(head, i + 2, chunk) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Logger.e("DownloadManager", "could not make the parts of copy $copyId", e)
                _playlistEditEvents.tryEmit(PlaylistEditEvent.SyncFailed(copyId))
            }
            _libraryUpdated.tryEmit(Unit)
        }.await()
    }

    /** A playlist SoundCloud just made as a copy ([PlaylistCopy]), in the library like one created here. */
    internal suspend fun keepCopiedPlaylist(id: Long, title: String, artworkUrl: String, trackCount: Int) {
        dao.insertPlaylist(
            LocalPlaylist(
                id = id,
                title = title,
                artist = com.alananasss.kittytune.data.local.PlayerPreferences().getCachedUsername() ?: str("me_artist"),
                artworkUrl = artworkUrl,
                trackCount = trackCount,
                isUserCreated = true,
            )
        )
        _libraryUpdated.emit(Unit)
    }

    /** SoundCloud's id in the `POST /playlists` answer: `{"playlist":{"urn":"soundcloud:playlists:N",…}}`. */
    internal fun createdPlaylistId(body: com.google.gson.JsonElement?): Long? {
        val root = body?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val playlist = root.get("playlist")?.takeIf { it.isJsonObject }?.asJsonObject ?: root
        fun idOf(o: com.google.gson.JsonObject): Long? =
            o.get("id")?.takeIf { it.isJsonPrimitive }?.asString?.toLongOrNull()
                ?: o.get("urn")?.takeIf { it.isJsonPrimitive }?.asString?.substringAfterLast(':')?.toLongOrNull()
        return idOf(playlist)?.takeIf { it > 0 } ?: idOf(root)?.takeIf { it > 0 }
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) = addTracksToPlaylistBulk(playlistId, listOf(track))

    suspend fun isTrackInPlaylist(playlistId: Long, trackId: Long): Boolean = dao.getRef(playlistId, trackId) != null

    /** What happened to an edit of a SoundCloud playlist that the user should hear about (issue #171). */
    sealed class PlaylistEditEvent {
        abstract val playlistId: Long
        /** [rejected] tracks were not added: SoundCloud keeps [PlaylistTrackEdits.MAX_TRACKS] at most. */
        data class Full(override val playlistId: Long, val rejected: Int) : PlaylistEditEvent()
        /** The edit could not be written to SoundCloud and was undone here. */
        data class SyncFailed(override val playlistId: Long) : PlaylistEditEvent()
        /** Past 500, tracks went to the playlist's part [partTitle] on SoundCloud (issue #128). */
        data class SpilledToPart(override val playlistId: Long, val partTitle: String) : PlaylistEditEvent()
    }

    private val _playlistEditEvents = MutableSharedFlow<PlaylistEditEvent>(extraBufferCapacity = 16)
    val playlistEditEvents = _playlistEditEvents.asSharedFlow()

    private class IncompletePlaylistException(playlistId: Long, got: Int, expected: Int?) :
        Exception("SoundCloud sent $got of ${expected ?: "?"} tracks for playlist $playlistId; not writing that back")

    /**
     * The playlist as SoundCloud holds it, for an edit that writes its track list back.
     *
     * Refuses a list shorter than the playlist's own count: sending it back would delete every track
     * it is missing, and a missing list (null) used to go out as an empty one.
     */
    private suspend fun fetchPlaylistForEdit(playlistId: Long): Playlist {
        val playlist = api.getPlaylistMobile(playlistId, forceRefresh = true)
        if (!PlaylistTrackEdits.isComplete(playlist.trackCount, playlist.tracks)) {
            throw IncompletePlaylistException(playlistId, playlist.tracks?.size ?: 0, playlist.trackCount)
        }
        return playlist
    }

    private fun Playlist.remoteTrackIds(): List<Long> = tracks.orEmpty().map { it.id }

    /**
     * [playlist] with its parts' tracks after its own when it heads a chain (issue #128), as it is otherwise.
     *
     * For everything that reads a playlist to play or show it outside its own screen (a library card's play
     * button, the track options, the details sheet): SoundCloud only gives the head, and those would play its
     * first 500 tracks. A part that cannot be read is left out.
     */
    suspend fun joinPlaylistParts(playlist: Playlist): Playlist {
        val partIds = PlaylistPartsStore.partsOf(playlist.id)
        if (partIds.isEmpty()) return playlist.withLocalTracks()
        val parts = coroutineScope {
            partIds.map { id -> async { runCatching { api.getPlaylistMobile(id) }.getOrNull() } }.awaitAll()
        }.filterNotNull()
        if (parts.isEmpty()) return playlist.withLocalTracks()
        val seen = HashSet<Long>()
        val joined = (playlist.tracks.orEmpty() + parts.flatMap { it.tracks.orEmpty() }).filter { seen.add(it.id) }
        return playlist.copy(
            tracks = joined,
            trackCount = (playlist.trackCount ?: 0) + parts.sumOf { it.trackCount ?: 0 },
        ).withLocalTracks()
    }

    private suspend fun Playlist.withLocalTracks(): Playlist {
        val held = tracks.orEmpty()
        val all = withLocalTracks(id, held)
        return if (all === held) this else copy(tracks = all, trackCount = trackCount?.plus(all.size - held.size))
    }

    /** [remote] with the songs of other services this device keeps in [playlistId], where they were put (issue #208). */
    suspend fun withLocalTracks(playlistId: Long, remote: List<Track>): List<Track> {
        if (playlistId <= 0) return remote
        val addedAt = dao.getAddedAtForPlaylist(playlistId)
        return PlaylistTrackEdits.mergeLocalTracks(
            remote = remote,
            remoteId = { it.id },
            localOrder = dao.getTracksForPlaylistSync(playlistId),
            localId = { it.id },
            isLocalOnly = { !PlaylistTrackEdits.isSoundCloudTrack(it.id, it.source) },
            convert = { local ->
                Track(
                    id = local.id,
                    title = local.title,
                    artworkUrl = local.localArtworkPath.ifEmpty { local.artworkUrl },
                    durationMs = local.duration,
                    user = User(0, local.artist, null),
                    likedAt = addedAt[local.id]?.takeIf { it > 0 },
                    source = local.playbackSource,
                    permalinkUrl = local.permalinkUrl,
                )
            },
        )
    }

    /**
     * Which of [playlistIds] hold [trackId]: from this device's rows, and for the ones on SoundCloud from the
     * last list read there, since those rows only cover what was added or downloaded here.
     */
    suspend fun playlistsHolding(trackId: Long, playlistIds: List<Long>): Set<Long> = withContext(Dispatchers.IO) {
        val here = dao.playlistsWithTrack(trackId).toSet()
        playlistIds.filterTo(HashSet()) { id ->
            id in here || (id > 0 && (listOf(id) + PlaylistPartsStore.partsOf(id)).any { part ->
                SoundCloudPlaylistRepository.fetcher
                    .peekCached(com.alananasss.kittytune.data.network.playlistUrnForId(part))
                    ?.tracks.orEmpty().any { it.id == trackId }
            })
        }
    }

    /**
     * Brings the parts of [headId] in line with the head on SoundCloud (issue #128), after an edit of the head.
     *
     * - Sharing: a head made private whose parts stayed public would still show their tracks on the profile.
     * - Title: "Night" gets "Night (2)", "Night (3)"…; the chain holds by the part lines, not the names.
     *
     * The desktop does not send covers to SoundCloud (a cover set here stays on this computer), so there is no
     * cover to pass on; KittyTune Android passes its uploads on to the parts. Each part keeps its tracks and its
     * description with its part line. Runs under the head's lock, so call it after an edit's own lock is released.
     */
    suspend fun syncPartsWithHead(headId: Long) {
        if (headId <= 0 || PlaylistPartsStore.partsOf(headId).isEmpty() || tokenManager.isGuestMode()) return
        runCatching {
            PlaylistTrackEdits.withPlaylistLock(headId) {
                val head = api.getPlaylistMobile(headId, forceRefresh = true)
                val isPublic = head.sharing == "public"
                for (part in fetchPartsForEdit(headId)) {
                    val index = PlaylistParts.parse(part.description)?.index ?: continue
                    val title = PlaylistParts.partTitle(head.title.orEmpty(), index)
                    if (part.title != title || (part.sharing == "public") != isPublic) {
                        updateRemotePlaylist(part.id, playlistUpdateRequest(part, part.remoteTrackIds(), title = title, isPublic = isPublic))
                        // This device's copy too: the "Linked playlists" dialog names parts from it.
                        dao.updatePlaylistTitle(part.id, title)
                    }
                }
            }
        }.onFailure {
            Logger.e("DownloadManager", "could not bring the parts of $headId in line: ${it.message}")
            _playlistEditEvents.tryEmit(PlaylistEditEvent.SyncFailed(headId))
        }
    }

    /** The playlist edits of [playlistId] go through: its head when it is a part (issue #128). */
    fun chainHeadOf(playlistId: Long): Long = PlaylistPartsStore.headOf(playlistId) ?: playlistId

    /**
     * The parts of [headId] as SoundCloud holds them, in order, for an edit.
     * A part SoundCloud no longer has (deleted elsewhere) is unlinked here and skipped.
     */
    private suspend fun fetchPartsForEdit(headId: Long): List<Playlist> {
        val out = mutableListOf<Playlist>()
        for (partId in PlaylistPartsStore.partsOf(headId)) {
            try {
                out += fetchPlaylistForEdit(partId)
            } catch (e: retrofit2.HttpException) {
                if (e.code() != 404) throw e
                Logger.i("DownloadManager", "part $partId of playlist $headId is gone, unlinking it")
                PlaylistPartsStore.removePart(headId, partId)
            }
        }
        return out
    }

    /**
     * Creates part [index] of [head] on SoundCloud holding [trackIds], with the head's sharing and the part line
     * in its description, and links it here. Returns its id.
     */
    private suspend fun createPart(head: Playlist, index: Int, trackIds: List<Long>): Long {
        val title = PlaylistParts.partTitle(head.title.orEmpty(), index)
        val isPublic = head.sharing == "public"
        val response = api.createPlaylist(
            PlaylistCreateRequest(PlaylistCreatePayload(title = title, isPublic = isPublic), trackUrns = trackUrns(trackIds))
        )
        if (!response.isSuccessful) throw Exception("SoundCloud refused to create part $index of ${head.id} (${response.code()})")
        val partId = createdPlaylistId(response.body())
            ?: throw Exception("SoundCloud created part $index of ${head.id} without an id")
        // Linked before the description is written: if that write fails the tracks still read as one here.
        PlaylistPartsStore.addPart(head.id, partId)
        updateRemotePlaylist(
            partId,
            playlistUpdateRequest(
                playlist = head.copy(id = partId, title = title, description = null),
                trackIds = trackIds,
                title = title,
                description = PlaylistParts.marker(head.id, index),
                isPublic = isPublic,
                // The part has its own address and is a plain playlist, whatever the head is.
                setType = null,
                releaseDate = null,
                permalink = null,
            )
        )
        Logger.i("DownloadManager", "created part $index ($partId) of playlist ${head.id} with ${trackIds.size} tracks")
        return partId
    }

    /** Every SoundCloud track of [headId]'s chain, head first, for counting it. */
    private fun chainTrackIds(head: Playlist, parts: List<Playlist>): List<Long> =
        head.remoteTrackIds() + parts.flatMap { it.remoteTrackIds() }

    /**
     * Reads which of the account's playlists [owned] are parts of another one, from their part lines (issue #128).
     *
     * The list SoundCloud gives may leave descriptions out: a playlist without one is only fetched in full
     * when its title looks like a part of another owned playlist ("Title (2)", "Title #2").
     */
    suspend fun discoverPlaylistParts(owned: List<Playlist>) {
        // A playlist deleted here a moment ago can still be in the list SoundCloud sent.
        val deleted = _deletedPlaylistIds.value
        val ownedIds = owned.map { it.id }.filter { it > 0 && it !in deleted }.toHashSet()
        val found = HashMap<Long, MutableList<Pair<Int, Long>>>()
        for (playlist in owned) {
            if (playlist.id <= 0 || playlist.id in deleted) continue
            var ref = PlaylistParts.parse(playlist.description)
            if (ref == null && playlist.description == null) {
                val title = playlist.title.orEmpty()
                val looksLikePart = owned.any { other ->
                    other.id != playlist.id && PlaylistParts.numberedAfter(other.title.orEmpty(), title) != null
                }
                if (looksLikePart) {
                    ref = runCatching { PlaylistParts.parse(api.getPlaylistMobile(playlist.id).description) }.getOrNull()
                }
            }
            if (ref != null && ref.headId != playlist.id && ref.headId in ownedIds) {
                found.getOrPut(ref.headId) { mutableListOf() } += ref.index to playlist.id
            }
        }
        PlaylistPartsStore.replaceFromDiscovery(
            found.mapValues { (_, parts) -> parts.sortedBy { it.first }.map { it.second } },
            ownedIds,
        )
    }

    /** Puts [tracks] at the end of this device's copy of [headId], which holds the whole chain. */
    private suspend fun addChainTracksLocally(headId: Long, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val incomplete = tracks.filter { it.title.isNullOrBlank() || it.user == null }.map { it.id }
        val hydrated = if (incomplete.isEmpty()) emptyMap() else runCatching {
            api.fetchTracksByIdsMobile(incomplete).associateBy { it.id }
        }.getOrDefault(emptyMap())
        dao.addMembers(headId, tracks.map { trackStub(hydrated[it.id] ?: it) }, System.currentTimeMillis())
    }

    /**
     * Links the account's playlist [partId] after the last part of [headId] (issue #128): its description gets
     * the part line, and its tracks join the head here. Returns whether SoundCloud took the change.
     */
    suspend fun linkPlaylistPart(headId: Long, partId: Long): Boolean = withContext(Dispatchers.IO) {
        if (headId <= 0 || partId <= 0 || headId == partId || tokenManager.isGuestMode()) return@withContext false
        runCatching {
            PlaylistTrackEdits.withPlaylistLock(headId) {
                val head = fetchPlaylistForEdit(headId)
                val parts = fetchPartsForEdit(headId)
                val index = (parts.mapNotNull { PlaylistParts.parse(it.description)?.index }.maxOrNull() ?: 1) + 1
                val part = fetchPlaylistForEdit(partId)
                updateRemotePlaylist(
                    partId,
                    playlistUpdateRequest(part, part.remoteTrackIds(), description = PlaylistParts.withMarker(part.description, headId, index))
                )
                PlaylistPartsStore.addPart(headId, partId)
                addChainTracksLocally(headId, part.tracks.orEmpty())
                setLocalTrackCount(headId, countTracks(headId, chainTrackIds(head, parts + part)))
            }
            _libraryUpdated.tryEmit(Unit)
        }.onFailure { Logger.e("DownloadManager", "could not link playlist $partId to $headId: ${it.message}") }.isSuccess
    }

    /**
     * Turns the part [partId] of [headId] back into a playlist of its own: its part line goes, and its tracks
     * leave this device's copy of the head. Returns whether SoundCloud took the change.
     */
    suspend fun unlinkPlaylistPart(headId: Long, partId: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            PlaylistTrackEdits.withPlaylistLock(headId) {
                val part = fetchPlaylistForEdit(partId)
                updateRemotePlaylist(
                    partId,
                    playlistUpdateRequest(part, part.remoteTrackIds(), description = PlaylistParts.withoutMarker(part.description))
                )
                PlaylistPartsStore.removePart(headId, partId)
                val head = fetchPlaylistForEdit(headId)
                val others = fetchPartsForEdit(headId)
                val stay = chainTrackIds(head, others).toHashSet()
                part.remoteTrackIds().filter { it !in stay }.forEach { dao.removeTrackFromPlaylist(headId, it) }
                setLocalTrackCount(headId, countTracks(headId, chainTrackIds(head, others)))
            }
            _libraryUpdated.tryEmit(Unit)
        }.onFailure { Logger.e("DownloadManager", "could not unlink playlist $partId from $headId: ${it.message}") }.isSuccess
    }

    private suspend fun setLocalTrackCount(playlistId: Long, count: Int) {
        val playlist = dao.getPlaylist(playlistId) ?: return
        if (playlist.trackCount != count) dao.updatePlaylist(playlist.copy(trackCount = count.coerceAtLeast(0)))
    }

    /**
     * What SoundCloud holds ([remoteTrackIds]) plus the tracks of other services kept here. Counting this device's
     * refs alone said 0 for a playlist filled on the website.
     */
    private suspend fun countTracks(playlistId: Long, remoteTrackIds: Collection<Long> = emptyList()): Int =
        if (remoteTrackIds.isEmpty()) dao.playlistSize(playlistId)
        else (remoteTrackIds + dao.playlistIds(playlistId)).toSet().size

    /** Whether SoundCloud holds the track list of [playlistId], so that counting the refs here is not enough. */
    private fun isHeldOnline(playlistId: Long) = playlistId > 0 && !tokenManager.isGuestMode()

    /**
     * Takes the title and track count the account gives for one of the user's own playlists.
     *
     * Left alone after a recent edit from here: SoundCloud may still be listing what came before it.
     */
    suspend fun refreshOwnPlaylist(online: Playlist) {
        if (PlaylistTrackEdits.editedSince(online.id, System.currentTimeMillis() - OWN_EDIT_SETTLES_MS)) return
        val local = dao.getPlaylist(online.id) ?: return
        // A head's count on SoundCloud is its own 500 at most: this device's copy counts the whole chain (issue #128).
        val count = if (PlaylistPartsStore.partsOf(online.id).isNotEmpty()) local.trackCount else online.trackCount?.plus(
            dao.getTracksForPlaylistSync(online.id).count { !PlaylistTrackEdits.isSoundCloudTrack(it.id, it.source) }
        ) ?: local.trackCount
        val updated = local.copy(
            title = online.title?.takeIf { it.isNotBlank() } ?: local.title,
            trackCount = count,
            isUserCreated = true,
        )
        if (updated != local) dao.updatePlaylist(updated)
    }

    private const val OWN_EDIT_SETTLES_MS = 60_000L

    private fun trackStub(track: Track) =
            LocalTrack(
                id = track.id,
                title = track.title ?: str("untitled_track"),
                artist = track.displayArtist.ifBlank { track.user?.username ?: str("unknown_artist") },
                artworkUrl = track.fullResArtwork,
                duration = track.effectiveFullDurationMs ?: 0L,
                localAudioPath = "",
                localArtworkPath = "",
                source = track.source?.takeIf { it != "soundcloud" },
                permalinkUrl = track.permalinkUrl.takeIf { track.source != null && track.source != "soundcloud" },
            )

    /**
     * Drops this device's refs to tracks an owned SoundCloud playlist no longer holds (issue #171).
     *
     * [remoteTrackIds] is the list the caller read at [fetchedAtMs]. Nothing is dropped if an edit of
     * the playlist ran since — the list may predate it — or for a track being added right now.
     */
    suspend fun reconcileOwnedPlaylistRefs(playlistId: Long, remoteTrackIds: List<Long>, fetchedAtMs: Long) {
        if (playlistId <= 0 || PlaylistTrackEdits.editedSince(playlistId, fetchedAtMs)) return
        // Tracks from other services are never on SoundCloud: they are not stale, just local.
        val local = dao.getTracksForPlaylistSync(playlistId)
            .filter { PlaylistTrackEdits.isSoundCloudTrack(it.id, it.source) }
            .map { it.id }
        val stale = PlaylistTrackEdits.staleLocalRefs(local, remoteTrackIds, PlaylistTrackEdits.pendingAdds(playlistId))
        stale.forEach { dao.removeTrackFromPlaylist(playlistId, it) }
        setLocalTrackCount(playlistId, countTracks(playlistId, remoteTrackIds))
        if (stale.isNotEmpty()) {
            Logger.i("DownloadManager", "playlist $playlistId: dropped ${stale.size} local refs SoundCloud does not hold")
            _libraryUpdated.tryEmit(Unit)
        }
    }

    /** The account's playlist [id] with its parts, exactly as SoundCloud holds it, or null when it cannot all be read. */
    internal suspend fun readOwnPlaylist(id: Long): Playlist? = try {
        // SoundCloud may still answer with what came before an edit made here a moment ago.
        if (PlaylistTrackEdits.editedSince(id, System.currentTimeMillis() - 60_000L) || PlaylistTrackEdits.pendingAdds(id).isNotEmpty()) null
        else {
            val head = fetchPlaylistForEdit(id)
            val tracks = (head.tracks.orEmpty() + fetchPartsForEdit(id).flatMap { it.tracks.orEmpty() }).distinctBy { it.id }
            val nameless = tracks.filter { it.title.isNullOrBlank() || it.user == null }.map { it.id }
            val named = if (nameless.isEmpty()) emptyMap() else api.fetchTracksByIdsMobile(nameless).associateBy { it.id }
            head.copy(tracks = withLocalTracks(id, tracks.map { named[it.id] ?: it }))
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long, syncToCloud: Boolean = true): TrackRemoval {
        val removal = TrackRemoval(playlistId, trackId)
        _trackRemovedFromPlaylist.tryEmit(playlistId to trackId)
        removal.job = scope.launch {
            removal.localOrder = dao.getTracksForPlaylistSync(playlistId).map { it.id }
            val ref = dao.getRef(playlistId, trackId)
            val countBefore = dao.getPlaylist(playlistId)?.trackCount ?: 0
            dao.removeTrackFromPlaylist(playlistId, trackId)
            setLocalTrackCount(playlistId, if (isHeldOnline(playlistId)) countBefore - 1 else countTracks(playlistId))

            // Before an undo can start: the song put back must be the last word.
            SyncPlaylists.removed(playlistId, trackId)
            removal.localRef.complete(ref)

            if (syncToCloud && playlistId > 0 && !tokenManager.isGuestMode()) {
                try {
                    PlaylistTrackEdits.withPlaylistLock(playlistId) {
                        val onlinePlaylist = fetchPlaylistForEdit(playlistId)
                        val trackIds = onlinePlaylist.remoteTrackIds().toMutableList()
                        if (trackIds.remove(trackId)) {
                            removal.remoteId = playlistId
                            removal.remoteOrder = onlinePlaylist.remoteTrackIds()
                            updateRemotePlaylist(playlistId, playlistUpdateRequest(onlinePlaylist, trackIds))
                        }
                        // Not in the head: in one of its parts (issue #128). An emptied part goes.
                        val parts = fetchPartsForEdit(playlistId).toMutableList()
                        if (trackId !in onlinePlaylist.remoteTrackIds()) {
                            for ((i, part) in parts.withIndex()) {
                                val partIds = part.remoteTrackIds().toMutableList()
                                if (!partIds.remove(trackId)) continue
                                removal.remoteId = part.id
                                removal.remoteOrder = part.remoteTrackIds()
                                if (partIds.isEmpty()) {
                                    api.deletePlaylist(part.id)
                                    PlaylistPartsStore.removePart(playlistId, part.id)
                                    parts.removeAt(i)
                                } else {
                                    updateRemotePlaylist(part.id, playlistUpdateRequest(part, partIds))
                                    parts[i] = part.copy(tracks = part.tracks.orEmpty().filter { it.id != trackId })
                                }
                                break
                            }
                        }
                        setLocalTrackCount(playlistId, countTracks(playlistId, trackIds + parts.flatMap { it.remoteTrackIds() }))
                    }
                } catch (e: Exception) {
                    Logger.e("DownloadManager", "could not remove track $trackId from playlist $playlistId: ${e.message}")
                    _playlistEditEvents.tryEmit(PlaylistEditEvent.SyncFailed(playlistId))
                }
            }
            _storageTrigger.update { it + 1 }
            _libraryUpdated.tryEmit(Unit)
        }
        removal.job.invokeOnCompletion { removal.localRef.complete(null) }
        return removal
    }

    /**
     * Puts [track] back where [removal] took it from: here at once, and on SoundCloud once the removal itself is over
     * there. What changed in the playlist in between stays.
     */
    fun undoTrackRemoval(removal: TrackRemoval, track: Track) {
        val playlistId = removal.playlistId
        // Marked at once: a playlist page reading SoundCloud right now must not drop it again (issue #171).
        PlaylistTrackEdits.startAdding(playlistId, listOf(track.id))
        scope.launch {
            try {
                removal.localRef.await()?.let { dao.insertPlaylistTrackRef(it) }
                SyncPlaylists.added(playlistId, listOf(track.id))
                val count = dao.getPlaylist(playlistId)?.trackCount ?: 0
                setLocalTrackCount(playlistId, if (isHeldOnline(playlistId)) count + 1 else countTracks(playlistId))
                _trackPutBack.tryEmit(TrackPutBack(playlistId, track, removal.localOrder))
                _libraryUpdated.tryEmit(Unit)

                removal.job.join()
                val remoteId = removal.remoteId
                if (remoteId == 0L) return@launch
                val isThere = PlaylistTrackEdits.withPlaylistLock(playlistId) {
                    // An emptied part was deleted, and another one may have been filled up since.
                    if (remoteId != playlistId && remoteId !in PlaylistPartsStore.partsOf(playlistId)) return@withPlaylistLock false
                    val online = fetchPlaylistForEdit(remoteId)
                    val current = online.remoteTrackIds()
                    val ids = PlaylistTrackEdits.putBack(current, track.id, removal.remoteOrder)
                    if (ids.size > PlaylistTrackEdits.MAX_TRACKS) return@withPlaylistLock false
                    if (ids != current) {
                        updateRemotePlaylist(remoteId, playlistUpdateRequest(online, ids))
                        // With parts, this device's copy already counts the whole chain.
                        if (PlaylistPartsStore.partsOf(playlistId).isEmpty()) setLocalTrackCount(playlistId, countTracks(playlistId, ids))
                    }
                    true
                }
                if (!isThere) addTrackToPlaylist(playlistId, track).await()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("DownloadManager", "could not put track ${track.id} back in playlist $playlistId: ${e.message}")
                _playlistEditEvents.tryEmit(PlaylistEditEvent.SyncFailed(playlistId))
            } finally {
                PlaylistTrackEdits.finishAdding(playlistId, listOf(track.id))
                _storageTrigger.update { it + 1 }
                _libraryUpdated.tryEmit(Unit)
            }
        }
    }

    fun swapTrackOrder(playlistId: Long, trackId1: Long, trackId2: Long) {
        scope.launch {
            val ref1 = dao.getRef(playlistId, trackId1); val ref2 = dao.getRef(playlistId, trackId2)
            if (ref1 != null && ref2 != null) {
                dao.updatePlaylistTrackRef(ref1.copy(addedAt = ref2.addedAt))
                dao.updatePlaylistTrackRef(ref2.copy(addedAt = ref1.addedAt))
                SyncPlaylists.reordered(playlistId)
            }
        }
    }

    fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<Long>) {
        scope.launch {
            val baseTime = System.currentTimeMillis()
            dao.reorderMembers(playlistId, orderedTrackIds, baseTime)
            SyncPlaylists.reordered(playlistId)
        }
    }

    fun syncPlaylistOrderOnline(playlistId: Long, newOrderIds: List<Long>) {
        scope.launch {
            if (playlistId > 0 && !tokenManager.isGuestMode()) {
                try {
                    PlaylistTrackEdits.withPlaylistLock(playlistId) {
                        val onlinePlaylist = fetchPlaylistForEdit(playlistId)
                        val parts = fetchPartsForEdit(playlistId)
                        if (parts.isEmpty()) {
                            val finalTrackIds = mergeReorderedTrackIds(onlinePlaylist.remoteTrackIds(), newOrderIds)
                            updateRemotePlaylist(playlistId, playlistUpdateRequest(onlinePlaylist, finalTrackIds))
                        } else {
                            // The order runs across the head and its parts: lay the chain out again, 500 a list,
                            // and write only the lists that changed (issue #128).
                            val targets = listOf(onlinePlaylist) + parts
                            val lists = targets.map { it.remoteTrackIds() }
                            val repacked = PlaylistParts.repack(lists, newOrderIds)
                                ?: throw Exception("playlist $playlistId: the new order does not fit its parts")
                            targets.forEachIndexed { i, target ->
                                if (repacked[i] != lists[i]) updateRemotePlaylist(target.id, playlistUpdateRequest(target, repacked[i]))
                            }
                        }
                    }
                } catch (e: Exception) {
                    Logger.e("DownloadManager", "could not reorder playlist $playlistId: ${e.message}")
                    _playlistEditEvents.tryEmit(PlaylistEditEvent.SyncFailed(playlistId))
                }
            }
        }
    }

    fun updatePlaylistCover(playlistId: Long, sourceFile: File, title: String? = null, artist: String? = null) {
        scope.launch {
            try {
                val file = File(AppDirs.imageCacheDir, "playlist_cover_$playlistId.jpg")
                sourceFile.copyTo(file, overwrite = true)
                val playlist = dao.getPlaylist(playlistId)
                if (playlist != null) {
                    dao.updatePlaylist(playlist.copy(localCoverPath = file.absolutePath))
                } else {
                    dao.insertPlaylist(
                        LocalPlaylist(
                            id = playlistId,
                            title = title ?: str("untitled_track"),
                            artist = artist ?: str("unknown_artist"),
                            artworkUrl = file.absolutePath,
                            localCoverPath = file.absolutePath,
                            trackCount = 0,
                            isUserCreated = true,
                            permalinkUrl = null,
                            isAlbum = false,
                            isDownloaded = false
                        )
                    )
                }
            } catch (e: Exception) { e.printStackTrace() }
        }
    }

    fun editPlaylistMetadata(
        playlistId: Long, newTitle: String, newDescription: String? = null, newSharing: String? = null,
        newTagList: String? = null, newPermalink: String? = null, newGenre: String? = null,
        newSetType: String? = null, newReleaseDate: String? = null, syncToCloud: Boolean = true
    ) {
        scope.launch {
            dao.updatePlaylistTitle(playlistId, newTitle)
            SyncPlaylists.renamed(playlistId, newTitle)
            if (syncToCloud && playlistId > 0 && !tokenManager.isGuestMode()) {
                try {
                    PlaylistTrackEdits.withPlaylistLock(playlistId) {
                        val onlinePlaylist = fetchPlaylistForEdit(playlistId)
                        val request = playlistUpdateRequest(
                            playlist = onlinePlaylist,
                            trackIds = onlinePlaylist.remoteTrackIds(),
                            title = newTitle,
                            description = newDescription ?: onlinePlaylist.description.orEmpty(),
                            genre = newGenre ?: onlinePlaylist.genre.orEmpty(),
                            tagList = newTagList ?: onlinePlaylist.tagList.orEmpty(),
                            isPublic = newSharing?.let { it == "public" } ?: (onlinePlaylist.sharing == "public"),
                            setType = newSetType ?: onlinePlaylist.setType,
                            releaseDate = newReleaseDate ?: onlinePlaylist.releaseDate,
                            permalink = newPermalink ?: onlinePlaylist.permalink
                        )
                        updateRemotePlaylist(playlistId, request)
                    }
                    // Its parts follow its title and sharing (issue #128).
                    syncPartsWithHead(playlistId)
                } catch (e: Exception) {
                    Logger.e("DownloadManager", "could not edit playlist $playlistId: ${e.message}")
                    _playlistEditEvents.tryEmit(PlaylistEditEvent.SyncFailed(playlistId))
                }
            }
            _storageTrigger.update { it + 1 }
            _libraryUpdated.tryEmit(Unit)
        }
    }

    fun getAllPlaylistsFlow() = dao.getAllPlaylists()
    /** The account's own playlists, parts of longer ones included (issue #128). */
    fun getOwnedPlaylistsWithPartsFlow() = dao.getUserPlaylists()

    /** The account's own playlists, without the parts of longer ones: those read as their head (issue #128). */
    fun getUserPlaylistsFlow() = kotlinx.coroutines.flow.combine(dao.getUserPlaylists(), PlaylistPartsStore.chains) { playlists, chains ->
        val parts = chains.values.flatten().toHashSet()
        if (parts.isEmpty()) playlists else playlists.filter { it.id !in parts }
    }
    fun isPlaylistInLibraryFlow(playlistId: Long) = dao.getPlaylistFlow(playlistId)

    fun importPlaylistToLibrary(
        playlist: Playlist,
        tracks: List<Track>,
        syncToCloud: Boolean = true,
        isDownloaded: Boolean? = null,
        likePlaylist: Boolean = true
    ) {
        scope.launch { storePlaylist(playlist, tracks, syncToCloud, isDownloaded, likePlaylist) }
    }

    private suspend fun storePlaylist(
        playlist: Playlist, tracks: List<Track>, syncToCloud: Boolean, isDownloaded: Boolean?,
        likePlaylist: Boolean,
    ) {
        // A radio is saved under its seed route, not under a transient
        // remote playlist id. This is what lets the library reopen the
        // exact snapshot the detail page liked.
        val libraryId = ExternalPlaylists.libraryIdFor(playlist.permalinkUrl, playlist.id)
        val targetPlaylist = if (libraryId != playlist.id) playlist.copy(id = libraryId) else playlist

        if (likePlaylist && targetPlaylist.id != 0L) {
            LikeRepository.togglePlaylistLike(
                playlistId = targetPlaylist.id,
                isLiked = true,
                permalink = targetPlaylist.permalinkUrl,
                urn = targetPlaylist.urn
            )
        }

        val existing = dao.getPlaylist(targetPlaylist.id)
        // Another service's list says so through syncToCloud when its link and urn do not.
        val isOnSoundCloud = (syncToCloud || targetPlaylist.urn?.startsWith("soundcloud:") == true) &&
            LocalPlaylistCopy.isOnSoundCloud(targetPlaylist.id, targetPlaylist.permalinkUrl, targetPlaylist.urn)
        if (isOnSoundCloud && LikeRepository.isPlaylistLiked(targetPlaylist.id)) {
            LikeRepository.rememberPlaylistLike(targetPlaylist)
        }
        if (isOnSoundCloud && isDownloaded != true &&
            LocalPlaylistCopy.isNeedlessForLike(targetPlaylist, existing, tokenManager.isGuestMode())
        ) return

        val isUserCreatedFinal = targetPlaylist.id < 0 || (existing?.isUserCreated == true)
        val localCover = existing?.localCoverPath ?: (if (targetPlaylist.id < 0) targetPlaylist.calculatedArtworkUrl ?: targetPlaylist.artworkUrl else null)
        val isDownloadedFinal = isDownloaded ?: (existing?.isDownloaded ?: false)
        val baseTime = System.currentTimeMillis()

        val firstTrackArt = tracks.firstOrNull { it.fullResArtwork.isNotBlank() && !it.fullResArtwork.contains("picsum") && !it.fullResArtwork.contains("avatars") }?.fullResArtwork ?: ""
        val rawArt = if (!targetPlaylist.artworkUrl.isNullOrEmpty() && !targetPlaylist.artworkUrl.contains("avatars")) {
            targetPlaylist.artworkUrl.replace("large", "t500x500")
        } else if (!targetPlaylist.calculatedArtworkUrl.isNullOrEmpty() && !targetPlaylist.calculatedArtworkUrl.contains("avatars")) {
            targetPlaylist.calculatedArtworkUrl.replace("large", "t500x500")
        } else {
            firstTrackArt
        }

        val localPlaylist = LocalPlaylist(
            id = targetPlaylist.id,
            title = targetPlaylist.title ?: str("untitled_track"),
            artist = targetPlaylist.user?.username ?: str("unknown_artist"),
            artworkUrl = rawArt,
            localCoverPath = localCover,
            // The tracks may not be loaded yet.
            trackCount = maxOf(tracks.size, targetPlaylist.trackCount ?: 0),
            isUserCreated = isUserCreatedFinal,
            permalinkUrl = targetPlaylist.permalinkUrl,
            isAlbum = targetPlaylist.isRealAlbum,
            addedAt = existing?.addedAt ?: baseTime,
            isDownloaded = isDownloadedFinal
        )
        dao.insertPlaylist(localPlaylist)

        dao.addMembers(targetPlaylist.id, tracks.map(::trackStub), baseTime)
        _libraryUpdated.tryEmit(Unit)
    }

    /**
     * Forgets this computer's copies of the account's own playlists that SoundCloud no longer has.
     *
     * A playlist deleted on the website, or on another device, used to stay in the library here for good: nothing
     * dropped the copy of an owned playlist. [listedIds] is the account's complete list; a copy missing from it is
     * only forgotten once SoundCloud answers 404 for it, so a playlist made a moment ago (not listed yet) or a
     * network hiccup never costs one. Downloaded copies stay: their files are the user's.
     */
    suspend fun forgetPlaylistsGoneFromSoundCloud(listedIds: Set<Long>) {
        if (tokenManager.isGuestMode()) return
        val candidates = dao.getAllPlaylists().first().filter {
            it.id > 0 && it.isUserCreated && !it.isDownloaded && it.id !in listedIds &&
                System.currentTimeMillis() - it.addedAt > 10 * 60_000L
        }.take(10)
        for (local in candidates) {
            val gone = try {
                api.getPlaylistMobile(local.id, forceRefresh = true)
                false
            } catch (e: retrofit2.HttpException) {
                e.code() == 404
            } catch (_: Exception) {
                false
            }
            if (!gone) continue
            Logger.i("DownloadManager", "playlist ${local.id} is gone from SoundCloud, forgetting it here")
            SyncPlaylists.deleted(local.id)
            PlaylistPartsStore.headOf(local.id)?.let { PlaylistPartsStore.removePart(it, local.id) }
            PlaylistPartsStore.removeHead(local.id)
            dao.deletePlaylist(local.id)
            dao.deletePlaylistRefs(local.id)
            _deletedPlaylistIds.update { it + local.id }
        }
        if (candidates.isNotEmpty()) {
            dao.cleanUnreferencedEmptyTracks()
            _libraryUpdated.tryEmit(Unit)
        }
    }

    /** Drops the copies older versions made of liked playlists, for those the account does list. */
    suspend fun dropNeedlessPlaylistCopies(listedOnline: Set<Long>) {
        val needless = dao.getAllPlaylists().first().filter {
            it.id in listedOnline && LocalPlaylistCopy.isNeedless(it, tokenManager.isGuestMode()) &&
                // A station is filed in its folder under the key of its copy.
                it.permalinkUrl?.contains("-stations") != true
        }
        if (needless.isEmpty()) return
        needless.forEach { dao.deleteLikedPlaylistCopy(it.id) }
        dao.cleanUnreferencedEmptyTracks()
    }

    fun deletePlaylist(playlistId: Long, syncToCloud: Boolean = true, forceUserCreated: Boolean? = null, forcePermalink: String? = null) {
        AutoDownloadLibrary.setPlaylist(playlistId, on = false)
        scope.launch {
            val playlistToDelete = dao.getPlaylist(playlistId)
            val externalPermalink = forcePermalink ?: playlistToDelete?.permalinkUrl

            // Radios and provider lists only exist in the local library; they
            // must never be unliked/deleted on SoundCloud.
            if (syncToCloud && playlistId > 0 && !ExternalPlaylists.isExternalPermalink(externalPermalink) && !tokenManager.isGuestMode()) {
                val token = tokenManager.getAccessToken()
                if (!token.isNullOrEmpty()) {
                    try {
                        val permalink = forcePermalink ?: playlistToDelete?.permalinkUrl ?: ""
                        val targetUrn = com.alananasss.kittytune.data.network.likeTargetUrn(playlistId, permalink)
                        val isUserCreated = forceUserCreated ?: playlistToDelete?.isUserCreated ?: false
                        if (isUserCreated) {
                            // A head's parts are the rest of the same playlist: they go with it (issue #128).
                            for (partId in PlaylistPartsStore.partsOf(playlistId)) {
                                runCatching { api.deletePlaylist(partId) }
                                    .onFailure { Logger.w("DownloadManager", "could not delete part $partId of $playlistId: ${it.message}") }
                                dao.deletePlaylist(partId)
                                dao.deletePlaylistRefs(partId)
                            }
                            PlaylistPartsStore.removeHead(playlistId)
                            val response = api.deletePlaylist(playlistId)
                            if (response.code() == 401) SessionManager.requestSessionRefresh(force = true)
                            else if (response.isSuccessful) {
                                SoundCloudPlaylistRepository.invalidate(playlistId)
                                com.alananasss.kittytune.ui.library.PlaylistDetailCache.invalidate(playlistId.toString())
                            }
                        } else {
                            val payload = PlaylistLikeRequest(likes = listOf(PlaylistLikeItem(targetUrn)))
                            val response = api.unlikePlaylist(payload)
                            if (response.code() == 401) SessionManager.requestSessionRefresh(force = true)
                        }
                    } catch (e: Exception) { e.printStackTrace() }
                }
            }

            val playlistTracks = dao.getTracksForPlaylistSync(playlistId)
            // First: an exchange running right now would otherwise bring the playlist back.
            if (syncToCloud || playlistId < 0) SyncPlaylists.deleted(playlistId)
            dao.deletePlaylist(playlistId)
            dao.deletePlaylistRefs(playlistId)
            if (syncToCloud) {
                HistoryRepository.removeFromHistory(playlistId)
                _deletedPlaylistIds.update { it + playlistId }
            }

            // Being on the list does not make a file the list's: a song downloaded on its own stays downloaded.
            playlistTracks.forEach { track ->
                if (track.isUserLocalMedia || !isPlaylistDownloadFile(track.localAudioPath, playlistId)) return@forEach
                val remainingRefCount = dao.getPlaylistRefCount(track.id)
                val remainingDownloadedRefCount = dao.getDownloadedPlaylistRefCount(track.id, excludePlaylistId = playlistId)
                if (remainingRefCount == 0 && track.id != 0L) {
                    deleteFileByPath(track.localAudioPath)
                    deleteFileByPath(track.localArtworkPath)
                    dao.deleteTrack(track.id)
                } else if (remainingDownloadedRefCount == 0 && track.id != 0L) {
                    val local = dao.getTrack(track.id)
                    if (local != null) {
                        deleteFileByPath(local.localAudioPath)
                        dao.updateTrack(local.copy(localAudioPath = ""))
                    }
                }
            }
            dao.cleanUnreferencedEmptyTracks()

            _storageTrigger.update { it + 1 }
            _libraryUpdated.tryEmit(Unit)
            MusicManager.notifyPlaylistDeleted(playlistId)
        }
    }

    fun removePlaylistDownloads(playlistId: Long, tracks: List<Track>? = null) {
        AutoDownloadLibrary.setPlaylist(playlistId, on = false)
        scope.launch {
            val playlist = dao.getPlaylist(playlistId)
            if (playlist != null) {
                dao.setPlaylistDownloaded(playlistId, false)
            }

            val dbTracks = dao.getTracksForPlaylistSync(playlistId)
            val allTrackIds = (dbTracks.map { it.id } + (tracks?.map { it.id } ?: emptyList())).toSet()
            val isUserOrLiked = playlist?.isUserCreated == true || playlistId < 0L || LikeRepository.isPlaylistLiked(playlistId)

            if (!isUserOrLiked) {
                dao.deletePlaylistRefs(playlistId)
            }

            allTrackIds.forEach { trackId ->
                if (trackId != 0L) {
                    val otherDownloadedRefs = dao.getDownloadedPlaylistRefCount(trackId, excludePlaylistId = playlistId)
                    if (otherDownloadedRefs == 0 && !AutoDownloadLibrary.keeps(trackId)) {
                        val local = dao.getTrack(trackId)
                        if (local != null && !local.isUserLocalMedia) {
                            deleteFileByPath(local.localAudioPath)
                            val refCount = dao.getPlaylistRefCount(trackId)
                            if (refCount > 0 || isUserOrLiked) {
                                dao.updateTrack(local.copy(localAudioPath = ""))
                            } else {
                                deleteFileByPath(local.localArtworkPath)
                                dao.deleteTrack(trackId)
                            }
                        }
                    }
                }
            }

            if (!isUserOrLiked) {
                if (playlist != null) {
                    dao.deletePlaylist(playlistId)
                }
                MusicManager.notifyPlaylistDeleted(playlistId)
            }

            dao.cleanUnreferencedEmptyTracks()
            _storageTrigger.update { it + 1 }
            _libraryUpdated.tryEmit(Unit)
        }
    }

    /** Removes the likes' downloads, which are then not kept up by themselves any more either. */
    fun removeDownloads(tracks: List<Track>) {
        AutoDownloadLibrary.setLikes(false)
        scope.launch { dropDownloads(tracks.map { it.id }) }
    }

    /** Deletes the files of [ids], except the songs a downloaded playlist holds. */
    internal suspend fun dropDownloads(ids: List<Long>) {
        ids.forEach { trackId ->
            if (trackId != 0L) {
                val downloadedRefs = dao.getDownloadedPlaylistRefCount(trackId, excludePlaylistId = -1L)
                if (downloadedRefs == 0) {
                    val local = dao.getTrack(trackId)
                    if (local != null && !local.isUserLocalMedia) {
                        deleteFileByPath(local.localAudioPath)
                        val refCount = dao.getPlaylistRefCount(trackId)
                        if (refCount > 0) {
                            dao.updateTrack(local.copy(localAudioPath = ""))
                        } else {
                            deleteFileByPath(local.localArtworkPath)
                            dao.deleteTrack(trackId)
                        }
                    }
                }
            }
        }
        dao.cleanUnreferencedEmptyTracks()
        _storageTrigger.update { it + 1 }
        _libraryUpdated.tryEmit(Unit)
    }

    fun toggleSaveArtist(user: User) {
        scope.launch {
            val userId = user.numericId
            val isSpotifyArtist = user.urn?.startsWith("spotify") == true || user.permalink?.length == 22
            val isOtherExternalArtist = user.urn?.let {
                it.startsWith("deezer:") || it.startsWith("tidal:") || it.startsWith("qobuz:") || it.startsWith("vk:")
            } == true
            if (isOtherExternalArtist) return@launch
            val isSaved = dao.getArtist(userId) != null
            val spotifyId = if (isSpotifyArtist) user.permalink ?: user.urn?.removePrefix("spotify:artist:") else null
            val playerPrefs = spotifyId?.takeIf { it.isNotBlank() }?.let {
                com.alananasss.kittytune.data.local.PlayerPreferences()
            }
            // Publish the catalogue mapping before the saved-artist row becomes observable.
            if (!isSaved && spotifyId != null) playerPrefs?.saveSpotifyArtistMapping(userId, spotifyId)
            if (isSaved) dao.deleteArtist(userId)
            else dao.insertArtist(LocalArtist(userId, user.username ?: str("menu_go_artist"), user.avatarUrl ?: "", user.trackCount))

            if (isSpotifyArtist) {
                if (spotifyId != null && playerPrefs != null) {
                    if (isSaved) {
                        playerPrefs.removeSpotifyArtistMapping(userId)
                        if (playerPrefs.isSpotifyArtistLiked(spotifyId)) {
                            playerPrefs.toggleLikeSpotifyArtist(spotifyId)
                        }
                    } else {
                        if (!playerPrefs.isSpotifyArtistLiked(spotifyId)) {
                            playerPrefs.toggleLikeSpotifyArtist(spotifyId)
                        }
                    }
                }
                _libraryUpdated.tryEmit(Unit)
                return@launch
            }

            if (!tokenManager.isGuestMode()) {
                try {
                    if (isSaved) api.unfollowUser(userId)
                    else {
                        val answer = api.followUser(userId)
                        // Refused (they blocked this account, or an age limit): not left in the library as followed.
                        if (!answer.followed(user.username) && answer.code() in 400..499) dao.deleteArtist(userId)
                    }
                } catch (e: Exception) { e.printStackTrace() }
            }
            _libraryUpdated.tryEmit(Unit)
        }
    }

    fun isArtistSavedFlow(artistId: Long) = dao.getArtistFlow(artistId)
    fun getSavedArtists() = dao.getAllSavedArtists()
    suspend fun isArtistSaved(artistId: Long): Boolean = dao.getArtist(artistId) != null
    suspend fun saveArtist(user: User) = dao.insertArtist(LocalArtist(user.numericId, user.username ?: "", user.avatarUrl ?: "", user.trackCount))
    suspend fun deleteArtist(artistId: Long) = dao.deleteArtist(artistId)

    private val followingsSyncMutex = Mutex()
    private val followingsPrefs by lazy {
        com.alananasss.kittytune.core.NamedPrefs("kittytune_followings_sync_v1")
    }
    @Volatile
    private var lastFollowingsSyncCheckMs: Long = 0L

    private const val FOLLOWINGS_CHECK_COOLDOWN_MS = 2 * 60 * 1000L
    private const val FOLLOWINGS_PROFILE_TTL_MS = 6 * 60 * 60 * 1000L
    private const val FOLLOWINGS_FETCH_BATCH_SIZE = 100
    private const val FOLLOWINGS_FETCH_CONCURRENCY = 4
    private const val PREF_FOLLOWINGS_PROFILE_REFRESH_MS = "last_profile_refresh_ms"
    private const val PREF_FOLLOWINGS_USER_ID = "last_user_id"

    fun resetFollowingsSyncCache() {
        lastFollowingsSyncCheckMs = 0L
        followingsPrefs.clear()
    }

    fun refreshFollowings(force: Boolean = false) {
        scope.launch {
            refreshFollowingsNow(force)
        }
    }

    suspend fun refreshFollowingsNow(force: Boolean = false) {
        followingsSyncMutex.withLock {
            try {
                if (tokenManager.isGuestMode()) return@withLock
                val now = System.currentTimeMillis()
                if (!force && now - lastFollowingsSyncCheckMs < FOLLOWINGS_CHECK_COOLDOWN_MS) {
                    return@withLock
                }

                val syncedViaMobile = runCatching {
                    syncFollowingsViaMobile(force = force, now = now)
                }.onFailure { e ->
                    if (e is CancellationException) throw e
                }.getOrDefault(false)

                if (syncedViaMobile) {
                    lastFollowingsSyncCheckMs = now
                    return@withLock
                }

                syncFollowingsViaGraphQl(now = now)
                lastFollowingsSyncCheckMs = now
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private suspend fun syncFollowingsViaMobile(force: Boolean, now: Long): Boolean {
        val followedIds = LinkedHashSet<Long>()
        val firstPage = api.getMyFollowingUrnsMobile()
        firstPage.collection.forEach { item ->
            com.alananasss.kittytune.data.network.parseSoundCloudUrnId(item.targetUrn)?.let(followedIds::add)
        }
        var nextUrl = firstPage.nextUrl
        var pageCount = 0
        while (!nextUrl.isNullOrBlank() && pageCount < 20) {
            val nextPage = api.getMobileFollowingsNextPage(nextUrl)
            nextPage.collection.forEach { item ->
                com.alananasss.kittytune.data.network.parseSoundCloudUrnId(item.targetUrn)?.let(followedIds::add)
            }
            nextUrl = nextPage.nextUrl
            pageCount++
        }

        val orderedIds = followedIds.toList()
        if (orderedIds.isEmpty()) {
            return true
        }

        val existingById = dao.getAllSavedArtists().first().associateBy { it.id }
        val lastProfileRefreshMs = followingsPrefs.getLong(PREF_FOLLOWINGS_PROFILE_REFRESH_MS, 0L)
        val cachedUserId = followingsPrefs.getLong(PREF_FOLLOWINGS_USER_ID, 0L)
        val currentUserId = LikeRepository.lastSyncedUserId() ?: 0L
        val userChanged = currentUserId > 0L && cachedUserId > 0L && currentUserId != cachedUserId
        val missingIds = orderedIds.filter { it !in existingById }
        val shouldRefreshAll = force ||
            existingById.isEmpty() ||
            userChanged ||
            (now - lastProfileRefreshMs >= FOLLOWINGS_PROFILE_TTL_MS)

        if (!shouldRefreshAll && missingIds.isEmpty()) {
            return true
        }

        val idsToFetch = if (shouldRefreshAll) orderedIds else missingIds
        val fetchedUsers = fetchMobileUsersByIds(idsToFetch)
        val artists = idsToFetch.mapIndexedNotNull { index, id ->
            val user = fetchedUsers[id] ?: return@mapIndexedNotNull null
            LocalArtist(
                id = id,
                username = user.username ?: "",
                avatarUrl = user.avatarUrl ?: "",
                trackCount = user.trackCount,
                savedAt = now - (index * 1000L)
            )
        }
        if (artists.isNotEmpty()) {
            dao.insertArtists(artists)
        }

        if (shouldRefreshAll) {
            followingsPrefs.putLong(PREF_FOLLOWINGS_PROFILE_REFRESH_MS, now)
            if (currentUserId > 0L) {
                followingsPrefs.putLong(PREF_FOLLOWINGS_USER_ID, currentUserId)
            }
        }
        return true
    }

    private suspend fun fetchMobileUsersByIds(ids: List<Long>): Map<Long, User> = coroutineScope {
        if (ids.isEmpty()) return@coroutineScope emptyMap()
        val semaphore = Semaphore(FOLLOWINGS_FETCH_CONCURRENCY)
        val chunks = ids.chunked(FOLLOWINGS_FETCH_BATCH_SIZE)
        val fetched = chunks.map { chunk ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val urns = chunk.map { "soundcloud:users:$it" }
                    api.fetchUsersMobile(
                        com.alananasss.kittytune.data.network.MobileUrnsFetchRequest(urns)
                    ).collection.map { it.toDomainUser() }
                }
            }
        }.awaitAll().flatten()
        fetched.filter { it.numericId != 0L }.associateBy { it.numericId }
    }

    private suspend fun syncFollowingsViaGraphQl(now: Long) {
        val me = api.getMePreferMobile()
        val allFollowings = mutableListOf<User>()

        var nextCursor: String?
        val userSchema = "urn permalink username avatarUrl firstName lastName city country countryCode tracksCount playlistCount followersCount followingsCount verified isPro description userAvatarUrlTemplate visualUrlTemplate stationUrns createdAt badges"
        val followingsQuery = "query UserFollowingsQuery(\$input: UserFollowsInput!) { userFollowings(input: \$input) { pageInfo { endCursor } items { user { $userSchema } } } }"

        val req = GraphQlFollowsRequest(
            operationName = "UserFollowingsQuery",
            query = followingsQuery,
            variables = GraphQlFollowsVariables(GraphQlFollowsInput(urn = "soundcloud:users:${me.id}", first = 200, after = null))
        )
        val firstPage = api.getUserFollowingsGraphQL(req)
        val result = firstPage.data?.userFollowings
        result?.items?.forEach { it.user?.let { u -> allFollowings.add(u) } }
        nextCursor = result?.pageInfo?.endCursor

        var safetyCount = 0
        while (nextCursor != null && safetyCount < 20) {
            val nextReq = req.copy(variables = GraphQlFollowsVariables(GraphQlFollowsInput(urn = "soundcloud:users:${me.id}", first = 200, after = nextCursor)))
            val page = api.getUserFollowingsGraphQL(nextReq)
            val pageResult = page.data?.userFollowings
            pageResult?.items?.forEach { it.user?.let { u -> allFollowings.add(u) } }
            nextCursor = pageResult?.pageInfo?.endCursor
            safetyCount++
        }

        val artists = allFollowings.filter { it.numericId != 0L }.mapIndexed { index, user ->
            LocalArtist(
                id = user.numericId,
                username = user.username ?: "",
                avatarUrl = user.avatarUrl ?: "",
                trackCount = user.trackCount,
                savedAt = now - (index * 1000L)
            )
        }
        if (artists.isNotEmpty()) {
            dao.insertArtists(artists)
        }
        followingsPrefs.putLong(PREF_FOLLOWINGS_PROFILE_REFRESH_MS, now)
    }

    /** Saves [playlist] with all its [tracks] in the library and downloads the [chosen] ones. */
    fun downloadPlaylist(playlist: Playlist, tracks: List<Track>, chosen: List<Track> = tracks) {
        val batchId = ExternalPlaylists.libraryIdFor(playlist.permalinkUrl, playlist.id)
        val title = playlist.title ?: "Playlist"
        val folderName = sanitizeFilename("${title}_${playlist.id}")
        downloadBatch(chosen, batchId, playlist.title.orEmpty(), playlist.artworkUrl ?: playlist.calculatedArtworkUrl, folderName) {
            storePlaylist(playlist, tracks, syncToCloud = true, isDownloaded = true, likePlaylist = true)
        }
    }

    /** Downloads [tracks] in their order. [prepare] runs first, inside the download, so stopping it stops that too. */
    fun downloadBatch(
        tracks: List<Track>,
        batchId: Long,
        title: String,
        cover: String? = null,
        subFolderName: String? = null,
        prepare: suspend () -> Unit = {},
    ) {
        val chosen = tracks.distinctBy { it.id }
        if (chosen.isEmpty() || isPlaylistDownloading(batchId)) return
        AutoDownloadLibrary.takenByHand(chosen.map { it.id })
        _batches.update { it + (batchId to DownloadBatch(batchId, title, cover, chosen.size)) }

        val batchJob = scope.launch(start = CoroutineStart.LAZY) {
            val self = coroutineContext[Job]!!
            try {
                prepare()
                runDownloads(
                    items = chosen,
                    workers = CONCURRENT_DOWNLOAD_LIMIT,
                    gate = downloadSemaphore,
                    isPaused = {
                        // One message and a pause, rather than one failure for every song left.
                        if (!hasEnoughFreeStorage() && _batches.value[batchId]?.paused == false) {
                            pauseBatch(batchId)
                            launch(Dispatchers.Main) { showMessage(str("error_not_enough_space")) }
                        }
                        _batches.value[batchId]?.paused == true
                    },
                    awaitResumed = { _batches.first { it[batchId]?.paused != true } },
                ) { track ->
                    if (!isTrackSaved(track.id) && !DownloadStorageLimit.hasRoom(track)) {
                        if (_batches.value[batchId]?.paused == false) {
                            pauseBatch(batchId)
                            withContext(Dispatchers.Main) { com.alananasss.kittytune.core.Toaster.show(str("download_limit_reached")) }
                        }
                        return@runDownloads false
                    }
                    updateBatch(batchId, self) { it.copy(running = it.running + track.id) }
                    if (!isTrackSaved(track.id)) {
                        coroutineScope {
                            val download = startDownloadJob(track, subFolderName, quiet = true)
                            try {
                                download.join()
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                // Stopped just as this one began: cancelBatch() may not have seen it.
                                download.cancel()
                                throw e
                            }
                        }
                    }
                    val saved = isTrackSaved(track.id)
                    val offline = !saved && !com.alananasss.kittytune.core.NetworkMonitor.isOnline.value
                    updateBatch(batchId, self) {
                        it.copy(
                            running = it.running - track.id,
                            done = it.done + if (saved) 1 else 0,
                            failed = it.failed + if (saved || offline) 0 else 1,
                            paused = it.paused || offline,
                        )
                    }
                    !offline
                }

                val result = _batches.value[batchId]
                if (batchId != 0L && batchId != LIKES_BATCH_ID && (result?.done ?: 0) > 0) dao.setPlaylistDownloaded(batchId, true)
                val failed = result?.failed ?: 0
                if (failed > 0) withContext(Dispatchers.Main) { showMessage(str("download_failed_count", failed)) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // cancelBatch() cancels the batch job; swallowing it here made the batch finish
                // "normally" with half the tracks missing. Rethrown so cancellation is honoured.
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                // A stopped batch can end after the next one for the same list has begun; that one is not its to clear.
                if (activePlaylistJobs.remove(batchId, self)) _batches.update { it - batchId }
                _storageTrigger.update { it + 1 }
                _libraryUpdated.tryEmit(Unit)
            }
        }
        activePlaylistJobs[batchId] = batchJob
        batchJob.start()
    }

    /**
     * The run of [AutoDownloadLibrary], shown and paused like any other list. Slower than one asked for, to leave the
     * network to the music being played. Returns when it is over or [endBatch] cut it short.
     */
    internal suspend fun downloadAutomatically(
        tracks: List<AutoTrack>,
        mayStart: suspend (Track) -> Boolean,
        onDone: suspend (Track, Boolean) -> Unit,
    ) {
        val batchId = AutoDownloadLibrary.BATCH_ID
        if (tracks.isEmpty() || isPlaylistDownloading(batchId)) return
        val title = str("auto_download_title")
        _batches.update { it + (batchId to DownloadBatch(batchId, title, tracks.first().track.artworkUrl, tracks.size)) }
        val run = scope.launch(start = CoroutineStart.LAZY) {
            val self = coroutineContext[Job]!!
            try {
                // A few at a time: the whole library's details at once would be a lot to ask before the first song.
                for (part in tracks.chunked(50)) {
                    if (!mayStart(part.first().track)) break
                    val folders = part.associate { it.track.id to it.folder }
                    runDownloads(
                        items = part.map { it.track },
                        workers = 2,
                        gate = downloadSemaphore,
                        isPaused = { _batches.value[batchId]?.paused == true },
                        awaitResumed = { _batches.first { it[batchId]?.paused != true } },
                    ) { track ->
                        // Someone is fetching it by hand, or the run is over.
                        if (isTrackDownloading(track.id) || !hasEnoughFreeStorage() || !mayStart(track)) return@runDownloads true
                        updateBatch(batchId, self) { it.copy(running = it.running + track.id) }
                        if (!isTrackSaved(track.id)) {
                            val download = startDownloadJob(track, folders[track.id], quiet = true)
                            try {
                                download.join()
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                cancelDownload(track.id)
                                throw e
                            }
                        }
                        val saved = isTrackSaved(track.id)
                        updateBatch(batchId, self) {
                            it.copy(running = it.running - track.id, done = it.done + if (saved) 1 else 0, failed = it.failed + if (saved) 0 else 1)
                        }
                        onDone(track, saved)
                        true
                    }
                }
            } finally {
                if (activePlaylistJobs.remove(batchId, self)) _batches.update { it - batchId }
                _storageTrigger.update { it + 1 }
                _libraryUpdated.tryEmit(Unit)
            }
        }
        activePlaylistJobs[batchId] = run
        run.start()
        try {
            run.join()
        } catch (e: kotlinx.coroutines.CancellationException) {
            endBatch(batchId)
            throw e
        }
    }

    /** Keeps this device's copy of an automatically downloaded playlist like the playlist itself. */
    internal suspend fun storeAutomaticPlaylist(playlist: Playlist, tracks: List<Track>, complete: Boolean) {
        val dao = AppDatabase.downloadDao
        storePlaylist(playlist, tracks, syncToCloud = false, isDownloaded = true, likePlaylist = false)
        if (complete) {
            val held = tracks.mapTo(HashSet()) { it.id }
            dao.getTracksForPlaylistSync(playlist.id).filter { it.id !in held }.forEach { dao.removeTrackFromPlaylist(playlist.id, it.id) }
        }
    }

    internal fun folderOf(playlist: Playlist): String = sanitizeFilename(playlist.title ?: "Playlist_${playlist.id}")

    private fun updateBatch(batchId: Long, job: Job, change: (DownloadBatch) -> DownloadBatch) {
        if (activePlaylistJobs[batchId] !== job) return
        _batches.update { all -> all[batchId]?.let { all + (batchId to change(it)) } ?: all }
    }

    private fun setBatchPaused(batchId: Long, paused: Boolean) =
        _batches.update { all -> all[batchId]?.let { all + (batchId to it.copy(paused = paused)) } ?: all }

    /** Lets the songs in flight finish and starts no other until [resumeBatch]. */
    fun pauseBatch(batchId: Long) = setBatchPaused(batchId, true)
    fun resumeBatch(batchId: Long) = setBatchPaused(batchId, false)

    private suspend fun isTrackSaved(trackId: Long): Boolean {
        val existing = dao.getTrack(trackId)
        return downloadFileUsable(existing?.localAudioPath) || existing?.isUserLocalMedia == true
    }

    private fun showMessage(message: String) = com.alananasss.kittytune.core.Toaster.show(message)

    fun downloadTrack(track: Track) {
        AutoDownloadLibrary.takenByHand(listOf(track.id))
        if (activeJobs.contains(track.id)) return
        scope.launch {
            val existing = dao.getTrack(track.id)
            if (downloadFileUsable(existing?.localAudioPath) || existing?.isUserLocalMedia == true) return@launch
            startSingleDownload(track)
        }
    }

    /**
     * Downloads [track] again because its file cannot be played, once per session and without saying anything: the
     * song is being streamed meanwhile. The damaged file stays until the new one is there.
     */
    internal fun repairDownload(track: Track) {
        if (!com.alananasss.kittytune.core.NetworkMonitor.isOnline.value || isTrackDownloading(track.id)) return
        scope.launch {
            val saved = dao.getTrack(track.id) ?: return@launch
            if (saved.localAudioPath.isEmpty() || saved.isUserLocalMedia || !DownloadHealth.claimRepair(track.id)) return@launch
            Logger.w("DownloadManager", "Download of ${track.id} cannot be played; fetching it again")
            val folder = File(saved.localAudioPath).parentFile
            val subFolder = folder?.takeIf { it.parentFile == outputDirFor(null) }?.name
            startDownloadJob(track, subFolder, replace = true)
        }
    }

    private fun startSingleDownload(track: Track) {
        _singleDownloads.update { it + (track.id to track) }
        startDownloadJob(track).invokeOnCompletion { _singleDownloads.update { it - track.id } }
    }

    /** [replace] downloads a track that is already saved. [quiet] says nothing about failures. */
    private fun startDownloadJob(
        track: Track,
        subFolderName: String? = null,
        replace: Boolean = false,
        quiet: Boolean = replace,
    ): Job {
        val job = activeJobs.launch(track.id) {
            if (!hasEnoughFreeStorage()) {
                Logger.e("DownloadManager", "Not enough storage space to download track: ${track.title}")
                if (!quiet) withContext(Dispatchers.Main) {
                    com.alananasss.kittytune.core.Toaster.show(str("error_not_enough_space"))
                }
                return@launch
            }
            if (!replace && !DownloadStorageLimit.reserve(track)) {
                if (!quiet) withContext(Dispatchers.Main) { com.alananasss.kittytune.core.Toaster.show(str("download_limit_reached")) }
                return@launch
            }
            trackMutexes.getOrPut(track.id) { Mutex() }.withLock {
                var tempAudioFile: File? = null
                var tempImageFile: File? = null
                var taggedAudioFile: File? = null

                try {
                    val doubleCheck = dao.getTrack(track.id)
                    if (!replace && (downloadFileUsable(doubleCheck?.localAudioPath) || doubleCheck?.isUserLocalMedia == true)) return@withLock

                    _downloadProgress.update { it + (track.id to 0) }

                val resolvedStream = StreamResolver.resolveStreamWithDrm(track, forDownload = true)
                if (resolvedStream == null) {
                    if (!quiet) withContext(Dispatchers.Main) {
                        com.alananasss.kittytune.core.Toaster.show(str("download_offline_source_unavailable"))
                    }
                    throw java.io.IOException("No source available for offline download")
                }
                val streamUrl = resolvedStream.url
                val licenseToken = resolvedStream.licenseAuthToken

                val isHlsStream = streamUrl.contains(".m3u8") || streamUrl.contains("hls")

                val isYoutubeStream = streamUrl.contains("googlevideo.com") || track.source == "youtube"
                val ext = if (isYoutubeStream || isHlsStream) "m4a" else "mp3"
                val mime = if (isYoutubeStream || isHlsStream) "audio/mp4" else "audio/mpeg"

                tempAudioFile = File(AppDirs.audioCacheDir, "temp_${track.id}.$ext")
                tempImageFile = File(AppDirs.audioCacheDir, "temp_art_${track.id}.jpg")
                taggedAudioFile = File(AppDirs.audioCacheDir, "tagged_${track.id}.$ext")
                val internalArtFile = File(AppDirs.downloadArtworkDir, "art_${track.id}.jpg")

                if (!licenseToken.isNullOrBlank()) {
                    // Protected HLS: FFmpeg cannot fetch it — every fragment is CENC-encrypted and has
                    // to go through the CDM — so the stream is read decrypted into a clear fragment
                    // sequence first, and remuxed like any other HLS. What lands on disk is a normal
                    // file that plays later without a CDM.
                    val decrypted = File(AppDirs.audioCacheDir, "temp_drm_${track.id}.mp4")
                    try {
                        DrmStreamDownloader.download(streamUrl, licenseToken, decrypted) { p ->
                            if (isActive) _downloadProgress.update { c -> c + (track.id to p) }
                        }
                        val remuxed = runCatching {
                            remuxHls(decrypted.absolutePath, tempAudioFile) { }
                        }.isSuccess && tempAudioFile.exists() && tempAudioFile.length() > 0L
                        if (!remuxed) {
                            Logger.w("DownloadManager", "Remux of the decrypted stream failed; keeping the fragments")
                            tempAudioFile.delete()
                            decrypted.copyTo(tempAudioFile, overwrite = true)
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // A protected download can fail on the licence rather than on the network, and
                        // that would otherwise look like a click that did nothing at all.
                        Logger.e("DownloadManager", "Protected download failed for ${track.id}: ${e.message}")
                        if (!quiet) withContext(Dispatchers.Main) {
                            com.alananasss.kittytune.core.Toaster.show(str("drm_download_failed"))
                        }
                        throw e
                    } finally {
                        decrypted.delete()
                    }
                } else if (isHlsStream) {
                    // Plain HLS: remux to .m4a with FFmpeg (no re-encode). DRM HLS was filtered out.
                    remuxHls(streamUrl, tempAudioFile) { p ->
                        if (isActive) _downloadProgress.update { c -> c + (track.id to p) }
                    }
                } else {
                    FileOutputStream(tempAudioFile).use { fos ->
                        downloadFileToStream(streamUrl, fos) { p ->
                            if (isActive) _downloadProgress.update { c -> c + (track.id to p) }
                        }
                    }
                }
                if (!AudioFileCheck.canPlay(tempAudioFile)) {
                    throw java.io.IOException("The downloaded audio of ${track.id} cannot be played")
                }
                // The artwork is metadata, not the download: a dead artwork URL (or a placeholder the
                // API filled in — picsum/avatars, the same heuristic the playlist cover uses) used to
                // abort the whole track even though the audio was already on disk. Best-effort
                // download, and the tag simply ships without an embedded image when it is missing.
                val artworkUrl = track.catalogArtwork
                val isRealArtwork = artworkUrl.isNotBlank() &&
                    !artworkUrl.contains("picsum") && !artworkUrl.contains("avatars")
                if (isRealArtwork) {
                    runCatching {
                        FileOutputStream(tempImageFile).use { fos ->
                            downloadFileToStream(artworkUrl, fos) { _ -> }
                        }
                    }
                    if (tempImageFile.exists() && tempImageFile.length() > 0L) {
                        tempImageFile.copyTo(internalArtFile, overwrite = true)
                    }
                }
                if (ext == "mp3") {
                    try {
                        val mp3file = Mp3File(tempAudioFile)
                        val id3v2Tag = if (mp3file.hasId3v2Tag()) mp3file.id3v2Tag else ID3v24Tag()
                        mp3file.id3v2Tag = id3v2Tag
                        id3v2Tag.title = track.title ?: str("untitled_track")
                        id3v2Tag.artist = track.displayArtist.ifBlank { track.user?.username ?: str("unknown_artist") }
                        id3v2Tag.album = subFolderName ?: str("app_name")
                        id3v2Tag.comment = str("download_comment")
                        if (tempImageFile.exists() && tempImageFile.length() > 0L) {
                            val imageBytes = tempImageFile.readBytes()
                            id3v2Tag.setAlbumImage(imageBytes, "image/jpeg")
                        }
                        mp3file.save(taggedAudioFile.absolutePath)
                    } catch (e: Exception) {
                        tempAudioFile.copyTo(taggedAudioFile, overwrite = true)
                    }
                } else {
                    tempAudioFile.copyTo(taggedAudioFile, overwrite = true)
                }

                val audioFile = DownloadFiles.store(taggedAudioFile, outputDirFor(subFolderName), track.id,
                    track.displayArtist.ifBlank { track.user?.username ?: str("generic_artist") },
                    track.title ?: str("generic_title"), ext)
                pendingDeletes.keep(audioFile)
                val audioPath = audioFile.absolutePath

                val existingTrack = dao.getTrack(track.id)
                // Existing nonempty path reached this point only because the old file was missing.
                // Publish a fresh timestamp even when its replacement uses the same path.
                val creationTimestamp = existingTrack?.takeIf { it.localAudioPath.isEmpty() }?.downloadedAt
                    ?: System.currentTimeMillis()

                val localTrack = LocalTrack(
                    id = track.id,
                    title = track.title ?: str("untitled_track"),
                    artist = track.displayArtist.ifBlank { track.user?.username ?: str("unknown_artist") },
                    artworkUrl = artworkUrl,
                    duration = track.effectiveFullDurationMs ?: 0L,
                    localAudioPath = audioPath,
                    localArtworkPath = internalArtFile.takeIf { it.isFile && it.length() > 0L }?.absolutePath.orEmpty(),
                    downloadedAt = creationTimestamp,
                    source = track.source,
                    permalinkUrl = track.permalinkUrl
                )
                if (existingTrack == null) dao.insertTrack(localTrack) else dao.updateTrack(localTrack)
                DownloadHealth.onDownloaded(track.id)
                existingTrack?.localAudioPath?.takeIf { it != audioPath && !existingTrack.isUserLocalMedia }?.let(::deleteFileByPath)

                _storageTrigger.update { it + 1 }
                _libraryUpdated.tryEmit(Unit)
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Cancellation must not be swallowed: cancelDownload()/cancelBatch() cancel this
                // job, and a caught-and-ignored CancellationException makes the coroutine finish
                // "normally" instead of cancelled — structured concurrency stops seeing it.
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                try {
                    tempAudioFile?.let { if (it.exists()) it.delete() }
                    tempImageFile?.let { if (it.exists()) it.delete() }
                    taggedAudioFile?.let { if (it.exists()) it.delete() }
                } catch (e: Exception) {}
                _downloadProgress.update { it - track.id }
            }
        }
    }
        job.invokeOnCompletion { DownloadStorageLimit.release(track.id) }
        return job
    }

    /** Remux a plain HLS stream to a local m4a container with FFmpeg (stream copy, no re-encode). */
    internal fun remuxHls(m3u8Url: String, outFile: File, onProgress: (Int) -> Unit) {
        val headerBlob = buildString {
            append("User-Agent: ${com.alananasss.kittytune.utils.Config.USER_AGENT}\r\n")
            append("Origin: https://soundcloud.com\r\n")
            append("Referer: https://soundcloud.com/\r\n")
        }

        fun configureGrabber(grabber: org.bytedeco.javacv.FFmpegFrameGrabber) {
            if (m3u8Url.startsWith("http://") || m3u8Url.startsWith("https://")) {
                grabber.setOption("headers", headerBlob)
                grabber.setOption("reconnect", "1")
                grabber.setOption("reconnect_streamed", "1")
                grabber.setOption("reconnect_on_network_error", "1")
            }
        }

        // Primary path: true lossless stream copy (packets copied as-is without decoding or re-encoding).
        // Calling grabSamples() + recordSamples() without setting audioBitrate previously decoded the
        // 160 kbps AAC stream and re-encoded it at FFmpegFrameRecorder's default 64 kbps (32 kbps/ch).
        val streamCopied = runCatching {
            org.bytedeco.javacv.FFmpegFrameGrabber(m3u8Url).use { grabber ->
                configureGrabber(grabber)
                grabber.start()
                org.bytedeco.javacv.FFmpegFrameRecorder(outFile.absolutePath, grabber.audioChannels).use { recorder ->
                    recorder.format = "mp4"
                    recorder.sampleRate = grabber.sampleRate
                    recorder.audioChannels = grabber.audioChannels
                    recorder.audioCodec = grabber.audioCodec
                    recorder.start(grabber.formatContext)
                    val total = grabber.lengthInTime.coerceAtLeast(1)
                    var copiedPackets = 0
                    var firstUs = Long.MIN_VALUE
                    var copiedUs = 0L
                    var pkt = grabber.grabPacket()
                    while (pkt != null) {
                        if (pkt.size() > 0) {
                            // Read before recording, which rescales the packet to the output's clock.
                            if (pkt.pts() != org.bytedeco.ffmpeg.global.avutil.AV_NOPTS_VALUE) {
                                val base = grabber.formatContext.streams(pkt.stream_index()).time_base()
                                val atUs = pkt.pts() * 1_000_000L * base.num() / base.den().coerceAtLeast(1)
                                if (firstUs == Long.MIN_VALUE) firstUs = atUs
                                copiedUs = maxOf(copiedUs, atUs - firstUs)
                            }
                            recorder.recordPacket(pkt)
                            copiedPackets++
                            onProgress(((copiedUs * 100) / total).toInt().coerceIn(0, 100))
                        }
                        pkt = grabber.grabPacket()
                    }
                    // A connection lost for good reads like the end of the stream: not a whole copy.
                    copiedPackets > 0 && !AudioFileCheck.isCutShort(copiedUs / 1000L, grabber.lengthInTime / 1000L)
                }
            }
        }.getOrDefault(false)

        if (!streamCopied || !outFile.exists() || outFile.length() == 0L) {
            outFile.delete()
            // Fallback when stream copy into MP4 is rejected: transcode at high bitrate (never 64 kbps default).
            org.bytedeco.javacv.FFmpegFrameGrabber(m3u8Url).use { grabber ->
                configureGrabber(grabber)
                grabber.start()
                val targetBitrate = grabber.audioBitrate.takeIf { it >= 160_000 } ?: 256_000
                org.bytedeco.javacv.FFmpegFrameRecorder(outFile.absolutePath, grabber.audioChannels).use { recorder ->
                    recorder.format = "mp4"
                    recorder.sampleRate = grabber.sampleRate
                    recorder.audioChannels = grabber.audioChannels
                    recorder.audioCodec = org.bytedeco.ffmpeg.global.avcodec.AV_CODEC_ID_AAC
                    recorder.audioBitrate = targetBitrate
                    recorder.start()
                    val total = grabber.lengthInTime.coerceAtLeast(1)
                    var frame = grabber.grabSamples()
                    val startUs = grabber.timestamp
                    var lastUs = startUs
                    while (frame != null) {
                        lastUs = grabber.timestamp
                        recorder.recordSamples(frame.sampleRate, frame.audioChannels, *frame.samples)
                        onProgress(((grabber.timestamp * 100) / total).toInt().coerceIn(0, 100))
                        frame = grabber.grabSamples()
                    }
                    if (AudioFileCheck.isCutShort((lastUs - startUs) / 1000L, grabber.lengthInTime / 1000L)) {
                        throw java.io.IOException("The stream stopped before its end")
                    }
                }
            }
        }
        onProgress(100)
    }

    internal suspend fun downloadFileToStream(url: String, outputStream: OutputStream, onProgress: (Int) -> Unit) {
        if (YoutubeAudioResolver.download(url, client, outputStream, onProgress)) return
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", com.alananasss.kittytune.utils.Config.USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw Exception("HTTP Error ${response.code}")
            val body = response.body ?: throw Exception(str("error_empty_body"))
            val total = body.contentLength()

            body.byteStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                var copied = 0L
                var read: Int
                var lastReportedProgress = -1
                while (input.read(buffer).also { read = it } >= 0) {
                    outputStream.write(buffer, 0, read)
                    copied += read
                    if (total > 0) {
                        val progress = ((copied * 100) / total).toInt()
                        // Only report progress if it changed by at least 1% to reduce emissions
                        if (progress != lastReportedProgress) {
                            onProgress(progress)
                            lastReportedProgress = progress
                        }
                    }
                }
                outputStream.flush()
            }
        }
    }

    /**
     * Deletes the download of [trackId]. The song itself is still there, so the queue keeps it and streams it from
     * now on; only a file of the user's own, which plays from nowhere else, leaves the queue with its row.
     */
    fun deleteTrack(trackId: Long) {
        AutoDownloadLibrary.deletedByHand(trackId)
        // A download still running, a repair for one, would bring back what is being deleted.
        if (isTrackDownloading(trackId)) cancelDownload(trackId)
        _trackRemovedFromPlaylist.tryEmit(-2L to trackId)
        scope.launch {
            if (trackId == 0L) return@launch
            val track = dao.getTrack(trackId)
            if (track != null) {
                if (!track.isUserLocalMedia) {
                    deleteFileByPath(track.localAudioPath)
                    deleteFileByPath(track.localArtworkPath)
                }
                val refCount = dao.getPlaylistRefCount(trackId)
                if (refCount > 0) {
                    dao.updateTrack(track.copy(localAudioPath = "", localArtworkPath = ""))
                    dao.cleanEmptyDownloadedPlaylists()
                } else {
                    dao.deleteTrack(trackId)
                }
                if (track.isUserLocalMedia) MusicManager.notifyTrackDeleted(trackId)
            }
            dao.cleanUnreferencedEmptyTracks()
            _storageTrigger.update { it + 1 }
            _libraryUpdated.tryEmit(Unit)
        }
    }

    fun cancelDownload(trackId: Long) {
        activeJobs.cancel(trackId)
        _downloadProgress.update { it - trackId }
        try {
            AppDirs.audioCacheDir.listFiles { file -> DownloadTemporaryFiles.belongsTo(file.name, trackId) }
                ?.forEach { it.delete() }
        } catch (e: Exception) {}
        _storageTrigger.update { it + 1 }
        _libraryUpdated.tryEmit(Unit)
    }

    fun isPlaylistDownloading(playlistId: Long): Boolean = _batches.value.containsKey(playlistId)
    fun isTrackDownloading(trackId: Long): Boolean = activeJobs.contains(trackId)
    suspend fun getLocalTrack(id: Long): LocalTrack? = dao.getTrack(id)

    /**
     * Adds [tracks] to a playlist, here at once and on SoundCloud behind it (issue #171).
     *
     * The SoundCloud write is one locked read-modify-write for the whole batch, capped at what
     * SoundCloud keeps. Tracks that did not fit, or a write that failed, are taken back out of the
     * local playlist and reported on [playlistEditEvents], so this device never shows a playlist
     * SoundCloud — and every other device — does not have.
     *
     * @return the ids this call put in the playlist, once SoundCloud has answered: not the ones that were already
     *   there, nor the ones taken back out.
     */
    fun addTracksToPlaylistBulk(playlistId: Long, tracks: List<Track>): Deferred<Set<Long>> {
        val unique = tracks.filter { it.id != 0L }.distinctBy { it.id }
        if (unique.isEmpty()) return CompletableDeferred(emptySet())
        val ids = unique.map { it.id }
        // Only SoundCloud tracks go to SoundCloud, and only they count against its 500.
        val soundCloudIds = unique.filter { PlaylistTrackEdits.isSoundCloudTrack(it.id, it.source) }.map { it.id }
        val remote = playlistId > 0 && !tokenManager.isGuestMode() && soundCloudIds.isNotEmpty()
        // Nothing is written to SoundCloud for these, so nothing else would drop the page kept in memory.
        if (!remote) com.alananasss.kittytune.ui.library.PlaylistDetailCache.invalidate(playlistId.toString())
        if (remote) PlaylistTrackEdits.startAdding(playlistId, soundCloudIds)
        return scope.async {
            var added = emptySet<Long>()
            try {
                val addedLocally = dao.addMembers(playlistId, unique.map(::trackStub), System.currentTimeMillis())
                added = addedLocally.toSet()
                SyncPlaylists.added(playlistId, addedLocally)
                val countBefore = dao.getPlaylist(playlistId)?.trackCount ?: 0
                setLocalTrackCount(
                    playlistId,
                    if (isHeldOnline(playlistId)) countBefore + addedLocally.size else countTracks(playlistId),
                )
                _libraryUpdated.tryEmit(Unit)

                if (remote) {
                    val outcome = runCatching {
                        PlaylistTrackEdits.withPlaylistLock(playlistId) {
                            val onlinePlaylist = fetchPlaylistForEdit(playlistId)
                            // The head and its parts, one list each: new tracks go at the end of the last one (issue #128).
                            val parts = fetchPartsForEdit(playlistId)
                            val lists = listOf(onlinePlaylist.remoteTrackIds()) + parts.map { it.remoteTrackIds() }
                            val chain = PlaylistParts.planChainAppend(lists, soundCloudIds)
                            for (i in chain.changed) {
                                val target = if (i == 0) onlinePlaylist else parts[i - 1]
                                updateRemotePlaylist(target.id, playlistUpdateRequest(target, chain.lists[i]))
                            }
                            var added = chain.added
                            var rejected = chain.overflow
                            if (rejected.isNotEmpty() && com.alananasss.kittytune.data.local.PlayerPreferences().getPlaylistOverflowPartsEnabled()) {
                                var index = (parts.mapNotNull { PlaylistParts.parse(it.description)?.index }.maxOrNull() ?: 1) + 1
                                for (chunk in rejected.chunked(PlaylistTrackEdits.MAX_TRACKS)) {
                                    createPart(onlinePlaylist, index, chunk)
                                    _playlistEditEvents.tryEmit(
                                        PlaylistEditEvent.SpilledToPart(playlistId, PlaylistParts.partTitle(onlinePlaylist.title.orEmpty(), index))
                                    )
                                    added = added + chunk
                                    rejected = rejected - chunk.toSet()
                                    index++
                                }
                            }
                            PlaylistTrackEdits.AppendPlan(chain.lists.flatten() + added.filter { it !in chain.added }, added, rejected)
                        }
                    }
                    outcome.onSuccess { plan ->
                        // This device may not have known a track was already in the playlist; SoundCloud does.
                        added = added.filterTo(HashSet()) { it !in soundCloudIds || it in plan.added }
                        if (plan.rejected.isNotEmpty()) {
                            plan.rejected.forEach { dao.removeTrackFromPlaylist(playlistId, it) }
                            Logger.i("DownloadManager", "playlist $playlistId is full: ${plan.rejected.size} tracks not added")
                            _playlistEditEvents.tryEmit(PlaylistEditEvent.Full(playlistId, plan.rejected.size))
                        }
                        setLocalTrackCount(playlistId, countTracks(playlistId, plan.trackIds))
                    }.onFailure { e ->
                        Logger.e("DownloadManager", "could not add ${soundCloudIds.size} tracks to playlist $playlistId: ${e.message}")
                        addedLocally.filter { it in soundCloudIds }.forEach { dao.removeTrackFromPlaylist(playlistId, it) }
                        added = added - soundCloudIds.toSet()
                        setLocalTrackCount(playlistId, countBefore + added.size)
                        _playlistEditEvents.tryEmit(PlaylistEditEvent.SyncFailed(playlistId))
                    }
                }
            } finally {
                if (remote) PlaylistTrackEdits.finishAdding(playlistId, soundCloudIds)
            }
            _storageTrigger.update { it + 1 }
            _libraryUpdated.tryEmit(Unit)
            added
        }
    }

    /** Stops the download of a list. The songs already saved stay. */
    /** Stops a list's download, for the automatic one until the app starts again. */
    fun cancelBatch(batchId: Long) {
        if (batchId == AutoDownloadLibrary.BATCH_ID) AutoDownloadLibrary.stoppedByHand()
        endBatch(batchId)
    }

    internal fun endBatch(batchId: Long) {
        activePlaylistJobs.remove(batchId)?.cancel()
        // Only the few that are running: cancelling each song of a long list went through the cache folder every time.
        val running = _batches.value[batchId]?.running.orEmpty()
        _batches.update { it - batchId }
        running.forEach(::cancelDownload)
        scope.launch {
            // Stopped before the first song was saved, a playlist is not a downloaded one.
            dao.cleanEmptyDownloadedPlaylists()
            _storageTrigger.update { it + 1 }
            _libraryUpdated.tryEmit(Unit)
        }
    }
}
