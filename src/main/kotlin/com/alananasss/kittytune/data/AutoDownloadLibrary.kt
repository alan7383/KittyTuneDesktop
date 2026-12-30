package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.NamedPrefs
import com.alananasss.kittytune.core.NetworkMonitor
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.SoundCloudApi
import com.alananasss.kittytune.data.network.getPlaylistMobile
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps the likes and the chosen playlists downloaded: what is added to them is fetched, what leaves them is removed
 * again a little later. Off until someone turns it on.
 *
 * [AutoDownloader] decides what to do; this is where it meets the app: when to look again, the network, the settings.
 */
object AutoDownloadLibrary {
    /** Its place among [DownloadManager.batches]. */
    const val BATCH_ID = Long.MIN_VALUE

    /** Lets a burst of likes settle, as SoundCloud's app does. */
    private const val SETTLE_MS = 3_000L
    private const val LOOK_AGAIN_MS = 30 * 60_000L
    private const val RETRY_MS = 15 * 60_000L
    private const val LIKES_FRESH_MS = 15 * 60_000L
    private const val PLAYLIST_FRESH_MS = 10 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = NamedPrefs("auto_downloads")
    private val store = AutoDownloadStore({ prefs.getString("state", null) }, { prefs.putString("state", it) })
    private val api: SoundCloudApi by lazy { RetrofitClient.create() }
    private val signals = Channel<Unit>(Channel.CONFLATED)
    private val started = AtomicBoolean()

    /** The lists or the settings changed: the round under way starts over. */
    @Volatile
    private var changed = false

    /** Stopped by the user; lasts until something is switched or the app starts again. */
    @Volatile
    private var held = false

    private val _report = MutableStateFlow(AutoDownloadReport(AutoDownloadStatus.OFF))
    val report = _report.asStateFlow()
    private val rounds = MutableStateFlow(0)

    /** The playlists kept downloaded, by id, with their titles. */
    val playlists: Flow<Map<Long, String>> get() = store.state.map { s -> s.playlists.mapValues { it.value.title } }.distinctUntilChanged()
    val likesOn: Flow<Boolean> get() = store.state.map { isLikesOn(it) }.distinctUntilChanged()
    val isOn: Boolean get() = store.value.isOn
    fun isLikesOn(): Boolean = isLikesOn(store.value)
    fun isPlaylistOn(id: Long): Boolean = id in store.value.playlists

    private fun isLikesOn(state: AutoDownloadState) = accountId()?.let { it in state.likesOf } == true

    /** 0 for a guest, null while nobody is known to be signed in. */
    private fun accountId(): Long? {
        val token = TokenManager
        if (token.isGuestMode()) return 0L
        return PlayerPreferences().getCachedUserId().takeIf { it > 0L }
    }

    fun setLikes(on: Boolean) {
        val account = accountId() ?: return
        if (on == (account in store.value.likesOf) && !(on && held)) return
        store.update { state ->
            if (on) state.copy(likesOf = state.likesOf + account, declined = emptySet(), failures = emptyMap())
            // The files stay, as the user's own; the ones a playlist holds go on being looked after.
            else state.copy(
                likesOf = state.likesOf - account,
                owned = state.owned.filterKeys { id -> state.playlists.values.any { id in it.trackIds.orEmpty() } },
            )
        }
        settingChanged()
    }

    fun keepPlaylist(playlist: Playlist) {
        if (playlist.id == 0L) return
        store.update { state ->
            state.copy(
                playlists = state.playlists + (playlist.id to AutoPlaylist(playlist.id, playlist.title.orEmpty(), playlist.artworkUrl ?: playlist.calculatedArtworkUrl)),
                // Asked for as a whole, songs deleted earlier included.
                declined = emptySet(),
                failures = emptyMap(),
            )
        }
        settingChanged()
    }

    /** With [on] false the playlist is no longer kept up; its files stay unless they are removed as well. */
    fun setPlaylist(id: Long, on: Boolean) {
        if (on || id !in store.value.playlists) return
        downloader.drop(id)
        settingChanged()
    }

    fun turnOff() {
        if (!store.value.isOn) return
        store.update { AutoDownloadState(account = it.account) }
        settingChanged()
    }

    /** Whether one of the lists kept downloaded holds this song. */
    internal fun keeps(trackId: Long): Boolean {
        val state = store.value
        if (!state.isOn) return false
        return (isLikesOn(state) && LikeRepository.isTrackLiked(trackId)) || state.playlists.values.any { trackId in it.trackIds.orEmpty() }
    }

    /** Downloaded on purpose: never to be removed by itself, whatever happens to the lists. */
    internal fun takenByHand(ids: Collection<Long>) {
        store.update { state ->
            state.copy(owned = state.owned - ids.toSet(), declined = state.declined - ids.toSet(), failures = state.failures - ids.toSet())
        }
    }

