package com.alananasss.kittytune.ui.library

import com.alananasss.kittytune.data.local.LibraryFolder
import com.alananasss.kittytune.data.local.LibraryItemMeta
import com.alananasss.kittytune.domain.StationLibraryItem
import com.alananasss.kittytune.domain.Track
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** Install the finally before switching contexts: cancellation may occur immediately after acquire. */
internal suspend fun runLibraryHydration(
    acquire: () -> Boolean,
    release: () -> Unit,
    main: CoroutineDispatcher = Dispatchers.Main,
    work: suspend () -> Unit,
) {
    var acquired = false
    try {
        withContext(main) { acquired = acquire() }
        if (acquired) work()
    } finally {
        if (acquired) withContext(NonCancellable + main) { release() }
    }
}

/** Capture inputs on Main, compute off Main, publish on the collector's context.
 * The final identity check also covers changes whose snapshot notification is still queued.
 */
internal suspend fun <I, O> collectLibraryResults(
    inputs: Flow<I>,
    isCurrent: (I) -> Boolean,
    compute: suspend (I) -> O,
    publish: (O) -> Unit,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    inputs.collectLatest { input ->
        val result = withContext(dispatcher) { compute(input) }
        if (isCurrent(input)) publish(result)
    }
}

/** Bound cancellation latency without a Job lookup on every sorting comparison. */
private suspend fun cancellationCheckpoint(): () -> Unit {
    val context = currentCoroutineContext()
    context.ensureActive()
    var steps = 0
    return { if (++steps and 255 == 0) context.ensureActive() }
}

/** How many of the newest library entries are enough to notice a change. */
internal const val LIBRARY_HEAD_SIZE = 20

/** One number for the newest entries: another one means something was added, removed, renamed or filled. */
internal fun libraryHeadOf(items: List<StationLibraryItem>): Int = items.take(LIBRARY_HEAD_SIZE).map { item ->
    // SoundCloud renames its own mixes and changes their tracks every day: only which ones are there counts.
    item.systemPlaylist?.urn ?: item.playlist?.let { listOf(it.id, it.title, it.trackCount) }
}.hashCode()

/** Whether a new entry would come among the first [LIBRARY_HEAD_SIZE]. */
internal fun isNewestFirst(items: List<StationLibraryItem>): Boolean {
    val dates = items.map { it.createdAt ?: return false }
    val rest = dates.drop(LIBRARY_HEAD_SIZE).maxOrNull() ?: ""
    return dates.take(LIBRARY_HEAD_SIZE).all { it >= rest } && dates.maxOrNull() == dates.firstOrNull()
}

/** The account's list, plus the likes made here that it does not have yet. */
internal fun withRecentLikes(online: List<LibraryItem>, recent: List<LibraryItem.PlaylistItem>): List<LibraryItem> {
    if (recent.isEmpty()) return online
    val listed = online.filterIsInstance<LibraryItem.PlaylistItem>()
    val ids = listed.mapTo(HashSet()) { it.playlist.id }
    val urns = listed.mapNotNullTo(HashSet()) { it.playlist.urn }
    return online + recent.filter { it.playlist.id !in ids && it.playlist.urn !in urns }
}

/** One of the user's own playlists as SoundCloud dates it: the copy only knows when it was first seen here. */
internal fun LibraryItem.PlaylistItem.datedLike(online: LibraryItem.PlaylistItem?): LibraryItem.PlaylistItem =
    if (online == null) this
    else copy(timestamp = online.timestamp.takeIf { it > 0L } ?: timestamp, updatedAt = online.updatedAt.takeIf { it > 0L } ?: updatedAt)

