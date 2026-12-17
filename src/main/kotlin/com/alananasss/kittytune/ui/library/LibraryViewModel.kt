package com.alananasss.kittytune.ui.library

import com.alananasss.kittytune.data.playbackSource

import androidx.compose.runtime.getValue
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.viewModelScope
import com.alananasss.kittytune.core.AndroidViewModel
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.SessionManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LibraryFolder
import com.alananasss.kittytune.data.local.LibraryItemMeta
import com.alananasss.kittytune.data.local.LocalArtist
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.getMePreferMobile
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.StationLibraryItem
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.utils.Logger
import com.alananasss.kittytune.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class LibraryItem(open val timestamp: Long, open val key: String, open val isPinned: Boolean = false) {
    data class FolderItem(
        val folder: LibraryFolder,
        val playlistCount: Int,
        val folderCount: Int,
        override val timestamp: Long = folder.createdAt,
        override val key: String = "folder_${folder.id}",
        override val isPinned: Boolean = folder.isPinned
    ) : LibraryItem(timestamp, key, isPinned)

    data class PlaylistItem(
        val playlist: Playlist,
        override val timestamp: Long,
        override val key: String = getPlaylistCanonicalKey(playlist),
        override val isPinned: Boolean = false,
        /** Stored here as one of the user's own. A copy carries no author id to tell it from. */
        val isOwn: Boolean = false,
    ) : LibraryItem(timestamp, key, isPinned)

    data class ArtistItem(
        val artist: LocalArtist,
        override val timestamp: Long,
        override val key: String = "artist_${artist.id}",
        override val isPinned: Boolean = false
    ) : LibraryItem(timestamp, key, isPinned)

    companion object {
        fun getPlaylistCanonicalKey(playlist: Playlist): String {
            val permalink = playlist.permalinkUrl
            return if (permalink != null && permalink.startsWith("yt_radio:")) {
                permalink
            } else if (playlist.urn?.startsWith("soundcloud:system-playlists:") == true) {
                "system_playlist:${playlist.urn}"
            } else {
                getPlaylistCanonicalKey(playlist.id)
            }
        }

        fun getPlaylistCanonicalKey(playlistId: Long): String =
            if (playlistId < 0) "local_playlist:$playlistId" else "playlist_$playlistId"
    }
}

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val prefs = com.alananasss.kittytune.core.NamedPrefs("library_prefs")
    private val tokenManager = TokenManager

    var userProfile by mutableStateOf<User?>(null)
    val likedTracks = mutableStateListOf<Track>()
    var uploadedTracks by mutableStateOf<List<Track>>(emptyList(), referentialEqualityPolicy())
        private set
    private var uploadsSession: LibraryUploadsCache.Session? = null
    private var uploadsState = LibraryUploadsState()
    private val rebuildRequests = Channel<LibraryBuildRequest>(Channel.CONFLATED)
    private var currentBuild: LibraryBuildRequest? = null

    private var onlineItemsCache = listOf<LibraryItem>()
    private var localItemsCache = listOf<LibraryItem>()
    private var savedArtistsCache = listOf<LibraryItem>()
    private var allFoldersCache = listOf<LibraryFolder>()
    private val _allItemMetas = MutableStateFlow<Map<String, LibraryItemMeta>>(emptyMap())
    val allItemMetas = _allItemMetas.asStateFlow()
    private var itemMetasState by mutableStateOf<Map<String, LibraryItemMeta>>(emptyMap())
    private var displayLikedPlaylistIds by mutableStateOf(LikeRepository.likedPlaylists.value)
    private var allItemMetasCache: Map<String, LibraryItemMeta>
        get() = itemMetasState
        set(value) {
            itemMetasState = value
            _allItemMetas.value = value
        }

    private var _allItems by mutableStateOf<List<LibraryItem>>(emptyList(), referentialEqualityPolicy())

    var currentFolderId by mutableStateOf<Long?>(null)

    val currentFolder: LibraryFolder?
        get() = currentFolderId?.let { id -> allFoldersCache.find { it.id == id } }

    private val _folderStack = mutableStateListOf<Long>()
    val folderStack: List<Long> get() = _folderStack

    fun navigateToFolder(folder: LibraryFolder) {
        _folderStack.add(folder.id)
        currentFolderId = folder.id
    }

    fun navigateUp(): Boolean {
        if (_folderStack.isNotEmpty()) {
            _folderStack.removeAt(_folderStack.size - 1)
            currentFolderId = _folderStack.lastOrNull()
            return true
        }
        if (currentFolderId != null) {
            currentFolderId = null
            return true
        }
        return false
    }

    fun navigateToRoot() {
        _folderStack.clear()
        currentFolderId = null
    }

    // Batch management
    var isBatchSelecting by mutableStateOf(false)
    val selectedBatchKeys = mutableStateListOf<String>()

    fun toggleBatchSelect(key: String) {
        if (selectedBatchKeys.contains(key)) {
            selectedBatchKeys.remove(key)
            if (selectedBatchKeys.isEmpty()) {
                isBatchSelecting = false
            }
        } else {
            selectedBatchKeys.add(key)
            isBatchSelecting = true
        }
    }

    fun selectAllBatch() {
        selectedBatchKeys.clear()
        selectedBatchKeys.addAll(displayedItems.map { it.key })
        isBatchSelecting = true
    }

    fun clearBatchSelection() {
        selectedBatchKeys.clear()
        isBatchSelecting = false
    }

    fun batchMoveToFolder(targetFolderId: Long?) {
        val keys = selectedBatchKeys.toList()
        viewModelScope.launch {
            for (key in keys) {
                if (key.startsWith("folder_")) {
                    val fId = key.removePrefix("folder_").toLongOrNull()
                    if (fId != null) {
                        moveFolderToFolder(fId, targetFolderId)
                    }
                } else {
                    moveItemToFolder(key, targetFolderId)
                }
            }
            clearBatchSelection()
        }
    }

    val displayedItems: List<LibraryItem>
        get() = if (isPreparingFolder) emptyList() else visibleItems
    val isPreparingFolder: Boolean get() = displayedFolderId != currentFolderId

    private var displayedFolderId by mutableStateOf<Long?>(null)
    private var visibleItems by mutableStateOf<List<LibraryItem>>(emptyList(), referentialEqualityPolicy())
    var displayedUploads by mutableStateOf<List<Track>>(emptyList(), referentialEqualityPolicy())
        private set

    private fun displayRequest(): LibraryDisplayRequest {
        val filter = selectedFilter?.let { label ->
            LibraryFilter.entries.firstOrNull { str(it.stringResKey) == label } ?: LibraryFilter.UPLOADS
        }
        return LibraryDisplayRequest(_allItems, allItemMetasCache, displayLikedPlaylistIds,
            currentFolderId, searchQuery, filter, ownershipFilter, sortOption, isSortDescending,
            userProfile?.id, userProfile?.username)
    }

    private fun uploadsRequest() =
        LibraryUploadsRequest(uploadedTracks, searchQuery, uploadsPrivacyFilter, uploadsSortOption)

    // --- state variables ---
    var isLoading by mutableStateOf(!tokenManager.isGuestMode() && !tokenManager.getAccessToken().isNullOrEmpty())
    var isLoadingItems by mutableStateOf(!tokenManager.isGuestMode() && !tokenManager.getAccessToken().isNullOrEmpty())
    var isOfflineMode by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    var isGuestUser by mutableStateOf(tokenManager.isGuestMode())
    var showLocalMedia by mutableStateOf(false)
    val isSyncing = LikeRepository.isSyncing
    var selectedFilter by mutableStateOf<String?>(null)
    var ownershipFilter by mutableStateOf(OwnershipFilter.ALL)
    var isGridLayout by mutableStateOf(prefs.getBoolean("is_grid_layout", true))
    var isSortDescending by mutableStateOf(true)
    var sortOption by mutableStateOf(
        try {
            LibrarySortOption.valueOf(prefs.getString("library_sort_option", LibrarySortOption.RECENTS.name) ?: LibrarySortOption.RECENTS.name)
        } catch (e: Exception) {
            LibrarySortOption.RECENTS
        }
    )
    var uploadsSortOption by mutableStateOf(
        try {
            UploadsSortOption.valueOf(
                prefs.getString("uploads_sort_option", UploadsSortOption.RECENTLY_ADDED.name) ?: UploadsSortOption.RECENTLY_ADDED.name
            )
        } catch (e: Exception) {
            UploadsSortOption.RECENTLY_ADDED
        }
    )
    var uploadsPrivacyFilter by mutableStateOf(
        try {
            UploadsPrivacyFilter.valueOf(
                prefs.getString("uploads_privacy_filter", UploadsPrivacyFilter.ALL.name) ?: UploadsPrivacyFilter.ALL.name
            )
        } catch (e: Exception) {
            UploadsPrivacyFilter.ALL
        }
    )

    // --- sidebar layout state (desktop) ---
    var viewMode by mutableStateOf(
        runCatching { LibraryViewMode.valueOf(prefs.getString("lib_view_mode", null) ?: "") }
            .getOrDefault(LibraryViewMode.LIST)
    )
    var sidebarWidth by mutableStateOf(
        prefs.getInt("sidebar_width", SIDEBAR_DEFAULT_WIDTH.toInt()).toFloat()
            .coerceIn(SIDEBAR_MIN_WIDTH, SIDEBAR_MAX_WIDTH)
    )
    var isSidebarCollapsed by mutableStateOf(prefs.getBoolean("sidebar_collapsed", false))

    var isLibraryFullScreen by mutableStateOf(false)
    var isCreatingPlaylist by mutableStateOf(false)

    var openSidebarPopupCount by mutableStateOf(0)
    val isSidebarPopupOpen: Boolean get() = openSidebarPopupCount > 0

    fun registerSidebarPopup() {
        openSidebarPopupCount++
    }

    fun unregisterSidebarPopup() {
        openSidebarPopupCount = (openSidebarPopupCount - 1).coerceAtLeast(0)
    }

    private var sidebarDragRaw = 0f

    fun sidebarDragStart(isHoverExpanded: Boolean = false) {
        sidebarDragRaw = if (isSidebarCollapsed && !isHoverExpanded) SIDEBAR_COLLAPSED_WIDTH else sidebarWidth
    }

    fun sidebarDragBy(deltaDp: Float, isHoverExpanded: Boolean = false) {
        sidebarDragRaw = (sidebarDragRaw + deltaDp).coerceIn(0f, SIDEBAR_MAX_WIDTH)
        if (sidebarDragRaw < SIDEBAR_SNAP_THRESHOLD) {
            isSidebarCollapsed = true
        } else {
            if (!isHoverExpanded) {
                isSidebarCollapsed = false
            }
            sidebarWidth = sidebarDragRaw.coerceIn(SIDEBAR_MIN_WIDTH, SIDEBAR_MAX_WIDTH)
        }
    }

    fun sidebarDragEnd(keepCollapsed: Boolean = false) {
        prefs.putInt("sidebar_width", sidebarWidth.toInt())
        if (keepCollapsed && sidebarDragRaw >= SIDEBAR_SNAP_THRESHOLD) {
            isSidebarCollapsed = true
            prefs.putBoolean("sidebar_collapsed", true)
        } else {
            prefs.putBoolean("sidebar_collapsed", isSidebarCollapsed)
        }
    }

    fun toggleSidebarCollapsed() {
        isSidebarCollapsed = !isSidebarCollapsed
        prefs.putBoolean("sidebar_collapsed", isSidebarCollapsed)
    }

    fun collapseSidebar() {
        isSidebarCollapsed = true
        prefs.putBoolean("sidebar_collapsed", true)
    }

    fun expandSidebar() {
        isSidebarCollapsed = false
        prefs.putBoolean("sidebar_collapsed", false)
    }

    fun createPlaylist(title: String, isPublic: Boolean, onCreated: (Long) -> Unit = {}) {
        val name = title.trim()
        if (name.isEmpty() || isCreatingPlaylist) return
        // Created from inside a folder, it belongs there; at the root it would not show in the list being looked at.
        val folderId = currentFolderId
        viewModelScope.launch {
            isCreatingPlaylist = true
            try {
                val id = DownloadManager.createUserPlaylist(name, isPublic)
                if (folderId != null) moveItemToFolder(LibraryItem.getPlaylistCanonicalKey(id), folderId)
                com.alananasss.kittytune.core.Toaster.show(str("lib_playlist_created"))
                onCreated(id)
            } catch (e: Exception) {
                e.printStackTrace()
                com.alananasss.kittytune.core.Toaster.show(str("lib_playlist_create_failed"))
            } finally {
                isCreatingPlaylist = false
            }
        }
    }

    fun createFolder(name: String, parentFolderId: Long? = currentFolderId, itemToMoveKey: String? = null, folderToMoveId: Long? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val newFolder = LibraryFolder(
                name = name.trim(),
                parentFolderId = parentFolderId
            )
            val newFolderId = folderDao.insertFolder(newFolder)
            if (itemToMoveKey != null) {
                moveItemToFolder(itemToMoveKey, newFolderId)
            }
            if (folderToMoveId != null) {
                moveFolderToFolder(folderToMoveId, newFolderId)
            }
        }
    }

    fun renameFolder(folderId: Long, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            folderDao.renameFolder(folderId, newName.trim())
        }
    }

    fun setFolderCover(folderId: Long, sourceFile: java.io.File, onResult: (Boolean) -> Unit = {}) =
        persistFolderCover(folderId, onResult) {
            com.alananasss.kittytune.data.local.FolderCovers.import(folderId, sourceFile)
        }

    fun setFolderCover(folderId: Long, image: org.jetbrains.skia.Image, onResult: (Boolean) -> Unit = {}) =
        persistFolderCover(folderId, onResult) {
            com.alananasss.kittytune.data.local.FolderCovers.saveImage(folderId, image)
        }

    private fun persistFolderCover(
        folderId: Long,
        onResult: (Boolean) -> Unit,
        writeCover: () -> String?,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val savedPath = writeCover()
            if (savedPath != null) {
                folderDao.updateFolderCover(folderId, savedPath)
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onResult(savedPath != null)
            }
        }
    }

    fun removeFolderCover(folderId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            com.alananasss.kittytune.data.local.FolderCovers.clear(folderId)
            folderDao.updateFolderCover(folderId, null)
        }
    }

    fun deleteFolder(folder: LibraryFolder) {
        viewModelScope.launch {
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                com.alananasss.kittytune.data.local.FolderCovers.clear(folder.id)
            }
            folderDao.deleteFolderSafely(folder.id)
            if (currentFolderId == folder.id) {
                navigateUp()
            }
        }
    }

    fun isItemPinned(itemKey: String, defaultPinned: Boolean = false): Boolean {
        return allItemMetasCache[itemKey]?.isPinned ?: defaultPinned
    }

    fun togglePinItem(itemKey: String, defaultPinned: Boolean = false) {
        viewModelScope.launch {
            val currentMeta = allItemMetasCache[itemKey]
            val currentPinned = currentMeta?.isPinned ?: defaultPinned
            val newPinned = !currentPinned
            folderDao.upsertItemMeta(
                LibraryItemMeta(
                    itemKey = itemKey,
                    folderId = currentMeta?.folderId,
                    isPinned = newPinned
                )
            )
        }
    }

    fun togglePinFolder(folderId: Long) {
        viewModelScope.launch {
            val folder = allFoldersCache.find { it.id == folderId } ?: return@launch
            val newPinned = !folder.isPinned
            folderDao.setFolderPinned(folderId, newPinned)
        }
    }

    fun moveItemToFolder(itemKey: String, targetFolderId: Long?) {
        viewModelScope.launch {
            folderDao.upsertItemMeta(
                LibraryItemMeta(
                    itemKey = itemKey,
                    folderId = targetFolderId,
                    isPinned = false
                )
            )
        }
    }

    fun moveFolderToFolder(folderId: Long, targetFolderId: Long?) {
        if (folderId == targetFolderId) return
        viewModelScope.launch {
            folderDao.moveFolder(folderId, targetFolderId)
        }
    }

    fun getAvailableTargetFolders(movingFolderId: Long?): List<LibraryFolder> {
        return allFoldersCache.filter { folder ->
            folder.parentFolderId == currentFolderId && (movingFolderId == null || folder.id != movingFolderId)
        }
    }

    fun getAllPlaylistsInFolder(folderId: Long, recursive: Boolean = false): List<Playlist> {
        if (!recursive) {
            return _allItems.filterIsInstance<LibraryItem.PlaylistItem>().filter { item ->
                allItemMetasCache[item.key]?.folderId == folderId
            }.map { it.playlist }
        }
        val targetFolderIds = mutableSetOf(folderId)
        val queue = ArrayDeque<Long>()
        queue.add(folderId)
        while (queue.isNotEmpty()) {
            val parentId = queue.removeFirst()
            val subFolders = allFoldersCache.filter { it.parentFolderId == parentId }
            for (sub in subFolders) {
                if (targetFolderIds.add(sub.id)) {
                    queue.add(sub.id)
                }
            }
        }
        return _allItems.filterIsInstance<LibraryItem.PlaylistItem>().filter { item ->
            val fId = allItemMetasCache[item.key]?.folderId
            fId != null && targetFolderIds.contains(fId)
        }.map { it.playlist }
    }

    fun playFolder(
        folderId: Long,
        playerViewModel: com.alananasss.kittytune.ui.player.PlayerViewModel,
        shuffle: Boolean = false,
        recursive: Boolean = false
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val playlists = getAllPlaylistsInFolder(folderId, recursive = recursive)
            val allTracks = mutableListOf<Track>()
            playlists.forEach { playlist ->
                val tracks = playlist.tracks
                if (!tracks.isNullOrEmpty()) {
                    allTracks.addAll(tracks)
                } else {
                    val localTracks = db.getTracksForPlaylist(playlist.id).first()
                    if (localTracks.isNotEmpty()) {
                        allTracks.addAll(localTracks.map { local ->
                            Track(
                                id = local.id,
                                title = local.title,
                                user = User(0, local.artist, null),
                                artworkUrl = local.artworkUrl,
                                durationMs = local.duration,
                                source = local.playbackSource,
                                permalinkUrl = local.permalinkUrl,
                            )
                        })
                    } else if (playlist.id > 0) {
                        try {
                            val online = RetrofitClient.create().getPlaylist(playlist.id)
                            if (!online.tracks.isNullOrEmpty()) {
                                allTracks.addAll(online.tracks!!)
                            }
                        } catch (e: Exception) {
                            Logger.e("LibraryVM", "Failed to load online playlist ${playlist.id}", e)
                        }
                    }
                }
            }
            if (allTracks.isNotEmpty()) {
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    if (shuffle) playerViewModel.playPlaylistShuffled(allTracks)
                    else playerViewModel.playPlaylist(allTracks, 0)
                }
            }
        }
    }

    private var isHydratingLikes = false
    private fun parseIsoDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        return runCatching { java.time.Instant.parse(raw).toEpochMilli() }.getOrNull()
            ?: runCatching { java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(raw)?.time }.getOrNull()
            ?: runCatching { java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(raw)?.time }.getOrNull()
            ?: runCatching { java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss Z", java.util.Locale.US).parse(raw)?.time }.getOrNull()
            ?: runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(raw)?.time }.getOrNull()
            ?: 0L
    }

    private val api = RetrofitClient.create()
    private val db = AppDatabase.downloadDao
    private val folderDao = AppDatabase.folderDao

    init {
        viewModelScope.launch {
            collectLibraryResults(rebuildRequests.receiveAsFlow(),
                isCurrent = { it === currentBuild },
                compute = { it.build() },
                publish = { _allItems = it })
        }
        viewModelScope.launch {
            collectLibraryResults(snapshotFlow { displayRequest() },
                isCurrent = { it.sameInputs(displayRequest()) },
                compute = { it.folderId to it.select() },
                publish = { (folder, items) ->
                    androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                        displayedFolderId = folder
                        visibleItems = items
                    }
                })
        }
        viewModelScope.launch {
            collectLibraryResults(snapshotFlow { uploadsRequest() },
                isCurrent = { it.sameInputs(uploadsRequest()) },
                compute = { it.select() },
                publish = { displayedUploads = it })
        }

        refreshUploadsSession()

        viewModelScope.launch {
            snapshotFlow { isGridLayout }.collect { isGrid ->
                prefs.putBoolean("is_grid_layout", isGrid)
            }
        }

        viewModelScope.launch {
            snapshotFlow { viewMode }.collect { mode ->
                prefs.putString("lib_view_mode", mode.name)
            }
        }

        viewModelScope.launch {
            snapshotFlow { sortOption }.collect { opt ->
                prefs.putString("library_sort_option", opt.name)
            }
        }

        viewModelScope.launch {
            snapshotFlow { uploadsSortOption }.collect { opt ->
                prefs.putString("uploads_sort_option", opt.name)
            }
        }

        viewModelScope.launch {
            snapshotFlow { uploadsPrivacyFilter }.collect { filter ->
                prefs.putString("uploads_privacy_filter", filter.name)
            }
        }

        viewModelScope.launch {
            LikeRepository.likedPlaylists.collect { displayLikedPlaylistIds = it }
        }

        viewModelScope.launch {
            LikeRepository.likedTracks.collect { tracksFromRepo ->
                // Compared off the UI thread, written on it: see [libraryListChanges]. This collector is the only
                // writer of likedTracks, and it takes one list at a time, so the copy is still current when the
                // changes come back.
                val current = likedTracks.toList()
                val changes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    libraryListChanges(current, tracksFromRepo)
                }
                androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                    applyLibraryListChanges(likedTracks, tracksFromRepo, changes)
                }
            }
        }

        viewModelScope.launch {
            SessionManager.isClientIdValid.collect { isReady ->
                if (isReady && userProfile == null) {
                    loadData()
                }
            }
        }

        // Back online with nothing loaded yet (offline at launch, or every attempt failed): load it now.
        viewModelScope.launch {
            com.alananasss.kittytune.core.NetworkMonitor.isOnline.collect { online ->
                if (online && userProfile == null && SessionManager.isClientIdValid.value) {
                    loadData()
                } else if (!online && userProfile == null) {
                    isOfflineMode = true
                    isLoading = false
                    isLoadingItems = false
                }
            }
        }

        viewModelScope.launch {
            SessionManager.sessionReadyEvent.collect {
                loadData(forceRefresh = true)
            }
        }

        viewModelScope.launch {
            DownloadManager.libraryUpdated.collect {
                rebuildAllItems()
            }
        }

        viewModelScope.launch {
            MusicManager.trackUpdatedFlow.collect { updatedTrack ->
                if (uploadsState.update(updatedTrack)) publishUploads()
            }
        }

        viewModelScope.launch {
            MusicManager.trackDeletedFlow.collect { deletedTrackId ->
                if (uploadsState.delete(deletedTrackId)) publishUploads()
            }
        }

        viewModelScope.launch {
            DownloadManager.deletedPlaylistIds.collect {
                rebuildAllItems()
            }
        }

        viewModelScope.launch {
            folderDao.getAllFolders().collect { folders ->
                allFoldersCache = folders
                rebuildAllItems()
            }
        }

        viewModelScope.launch {
            folderDao.getAllItemMetas().collect { metas ->
                allItemMetasCache = withContext(Dispatchers.Default) { metas.associateBy { it.itemKey } }
                rebuildAllItems()
            }
        }

        viewModelScope.launch {
            combine(
                db.getAllPlaylists(),
                LikeRepository.likedPlaylists,
                DownloadManager.deletedPlaylistIds
            ) { allLocalPlaylists, likedIds, deletedIds ->
                allLocalPlaylists.filter { local ->
                    !deletedIds.contains(local.id) && (local.id < 0 || local.isUserCreated || !local.localCoverPath.isNullOrEmpty() || local.isDownloaded || likedIds.contains(local.id) || local.permalinkUrl?.contains("spotify") == true)
                }
            }.flowOn(Dispatchers.Default).conflate().collect { localPlaylists ->
                // conflate, not collectLatest: a large library takes a while to map, and writes that keep coming would
                // cancel every attempt before it reached the screen.
                val localIds = localPlaylists.map { it.id }.toSet()
                if (DownloadManager.deletedPlaylistIds.value.any { localIds.contains(it) }) {
                    DownloadManager.clearDeletedPlaylistIds(localIds)
                }
                localItemsCache = withContext(Dispatchers.IO) {
                    localPlaylists.map { local ->
                        currentCoroutineContext().ensureActive()
                        val localCoverFile = java.io.File(com.alananasss.kittytune.core.AppDirs.imageCacheDir, "playlist_cover_${local.id}.jpg")
                        val effectiveCover = local.localCoverPath ?: if (localCoverFile.exists()) localCoverFile.absolutePath else null
                        val rawArt = if (!effectiveCover.isNullOrEmpty()) effectiveCover else local.artworkUrl
                        val validArt = if (rawArt?.contains("avatars") == true) {
                            if (!effectiveCover.isNullOrEmpty()) effectiveCover else ""
                        } else (rawArt ?: "")
                        val finalArtwork = if (validArt.isNotEmpty()) {
                            validArt
                        } else {
                            db.getTracksForPlaylistSync(local.id).firstOrNull { it.localArtworkPath.isNotEmpty() || (it.artworkUrl.isNotEmpty() && !it.artworkUrl.contains("avatars")) }?.let {
                                if (it.localArtworkPath.isNotEmpty()) it.localArtworkPath else it.artworkUrl
                            } ?: ""
                        }
                        val p = Playlist(
                            id = local.id,
                            title = local.title,
                            artworkUrl = finalArtwork,
                            calculatedArtworkUrl = null,
                            trackCount = local.trackCount,
                            user = User(0, local.artist, null),
                            tracks = null,
                            isAlbum = local.isAlbum,
                            permalinkUrl = local.permalinkUrl
                        )

                        val key = LibraryItem.getPlaylistCanonicalKey(p)
                        LibraryItem.PlaylistItem(p, local.addedAt, key, isOwn = local.isUserCreated)
                    }
                }
                rebuildAllItems()
            }
        }

        viewModelScope.launch {
            DownloadManager.getSavedArtists().collect { artists ->
                savedArtistsCache = withContext(Dispatchers.Default) {
                    artists.map { LibraryItem.ArtistItem(it, it.savedAt, "artist_${it.id}", false) }
                }
                rebuildAllItems()
            }
        }
    }

    private fun rebuildAllItems() {
        val justLiked = LikeRepository.recentPlaylistLikes.map { LibraryItem.PlaylistItem(it.playlist, it.likedAt) }
        val request = LibraryBuildRequest(withRecentLikes(onlineItemsCache, justLiked), localItemsCache, savedArtistsCache,
            allFoldersCache, allItemMetasCache, DownloadManager.deletedPlaylistIds.value)
        currentBuild = request
        rebuildRequests.trySend(request)
    }

    private fun refreshUploadsSession(): LibraryUploadsCache.Session? {
        val session = LibraryUploadsCache.session()
        if (session == uploadsSession) return session
        val previousSession = uploadsSession
        uploadsSession = session
        uploadsState = LibraryUploadsState()
        uploadedTracks = emptyList()
        if (previousSession != null) {
            userProfile = null
            refreshJob?.cancel()
            libraryHead = null
            onlineItemsCache = emptyList()
            isLoadingItems = session != null && !tokenManager.isGuestMode()
            rebuildAllItems()
        }
        if (session != null) viewModelScope.launch {
            val cached = try {
                session.read()
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                Logger.w("LibraryVM", "Failed to restore uploads cache", e)
                emptyList()
            }
            if (session == uploadsSession && session.isCurrent() && uploadsState.restore(cached)) {
                publishUploads(persist = uploadsState.editedDuringRestore)
            }
        }
        return session
    }

    private fun publishUploads(persist: Boolean = true) {
        uploadedTracks = uploadsState.tracks
        if (persist) uploadsSession?.write(uploadedTracks)
    }

    private var loadJob: Job? = null
    private var refreshJob: Job? = null
    private var playlistsAskedAt = 0L

    /** [libraryHeadOf] the list on screen, or null when it says nothing about the rest. */
    private var libraryHead: Int? = null

    private companion object {
        /** Waits between library load attempts; null = last attempt. */
        val LOAD_RETRY_DELAYS_MS = listOf(3_000L, 10_000L, 30_000L, null)
        const val PLAYLISTS_STALE_MS = 5 * 60_000L
        /** When the newest entries cannot tell whether anything changed, and the whole list has to be read. */
        const val PLAYLISTS_STALE_UNCHECKED_MS = 30 * 60_000L
    }

    /**
     * Picks up what changed elsewhere (the website, a phone) when the user comes back to the app.
     *
     * Nothing runs while the app is used or in the background: no timer, only this call when the window gets the
     * focus back. It then asks for the newest few entries, and goes no further when they are the ones it had, which
     * is nearly always. Otherwise it reads the playlists again, never the thousands of likes; [loadData] does that.
     */
    fun refreshPlaylistsIfStale() {
        val user = userProfile ?: return
        if (tokenManager.isGuestMode() || loadJob?.isActive == true || refreshJob?.isActive == true) return
        val now = System.currentTimeMillis()
        val known = libraryHead
        val staleAfter = if (known != null) PLAYLISTS_STALE_MS else PLAYLISTS_STALE_UNCHECKED_MS
        if (now - playlistsAskedAt < staleAfter || !NetworkUtils.isInternetAvailable()) return
        playlistsAskedAt = now
        refreshJob = viewModelScope.launch {
            if (known != null) {
                val head = try {
                    withContext(Dispatchers.IO) { libraryHeadOf(api.getMyLibraryAll(limit = LIBRARY_HEAD_SIZE).collection) }
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    return@launch
                }
                if (head == known) return@launch
            }
            loadOnlineData(user, uploadsSession, playlistsOnly = true)
        }
    }

    fun loadData(forceRefresh: Boolean = false) {
        val previousSession = uploadsSession
        val session = refreshUploadsSession()
        if (previousSession != session) loadJob?.cancel()
        if (!forceRefresh && userProfile != null) return
        if (loadJob?.isActive == true && !forceRefresh) return

        val playerPrefs = PlayerPreferences()
        showLocalMedia = playerPrefs.getLocalMediaEnabled()

        isGuestUser = tokenManager.isGuestMode()
        val token = tokenManager.getAccessToken()
        if (!isGuestUser && token.isNullOrEmpty()) {
            isLoading = false
            isLoadingItems = false
            return
        }

        if (isGuestUser) {
            userProfile = User(0, str("guest_user"), null)
            uploadedTracks = emptyList()
            isOfflineMode = false
            isLoading = false
            isLoadingItems = false
            return
        }

        val previousLoad = loadJob
        previousLoad?.cancel()
        refreshJob?.cancel()
        playlistsAskedAt = System.currentTimeMillis()
        isLoading = true
        isLoadingItems = true
        loadJob = viewModelScope.launch {
            previousLoad?.join()
            isLoading = true
            isLoadingItems = true
            if (NetworkUtils.isInternetAvailable()) {
                isOfflineMode = false
                // The library is only fetched here: one failed /me (SoundCloud answers the odd 500) used to leave it
                // empty until the app was restarted. Try again a few times; the network watcher covers the rest.
                for ((attempt, wait) in LOAD_RETRY_DELAYS_MS.withIndex()) {
                    try {
                        val user = userProfile ?: api.getMePreferMobile()
                        userProfile = user
                        playerPrefs.setCachedUserId(user.id)
                        playerPrefs.setCachedUsername(user.username)
                        loadOnlineData(user, session)
                        break
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Logger.e("LibraryVM", "Library load failed (attempt ${attempt + 1})", e)
                        if (wait == null || !NetworkUtils.isInternetAvailable()) {
                            isLoading = false
                            isLoadingItems = false
                            break
                        }
                        kotlinx.coroutines.delay(wait)
                    }
                }
            } else {
                isOfflineMode = true
                isLoading = false
                isLoadingItems = false
            }
        }
    }

    private suspend fun loadOnlineData(user: User, session: LibraryUploadsCache.Session?, playlistsOnly: Boolean = false) {
        if (!playlistsOnly) DownloadManager.refreshFollowings()
        // A list that failed is cut short, not shorter: it must not replace the one on screen.
        val cutShort = java.util.concurrent.atomic.AtomicBoolean(false)
        try {
            withContext(Dispatchers.IO) {
                val likedPlaylistsDeferred = async {
                    val allLiked = mutableListOf<com.alananasss.kittytune.domain.PlaylistLikeItem>()
                    var complete = false
                    try {
                        var resp = api.getUserPlaylistLikes(user.id, limit = 200)
                        allLiked.addAll(resp.collection)
                        while (!resp.next_href.isNullOrEmpty()) {
                            resp = api.getPlaylistLikesNextPage(resp.next_href!!)
                            allLiked.addAll(resp.collection)
                        }
                        complete = true
                    } catch (e: Exception) {
                        cutShort.set(true)
                        Logger.e("LibraryVM", "Failed to fetch playlist likes", e)
                    }
                    allLiked to complete
                }
                val createdPlaylistsDeferred = async {
                    val allCreated = mutableListOf<Playlist>()
                    try {
                        var resp = api.getUserCreatedPlaylists(user.id, limit = 200)
                        allCreated.addAll(resp.collection)
                        while (!resp.next_href.isNullOrEmpty()) {
                            resp = api.getSearchPlaylistsNextPage(resp.next_href!!)
                            allCreated.addAll(resp.collection)
                        }
                    } catch (e: Exception) {
                        cutShort.set(true)
                        Logger.e("LibraryVM", "Failed to fetch created playlists", e)
                    }
                    allCreated
                }
                // Each call stays on its own: an unguarded one failing here took every other list down with it.
                val repostedPlaylistsDeferred = async {
                    try {
                        api.getMyPlaylistPosts()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        cutShort.set(true)
                        Logger.e("LibraryVM", "Failed to fetch reposted playlists", e)
                        com.alananasss.kittytune.domain.RepostCollection(emptyList(), null)
                    }
                }
                val libraryAllDeferred = async {
                    val allItems = mutableListOf<StationLibraryItem>()
                    var complete = false
                    try {
                        // SoundCloud sometimes answers a 200-item page of library/all with a 500 that 100 does not get.
                        var resp = try {
                            api.getMyLibraryAll(limit = 200)
                        } catch (e: retrofit2.HttpException) {
                            Logger.e("LibraryVM", "library/all failed with 200 items, retrying with 100", e)
                            api.getMyLibraryAll(limit = 100)
                        }
                        allItems.addAll(resp.collection)
                        while (!resp.next_href.isNullOrEmpty()) {
                            resp = api.getStationLibraryNextPage(resp.next_href!!)
                            allItems.addAll(resp.collection)
                        }
                        complete = true
                    } catch (e: Exception) {
                        cutShort.set(true)
                        Logger.e("LibraryVM", "Failed to fetch library/all", e)
                    }
                    allItems to complete
                }
                val uploadedTracksDeferred = async {
                    val tracks = mutableListOf<Track>()
                    if (!playlistsOnly) try {
                        val firstPage = api.getUserTracks(user.id, limit = 50)
                        tracks.addAll(firstPage.collection.filterNotNull())
                        var nextUrl = firstPage.next_href
                        var pageCount = 0
                        while (nextUrl != null && pageCount < 5) {
                            val nextPage = api.getUserTracksNextPage(nextUrl)
                            tracks.addAll(nextPage.collection.filterNotNull())
                            nextUrl = nextPage.next_href
                            pageCount++
                        }
                    } catch (e: Exception) {
                        Logger.e("LibraryVM", "Failed to fetch uploaded tracks", e)
                    }
                    tracks
                }

                val (likedResponse, likesComplete) = likedPlaylistsDeferred.await()
                val createdResponse = createdPlaylistsDeferred.await()
                val repostedResponse = repostedPlaylistsDeferred.await()
                val (libraryAllResponse, libraryComplete) = libraryAllDeferred.await()
                val uploadedResponse = uploadedTracksDeferred.await()

                if (!playlistsOnly) withContext(Dispatchers.Main) {
                    if (session == uploadsSession && session?.isCurrent() == true) {
                        uploadsState.replace(uploadedResponse)
                        publishUploads()
                    }
                }

                val coverIds = buildSet {
                    likedResponse.mapNotNullTo(this) { it.playlist?.id }
                    createdResponse.mapTo(this) { it.id }
                    repostedResponse.collection.mapNotNullTo(this) { it.playlist?.id }
                    libraryAllResponse.mapNotNullTo(this) { it.playlist?.id }
                }
                val localCoverPaths = try {
                    db.getPlaylistCoverPaths(coverIds)
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    Logger.w("LibraryVM", "Failed to load local playlist covers", e)
                    emptyMap()
                }

                val newOnlineItems = mutableListOf<LibraryItem>()
                val addedPlaylistIds = mutableSetOf<Long>()
                val trulyLikedIds = mutableSetOf<Long>()

                likedResponse.forEach { item ->
                    val pl = item.playlist
                    val sp = item.systemPlaylist

                    if (pl != null && addedPlaylistIds.add(pl.id)) {
                        trulyLikedIds.add(pl.id)
                        val date = parseIsoDate(item.likedAt)
                        val localCoverFile = java.io.File(com.alananasss.kittytune.core.AppDirs.imageCacheDir, "playlist_cover_${pl.id}.jpg")
                        val effectiveCover = localCoverPaths[pl.id] ?: if (localCoverFile.exists()) localCoverFile.absolutePath else null
                        val adjustedPlaylist = if (!effectiveCover.isNullOrEmpty()) {
                            pl.copy(artworkUrl = effectiveCover)
                        } else {
                            pl
                        }
                        newOnlineItems.add(LibraryItem.PlaylistItem(adjustedPlaylist, date))
                    } else if (sp != null) {
                        val numId = if (sp.numericId != 0L) sp.numericId else (sp.urn?.let { kotlin.math.abs(it.hashCode().toLong()) } ?: 0L)
                        if (numId != 0L && addedPlaylistIds.add(numId)) {
                            trulyLikedIds.add(numId)
                            val stationPermalink = sp.permalinkUrl ?: if (sp.isArtistStation) "https://soundcloud.com/discover/sets/artist-stations:${sp.numericId}" else "https://soundcloud.com/discover/sets/track-stations:${sp.numericId}"
                            val fakePlaylist = Playlist(
                                id = numId,
                                title = sp.title,
                                artworkUrl = sp.artworkUrl,
                                calculatedArtworkUrl = sp.calculatedArtworkUrl,
                                trackCount = sp.tracks?.size,
                                user = sp.user,
                                tracks = null,
                                permalinkUrl = stationPermalink,
                                urn = sp.urn
                            )
                            val date = parseIsoDate(item.likedAt)
                            newOnlineItems.add(LibraryItem.PlaylistItem(fakePlaylist, date))
                        }
                    }
                }

                createdResponse.forEach { playlist ->
                    if (addedPlaylistIds.add(playlist.id)) {
                        val date = parseIsoDate(playlist.lastModified ?: playlist.createdAt)

                        val validCustomArt = playlist.artworkUrl?.takeIf { !it.contains("avatars") && !it.contains("default_avatar") }
                        val validCalcArt = playlist.calculatedArtworkUrl?.takeIf { !it.contains("avatars") && !it.contains("default_avatar") }
                        val trackArtFromTracks = playlist.tracks?.firstOrNull {
                            it.fullResArtwork.isNotBlank() && !it.fullResArtwork.contains("picsum") && !it.fullResArtwork.contains("avatars")
                        }?.fullResArtwork

                        val localTrackArt = if (validCustomArt == null && validCalcArt == null && trackArtFromTracks == null) {
                            db.getTracksForPlaylistSync(playlist.id).firstOrNull {
                                it.localArtworkPath.isNotEmpty() || (it.artworkUrl.isNotEmpty() && !it.artworkUrl.contains("avatars"))
                            }?.let { if (it.localArtworkPath.isNotEmpty()) it.localArtworkPath else it.artworkUrl }
                        } else null

                        val resolvedArt = validCustomArt ?: validCalcArt ?: trackArtFromTracks ?: localTrackArt ?: ""

                        val localCoverFile = java.io.File(com.alananasss.kittytune.core.AppDirs.imageCacheDir, "playlist_cover_${playlist.id}.jpg")
                        val effectiveCover = localCoverPaths[playlist.id] ?: if (localCoverFile.exists()) localCoverFile.absolutePath else null

                        val plForDisplay = playlist.copy(
                            artworkUrl = effectiveCover ?: resolvedArt.ifEmpty { null },
                            calculatedArtworkUrl = null,
                            user = playlist.user?.copy(avatarUrl = null)
                        )
                        newOnlineItems.add(LibraryItem.PlaylistItem(plForDisplay, date))
                    }
                }

                launch(Dispatchers.IO) {
                    createdResponse.forEach { playlist ->
                        try {
                            val localInDb = db.getPlaylist(playlist.id)
                            if (localInDb == null) {
                                db.cacheOnlinePlaylist(
                                    LocalPlaylist(
                                        id = playlist.id,
                                        title = playlist.title ?: str("untitled_track"),
                                        artist = playlist.user?.username ?: user.username ?: str("unknown_artist"),
                                        artworkUrl = playlist.fullResArtwork,
                                        localCoverPath = null,
                                        trackCount = playlist.trackCount ?: playlist.tracks?.size ?: 0,
                                        isUserCreated = true,
                                        permalinkUrl = playlist.permalinkUrl,
                                        isAlbum = playlist.isRealAlbum,
                                        isDownloaded = false
                                    )
                                )
                            } else {
                                DownloadManager.refreshOwnPlaylist(playlist)
                            }
                            if (localInDb?.isUserCreated != true) {
                                db.markPlaylistCreated(playlist.id)
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }

                repostedResponse.collection.forEach { item ->
                    val playlist = item.playlist ?: return@forEach
                    if (addedPlaylistIds.add(playlist.id)) {
                        val date = parseIsoDate(playlist.lastModified ?: playlist.createdAt)
                        val localCoverFile = java.io.File(com.alananasss.kittytune.core.AppDirs.imageCacheDir, "playlist_cover_${playlist.id}.jpg")
                        val effectiveCover = localCoverPaths[playlist.id] ?: if (localCoverFile.exists()) localCoverFile.absolutePath else null
                        val adjustedPlaylist = if (!effectiveCover.isNullOrEmpty()) {
                            playlist.copy(artworkUrl = effectiveCover)
                        } else {
                            playlist
                        }
                        newOnlineItems.add(LibraryItem.PlaylistItem(adjustedPlaylist, date))
                    }
                }

                // Add liked user playlists, system playlists and stations from library/all
                libraryAllResponse.forEach { item ->
                    val pl = item.playlist
                    val sp = item.systemPlaylist

                    if (pl != null) {
                        if (addedPlaylistIds.add(pl.id)) {
                            val isUserOwned = pl.user?.id == user.id
                            val date = parseIsoDate(item.createdAt ?: pl.lastModified ?: pl.createdAt)

                            val localCoverFile = java.io.File(com.alananasss.kittytune.core.AppDirs.imageCacheDir, "playlist_cover_${pl.id}.jpg")
                            val effectiveCover = localCoverPaths[pl.id] ?: if (localCoverFile.exists()) localCoverFile.absolutePath else null
                            val adjustedPlaylist = if (!effectiveCover.isNullOrEmpty()) {
                                pl.copy(artworkUrl = effectiveCover)
                            } else {
                                pl
                            }
                            newOnlineItems.add(LibraryItem.PlaylistItem(adjustedPlaylist, date))

                            // Only the user's own: someone else's liked playlist stays on the account.
                            if (isUserOwned) launch(Dispatchers.IO) {
                                try {
                                    val existing = db.getPlaylist(pl.id)
                                    if (existing == null) {
                                        db.cacheOnlinePlaylist(
                                            LocalPlaylist(
                                                id = pl.id,
                                                title = pl.title ?: str("untitled_track"),
                                                artist = pl.user?.username ?: user.username ?: str("unknown_artist"),
                                                artworkUrl = pl.fullResArtwork,
                                                localCoverPath = null,
                                                trackCount = pl.trackCount ?: pl.tracks?.size ?: 0,
                                                isUserCreated = true,
                                                permalinkUrl = pl.permalinkUrl,
                                                isAlbum = pl.isRealAlbum,
                                                isDownloaded = false
                                            )
                                        )
                                    } else {
                                        DownloadManager.refreshOwnPlaylist(pl)
                                    }
                                    if (existing?.isUserCreated != true) {
                                        db.markPlaylistCreated(pl.id)
                                    }
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }
                        }
                    } else if (sp != null) {
                        val numId = if (sp.numericId != 0L) sp.numericId else (sp.urn?.let { kotlin.math.abs(it.hashCode().toLong()) } ?: 0L)
                        if (numId != 0L && addedPlaylistIds.add(numId)) {
                            trulyLikedIds.add(numId)
                            val stationPermalink = sp.permalinkUrl ?: if (sp.isArtistStation) "https://soundcloud.com/discover/sets/artist-stations:${sp.numericId}" else "https://soundcloud.com/discover/sets/track-stations:${sp.numericId}"
                            val fakePlaylist = Playlist(
                                id = numId,
                                title = sp.title,
                                artworkUrl = sp.artworkUrl,
                                calculatedArtworkUrl = sp.calculatedArtworkUrl,
                                trackCount = sp.tracks?.size,
                                user = sp.user,
                                tracks = null,
                                permalinkUrl = stationPermalink,
                                urn = sp.urn
                            )
                            val date = parseIsoDate(item.createdAt)
                            newOnlineItems.add(LibraryItem.PlaylistItem(fakePlaylist, date))
                        }
                    }
                }

                val published = withContext(Dispatchers.Main) {
                    val isCurrent = session == uploadsSession && session?.isCurrent() == true
                    if (isCurrent) {
                        if (playlistRefreshComplete(likesComplete, libraryComplete)) {
                            LikeRepository.setLikedPlaylists(trulyLikedIds)
                        } else {
                            // A partial page can prove membership, never removal.
                            LikeRepository.restorePlaylistLikes(trulyLikedIds)
                        }
                        if (!(cutShort.get() && onlineItemsCache.isNotEmpty())) {
                            onlineItemsCache = newOnlineItems
                            libraryHead = if (!cutShort.get() && isNewestFirst(libraryAllResponse)) libraryHeadOf(libraryAllResponse) else null
                            rebuildAllItems()
                        }
                        isLoadingItems = false
                    }
                    isCurrent
                }
                if (!published || cutShort.get()) {
                    if (published && !playlistsOnly) {
                        withContext(Dispatchers.Main) { isLoading = false }
                    }
                    return@withContext
                }
                launch {
                    try {
                        DownloadManager.dropNeedlessPlaylistCopies(addedPlaylistIds.toSet())
                    } catch (e: Exception) {
                        currentCoroutineContext().ensureActive()
                        Logger.w("LibraryVM", "Failed to drop copies of liked playlists", e)
                    }
                }

                if (playlistsOnly) return@withContext

                runLibraryHydration(
                    acquire = {
                        if (isHydratingLikes) {
                            isLoading = false
                            false
                        } else {
                            isHydratingLikes = true
                            LikeRepository.setSyncing(true)
                            true
                        }
                    },
                    release = {
                        isHydratingLikes = false
                        isLoading = false
                        LikeRepository.setSyncing(false)
                    },
                ) {
                    try {
                        LikeRepository.awaitReady()
                        val slimmer = com.alananasss.kittytune.data.LibraryTrackSlimmer()
                        val deltaOutcome = try {
                            com.alananasss.kittytune.data.LikesDeltaSync.sync(
                                api = api,
                                localTracks = LikeRepository.likedTracks.value,
                                blacklist = LikeRepository.snapshotBlacklist(),
                                previousSyncedUserId = LikeRepository.lastSyncedUserId(),
                                currentUserId = user.id,
                                onSlimTrack = slimmer::slim,
                            )
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Logger.w("LibraryViewModel", "Mobile delta likes sync failed, falling back to api-v2", e)
                            null
                        }

                        if (deltaOutcome != null) {
                            Logger.i(
                                "LibraryViewModel",
                                "Mobile delta likes sync (${if (deltaOutcome.usedPaginated) "v3" else "v2"}): " +
                                    "+${deltaOutcome.addedTracks.size} added, " +
                                    "~${deltaOutcome.updatedTimestamps.size} updated, " +
                                    "-${deltaOutcome.removedIds.size} removed, " +
                                    "${deltaOutcome.missingCount} unavailable in " +
                                    "${deltaOutcome.deltaCalls} delta + ${deltaOutcome.fetchCalls} fetch call(s) " +
                                    "(${deltaOutcome.elapsedMs}ms)",
                            )
                            LikeRepository.applyDeltaLikes(deltaOutcome, currentUserId = user.id)
                            return@runLibraryHydration
                        }

                        // Fallback to legacy api-v2 full pagination only if mobile delta sync fails.
                        // Every page of a whole library ends up in one list that is then
                        // held for the session, so each track is shrunk as it arrives rather
                        // than after: the peak matters as much as what is kept (issue #33).
                        val allCollectedLikes = mutableListOf<Track>()
                        var nextUrl: String? = null
                        var pages = 0
                        var skippedEmpty = 0
                        var failedAt: String? = null

                        /**
                         * One page's tracks, minus the entries with nothing in them.
                         *
                         * A like whose track was deleted, made private or blocked arrives
                         * with no track at all. Mapping it used to dereference that null,
                         * and since the only `catch` sat outside the whole loop, one such
                         * entry ended the entire hydration: [LikeRepository.replaceAllLikes]
                         * was never reached and the liked list quietly stayed at whatever
                         * had been cached, missing everything liked since. Skipped and
                         * counted instead (issue #33).
                         */
                        fun collect(items: List<com.alananasss.kittytune.domain.TrackLikeItem>) {
                            for (item in items) {
                                val track = item.track
                                if (track == null) {
                                    skippedEmpty++
                                    continue
                                }
                                val time = parseIsoDate(item.createdAt).takeIf { it > 0 }
                                allCollectedLikes.add(slimmer.slim(track.copy(likedAt = time)))
                            }
                        }

                        // The first page is the one failure that has to abort: with nothing
                        // collected there is no list worth writing.
                        val firstPage = api.getUserTrackLikes(user.id, limit = 200)
                        collect(firstPage.collection)
                        nextUrl = firstPage.next_href
                        pages++

                        // Every later page is isolated. A page that fails stops the walk
                        // and keeps what came before it, rather than throwing away a
                        // library's worth of likes because request 37 timed out.
                        while (nextUrl != null && pages < MAX_LIKES_PAGES) {
                            val page = try {
                                api.getTrackLikesNextPage(nextUrl!!)
                            } catch (e: Exception) {
                                failedAt = e.toString()
                                break
                            }
                            collect(page.collection)
                            nextUrl = page.next_href
                            pages++
                        }

                        val complete = nextUrl == null && failedAt == null

                        com.alananasss.kittytune.utils.Logger.e(
                            "LibraryViewModel",
                            "Hydrated ${allCollectedLikes.size} likes over $pages page(s), " +
                                "${slimmer.internedArtistCount} distinct artists, " +
                                "$skippedEmpty entry(ies) with no track" +
                                when {
                                    failedAt != null -> "; stopped early on $failedAt"
                                    nextUrl != null -> "; stopped at the $MAX_LIKES_PAGES-page ceiling, more remain"
                                    else -> "; complete"
                                }
                        )

                        LikeRepository.replaceAllLikes(
                            allCollectedLikes,
                            currentUserId = user.id,
                            serverListComplete = complete,
                        )

                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            Logger.e("LibraryVM", "Failed to load the library", e)
            isLoading = false
            isLoadingItems = false
        }
    }
}

enum class LibraryFilter(val stringResKey: String) {
    PLAYLISTS("lib_playlists"),
    ALBUMS("lib_albums"),
    ARTISTS("lib_artists"),
    STATIONS("lib_stations"),
    UPLOADS("lib_your_uploads")
}

enum class OwnershipFilter { ALL, CREATED, LIKED }

enum class LibrarySortOption {
    RECENTS,
    DATE_ADDED,
    ALPHABETICAL,
    CREATOR
}

enum class UploadsSortOption(val stringResKey: String) {
    RECENTLY_ADDED("uploads_sort_recently_added"),
    FIRST_ADDED("uploads_sort_first_added"),
    TITLE("uploads_sort_title"),
    ARTIST("uploads_sort_artist")
}

enum class UploadsPrivacyFilter(val stringResKey: String) {
    ALL("uploads_filter_all"),
    PUBLIC("uploads_filter_public"),
    PRIVATE("uploads_filter_private")
}

/** The four sidebar display styles (compact list / list / cover grid / grid with titles). */
enum class LibraryViewMode { COMPACT_LIST, LIST, COMPACT_GRID, GRID }

// Sidebar sizing (dp) — shared between LibraryViewModel and MainScreen/Sidebar.
const val SIDEBAR_MIN_WIDTH = 264f
const val SIDEBAR_MAX_WIDTH = 480f
const val SIDEBAR_DEFAULT_WIDTH = 300f
const val SIDEBAR_COLLAPSED_WIDTH = 72f
const val SIDEBAR_SNAP_THRESHOLD = 176f

/**
 * A ceiling on the walk through `track_likes`, in pages of 200 (issue #33).
 *
 * A safety net, not a feature: 40 000 liked tracks is far past any real library, and the loop that
 * collects them had no bound at all — it kept every page in one list until the server ran out, which
 * is a design that cannot be reasoned about and did in fact run a machine out of heap.
 *
 * Reaching it means some likes are missing from the list, which is why it is logged rather than
 * silent. If anyone ever hits it, the fix is to page the library instead of raising this.
 */
private const val MAX_LIKES_PAGES = 200