    /** Deleted on purpose: not to be fetched right back. */
    internal fun deletedByHand(id: Long) {
        val declined = keeps(id)
        store.update { state -> state.copy(owned = state.owned - id, declined = if (declined) state.declined + id else state.declined) }
    }

    internal fun stoppedByHand() {
        held = true
    }

    internal fun playlistChanged(id: Long) {
        if (id !in store.value.playlists) return
        read.remove(id)
        lookAgain(changed = true)
    }

    /** The limit or the network to use changed. */
    fun settingChanged() {
        held = false
        if (!store.value.isOn) {
            _report.value = AutoDownloadReport(AutoDownloadStatus.OFF)
            DownloadManager.endBatch(BATCH_ID)
        }
        lookAgain(changed = true)
    }

    private fun lookAgain(changed: Boolean) {
        if (changed) this.changed = true
        signals.trySend(Unit)
    }

    /** Once, when the app starts. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            NetworkMonitor.isOnline.drop(1).collect { online ->
                // What is running has nothing to run on; what waited can go on.
                if (!online) DownloadManager.endBatch(BATCH_ID) else if (store.value.isOn) lookAgain(changed = false)
            }
        }
        scope.launch { rounds() }
        scope.launch {
            LikeRepository.likedTracks.map { tracks -> tracks.mapTo(HashSet()) { it.id } }.distinctUntilChanged().drop(1).collect {
                if (isLikesOn()) lookAgain(changed = true)
            }
        }
        scope.launch {
            // A playlist that lives on this device only has nobody else to say it changed.
            @OptIn(FlowPreview::class)
            DownloadManager.libraryUpdated.debounce(2_000).collect {
                val changed = store.value.playlists.values.any { kept ->
                    kept.id < 0 && kept.trackIds != null && AppDatabase.downloadDao.getTracksForPlaylistSync(kept.id).map { it.id }.toSet() != kept.trackIds.toSet()
                }
                if (changed) lookAgain(changed = true)
            }
        }
        if (store.value.isOn) lookAgain(changed = false)
    }

    private suspend fun rounds() {
        var wait: Long? = null
        while (true) {
            if (wait == null) signals.receive() else withTimeoutOrNull(wait) { signals.receive() }
            delay(SETTLE_MS)
            signals.tryReceive()
            changed = false
            val result = try {
                downloader.round(isChanged = { changed }, isStopped = { held })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.alananasss.kittytune.utils.Logger.e("AutoDownload", "Round failed", e)
                AutoDownloadReport(AutoDownloadStatus.RETRYING)
            }
            _report.value = result
            rounds.value++
            wait = when (result.status) {
                AutoDownloadStatus.CHANGED -> 0L
                AutoDownloadStatus.OFF, AutoDownloadStatus.STOPPED -> null
                else -> {
                    val usual = if (result.status == AutoDownloadStatus.RETRYING) RETRY_MS else LOOK_AGAIN_MS
                    val due = result.nextCheckAt?.minus(System.currentTimeMillis()) ?: usual
                    minOf(usual, due).coerceAtLeast(1_000L)
                }
            }
        }
    }

    private class ReadPlaylist(val content: AutoPlaylistContent.Loaded, val at: Long)

    private val read = ConcurrentHashMap<Long, ReadPlaylist>()
    @Volatile
    private var likesReadAt = 0L

    private val port = object : AutoDownloadPort {
        override fun accountId(): Long? = this@AutoDownloadLibrary.accountId()

        override suspend fun likes(): AutoList {
            LikeRepository.awaitReady()
            val guest = accountId() == 0L
            val age = System.currentTimeMillis() - likesReadAt
            if (!guest && (age !in 0..LIKES_FRESH_MS || (!LikeRepository.isInStepWithSoundCloud && age > 60_000L))) {
                likesReadAt = System.currentTimeMillis()
                LikeRepository.refreshFromSoundCloud()
            }
            // Read after the list: an account signing out in between must not make an empty list look whole.
            val tracks = LikeRepository.likedTracks.value
            return AutoList(tracks, complete = LikeRepository.isReady && (guest || LikeRepository.isInStepWithSoundCloud))
        }

        override suspend fun playlist(playlist: AutoPlaylist): AutoPlaylistContent {
            read[playlist.id]?.takeIf { System.currentTimeMillis() - it.at in 0..PLAYLIST_FRESH_MS }?.let { return it.content }
            val content = if (playlist.id < 0) localPlaylist(playlist.id) else soundCloudPlaylist(playlist)
            if (content is AutoPlaylistContent.Loaded && playlist.id > 0) read[playlist.id] = ReadPlaylist(content, System.currentTimeMillis())
            return content
        }

        override suspend fun savedIds(): Set<Long> = AppDatabase.downloadDao.getAllTracksList().mapTo(HashSet()) { it.id }

        override suspend fun remove(ids: List<Long>): List<Long> {
            val gone = ids - setOfNotNull(MusicManager.currentTrack?.id)
            if (gone.isNotEmpty()) DownloadManager.dropDownloads(gone)
            return gone
        }

        override suspend fun network(fresh: Boolean): AutoNetwork = if (if (fresh) NetworkMonitor.check() else NetworkMonitor.isOnline.value) AutoNetwork.READY else AutoNetwork.OFFLINE

        override suspend fun hasRoom(track: Track): Boolean = DownloadManager.hasEnoughFreeStorage() && DownloadStorageLimit.hasRoom(track)

        override suspend fun download(tracks: List<AutoTrack>, mayStart: suspend (Track) -> Boolean, onDone: suspend (Track, Boolean) -> Unit) =
            DownloadManager.downloadAutomatically(tracks, mayStart, onDone)
    }

    private suspend fun localPlaylist(id: Long): AutoPlaylistContent {
        val dao = AppDatabase.downloadDao
        val saved = dao.getPlaylist(id) ?: return AutoPlaylistContent.Gone
        val tracks = dao.getTracksForPlaylistSync(id).map { local ->
            Track(
                id = local.id,
                title = local.title,
                artworkUrl = local.artworkUrl,
                durationMs = local.duration,
                user = User(0, local.artist, null),
                source = local.source,
                permalinkUrl = local.permalinkUrl,
            )
        }
        dao.setPlaylistDownloaded(id, true)
        return AutoPlaylistContent.Loaded(AutoList(tracks, complete = true), DownloadManager.folderOf(Playlist(id, saved.title, null, null, null, null, null)))
    }

    private suspend fun soundCloudPlaylist(kept: AutoPlaylist): AutoPlaylistContent {
        val head = try {
            api.getPlaylistMobile(kept.id, forceRefresh = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: retrofit2.HttpException) {
            return if (e.code() == 404) AutoPlaylistContent.Gone else AutoPlaylistContent.Unknown
        } catch (e: Exception) {
            return AutoPlaylistContent.Unknown
        }
        var complete = PlaylistTrackEdits.isComplete(head.trackCount, head.tracks)
        val tracks = head.tracks.orEmpty().toMutableList()
        for (partId in PlaylistPartsStore.partsOf(kept.id)) {
            val part = try {
                api.getPlaylistMobile(partId, forceRefresh = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (part == null || !PlaylistTrackEdits.isComplete(part.trackCount, part.tracks)) complete = false
            tracks += part?.tracks.orEmpty()
        }
        val all = DownloadManager.withLocalTracks(kept.id, tracks.distinctBy { it.id })
        val playlist = head.copy(tracks = null)
        // Written again only when something moved: every write makes the library draw itself anew.
        val dao = AppDatabase.downloadDao
        if (dao.getPlaylist(kept.id)?.isDownloaded != true || all.map { it.id } != kept.trackIds) {
            DownloadManager.storeAutomaticPlaylist(playlist, all, complete)
        }
        return AutoPlaylistContent.Loaded(AutoList(all, complete), DownloadManager.folderOf(playlist))
    }

    private val downloader = AutoDownloader(port, store) { _report.value = it }
}

/** How much of the disk the downloads may take, the ones asked for included. */
object DownloadStorageLimit {
    /** What the settings offer, in gigabytes; 0 is no limit. */
    val CHOICES = listOf(0, 1, 2, 5, 10, 20, 50, 100)

    private val sizes = ConcurrentHashMap<String, Long>()
    private val budget = StorageBudget(limit = { limitBytes }, used = ::usedBytes)

    private val prefs = NamedPrefs("auto_downloads")

    var gigabytes: Int
        get() = prefs.getInt("limit_gb", 0).coerceAtLeast(0)
        set(value) {
            prefs.putInt("limit_gb", value)
            AutoDownloadLibrary.settingChanged()
        }

    val limitBytes: Long get() = gigabytes * 1024L * 1024 * 1024

    internal suspend fun hasRoom(track: Track) = budget.hasRoom(track.id, StorageBudget.estimate(track.effectiveFullDurationMs))
    internal suspend fun reserve(track: Track) = budget.reserve(track.id, StorageBudget.estimate(track.effectiveFullDurationMs))
    internal fun release(id: Long) = budget.release(id)

    suspend fun usedBytes(): Long = AppDatabase.downloadDao.getAllTracksList()
        .filterNot { it.isUserLocalMedia }
        .distinctBy { it.localAudioPath }
        .sumOf { row -> sizes.getOrPut("${row.localAudioPath}|${row.downloadedAt}") { File(row.localAudioPath).length() } }
}