internal class LibraryBuildRequest(
    private val onlineItems: List<LibraryItem>,
    private val localItems: List<LibraryItem>,
    private val artists: List<LibraryItem>,
    private val folders: List<LibraryFolder>,
    private val metas: Map<String, LibraryItemMeta>,
    private val deletedIds: Set<Long>,
) {
    suspend fun build(): List<LibraryItem> {
        val checkpoint = cancellationCheckpoint()
        val localIds = localItems
            .filterIsInstance<LibraryItem.PlaylistItem>()
            .map { it.playlist.id }
            .toSet()

        val onlinePlaylistMap = onlineItems
            .filterIsInstance<LibraryItem.PlaylistItem>()
            .associateBy { it.playlist.id }

        val updatedOnlineItems = onlineItems.map { item ->
            checkpoint()
            if (item is LibraryItem.PlaylistItem) {
                val meta = metas[item.key]
                val isPinned = if (meta?.folderId == null) (meta?.isPinned == true) else false
                item.copy(isPinned = isPinned)
            } else item
        }

        val updatedLocalItems = localItems.map { item ->
            checkpoint()
            if (item is LibraryItem.PlaylistItem) {
                val meta = metas[item.key]
                val isPinned = if (meta?.folderId == null) (meta?.isPinned == true) else false
                val online = onlinePlaylistMap[item.playlist.id]
                val onlinePl = online?.playlist
                // Someone else's playlist is what SoundCloud says it is; the copy only lends its cover.
                if (onlinePl != null && !item.isOwn) return@map item.copy(
                    playlist = onlinePl.copy(artworkUrl = item.playlist.artworkUrl?.ifEmpty { null } ?: onlinePl.artworkUrl),
                    isPinned = isPinned,
                ).datedLike(online)
                val fixedPl = if (onlinePl != null && onlinePl.isRealAlbum && !item.playlist.isRealAlbum) {
                    item.playlist.copy(
                        isAlbum = true,
                        setType = onlinePl.setType,
                        playlistType = onlinePl.playlistType
                    )
                } else item.playlist
                item.copy(playlist = fixedPl, isPinned = isPinned).datedLike(online)
            } else item
        }

        val filteredOnlineItems = updatedOnlineItems.filter { item ->
            checkpoint()
            if (item is LibraryItem.PlaylistItem) !localIds.contains(item.playlist.id) && !deletedIds.contains(item.playlist.id) else true
        }

        val filteredLocalItems = updatedLocalItems.filter { item ->
            checkpoint()
            if (item is LibraryItem.PlaylistItem) !deletedIds.contains(item.playlist.id) else true
        }

        val playlistCounts = countLibraryChildren(
            (filteredOnlineItems.asSequence() + filteredLocalItems.asSequence())
                .filterIsInstance<LibraryItem.PlaylistItem>()
                .map { metas[it.key]?.folderId }
        )
        val folderCounts = countLibraryChildren(folders.asSequence().map { it.parentFolderId })
        // Build folder items with playlist and folder counts
        val folderItems = folders.map { folder ->
            checkpoint()
            val childPlaylistsCount = playlistCounts[folder.id] ?: 0
            val childFoldersCount = folderCounts[folder.id] ?: 0
            val isPinned = if (folder.parentFolderId == null) folder.isPinned else false
            LibraryItem.FolderItem(
                folder = folder,
                playlistCount = childPlaylistsCount,
                folderCount = childFoldersCount,
                timestamp = folder.createdAt,
                key = "folder_${folder.id}",
                isPinned = isPinned
            )
        }

        // An artist is pinned by the same row of item metadata as a playlist; it was never read for them, so pinning
        // an artist changed nothing in the list.
        val artistItems = artists.map { item ->
            checkpoint()
            if (item is LibraryItem.ArtistItem) {
                val meta = metas[item.key]
                item.copy(isPinned = meta?.folderId == null && meta?.isPinned == true)
            } else item
        }

        val next = ArrayList<LibraryItem>(folderItems.size + filteredOnlineItems.size + filteredLocalItems.size + artistItems.size)
        next.addAll(folderItems)
        next.addAll(filteredOnlineItems)
        next.addAll(filteredLocalItems)
        next.addAll(artistItems)
        return next
    }
}

internal class LibraryDisplayRequest(
    private val allItems: List<LibraryItem>,
    private val metas: Map<String, LibraryItemMeta>,
    private val likedIds: Set<Long>,
    val folderId: Long?,
    private val searchQuery: String,
    private val selectedFilter: LibraryFilter?,
    private val ownershipFilter: OwnershipFilter,
    private val sortOption: LibrarySortOption,
    private val isSortDescending: Boolean,
    private val userId: Long?,
    private val username: String?,
    downloadedOnly: Boolean = false,
) {
    /** Artists and uploads are not downloaded as such: the filter leaves them alone. */
    private val downloadedOnly = downloadedOnly && selectedFilter != LibraryFilter.ARTISTS && selectedFilter != LibraryFilter.UPLOADS

    fun sameInputs(other: LibraryDisplayRequest): Boolean =
        allItems === other.allItems && metas === other.metas && likedIds === other.likedIds &&
            folderId == other.folderId && searchQuery == other.searchQuery &&
            selectedFilter == other.selectedFilter && ownershipFilter == other.ownershipFilter &&
            sortOption == other.sortOption && isSortDescending == other.isSortDescending &&
            userId == other.userId && username == other.username && downloadedOnly == other.downloadedOnly

    suspend fun select(): List<LibraryItem> {
        val checkpoint = cancellationCheckpoint()
        val currentFolderId = folderId
        val items = allItems.filter { item ->
            checkpoint()
            when (item) {
                is LibraryItem.FolderItem -> {
                    val matchesFolder = if (searchQuery.isNotBlank()) true else item.folder.parentFolderId == currentFolderId
                    val matchesSearch = if (searchQuery.isBlank()) true else {
                        item.folder.name.contains(searchQuery, ignoreCase = true)
                    }
                    val matchesType = selectedFilter == null || selectedFilter == LibraryFilter.PLAYLISTS
                    matchesFolder && matchesSearch && matchesType && !downloadedOnly
                }
                is LibraryItem.PlaylistItem -> {
                    val meta = metas[item.key]
                    // What is downloaded inside folders is listed too: the folders themselves are not.
                    val everywhere = searchQuery.isNotBlank() || (downloadedOnly && currentFolderId == null)
                    val matchesFolder = everywhere || meta?.folderId == currentFolderId
                    val matchesSearch = if (searchQuery.isBlank()) true else {
                        item.playlist.title?.contains(searchQuery, ignoreCase = true) == true ||
                                item.playlist.user?.username?.contains(searchQuery, ignoreCase = true) == true
                    }
                    val isAlbum = item.playlist.isRealAlbum
                    val isStation = item.playlist.permalinkUrl?.let {
                        it.contains("artist-stations") || it.contains("track-stations")
                    } == true
                    val matchesType = when (selectedFilter) {
                        LibraryFilter.PLAYLISTS -> !isAlbum && !isStation
                        LibraryFilter.ALBUMS -> isAlbum && !isStation
                        LibraryFilter.STATIONS -> isStation
                        null -> !isStation || downloadedOnly
                        else -> false
                    }
                    val matchesOwnership = if (matchesType && !isStation) {
                        when (ownershipFilter) {
                            OwnershipFilter.ALL -> true
                            OwnershipFilter.CREATED -> item.isOwn || item.playlist.id < 0L || (userId != null && userId != 0L && item.playlist.user?.id == userId)
                            OwnershipFilter.LIKED -> item.playlist.id in likedIds
                        }
                    } else true
                    matchesFolder && matchesSearch && matchesType && matchesOwnership && (!downloadedOnly || item.isDownloaded)
                }
                is LibraryItem.ArtistItem -> {
                    val matchesFolder = if (searchQuery.isNotBlank()) true else currentFolderId == null
                    val matchesSearch = if (searchQuery.isBlank()) true else {
                        item.artist.username.contains(searchQuery, ignoreCase = true)
                    }
                    // Artists are a list of their own, behind the "Artists" filter or a search; one that was pinned
                    // asked to be on the front, so it is shown in the plain list too.
                    val matchesType = selectedFilter == LibraryFilter.ARTISTS ||
                        (selectedFilter == null && !downloadedOnly && (searchQuery.isNotBlank() || item.isPinned))
                    matchesFolder && matchesSearch && matchesType
                }
            }
        }

        val sorted = when (sortOption) {
            LibrarySortOption.RECENTS, LibrarySortOption.DATE_ADDED ->
                if (isSortDescending) items.sortedByDescending { checkpoint(); it.timestamp }
                else items.sortedBy { checkpoint(); it.timestamp }
            LibrarySortOption.UPDATED -> items.sortedByDescending { item ->
                checkpoint()
                (item as? LibraryItem.PlaylistItem)?.updatedAt?.takeIf { it > 0L } ?: item.timestamp
            }

            LibrarySortOption.ALPHABETICAL -> {
                items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { item ->
                    checkpoint()
                    when (item) {
                        is LibraryItem.FolderItem -> item.folder.name
                        is LibraryItem.PlaylistItem -> item.playlist.title.orEmpty()
                        is LibraryItem.ArtistItem -> item.artist.username
                    }
                })
            }
            LibrarySortOption.CREATOR -> {
                items.sortedWith(compareBy<LibraryItem, String>(String.CASE_INSENSITIVE_ORDER) { item ->
                    checkpoint()
                    when (item) {
                        is LibraryItem.FolderItem -> username.orEmpty()
                        is LibraryItem.PlaylistItem -> item.playlist.user?.username.orEmpty()
                        is LibraryItem.ArtistItem -> item.artist.username
                    }
                }.thenBy(String.CASE_INSENSITIVE_ORDER) { (it as? LibraryItem.PlaylistItem)?.playlist?.title.orEmpty() })
            }
        }

        // When at root level, pinned items sort to top!
        return if (currentFolderId == null) {
            val (pinned, unpinned) = sorted.partition { it.isPinned }
            pinned + unpinned
        } else sorted
    }
}

internal class LibraryUploadsRequest(
    private val tracks: List<Track>, private val query: String,
    private val privacy: UploadsPrivacyFilter, private val sort: UploadsSortOption,
) {
    fun sameInputs(other: LibraryUploadsRequest) = tracks === other.tracks && query == other.query &&
        privacy == other.privacy && sort == other.sort

    suspend fun select(): List<Track> {
        return selectLibraryUploads(tracks, query, privacy, sort, cancellationCheckpoint())
    }
}

internal fun selectLibraryUploads(
    tracks: List<Track>, query: String, privacy: UploadsPrivacyFilter, sort: UploadsSortOption,
    checkpoint: () -> Unit = {},
): List<Track> {
    val blank = query.isBlank()
    val filtered = tracks.filter {
        checkpoint()
        val matchesSearch = blank || it.title?.contains(query, ignoreCase = true) == true ||
            it.user?.username?.contains(query, ignoreCase = true) == true
        val isPrivate = it.sharing?.equals("private", ignoreCase = true) == true
        matchesSearch && when (privacy) {
            UploadsPrivacyFilter.ALL -> true
            UploadsPrivacyFilter.PUBLIC -> !isPrivate
            UploadsPrivacyFilter.PRIVATE -> isPrivate
        }
    }
    return when (sort) {
        UploadsSortOption.RECENTLY_ADDED -> filtered
        UploadsSortOption.FIRST_ADDED -> filtered.asReversed()
        UploadsSortOption.TITLE -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) {
            checkpoint(); it.title.orEmpty()
        })
        UploadsSortOption.ARTIST -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) {
            checkpoint(); it.user?.username.orEmpty()
        })
    }
}

/** Main-confined state: a delayed disk read must not undo newer network data, edits or deletions. */
internal class LibraryUploadsState {
    var tracks: List<Track> = emptyList()
        private set
    private var restored = false
    private val pendingEdits = LinkedHashMap<Long, Track?>()
    var editedDuringRestore = false
        private set

    fun restore(cached: List<Track>): Boolean {
        if (restored) return false
        restored = true
        editedDuringRestore = pendingEdits.isNotEmpty()
        tracks = if (pendingEdits.isEmpty()) cached else cached.mapNotNull {
            if (pendingEdits.containsKey(it.id)) pendingEdits[it.id] else it
        }
        pendingEdits.clear()
        return true
    }

    fun replace(next: List<Track>) {
        restored = true
        pendingEdits.clear()
        tracks = next
    }

    fun update(track: Track): Boolean {
        if (!restored) pendingEdits[track.id] = track
        val index = tracks.indexOfFirst { it.id == track.id }
        if (index < 0) return false
        tracks = tracks.toMutableList().apply { set(index, track) }
        return true
    }

    fun delete(id: Long): Boolean {
        if (!restored) pendingEdits[id] = null
        val index = tracks.indexOfFirst { it.id == id }
        if (index < 0) return false
        tracks = tracks.toMutableList().apply { removeAt(index) }
        return true
    }
}
