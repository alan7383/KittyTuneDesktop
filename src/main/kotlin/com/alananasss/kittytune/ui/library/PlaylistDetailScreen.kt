@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)
package com.alananasss.kittytune.ui.library

import com.alananasss.kittytune.data.isUserLocalMedia
import com.alananasss.kittytune.data.playbackSource

import androidx.compose.material3.IconButtonDefaults

import androidx.compose.material3.ButtonDefaults

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import com.alananasss.kittytune.ui.game.SnakeGameLauncher
import com.alananasss.kittytune.ui.game.SnakeGameMode
import com.alananasss.kittytune.ui.game.SnakeGameRequest
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import com.alananasss.kittytune.ui.common.TrackArtistClick
import androidx.compose.ui.platform.LocalFocusManager
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.ui.common.escapeDismisses
import com.alananasss.kittytune.ui.common.ArtistLinkText
import com.alananasss.kittytune.ui.common.rememberReleaseDate
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.onClick
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextDecoration
import com.alananasss.kittytune.ui.player.lyrics.lyricUnderline
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.material3.toPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.alananasss.kittytune.core.trackTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import coil3.PlatformContext
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.AlbumResolver
import com.alananasss.kittytune.data.AutoDownloadLibrary
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.LocalPlaylistCopy
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.ExternalPlaylists
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.getMePreferMobile
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.common.viewableCover
import com.alananasss.kittytune.ui.common.rememberFilteredTracks
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerCircle
import com.alananasss.kittytune.ui.common.ShimmerConnectedButtons
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerPill
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.shimmerSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerTitleFraction
import com.alananasss.kittytune.ui.player.PlaybackContext
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.utils.NetworkUtils
import kotlinx.coroutines.flow.first
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URLDecoder

enum class TrackSortBy {
    FIRST_ADDED, RECENTLY_ADDED, TITLE_AZ, ARTIST_AZ
}

/** Width of the gap between likes-table columns; the header's drag handles live in it. */
private val COLUMN_GAP = 16.dp
private val PLAYS_COLUMN_WIDTH = 96.dp

/** Contextual search hint key for [PlaylistDetailScreen] (#47): Liked Tracks uses its own label. */
internal fun playlistSearchHintKey(playlistId: String): String =
    when (playlistId) {
        "likes" -> "search_liked_tracks_hint"
        "downloads" -> "downloads_search_hint"
        else -> "search_playlist_hint"
    }

/** What the pages that are not the downloads see of them. */
private val NO_DOWNLOADS = DownloadsView(emptyList(), emptyList(), false, DownloadsState.EMPTY, emptyMap())

/** Formats an API date ("2022-10-04T21:58:09Z" or "2022/10/04 21:58:09 +0000") as "dd MMM yyyy". */
internal fun formatApiDate(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    // Catalog dates sometimes stop at the year or the month; those match none of the
    // patterns below and used to render as an empty cell.
    Regex("^(\\d{4})(?:-(\\d{2}))?$").find(raw.trim())?.let { m ->
        val year = m.groupValues[1]
        val month = m.groupValues[2]
        if (month.isBlank()) return year
        val monthDate = runCatching {
            java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).parse("$year-$month")
        }.getOrNull() ?: return year
        return java.text.SimpleDateFormat("MMM yyyy", com.alananasss.kittytune.core.Strings.locale()).format(monthDate)
    }
    val millis = runCatching { java.time.Instant.parse(raw).toEpochMilli() }.getOrNull()
        ?: runCatching {
            java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss Z", java.util.Locale.US).parse(raw)?.time
        }.getOrNull()
        ?: runCatching {
            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(raw)?.time
        }.getOrNull()
        ?: return ""
    return java.text.SimpleDateFormat("dd MMM yyyy", com.alananasss.kittytune.core.Strings.locale()).format(java.util.Date(millis))
}

/**
 * User-resizable column weights for the playlist track table (Spotify-style drag
 * handles in the header). Shared by TrackTableHeaderRow and TrackTableItem so header
 * and rows stay aligned; persisted so the layout survives restarts.
 */
/** Spotify-style display mode for playlist/likes/album track lists. */
enum class TrackViewMode { COMPACT, LIST }

/** Single shared instance: TrackTableColumns and TrackViewModePref write the same file. */
private val uiPrefs = com.alananasss.kittytune.core.NamedPrefs("ui_prefs")

/** Persisted display mode, shared by every playlist/likes/album page. */
private object TrackViewModePref {
    var mode by mutableStateOf(
        runCatching { TrackViewMode.valueOf(uiPrefs.getString("track_view_mode", "") ?: "") }
            .getOrDefault(TrackViewMode.LIST)
    )
        private set

    fun set(value: TrackViewMode) {
        mode = value
        uiPrefs.putString("track_view_mode", value.name)
    }
}

private object TrackTableColumns {
    private val prefs get() = uiPrefs
    private const val MIN_WEIGHT = 1f

    var title by mutableStateOf(prefs.getInt("likes_col_title", 500) / 100f)
        private set
    var album by mutableStateOf(prefs.getInt("likes_col_album", 300) / 100f)
        private set
    var date by mutableStateOf(prefs.getInt("likes_col_date", 200) / 100f)
        private set

    fun total(albumVisible: Boolean, dateVisible: Boolean) =
        title + (if (albumVisible) album else 0f) + (if (dateVisible) date else 0f)

    /**
     * With all columns visible: divider 0 = title|album, divider 1 = album|date.
     * With one middle/right column hidden, the single divider 0 resizes the two
     * remaining columns (title|date on album pages, title|album on remote playlists).
     */
    fun drag(divider: Int, deltaWeight: Float, albumVisible: Boolean, dateVisible: Boolean) {
        when {
            !albumVisible && !dateVisible -> return
            !albumVisible -> {
                val pair = title + date
                val newTitle = (title + deltaWeight).coerceIn(MIN_WEIGHT, pair - MIN_WEIGHT)
                title = newTitle
                date = pair - newTitle
            }
            divider == 0 -> {
                val pair = title + album
                val newTitle = (title + deltaWeight).coerceIn(MIN_WEIGHT, pair - MIN_WEIGHT)
                title = newTitle
                album = pair - newTitle
            }
            dateVisible -> {
                val pair = album + date
                val newAlbum = (album + deltaWeight).coerceIn(MIN_WEIGHT, pair - MIN_WEIGHT)
                album = newAlbum
                date = pair - newAlbum
            }
        }
    }

    fun save() {
        prefs.putInt("likes_col_title", (title * 100).toInt())
        prefs.putInt("likes_col_album", (album * 100).toInt())
        prefs.putInt("likes_col_date", (date * 100).toInt())
    }
}

/**
 * User-resizable column weights for the compact view (no artwork, artist in its
 * own column, denser rows). Same drag-handle mechanism as [TrackTableColumns],
 * persisted separately so each mode keeps its own layout.
 */
private object TrackCompactColumns {
    private val prefs get() = uiPrefs
    private const val MIN_WEIGHT = 1f

    var title by mutableStateOf(prefs.getInt("compact_col_title", 350) / 100f)
        private set
    var artist by mutableStateOf(prefs.getInt("compact_col_artist", 220) / 100f)
        private set
    var album by mutableStateOf(prefs.getInt("compact_col_album", 280) / 100f)
        private set
    var date by mutableStateOf(prefs.getInt("compact_col_date", 200) / 100f)
        private set

    fun total(albumVisible: Boolean, dateVisible: Boolean) =
        title + artist + (if (albumVisible) album else 0f) + (if (dateVisible) date else 0f)

    /**
     * Divider 0 = title|artist, divider 1 = artist|album (or artist|date when the
     * album column is hidden), divider 2 = album|date.
     */
    fun drag(divider: Int, deltaWeight: Float, albumVisible: Boolean, dateVisible: Boolean) {
        when (divider) {
            0 -> {
                val pair = title + artist
                val newTitle = (title + deltaWeight).coerceIn(MIN_WEIGHT, pair - MIN_WEIGHT)
                title = newTitle
                artist = pair - newTitle
            }
            1 -> when {
                albumVisible -> {
                    val pair = artist + album
                    val newArtist = (artist + deltaWeight).coerceIn(MIN_WEIGHT, pair - MIN_WEIGHT)
                    artist = newArtist
                    album = pair - newArtist
                }
                dateVisible -> {
                    val pair = artist + date
                    val newArtist = (artist + deltaWeight).coerceIn(MIN_WEIGHT, pair - MIN_WEIGHT)
                    artist = newArtist
                    date = pair - newArtist
                }
            }
            2 -> if (albumVisible && dateVisible) {
                val pair = album + date
                val newAlbum = (album + deltaWeight).coerceIn(MIN_WEIGHT, pair - MIN_WEIGHT)
                album = newAlbum
                date = pair - newAlbum
            }
        }
    }

    fun save() {
        prefs.putInt("compact_col_title", (title * 100).toInt())
        prefs.putInt("compact_col_artist", (artist * 100).toInt())
        prefs.putInt("compact_col_album", (album * 100).toInt())
        prefs.putInt("compact_col_date", (date * 100).toInt())
    }
}

/**
 * Clickable album title for the track tables.
 *
 * Same hand-drawn rule as the lyrics and artist links: album titles are user
 * text and can be Cyrillic / Arabic / CJK, where the native
 * TextDecoration.Underline comes out as a mismatched dashed rule (one
 * underline per font run). One rect per laid-out line instead.
 */
@Composable
private fun AlbumHoverLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    val style = MaterialTheme.typography.bodyMedium
    val linkColor = if (hovered) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = text,
        style = style,
        color = linkColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout = it },
        modifier = modifier
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .lyricUnderline(
                layout = { layout },
                visible = hovered,
                fontSizeSp = style.fontSize.value,
                color = linkColor,
            )
    )
}

/**
 * Desktop port of the Android PlaylistDetailScreen.
 * Renders inside the center panel; the Android bottom sheets become dropdown
 * menus, drag-reorder/swipe-delete become menu actions, the photo picker is an
 * AWT FileDialog and "share" copies the URL to the clipboard.
 *
 * Handles the same playlistId protocol: "likes", "downloads", "local_files",
 * numeric ids, "station:", "station_artist:", "liked_by:", "local_playlist:",
 * "system_playlist:", "downloaded_section:", "yt_radio:<encoded url>".
 */

@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    onBackClick: () -> Unit,
    onNavigate: (String) -> Unit,
    playerViewModel: PlayerViewModel,
    youtubeRadioViewModel: YoutubeRadioViewModel = viewModel(key = "yt_radio_$playlistId") {
        YoutubeRadioViewModel(AppInstance.application)
    }
) {
    val api = remember { RetrofitClient.create() }
    val storageTrigger by DownloadManager.storageTrigger.collectAsState()
    val debouncedStorageTrigger by DownloadManager.debouncedStorageTrigger.collectAsState(0)
    val scope = rememberCoroutineScope()
    val isYoutubeRadio = playlistId.startsWith("yt_radio:")
    val cachedSnapshot = remember(playlistId) { PlaylistDetailCache.get(playlistId) }

    val tracks = remember(playlistId) {
        mutableStateListOf<Track>().apply {
            cachedSnapshot?.tracks?.let(::addAll)
        }
    }
    val downloadedPlaylists = remember(playlistId) { mutableStateListOf<Playlist>() }

    val likedTracksRepo by LikeRepository.likedTracks.collectAsState()
    val likedPlaylistsRepo by LikeRepository.likedPlaylists.collectAsState()
    var isAlbum by remember(playlistId) { mutableStateOf(cachedSnapshot?.isAlbum ?: false) }

    var playlistTitle by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistTitle ?: "") }
    var playlistSharing by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistSharing) }
    var playlistCover by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistCover) }
    var playlistDescription by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistDescription) }
    // How many like and repost it, and when it last changed (or was made): the header's facts.
    var playlistLikes by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistLikes) }
    var playlistReposts by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistReposts) }
    var playlistUpdated by remember(playlistId) { mutableStateOf(com.alananasss.kittytune.data.network.normalizeSoundCloudTimestampOrNull(cachedSnapshot?.playlistUpdated)) }
    var playlistUrn by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistUrn) }
    var playlistPermalinkUrl by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistPermalinkUrl) }

    var playlistGenre by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistGenre) }
    var playlistTagList by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistTagList) }
    var playlistSetType by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistSetType) }
    var playlistReleaseDate by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistReleaseDate) }
    var playlistCountdown by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistCountdown) }
    // Catalog extras: "2025 • Album" style subtitle shown under the title.
    var playlistMetaSubtitle by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistMetaSubtitle) }
    var playlistPermalink by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistPermalink) }

    var playlistUser by remember(playlistId) { mutableStateOf(cachedSnapshot?.playlistUser) }
    // Every artist credited on the header (a Spotify album can list several); the
    // header line offers the picker instead of silently opening the first one.
    var playlistArtists by remember(playlistId) {
        mutableStateOf(cachedSnapshot?.playlistArtists ?: emptyList())
    }
    var isLoading by remember(playlistId) { mutableStateOf(cachedSnapshot == null) }
    var isPlaybackUnavailable by remember(playlistId) { mutableStateOf(false) }
    var hasSavedRadio by remember(playlistId) { mutableStateOf(false) }
    var defaultIcon by remember { mutableStateOf<ImageVector?>(null) }

    val downloadProgress by DownloadManager.downloadProgress.collectAsState()
    val downloadBatches by DownloadManager.batches.collectAsState()
    val downloadedIds by DownloadManager.downloadedIds.collectAsState()

    val isDownloadedView = playlistId.startsWith("downloaded_section:")
    val isDeezerArtist = playlistId.startsWith("deezer:artist:")
    val isTidalArtist = playlistId.startsWith("tidal:artist:")
    val isQobuzArtist = playlistId.startsWith("qobuz:artist:")
    val isArtistStation = playlistId.startsWith("station_artist:")
    val isArtistView = isDeezerArtist || isTidalArtist || isQobuzArtist

    val cleanIdStr = playlistId.replace("station_artist:", "")
        .replace("station_spotify:", "")
        .replace("spotify:album:", "")
        .replace("spotify_album:", "")
        .replace("spotify:playlist:", "")
        .replace("spotify_playlist:", "")
        .replace("deezer:album:", "")
        .replace("deezer:playlist:", "")
        .replace("deezer:artist:", "")
        .replace("deezer_radio:", "")
        .replace("tidal:album:", "")
        .replace("tidal:playlist:", "")
        .replace("tidal:artist:", "")
        .replace("tidal_radio:", "")
        .replace("qobuz:album:", "")
        .replace("qobuz:playlist:", "")
        .replace("qobuz:artist:", "")
        .replace("qobuz_radio:", "")
        .replace("station:", "")
        .replace("liked_by:", "")
        .replace("local_playlist:", "")
        .replace("yt_radio:", "")
        .replace("downloaded_section:", "")
        .replace("system_playlist:", "")

    val stationIdFromUrn = cleanIdStr.substringAfterLast(":").toLongOrNull()
    val currentIdLong = stationIdFromUrn ?: cleanIdStr.toLongOrNull() ?: 0L

    val isSpotifyRadioRoute = playlistId.startsWith("spotify_radio:") || playlistId.startsWith("station_spotify:")
    val radioRoutePermalink = remember(playlistId, isSpotifyRadioRoute) {
        when {
            playlistId.startsWith("yt_radio:") -> playlistId
            playlistId.startsWith("tidal_radio:") -> playlistId
            playlistId.startsWith("deezer_radio:") -> playlistId
            playlistId.startsWith("qobuz_radio:") -> playlistId
            isSpotifyRadioRoute -> {
                val seed = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(playlistId)
                seed.takeIf { it.isNotBlank() }?.let { "spotify_radio:$it" }
            }
            else -> null
        }
    }

    // Kept for likes saved by older builds, which hashed the raw route.
    val legacyStableId = remember(playlistId, cleanIdStr, currentIdLong) {
        if (currentIdLong != 0L) currentIdLong else cleanIdStr.hashCode().toLong()
    }
    val stableId = remember(playlistId, radioRoutePermalink, legacyStableId) {
        ExternalPlaylists.radioStableId(radioRoutePermalink) ?: legacyStableId
    }

    val playlistInDb by DownloadManager.isPlaylistInLibraryFlow(stableId).collectAsState(initial = null)

    val effectiveBatchId = if (playlistId == "likes") DownloadManager.LIKES_BATCH_ID else stableId
    val downloadBatch = downloadBatches[effectiveBatchId]
    val autoLikes by AutoDownloadLibrary.likesOn.collectAsState(initial = AutoDownloadLibrary.isLikesOn())
    val autoPlaylists by AutoDownloadLibrary.playlists.collectAsState(initial = emptyMap())
    val isAlbumOrPlaylist = if (stableId < 0) playlistInDb?.isUserCreated == true && !isYoutubeRadio
    else stableId != 0L && stableId == currentIdLong && LocalPlaylistCopy.isOnSoundCloud(stableId, playlistPermalinkUrl, playlistUrn) && playlistUrn?.contains("system-playlists") != true
    val isPlaylistDownloading = downloadBatch != null

    var isUserCreated by remember(playlistId) { mutableStateOf(cachedSnapshot?.isUserCreated ?: false) }
    var isLocalPlaylist by remember(playlistId) { mutableStateOf(cachedSnapshot?.isLocalPlaylist ?: false) }

    // The order each removed track was taken from, to put it back there if that is undone.
    val removedFrom = remember(playlistId) { HashMap<Long, List<Long>>() }
    LaunchedEffect(stableId, playlistId) {
        DownloadManager.trackPutBack.collect { back ->
            if (back.playlistId != stableId || tracks.any { it.id == back.track.id }) return@collect
            val order = com.alananasss.kittytune.data.PlaylistTrackEdits.putBack(
                tracks.map { it.id }, back.track.id, removedFrom.remove(back.track.id) ?: back.order,
            )
            tracks.add(order.indexOf(back.track.id), back.track)
            PlaylistDetailCache.invalidate(playlistId)
        }
    }
    LaunchedEffect(stableId, playlistId) {
        DownloadManager.trackRemovedFromPlaylist.collect { (targetPlaylistId, removedTrackId) ->
            if (targetPlaylistId == stableId || (playlistId == "downloads" && targetPlaylistId == -2L)) {
                if (tracks.any { it.id == removedTrackId }) removedFrom[removedTrackId] = tracks.map { it.id }
                tracks.removeAll { it.id == removedTrackId }
                PlaylistDetailCache.invalidate(playlistId)
            }
        }
    }

    LaunchedEffect(playlistCover, playlistId) {
        if (!playlistCover.isNullOrEmpty() && playlistId != "downloads" && playlistId != "likes" && currentIdLong != 0L) {
            val db = AppDatabase.downloadDao
            db.updateHistoryItemImageUrl(playlistId, playlistCover!!)
        }
    }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showLinkedPlaylists by remember { mutableStateOf(false) }
    var showCopyDialog by remember { mutableStateOf(false) }
    // Bumped when parts are linked or unlinked, so the joined list is read again (issue #128).
    var linkRevision by remember { mutableStateOf(0) }
    var showRemoveDownloadDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showOptionsMenu by remember { mutableStateOf(false) }
    var showDetailsSheet by remember { mutableStateOf(false) }

    var playlistSearchQuery by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    BackHandler(enabled = playlistSearchQuery.isNotEmpty()) {
        playlistSearchQuery = ""
        focusManager.clearFocus()
    }
    var playlistSortBy by remember(playlistId) {
        mutableStateOf(if (playlistId == "downloads") DownloadsChoices.sort() else TrackSortBy.FIRST_ADDED)
    }
    var downloadsFilter by remember(playlistId) { mutableStateOf(DownloadsChoices.filter()) }
    // Closed every time the page opens, like the vibes of the likes.
    var showDownloadsFilter by remember(playlistId) { mutableStateOf(false) }
    val chooseDownloadsFilter: (DownloadsFilter) -> Unit = { downloadsFilter = it; DownloadsChoices.save(it) }

    val listState = rememberLazyListState()

    val isSpecialPlaylist = playlistId == "likes" || playlistId == "downloads" || playlistId == "local_files" || playlistId.startsWith("liked_by:") || playlistId.startsWith("station") || playlistId.startsWith("system_playlist:")

    // --- Mix Mode (port of Android PR #83) ---------------------------------------------------------------
    // Every row shows its analysed tempo and Camelot key, a transition connector sits between rows, and the
    // harmonic smart sort is offered. Only on the user's own playlists: a mix belongs to a list they curate.
    val mixAvailable = isUserCreated && !isSpecialPlaylist
    val suggestions = remember(currentIdLong) { PlaylistSuggestions(currentIdLong) }
    // One setting, in the Automix card of the effects; it was a toggle here that reset on every visit (tester's list, 70).
    val mixModeSetting by com.alananasss.kittytune.data.mix.MixModePref.enabled.collectAsState()
    val isMixMode = mixAvailable && mixModeSetting
    // The pair whose transition is being edited; non-null shows the editor on top of the page.
    var transitionEditor by remember { mutableStateOf<Pair<Track, Track>?>(null) }
    // The order before the smart sort, restored when Mix Mode is switched off unless a drag saved a new one.
    var preMixOrder by remember(playlistId) { mutableStateOf<List<Long>?>(null) }
    // Bumped when a seam's plan is saved, so the connectors re-read the store.
    var mixPlansVersion by remember { mutableStateOf(0) }
    val mixScope = rememberCoroutineScope()
    val mixReferenceProfile by remember(isMixMode, playerViewModel.uiCurrentTrack?.id) {
        val playing = playerViewModel.uiCurrentTrack
        if (isMixMode && playing != null) com.alananasss.kittytune.data.mix.MixPlaylistAnalyzer.profileFlow(playing)
        else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsState(initial = null)
    val applySmartMixSort: () -> Unit = {
        mixScope.launch {
            val source = tracks.toList()
            if (source.size > 1) {
                val profiles = com.alananasss.kittytune.data.mix.MixPlaylistAnalyzer.profilesFor(source)
                val ordered = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    com.alananasss.kittytune.data.mix.MixQueuePlanner.greedyMixOrder(source) { profiles[it.id] }
                }
                if (tracks.size != source.size || source.indices.any { source[it] !== tracks[it] }) return@launch
                if (preMixOrder == null) preMixOrder = source.map { it.id }
                tracks.clear()
                tracks.addAll(ordered)
                com.alananasss.kittytune.core.Toaster.show(str("mix_smart_sort_applied"))
            }
        }
    }
    LaunchedEffect(isMixMode) {
        if (!isMixMode) {
            transitionEditor = null
            // Leaving Mix Mode drops the smart sort: the playlist shows its own order again.
            preMixOrder?.let { original ->
                val byId = tracks.associateBy { it.id }
                val restored = original.mapNotNull { byId[it] }
                if (restored.size == tracks.size) {
                    tracks.clear()
                    tracks.addAll(restored)
                }
            }
            preMixOrder = null
        }
    }

    // Drag-to-reorder — only active for user-owned playlists with no active search/sort
    val canReorder = !isSpecialPlaylist && isUserCreated && playlistSearchQuery.isEmpty() && playlistSortBy == TrackSortBy.FIRST_ADDED
    val reorderableState = rememberReorderableLazyListState(lazyListState = listState) { from, to ->
        if (canReorder) {
            val fromKey = from.key as? String
            val toKey = to.key as? String
            if (fromKey != null && toKey != null && fromKey != toKey) {
                val fromIndex = tracks.indices.firstOrNull { i -> getPlaylistTrackStableKey(i, tracks[i].id, tracks) == fromKey } ?: -1
                val toIndex = tracks.indices.firstOrNull { i -> getPlaylistTrackStableKey(i, tracks[i].id, tracks) == toKey } ?: -1
                if (fromIndex != -1 && toIndex != -1 && fromIndex != toIndex) {
                    tracks.add(toIndex, tracks.removeAt(fromIndex))
                }
            }
        }
    }
    // Sync to local DB + SoundCloud when the drag ends. The wasDragging latch keeps
    // the effect from firing on first composition with the untouched order. Local
    // persistence also covers negative (local-only) playlist ids; the online sync
    // guards on id > 0 internally.
    val isDragging = reorderableState.isAnyItemDragging
    var wasDragging by remember { mutableStateOf(false) }
    LaunchedEffect(isDragging) {
        if (wasDragging && !isDragging && canReorder && currentIdLong != 0L) {
            val newOrder = tracks.map { it.id }
            DownloadManager.reorderPlaylistTracks(currentIdLong, newOrder)
            DownloadManager.syncPlaylistOrderOnline(currentIdLong, newOrder)
            com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.invalidate(currentIdLong)
            PlaylistDetailCache.invalidate(playlistId)
            // The dragged order is saved: it is the playlist's own order from now on.
            preMixOrder = null
            if (isMixMode && tracks.size > 1) {
                val snapshot = tracks.toList()
                mixScope.launch {
                    val profiles = com.alananasss.kittytune.data.mix.MixPlaylistAnalyzer.profilesFor(snapshot)
                    com.alananasss.kittytune.data.mix.MixQueuePlanner.recomputeTransitionsForReorderedTracks(playlistId, snapshot, profiles)
                    mixPlansVersion++
                }
            }
        }
        wasDragging = isDragging
    }

    val unfilteredTracks: List<Track> = if (playlistId == "likes") likedTracksRepo else tracks
    // Content filtering (issue #41): blocked tracks — and tracks of blocked
    // artists, via BlockManager.isBlocked — are hidden from every list below,
    // including the queue built from it. Uniform for likes too, by design.
    val rawTracks = rememberFilteredTracks(unfilteredTracks)

    val vibes by com.alananasss.kittytune.data.VibesRepository.vibes.collectAsState()
    var selectedVibeId by remember(playlistId) { mutableStateOf<String?>(null) }
    // Closed every time the page opens: the list comes first.
    var showVibes by remember(playlistId) { mutableStateOf(false) }
    LaunchedEffect(playlistId, likedTracksRepo.size) {
        if (playlistId == "likes") com.alananasss.kittytune.data.VibesRepository.loadVibes(likedTracksRepo)
    }
    val vibeChoices = remember(rawTracks, vibes, playlistId) { if (playlistId == "likes") vibeChoices(vibes, rawTracks) else emptyList() }
    val selectedChoice = vibeChoices.firstOrNull { it.vibe.id == selectedVibeId }
    val selectedVibe = selectedChoice?.vibe
    val vibeTracks = if (selectedVibe == null) rawTracks else remember(rawTracks, selectedVibe) { rawTracks.filter { it.id in selectedVibe.trackIds } }

    // Warm the album cache from SQLite so already-resolved rows render instantly.
    LaunchedEffect(rawTracks.size) {
        if (rawTracks.isNotEmpty()) AlbumResolver.prefetchFromDb(rawTracks)
    }

    val downloadedLikes = if (playlistId != "downloads") 0 else remember(likedTracksRepo, downloadedIds) { likedTracksRepo.count { it.id in downloadedIds } }
    val likesTitle = str("lib_liked_tracks")
    // A page of downloads shows playlists too, so what it keeps is worked out apart from the plain lists.
    val downloads by remember(playlistId, rawTracks, downloadedPlaylists, downloadedLikes, likesTitle) {
        derivedStateOf {
            if (playlistId != "downloads") NO_DOWNLOADS
            else downloadsView(rawTracks, downloadedPlaylists, downloadedLikes, likesTitle, downloadsFilter, playlistSearchQuery, playlistSortBy)
        }
    }

    val tracksToDisplay = if (playlistId == "downloads") {
        downloads.tracks
    } else if (playlistSearchQuery.isEmpty() && playlistSortBy == TrackSortBy.FIRST_ADDED) {
        vibeTracks
    } else {
        val filtered = vibeTracks.filter {
            it.title?.contains(playlistSearchQuery, ignoreCase = true) == true ||
                it.user?.username?.contains(playlistSearchQuery, ignoreCase = true) == true
        }
        when (playlistSortBy) {
            TrackSortBy.FIRST_ADDED -> filtered
            TrackSortBy.RECENTLY_ADDED -> filtered.reversed()
            TrackSortBy.TITLE_AZ -> filtered.sortedBy { it.title?.lowercase() ?: "" }
            TrackSortBy.ARTIST_AZ -> filtered.sortedBy { it.user?.username?.lowercase() ?: "" }
        }
    }

    // Date column uses added-at where available (likes, local playlists, downloads) and
    // falls back to release/upload date for remote playlists — but only when the rows can
    // actually produce one. Spotify list payloads ship no dates, so those rows resolve
    // theirs individually as they scroll into view (see rememberReleaseDate); lists that
    // can never have a date, like YouTube mixes, drop the column instead of showing blanks.
    // Computed directly (no remember): tracksToDisplay can be a SnapshotStateList
    // whose identity never changes, and `any` short-circuits on the first element.
    val showDateColumn = tracksToDisplay.any {
        it.likedAt != null || !it.releaseDate.isNullOrBlank() || !it.createdAt.isNullOrBlank() ||
            it.source == "spotify"
    }
    val useReleaseDate = !isSpecialPlaylist && tracksToDisplay.any { it.likedAt == null }

    val downloadedCount = remember(tracks.size, tracksToDisplay.size, downloadedIds) {
        if (tracksToDisplay.isEmpty()) 0
        else tracksToDisplay.count { track -> downloadedIds.contains(track.id) }
    }

    val isFullyDownloaded = remember(
        tracksToDisplay.size,
        downloadedCount,
        isPlaylistDownloading,
        isDownloadedView,
        playlistInDb,
        playlistId
    ) {
        if (tracksToDisplay.isEmpty()) false
        else if (isDownloadedView) true
        else if (playlistId == "likes") downloadedCount == tracksToDisplay.size && !isPlaylistDownloading
        else (playlistInDb != null && playlistInDb?.isDownloaded == true && downloadedCount == tracksToDisplay.size && !isPlaylistDownloading)
    }
    val refreshTrigger =
        if (playlistId == "downloads" || playlistId == "local_files" || currentIdLong < 0L || isDownloadedView) debouncedStorageTrigger else 0

    val shareUrl = remember(playlistId, currentIdLong, playlistPermalinkUrl, playlistUser) {
        when {
            playlistId.startsWith("station_artist:") -> "https://soundcloud.com/discover/sets/artist-stations:$currentIdLong"
            playlistId.startsWith("station:") -> "https://soundcloud.com/discover/sets/track-stations:$currentIdLong"
            playlistId.startsWith("yt_radio:") -> {
                val decodedUrl = URLDecoder.decode(cleanIdStr, "UTF-8")
                val videoId = decodedUrl.substringAfter("v=").substringBefore("&")
                "https://www.youtube.com/watch?v=$videoId&list=RD$videoId"
            }
            playlistId.startsWith("liked_by:") -> {
                val profileUrl = playlistPermalinkUrl ?: playlistUser?.permalinkUrl
                if (profileUrl != null) "$profileUrl/likes"
                else "https://soundcloud.com/discover/sets/liked-by::$currentIdLong"
            }
            playlistId == "likes" -> {
                val user = playlistUser
                if (user != null && user.id > 0 && !user.permalinkUrl.isNullOrEmpty()) "${user.permalinkUrl}/likes" else ""
            }
            playlistId == "downloads" -> ""
            currentIdLong > 0 -> playlistPermalinkUrl ?: "https://soundcloud.com/playlists/$currentIdLong"
            else -> ""
        }
    }

    LaunchedEffect(playlistInDb, currentIdLong, playlistUser, playerViewModel.currentUserId, playlistId) {
        if (isSpecialPlaylist) {
            isLocalPlaylist = false
            isUserCreated = false
            return@LaunchedEffect
        }
        val playerPrefs = com.alananasss.kittytune.data.local.PlayerPreferences()
        val currentUserId = playerViewModel.currentUserId.takeIf { it != 0L }
            ?: playerPrefs.getCachedUserId().takeIf { it != 0L }
        val currentUsername = playerViewModel.currentUser?.username
            ?: playerPrefs.getCachedUsername()

        val isOwnedByCurrentAccount = (playlistUser?.id != null && playlistUser?.id != 0L && playlistUser?.id == currentUserId) ||
            (!currentUsername.isNullOrBlank() && (playlistInDb?.artist?.equals(currentUsername, ignoreCase = true) == true || playlistUser?.username?.equals(currentUsername, ignoreCase = true) == true))

        val isLocalUser = currentIdLong < 0 || (playlistInDb?.isUserCreated == true) || isOwnedByCurrentAccount
        isLocalPlaylist = isDownloadedView || currentIdLong < 0
        isUserCreated = isLocalUser

        if (playlistInDb != null) {
            if (isLocalUser && !playlistInDb!!.isUserCreated) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    try {
                        val dao = com.alananasss.kittytune.data.local.AppDatabase.downloadDao
                        dao.updatePlaylist(playlistInDb!!.copy(isUserCreated = true))
                    } catch (_: Exception) {}
                }
            }
            val dbTitle = playlistInDb!!.title
            if (!dbTitle.isNullOrBlank() && dbTitle != str("untitled_track") && dbTitle != str("track_untitled")) {
                playlistTitle = dbTitle
            }
            val localCoverFile = java.io.File(com.alananasss.kittytune.core.AppDirs.imageCacheDir, "playlist_cover_${currentIdLong}.jpg")
            val dbCover = playlistInDb!!.localCoverPath ?: if (localCoverFile.exists()) localCoverFile.absolutePath else playlistInDb!!.artworkUrl
            if (!dbCover.isNullOrBlank()) {
                playlistCover = dbCover
            }
        } else if (currentIdLong > 0) {
            val localCoverFile = java.io.File(com.alananasss.kittytune.core.AppDirs.imageCacheDir, "playlist_cover_${currentIdLong}.jpg")
            if (localCoverFile.exists() && playlistCover != localCoverFile.absolutePath) {
                playlistCover = localCoverFile.absolutePath
            }
        }
    }

    val copySource = if (isLocalPlaylist) null
    else com.alananasss.kittytune.data.PlaylistCopy.sourceUrn(playlistId, currentIdLong, isUserCreated, isAlbum, playlistUrn)
    val canCopy = !isYoutubeRadio && com.alananasss.kittytune.data.PlaylistCopy.isPlaylist(playlistId) && (copySource != null || tracksToDisplay.isNotEmpty())
    if (showCopyDialog && canCopy) {
        CopyPlaylistDialog(
            title = playlistTitle,
            onSoundCloud = !com.alananasss.kittytune.data.TokenManager.isGuestMode(),
            onDismiss = { showCopyDialog = false },
            onCopied = { id ->
                showCopyDialog = false
                playerViewModel.navigateToPlaylistId = if (id < 0) "local_playlist:$id" else id.toString()
            },
            copy = { name, isPublic -> com.alananasss.kittytune.data.PlaylistCopy.copy(api, copySource, name, isPublic, unfilteredTracks.toList()) },
        )
    }

    if (showLinkedPlaylists) {
        LinkedPlaylistsDialog(
            headId = stableId,
            headTitle = playlistTitle,
            onDismiss = { showLinkedPlaylists = false },
            onChanged = { linkRevision++ },
        )
    }

    LaunchedEffect(playlistId, refreshTrigger, linkRevision) {
        if (playlistId.startsWith("yt_radio:")) {
            // A liked radio is a snapshot. Reopen it instead of re-resolving
            // the seed remotely, which used to come back empty after a while.
            val db = AppDatabase.downloadDao
            val saved = if (stableId != 0L) db.getPlaylist(stableId) else null
            val savedTracks = if (saved != null) db.getTracksForPlaylistSync(stableId) else emptyList()
            if (saved != null && savedTracks.isNotEmpty()) {
                hasSavedRadio = true
                playlistTitle = saved.title
                playlistCover = saved.localCoverPath ?: saved.artworkUrl
                playlistUser = User(0, saved.artist, null)
                playlistPermalinkUrl = saved.permalinkUrl ?: playlistId
                defaultIcon = Icons.Rounded.Radio
                val addedAtMap = db.getAddedAtForPlaylist(stableId)
                tracks.clear()
                tracks.addAll(savedTracks.map { local ->
                    Track(
                        id = local.id,
                        title = local.title,
                        artworkUrl = local.localArtworkPath.ifEmpty { local.artworkUrl },
                        durationMs = local.duration,
                        user = User(0, local.artist, null),
                        likedAt = addedAtMap[local.id]?.takeIf { it > 0 },
                        source = local.source ?: "youtube",
                        permalinkUrl = local.permalinkUrl,
                    )
                })
                isLoading = false
                return@LaunchedEffect
            }

            val encodedUrl = playlistId.removePrefix("yt_radio:")
            val url = URLDecoder.decode(encodedUrl, "UTF-8")
            youtubeRadioViewModel.loadInitial(url)
            return@LaunchedEffect
        }

        val isExternalOrLikedBy = playlistId.startsWith("spotify") ||
            playlistId.startsWith("station_spotify:") ||
            playlistId.startsWith("deezer:") ||
            playlistId.startsWith("tidal:") ||
            playlistId.startsWith("qobuz:") ||
            playlistId == "vk_likes" ||
            playlistId.startsWith("vk_playlist:") ||
            playlistId.startsWith("liked_by:")
        // SoundCloud playlists always revalidate via lightweight POST /playlists/fetch (~60 ms)
        // while showing the cached snapshot immediately, so newly added/removed/reordered tracks
        // show up right away on reopen instead of waiting 5 minutes.
        val freshCached = if (isExternalOrLikedBy) {
            cachedSnapshot?.takeIf { refreshTrigger == 0 && PlaylistDetailCache.isFresh(it) }
        } else null
        if (freshCached != null && tracks.isNotEmpty()) {
            isLoading = false
            return@LaunchedEffect
        }

        if (tracks.isEmpty() && downloadedPlaylists.isEmpty()) {
            isLoading = true
        }

        val newTracks = mutableListOf<Track>()
        val newDownloadedPlaylists = mutableListOf<Playlist>()
        var soundCloudRevalidatedUnchanged = false
        playlistArtists = emptyList()

        try {
            if (playerViewModel.currentUserId == 0L) {
                playerViewModel.fetchUserProfile()
            }

            val db = AppDatabase.downloadDao

            when {
                playlistId.startsWith("spotify") || playlistId.startsWith("station_spotify:") -> {
                    val isSpotifyAlbum = playlistId.startsWith("spotify:album:") || playlistId.startsWith("spotify_album:")
                    val isSpotifyPlaylist = playlistId.startsWith("spotify:playlist:") || playlistId.startsWith("spotify_playlist:")
                    val isSpotifyRadio = playlistId.startsWith("spotify_radio:") || playlistId.startsWith("station_spotify:")

                    if (isSpotifyAlbum) {
                        val album = com.alananasss.kittytune.data.spotify.SpotifyRepository.getAlbum(cleanIdStr)
                        if (album != null) {
                            isAlbum = true
                            playlistTitle = album.name
                            playlistCover = album.artworkUrl
                            val uniqueArtists = album.artists.distinctBy { it.id.ifBlank { it.name } }
                            val firstArtist = uniqueArtists.firstOrNull()
                            playlistArtists = uniqueArtists
                            playlistUser = User(
                                id = kotlin.math.abs(firstArtist?.id?.hashCode()?.toLong() ?: 0L),
                                username = album.artistName,
                                avatarUrl = firstArtist?.avatarUrl ?: album.artworkUrl,
                                urn = firstArtist?.id?.let { "spotify:artist:$it" },
                                permalink = firstArtist?.id,
                                verified = firstArtist?.verified ?: false
                            )
                            playlistReleaseDate = album.releaseDate
                            playlistMetaSubtitle = album.formattedSubtitle
                            playlistPermalinkUrl = "https://open.spotify.com/album/${album.id}"
                            playlistUrn = "spotify:album:${album.id}"
                            newTracks.addAll(album.tracks.map { it.toTrack() })
                        }
                    } else if (isSpotifyPlaylist) {
                        val pl = com.alananasss.kittytune.data.spotify.SpotifyRepository.getPlaylist(cleanIdStr)
                        if (pl != null) {
                            isAlbum = false
                            playlistTitle = pl.name
                            playlistCover = pl.artworkUrl
                            playlistDescription = pl.description
                            playlistMetaSubtitle = pl.followersCount?.takeIf { it > 0 }?.let {
                                java.text.NumberFormat.getNumberInstance(java.util.Locale.getDefault()).format(it) + " " + str("profile_followers")
                            }
                            playlistUser = User(
                                id = 0L,
                                username = pl.ownerName ?: "Spotify",
                                avatarUrl = pl.artworkUrl
                            )
                            playlistPermalinkUrl = "https://open.spotify.com/playlist/${pl.id}"
                            playlistUrn = "spotify:playlist:${pl.id}"
                            newTracks.addAll(pl.tracks.map { it.toTrack() })
                        }
                    } else if (isSpotifyRadio) {
                        // Prefer the snapshot saved when the radio was liked.
                        val saved = if (stableId != 0L) db.getPlaylist(stableId) else null
                        val savedTracks = if (saved != null) db.getTracksForPlaylistSync(stableId) else emptyList()
                        if (saved != null && savedTracks.isNotEmpty()) {
                            isAlbum = false
                            hasSavedRadio = true
                            playlistTitle = saved.title
                            playlistCover = saved.localCoverPath ?: saved.artworkUrl
                            defaultIcon = Icons.Rounded.Radio
                            playlistUser = User(0, saved.artist, null)
                            playlistPermalinkUrl = saved.permalinkUrl ?: radioRoutePermalink
                            val addedAtMap = db.getAddedAtForPlaylist(stableId)
                            newTracks.addAll(savedTracks.map { local ->
                                Track(
                                    id = local.id,
                                    title = local.title,
                                    artworkUrl = local.localArtworkPath.ifEmpty { local.artworkUrl },
                                    durationMs = local.duration,
                                    user = User(0, local.artist, null),
                                    likedAt = addedAtMap[local.id]?.takeIf { it > 0 },
                                    source = local.source ?: "spotify",
                                    permalinkUrl = local.permalinkUrl,
                                )
                            })
                        } else {
                        val isArtistStationSeed = playlistId.startsWith("station_artist:") || playlistId.startsWith("spotify:artist:") || playlistId.startsWith("spotify_artist:")
                        var radioPlaylist = com.alananasss.kittytune.data.spotify.SpotifyRepository.getRadio(cleanIdStr, isArtist = isArtistStationSeed)
                        if (radioPlaylist == null) {
                            radioPlaylist = com.alananasss.kittytune.data.spotify.SpotifyRepository.getRadio(cleanIdStr, isArtist = !isArtistStationSeed)
                        }
                        if (radioPlaylist != null) {
                            isAlbum = false
                            playlistTitle = radioPlaylist.name
                            playlistCover = radioPlaylist.artworkUrl
                            defaultIcon = Icons.Rounded.Radio
                            playlistUser = User(
                                id = kotlin.math.abs("Spotify".hashCode().toLong()),
                                username = radioPlaylist.ownerName ?: "Spotify",
                                avatarUrl = radioPlaylist.artworkUrl
                            )
                            playlistPermalinkUrl = "https://open.spotify.com/playlist/${radioPlaylist.id}"
                            playlistUrn = "spotify:playlist:${radioPlaylist.id}"
                            newTracks.addAll(radioPlaylist.tracks.map { it.toTrack() })
                        } else {
                            val seedTrack = com.alananasss.kittytune.data.spotify.SpotifyRepository.getTrack(cleanIdStr)
                            val radioTitle = if (seedTrack != null) str("spotify_radio_title", seedTrack.name) else "Spotify Radio"
                            playlistTitle = radioTitle
                            playlistCover = seedTrack?.artworkUrl
                            defaultIcon = Icons.Rounded.Radio
                            isAlbum = false
                            if (seedTrack != null) {
                                playlistArtists = seedTrack.artists
                                playlistUser = User(
                                    id = kotlin.math.abs(seedTrack.artists.firstOrNull()?.id?.hashCode()?.toLong() ?: 0L),
                                    username = seedTrack.artistName,
                                    avatarUrl = seedTrack.artists.firstOrNull()?.avatarUrl ?: seedTrack.artworkUrl,
                                    urn = seedTrack.artists.firstOrNull()?.id?.let { "spotify:artist:$it" }
                                )
                                playlistPermalinkUrl = seedTrack.shareUrl
                                val radioList = com.alananasss.kittytune.data.spotify.SpotifyRepository.getRadioTracks(cleanIdStr)
                                newTracks.addAll(radioList.map { it.toTrack() })
                            } else {
                                val artist = com.alananasss.kittytune.data.spotify.SpotifyRepository.getArtist(cleanIdStr)
                                if (artist != null) {
                                    playlistTitle = "${artist.name} Radio"
                                    playlistCover = artist.avatarUrl ?: artist.headerImageUrl
                                    playlistArtists = listOf(
                                        com.alananasss.kittytune.data.spotify.SpotifyArtistRef(
                                            id = artist.id,
                                            name = artist.name,
                                            avatarUrl = artist.avatarUrl
                                        )
                                    )
                                    playlistUser = User(
                                        id = kotlin.math.abs(artist.id.hashCode().toLong()),
                                        username = artist.name,
                                        avatarUrl = artist.avatarUrl,
                                        urn = "spotify:artist:${artist.id}"
                                    )
                                    newTracks.addAll(artist.topTracks.map { it.toTrack() })
                                }
                            }
                        }
                        }
                    }
                }

                playlistId.startsWith("deezer:") -> {
                    val isDeezerAlbum = playlistId.startsWith("deezer:album:")
                    val isDeezerPlaylist = playlistId.startsWith("deezer:playlist:")
                    val isDeezerArtist = playlistId.startsWith("deezer:artist:")

                    if (isDeezerAlbum) {
                        val pl = com.alananasss.kittytune.data.deezer.DeezerSearchRepository.getAlbum(cleanIdStr)
                        if (pl != null) {
                            isAlbum = true
                            playlistTitle = pl.title.orEmpty()
                            playlistCover = pl.artworkUrl
                            playlistUser = pl.user
                            playlistReleaseDate = pl.releaseDate
                            playlistPermalinkUrl = pl.permalinkUrl
                            playlistUrn = pl.urn
                            newTracks.addAll(pl.tracks ?: emptyList())
                        }
                    } else if (isDeezerPlaylist) {
                        val pl = com.alananasss.kittytune.data.deezer.DeezerSearchRepository.getPlaylist(cleanIdStr)
                        if (pl != null) {
                            isAlbum = false
                            playlistTitle = pl.title.orEmpty()
                            playlistCover = pl.artworkUrl
                            playlistDescription = pl.description
                            playlistUser = pl.user
                            playlistPermalinkUrl = pl.permalinkUrl
                            playlistUrn = pl.urn
                            newTracks.addAll(pl.tracks ?: emptyList())
                        }
                    } else if (isDeezerArtist) {
                        val pl = com.alananasss.kittytune.data.deezer.DeezerSearchRepository.getArtist(cleanIdStr)
                        if (pl != null) {
                            isAlbum = false
                            playlistTitle = pl.title.orEmpty()
                            playlistCover = pl.artworkUrl
                            playlistUser = pl.user
                            playlistPermalinkUrl = pl.permalinkUrl
                            playlistUrn = pl.urn
                            newTracks.addAll(pl.tracks ?: emptyList())
                        }
                    }
                }

                playlistId.startsWith("tidal:") || playlistId.startsWith("tidal_radio:") || playlistId.startsWith("deezer_radio:") || playlistId.startsWith("qobuz_radio:") -> {
                    val isTidalAlbum = playlistId.startsWith("tidal:album:")
                    val isTidalPlaylist = playlistId.startsWith("tidal:playlist:")
                    val isTidalArtist = playlistId.startsWith("tidal:artist:")
                    val isTidalRadio = playlistId.startsWith("tidal_radio:")
                    val isDeezerRadio = playlistId.startsWith("deezer_radio:")
                    val isQobuzRadio = playlistId.startsWith("qobuz_radio:")

                    if (isTidalAlbum) {
                        val pl = com.alananasss.kittytune.data.tidal.TidalSearchRepository.getAlbum(cleanIdStr)
                        if (pl != null) {
                            isAlbum = true
                            playlistTitle = pl.title.orEmpty()
                            playlistCover = pl.artworkUrl
                            playlistUser = pl.user
                            playlistReleaseDate = pl.releaseDate
                            playlistPermalinkUrl = pl.permalinkUrl
                            playlistUrn = pl.urn
                            newTracks.addAll(pl.tracks ?: emptyList())
                        }
                    } else if (isTidalPlaylist) {
                        val pl = com.alananasss.kittytune.data.tidal.TidalSearchRepository.getPlaylist(cleanIdStr)
                        if (pl != null) {
                            isAlbum = false
                            playlistTitle = pl.title.orEmpty()
                            playlistCover = pl.artworkUrl
                            playlistDescription = pl.description
                            playlistUser = pl.user
                            playlistPermalinkUrl = pl.permalinkUrl
                            playlistUrn = pl.urn
                            newTracks.addAll(pl.tracks ?: emptyList())
                        }
                    } else if (isTidalArtist) {
                        val pl = com.alananasss.kittytune.data.tidal.TidalSearchRepository.getArtist(cleanIdStr)
                        if (pl != null) {
                            isAlbum = false
                            playlistTitle = pl.title.orEmpty()
                            playlistCover = pl.artworkUrl
                            playlistUser = pl.user
                            playlistPermalinkUrl = pl.permalinkUrl
                            playlistUrn = pl.urn
                            newTracks.addAll(pl.tracks ?: emptyList())
                        }
                    } else if (isTidalRadio) {
                        // TIDAL builds a radio around the seed itself: the seed, then
                        // the tracks it considers close. The route keeps the seed id
                        // so the same radio can be reopened from the library.
                        val radioTracks = com.alananasss.kittytune.data.tidal.TidalSearchRepository.getRadio(cleanIdStr)
                        // TIDAL refuses to build a radio for some tracks; showing the
                        // track itself beats an empty screen.
                        val radio = radioTracks.ifEmpty {
                            listOfNotNull(com.alananasss.kittytune.data.tidal.TidalSearchRepository.getTrack(cleanIdStr))
                        }
                        if (radio.isNotEmpty()) {
                            val seed = radio.first()
                            isAlbum = false
                            playlistTitle = str("tidal_radio_title", seed.title ?: "")
                            playlistCover = seed.artworkUrl
                            defaultIcon = Icons.Rounded.Radio
                            playlistUser = User(
                                id = kotlin.math.abs("TIDAL".hashCode().toLong()),
                                username = "TIDAL",
                                avatarUrl = seed.artworkUrl
                            )
                            playlistPermalinkUrl = "https://tidal.com/browse/track/$cleanIdStr"
                            playlistUrn = "tidal_radio:$cleanIdStr"
                            newTracks.addAll(radio)
                        }
                    } else if (isDeezerRadio) {
                        // Deezer's own artist radio: a station around the artist,
                        // not just their greatest hits.
                        val radioTracks = com.alananasss.kittytune.data.deezer.DeezerSearchRepository.getRadio(cleanIdStr)
                        if (radioTracks.isNotEmpty()) {
                            val seed = radioTracks.first()
                            isAlbum = false
                            playlistTitle = str("deezer_radio_title", seed.user?.username ?: "Deezer")
                            playlistCover = seed.artworkUrl
                            defaultIcon = Icons.Rounded.Radio
                            playlistUser = User(
                                id = seed.user?.id ?: 0L,
                                username = seed.user?.username ?: "Deezer",
                                avatarUrl = seed.user?.avatarUrl
                            )
                            playlistPermalinkUrl = "https://www.deezer.com/artist/$cleanIdStr"
                            playlistUrn = "deezer_radio:$cleanIdStr"
                            newTracks.addAll(radioTracks)
                        }
                    } else if (isQobuzRadio) {
                        // A Qobuz station around the seed: the album it belongs to,
                        // the artist, and the artists Qobuz lists as similar.
                        val radioTracks = com.alananasss.kittytune.data.qobuz.QobuzSearchRepository.getRadio(cleanIdStr)
                        if (radioTracks.isNotEmpty()) {
                            val seed = radioTracks.first()
                            isAlbum = false
                            playlistTitle = str("qobuz_radio_title", seed.title ?: "")
                            playlistCover = seed.artworkUrl
                            defaultIcon = Icons.Rounded.Radio
                            playlistUser = User(
                                id = seed.user?.id ?: 0L,
                                username = seed.user?.username ?: "Qobuz",
                                avatarUrl = seed.user?.avatarUrl
                            )
                            playlistPermalinkUrl = "https://open.qobuz.com/track/$cleanIdStr"
                            playlistUrn = "qobuz_radio:$cleanIdStr"
                            newTracks.addAll(radioTracks)
                        }
                    }
                }

                playlistId.startsWith("qobuz:") -> {
                    val isQobuzAlbum = playlistId.startsWith("qobuz:album:")
                    val isQobuzPlaylist = playlistId.startsWith("qobuz:playlist:")
                    val isQobuzArtist = playlistId.startsWith("qobuz:artist:")

                    if (isQobuzAlbum) {
                        val pl = com.alananasss.kittytune.data.qobuz.QobuzSearchRepository.getAlbum(cleanIdStr)
                        if (pl != null) {
                            isAlbum = true
                            playlistTitle = pl.title.orEmpty()
                            playlistCover = pl.artworkUrl
                            playlistUser = pl.user
                            playlistReleaseDate = pl.releaseDate
                            playlistPermalinkUrl = pl.permalinkUrl
                            playlistUrn = pl.urn
                            newTracks.addAll(pl.tracks ?: emptyList())
                        }
                    } else if (isQobuzPlaylist) {
                        val pl = com.alananasss.kittytune.data.qobuz.QobuzSearchRepository.getPlaylist(cleanIdStr)
                        if (pl != null) {
                            isAlbum = false
                            playlistTitle = pl.title.orEmpty()
                            playlistCover = pl.artworkUrl
                            playlistDescription = pl.description
                            playlistUser = pl.user
                            playlistPermalinkUrl = pl.permalinkUrl
                            playlistUrn = pl.urn
                            newTracks.addAll(pl.tracks ?: emptyList())
                        }
                    } else if (isQobuzArtist) {
                        val pl = com.alananasss.kittytune.data.qobuz.QobuzSearchRepository.getArtist(cleanIdStr)
                        if (pl != null) {
                            isAlbum = false
                            playlistTitle = pl.title.orEmpty()
                            playlistCover = pl.artworkUrl
                            playlistUser = pl.user
                            playlistPermalinkUrl = pl.permalinkUrl
                            playlistUrn = pl.urn
                            newTracks.addAll(pl.tracks ?: emptyList())
                        }
                    }
                }

                playlistId == "likes" -> {
                    playlistTitle = str("lib_liked_tracks")
                    defaultIcon = Icons.Rounded.Favorite
                    // The profile the library cached, when there is one: asking the API for it every time put
                    // the "By <you>" line a round-trip behind the rest of the header, popping in last on every
                    // visit (issue #66).
                    val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
                    val cachedUsername = prefs.getCachedUsername()
                    playlistUser = playerViewModel.currentUser ?: if (cachedUsername != null && prefs.getCachedUserId() > 0) {
                        User(prefs.getCachedUserId(), cachedUsername, null)
                    } else try {
                        api.getMePreferMobile()
                    } catch (e: Exception) {
                        User(0, str("me_artist"), null)
                    }
                }

                playlistId == "downloads" -> {
                    playlistTitle = str("lib_downloads")
                    defaultIcon = Icons.Rounded.Folder
                    isLocalPlaylist = false
                    val localPlaylists = db.getDownloadedPlaylists().first()
                    newDownloadedPlaylists.addAll(localPlaylists.mapNotNull { local ->
                        val tracksInPlaylist = db.getTracksForPlaylistSync(local.id)
                        val realDownloadedCount = tracksInPlaylist.count { it.localAudioPath.isNotEmpty() }
                        if (realDownloadedCount == 0) return@mapNotNull null
                        val firstTrackArt = tracksInPlaylist.firstOrNull { it.localArtworkPath.isNotEmpty() || it.artworkUrl.isNotEmpty() }?.let {
                            if (it.localArtworkPath.isNotEmpty()) it.localArtworkPath else it.artworkUrl
                        }
                        val finalArt = local.localCoverPath ?: local.artworkUrl.ifEmpty { firstTrackArt ?: "" }
                        Playlist(
                            id = local.id,
                            title = local.title,
                            artworkUrl = finalArt,
                            calculatedArtworkUrl = local.localCoverPath,
                            trackCount = realDownloadedCount,
                            user = User(0, local.artist, null),
                            tracks = null,
                            isAlbum = local.isAlbum,
                            permalinkUrl = local.permalinkUrl,
                        )
                    })
                    val allDownloadedTracks = db.getAllTracksList().filter { it.localAudioPath.isNotEmpty() }
                    newTracks.addAll(allDownloadedTracks.map { local ->
                        Track(
                            id = local.id,
                            title = local.title,
                            artworkUrl = local.localArtworkPath.ifEmpty { local.artworkUrl },
                            durationMs = local.duration,
                            user = User(0, local.artist, null),
                            isLiked = true,
                            likedAt = local.downloadedAt.takeIf { it > 0 },
                            source = local.playbackSource,
                            permalinkUrl = local.permalinkUrl,
                        )
                    })
                }

                playlistId == "local_files" -> {
                    playlistTitle = str("lib_local_media")
                    defaultIcon = Icons.Default.SdStorage
                    isLocalPlaylist = false
                    val allTracks = db.getAllTracksList()
                    val localFileTracks = allTracks.filter { it.isUserLocalMedia }
                    newTracks.addAll(localFileTracks.map { local ->
                        Track(
                            id = local.id,
                            title = local.title,
                            artworkUrl = local.localArtworkPath.ifEmpty { local.artworkUrl },
                            durationMs = local.duration,
                            user = User(0, local.artist, null),
                            description = str("description_local_file", local.localAudioPath),
                            likedAt = local.downloadedAt.takeIf { it > 0 },
                            source = "local",
                        )
                    })
                }

                playlistId.startsWith("liked_by:") -> {
                    val targetUserId = currentIdLong
                    defaultIcon = Icons.Rounded.Favorite
                    val user = api.getUser(targetUserId)
                    playlistTitle = "Liked by ${user.username}"
                    playlistCover = user.avatarUrl?.replace("large", "t500x500")
                    playlistUser = user
                    playlistPermalinkUrl = user.permalinkUrl

                    val allCollectedTracks = mutableListOf<Track>()
                    val likesResponse = api.getUserTrackLikes(targetUserId, limit = 200)
                    // mapNotNull: a like whose track was deleted, made private or blocked comes
                    // back with no track, and one of those used to take the whole page down with it.
                    allCollectedTracks.addAll(likesResponse.collection.mapNotNull { item ->
                        val track = item.track ?: return@mapNotNull null
                        val millis = item.createdAt?.let { raw ->
                            runCatching { java.time.Instant.parse(raw).toEpochMilli() }.getOrNull()
                                ?: runCatching { java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss Z", java.util.Locale.US).parse(raw)?.time }.getOrNull()
                        }
                        track.copy(likedAt = millis ?: track.likedAt, createdAt = item.createdAt ?: track.createdAt)
                    })

                    var nextUrl = likesResponse.next_href
                    var safetyPageCount = 0
                    while (nextUrl != null && safetyPageCount < 50) {
                        try {
                            val nextResponse = api.getTrackLikesNextPage(nextUrl)
                            allCollectedTracks.addAll(nextResponse.collection.mapNotNull { item ->
                                val track = item.track ?: return@mapNotNull null
                                val millis = item.createdAt?.let { raw ->
                                    runCatching { java.time.Instant.parse(raw).toEpochMilli() }.getOrNull()
                                        ?: runCatching { java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss Z", java.util.Locale.US).parse(raw)?.time }.getOrNull()
                                }
                                track.copy(likedAt = millis ?: track.likedAt, createdAt = item.createdAt ?: track.createdAt)
                            })
                            nextUrl = nextResponse.next_href
                            safetyPageCount++
                        } catch (e: Exception) {
                            e.printStackTrace()
                            break
                        }
                    }
                    newTracks.addAll(allCollectedTracks.distinctBy { it.id })
                }

                else -> {
                    val isOffline = !NetworkUtils.isInternetAvailable()
                    // A radio is a self-contained snapshot, and so is any
                    // provider list saved in the library. On a route (liked
                    // radio) load it when it has tracks; legacy rows are opened
                    // numerically and must always load locally so they never
                    // fall through to SoundCloud's playlist endpoint.
                    val localExternalRow = if (stableId != 0L) db.getPlaylist(stableId)?.takeIf { local ->
                        radioRoutePermalink != null || ExternalPlaylists.isExternalPermalink(local.permalinkUrl)
                    } else null
                    val localExternalTracks = if (localExternalRow != null) db.getTracksForPlaylistSync(stableId) else emptyList()
                    val forceLocal = isOffline || isDownloadedView || currentIdLong < 0 ||
                        (localExternalRow != null && (localExternalTracks.isNotEmpty() || radioRoutePermalink == null))
                    val localPlaylist = if (stableId != 0L && forceLocal) localExternalRow ?: db.getPlaylist(stableId) else null
                    if (localPlaylist != null) {
                        playlistTitle = localPlaylist.title
                        playlistCover = localPlaylist.localCoverPath ?: localPlaylist.artworkUrl
                        playlistUser = User(0, localPlaylist.artist, null)
                        if (radioRoutePermalink != null || ExternalPlaylists.isRadioPermalink(localExternalRow?.permalinkUrl)) {
                            defaultIcon = Icons.Rounded.Radio
                        }
                        isUserCreated = localPlaylist.isUserCreated || currentIdLong < 0
                        isLocalPlaylist = isDownloadedView || currentIdLong < 0
                        playlistPermalinkUrl = localPlaylist.permalinkUrl

                        val playlistTracks = db.getTracksForPlaylistSync(stableId)
                        val filteredTracks = if (isDownloadedView) {
                            playlistTracks.filter { it.localAudioPath.isNotEmpty() }
                        } else playlistTracks

                        val addedAtMap = db.getAddedAtForPlaylist(stableId)
                        newTracks.addAll(filteredTracks.map { local ->
                            Track(
                                id = local.id,
                                title = local.title,
                                artworkUrl = local.localArtworkPath.ifEmpty { local.artworkUrl },
                                durationMs = local.duration,
                                user = User(0, local.artist, null),
                                likedAt = addedAtMap[local.id]?.takeIf { it > 0 },
                                source = local.playbackSource,
                                permalinkUrl = local.permalinkUrl,
                            )
                        })
                    } else {
                        val isSystemPlaylistRoute = playlistId.startsWith("system_playlist:")
                        if (currentIdLong > 0L || isSystemPlaylistRoute) {
                            val localFallback = if (currentIdLong != 0L) db.getPlaylist(currentIdLong) else null
                            if (localFallback != null) {
                                playlistTitle = localFallback.title
                                playlistCover = localFallback.localCoverPath ?: localFallback.artworkUrl
                                playlistUser = User(0, localFallback.artist, null)
                                isUserCreated = localFallback.isUserCreated
                            }

                            if (currentIdLong > 0L) {
                                com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.rememberFromUrl(currentIdLong, localFallback?.permalinkUrl)
                            }
                            val decodedRoute = runCatching { URLDecoder.decode(playlistId, "UTF-8") }.getOrDefault(playlistId)
                            val routeSecretToken = com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.extractFromUrl(decodedRoute)
                                ?: com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.extractFromUrl(playlistId)
                            if (currentIdLong > 0L && routeSecretToken != null) {
                                com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.remember(currentIdLong, routeSecretToken)
                            }

                            val permalinkForCheck = localFallback?.permalinkUrl ?: playlistId
                            val isArtistStation = playlistId.startsWith("station_artist:") || permalinkForCheck.contains("artist-stations") || cleanIdStr.contains("artist-stations")
                            val isTrackStation = playlistId.startsWith("station:") || permalinkForCheck.contains("track-stations") || cleanIdStr.contains("track-stations")
                            val directUrn = when {
                                isTrackStation && currentIdLong > 0L -> com.alananasss.kittytune.data.network.trackStationUrn(currentIdLong)
                                isArtistStation && currentIdLong > 0L -> com.alananasss.kittytune.data.network.artistStationUrn(currentIdLong)
                                isSystemPlaylistRoute -> cleanIdStr
                                currentIdLong > 0L -> com.alananasss.kittytune.data.network.playlistUrnForId(currentIdLong)
                                else -> null
                            }
                            if (tracks.isEmpty() && directUrn != null && !isSystemPlaylistRoute && !isArtistStation && !isTrackStation) {
                                val diskCached = com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher.peekCached(directUrn)
                                if (diskCached != null) {
                                    isAlbum = diskCached.isRealAlbum
                                    playlistTitle = diskCached.title.takeIf { !it.isNullOrBlank() } ?: playlistTitle
                                    playlistUser = diskCached.user ?: playlistUser
                                    if (diskCached.fullResArtwork.isNotBlank() && !diskCached.fullResArtwork.contains("picsum")) {
                                        playlistCover = diskCached.fullResArtwork
                                    }
                                    playlistSharing = diskCached.sharing
                                    playlistDescription = diskCached.description
                                    playlistLikes = diskCached.likesCount
                                    playlistReposts = diskCached.repostsCount
                                    playlistUpdated = com.alananasss.kittytune.data.network.resolvePlaylistUpdatedTimestamp(diskCached.lastModified, diskCached.createdAt)
                                    playlistUrn = diskCached.urn
                                    playlistGenre = diskCached.genre
                                    playlistTagList = diskCached.tagList
                                    playlistSetType = diskCached.setType
                                    playlistReleaseDate = diskCached.releaseDate
                                    playlistCountdown = diskCached.releaseCountdown
                                    playlistPermalink = diskCached.permalink
                                    playlistPermalinkUrl = diskCached.permalinkUrl
                                    diskCached.tracks?.let { cachedList ->
                                        if (cachedList.isNotEmpty()) {
                                            tracks.addAll(DownloadManager.withLocalTracks(currentIdLong, cachedList))
                                            isLoading = false
                                        }
                                    }
                                }
                            }

                            val playlistFetchedAt = System.currentTimeMillis()
                            val headPlaylistObj = try {
                                when {
                                    isOffline && directUrn != null -> {
                                        com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher.peekCached(directUrn)
                                            ?: throw java.io.IOException("Offline and playlist not cached: $directUrn")
                                    }
                                    isTrackStation -> com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                        .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.trackStationUrn(currentIdLong))
                                        .playlist
                                    isArtistStation -> com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                        .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.artistStationUrn(currentIdLong))
                                        .playlist
                                    isSystemPlaylistRoute -> {
                                        if (cleanIdStr.startsWith("http://") || cleanIdStr.startsWith("https://") || cleanIdStr.contains("soundcloud.com") || cleanIdStr.contains("discover/sets/")) {
                                            val fullUrl = if (cleanIdStr.startsWith("http")) cleanIdStr else "https://soundcloud.com/${cleanIdStr.removePrefix("/")}"
                                            com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher.resolvePlaylist(api, fullUrl)
                                        } else {
                                            com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                                .fetchPlaylistResult(api, cleanIdStr)
                                                .playlist
                                        }
                                    }
                                    else -> {
                                        val res = com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                            .fetchPlaylistResult(
                                                api = api,
                                                rawUrn = com.alananasss.kittytune.data.network.playlistUrnForId(currentIdLong),
                                                secretToken = routeSecretToken,
                                            )
                                        if (res.fromCache) {
                                            soundCloudRevalidatedUnchanged = true
                                        }
                                        res.playlist
                                    }
                                }
                            } catch (e: Exception) {
                                if (isSystemPlaylistRoute && cleanIdStr.contains("your-playback") && e is retrofit2.HttpException && e.code() == 404) {
                                    isPlaybackUnavailable = true
                                    null
                                } else if (e is retrofit2.HttpException && e.code() == 404 && currentIdLong > 0L) {
                                    val fallbackPermalink = localFallback?.permalinkUrl ?: playlistPermalinkUrl ?: ""
                                    when {
                                        fallbackPermalink.contains("track-stations") -> com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                            .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.trackStationUrn(currentIdLong)).playlist
                                        fallbackPermalink.contains("artist-stations") -> com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                            .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.artistStationUrn(currentIdLong)).playlist
                                        fallbackPermalink.contains("soundcloud.com") || fallbackPermalink.contains("discover/sets") -> {
                                            val fullUrl = if (fallbackPermalink.startsWith("http")) fallbackPermalink else "https://soundcloud.com/${fallbackPermalink.removePrefix("/")}"
                                            com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher.resolvePlaylist(api, fullUrl)
                                        }
                                        else -> {
                                            try {
                                                com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                                    .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.trackStationUrn(currentIdLong)).playlist
                                            } catch (_: Exception) {
                                                try {
                                                    com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                                        .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.artistStationUrn(currentIdLong)).playlist
                                                } catch (_: Exception) {
                                                    throw e
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    throw e
                                }
                            }
                            // A long playlist's parts are the rest of it (issue #128): their tracks follow the head's,
                            // in order, as SoundCloud holds them, and the whole chain is what this screen shows.
                            val playlistObj = headPlaylistObj?.let { head ->
                                val partIds = com.alananasss.kittytune.data.PlaylistPartsStore.partsOf(head.id)
                                if (partIds.isEmpty() || stableId != currentIdLong) head else {
                                    val parts = kotlinx.coroutines.coroutineScope {
                                        partIds.map { id ->
                                            async {
                                                runCatching {
                                                    com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                                        .fetchPlaylistResult(api, com.alananasss.kittytune.data.network.playlistUrnForId(id), null, true)
                                                        .playlist
                                                }.onFailure { e ->
                                                    // Deleted on the website: it is no longer part of anything.
                                                    if (e is retrofit2.HttpException && e.code() == 404) {
                                                        com.alananasss.kittytune.data.PlaylistPartsStore.removePart(head.id, id)
                                                    }
                                                }.getOrNull()
                                            }
                                        }.awaitAll()
                                    }
                                    // A part gone for good (404) is unlinked above and does not hold the reconcile back.
                                    val stillLinked = com.alananasss.kittytune.data.PlaylistPartsStore.partsOf(head.id).toSet()
                                    val allRead = partIds.zip(parts).all { (id, p) ->
                                        id !in stillLinked || (p != null && com.alananasss.kittytune.data.PlaylistTrackEdits.isComplete(p.trackCount, p.tracks))
                                    }
                                    val seen = HashSet<Long>()
                                    val joined = (head.tracks.orEmpty() + parts.flatMap { it?.tracks.orEmpty() }).filter { seen.add(it.id) }
                                    head.copy(
                                        tracks = joined,
                                        // Read in part only: the count stays short so nothing is reconciled from it.
                                        trackCount = if (allRead) joined.size else (head.trackCount ?: 0) + parts.sumOf { it?.trackCount ?: 0 } + 1,
                                    )
                                }
                            }
                            if (playlistObj != null) {
                                isAlbum = playlistObj.isRealAlbum

                                playlistTitle = playlistObj.title.takeIf { !it.isNullOrBlank() } ?: playlistTitle
                                playlistUser = playlistObj.user ?: playlistUser
                                isUserCreated = (playlistUser?.id != 0L && playlistUser?.id == playerViewModel.currentUserId) ||
                                    (playerViewModel.currentUser != null && playlistUser?.username == playerViewModel.currentUser?.username)
                                // This device's refs follow SoundCloud for a playlist the account owns: a track
                                // SoundCloud refused (past its 500) or another device removed must not linger
                                // here as if it were still in the playlist (issue #171).
                                if (isUserCreated && !isTrackStation && !isArtistStation && !isSystemPlaylistRoute &&
                                    currentIdLong > 0 && stableId == currentIdLong &&
                                    com.alananasss.kittytune.data.PlaylistTrackEdits.isComplete(playlistObj.trackCount, playlistObj.tracks)
                                ) {
                                    DownloadManager.reconcileOwnedPlaylistRefs(
                                        currentIdLong, playlistObj.tracks.orEmpty().map { it.id }, playlistFetchedAt
                                    )
                                }

                                val rawOnlineArt = if (isUserCreated) {
                                    val validCustom = playlistObj.artworkUrl?.takeIf { !it.contains("avatars") && !it.contains("default_avatar") }
                                    val validCalc = playlistObj.calculatedArtworkUrl?.takeIf { !it.contains("avatars") && !it.contains("default_avatar") }
                                    validCustom ?: validCalc ?: ""
                                } else {
                                    playlistObj.fullResArtwork
                                }
                                if (rawOnlineArt.isNotBlank() && !rawOnlineArt.contains("picsum")) {
                                    playlistCover = rawOnlineArt
                                }
                                playlistSharing = playlistObj.sharing
                                playlistDescription = playlistObj.description
                                playlistLikes = playlistObj.likesCount
                                playlistReposts = playlistObj.repostsCount
                                playlistUpdated = com.alananasss.kittytune.data.network.resolvePlaylistUpdatedTimestamp(playlistObj.lastModified, playlistObj.createdAt)
                                playlistUrn = playlistObj.urn
                                playlistGenre = playlistObj.genre
                                playlistTagList = playlistObj.tagList
                                playlistSetType = playlistObj.setType
                                playlistReleaseDate = playlistObj.releaseDate
                                playlistCountdown = playlistObj.releaseCountdown
                                playlistPermalink = playlistObj.permalink
                                playlistPermalinkUrl = playlistObj.permalinkUrl.takeIf { !it.isNullOrBlank() }
                                    ?: if (isArtistStation) "https://soundcloud.com/discover/sets/artist-stations:$currentIdLong"
                                    else if (isTrackStation) "https://soundcloud.com/discover/sets/track-stations:$currentIdLong"
                                    else null

                                val rawPlaylistTracks = playlistObj.tracks ?: emptyList()
                                val incompleteIds = rawPlaylistTracks.filter { it.title.isNullOrBlank() || it.user == null }.map { it.id }

                                if (incompleteIds.isNotEmpty()) {
                                    val fetchedTracksMap = try {
                                        com.alananasss.kittytune.data.network.SoundCloudPlaylistRepository.fetcher
                                            .fetchTracksByIds(api, incompleteIds)
                                            .associateBy { it.id }
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                        emptyMap()
                                    }
                                    newTracks.addAll(rawPlaylistTracks.map { track ->
                                        if (track.title.isNullOrBlank() || track.user == null) fetchedTracksMap[track.id] ?: track else track
                                    })
                                } else {
                                    newTracks.addAll(rawPlaylistTracks)
                                }
                                // A YouTube song in a SoundCloud playlist is only known here (issue #208).
                                if (!isTrackStation && !isArtistStation && !isSystemPlaylistRoute) {
                                    val withLocal = DownloadManager.withLocalTracks(currentIdLong, newTracks.toList())
                                    newTracks.clear()
                                    newTracks.addAll(withLocal)
                                }
                            }
                        }
                    }
                }
            }

            if (playlistId != "likes") {
                val keepExistingTracks = soundCloudRevalidatedUnchanged &&
                    tracks.size == newTracks.size &&
                    tracks.indices.all { i -> tracks[i].id == newTracks[i].id }
                if (!keepExistingTracks) {
                    tracks.clear()
                    tracks.addAll(newTracks)
                }
                if ((playlistCover.isNullOrBlank() || (isUserCreated && playlistCover?.contains("avatars") == true)) && newTracks.isNotEmpty()) {
                    val firstArt = newTracks.firstOrNull { it.fullResArtwork.isNotBlank() && !it.fullResArtwork.contains("picsum") && !it.fullResArtwork.contains("avatars") }?.fullResArtwork
                    if (!firstArt.isNullOrBlank()) {
                        playlistCover = firstArt
                    }
                }
                if (stableId != 0L) {
                    val localInDb = db.getPlaylist(stableId)
                    if (localInDb != null && (localInDb.artworkUrl.isBlank() || localInDb.artworkUrl.contains("avatars")) && !playlistCover.isNullOrBlank()) {
                        db.updatePlaylist(localInDb.copy(artworkUrl = playlistCover!!))
                    }
                }
                if (newTracks.isEmpty()) {
                    PlaylistDetailCache.invalidate(playlistId)
                } else {
                    PlaylistDetailCache.put(
                        playlistId = playlistId,
                        snapshot = PlaylistDetailCache.Snapshot(
                            playlistTitle = playlistTitle,
                            playlistCover = playlistCover,
                            playlistUser = playlistUser,
                            playlistArtists = playlistArtists,
                            isAlbum = isAlbum,
                            isUserCreated = isUserCreated,
                            isLocalPlaylist = isLocalPlaylist,
                            playlistSharing = playlistSharing,
                            playlistDescription = playlistDescription,
                            playlistGenre = playlistGenre,
                            playlistTagList = playlistTagList,
                            playlistSetType = playlistSetType,
                            playlistReleaseDate = playlistReleaseDate,
                            playlistCountdown = playlistCountdown,
                            playlistMetaSubtitle = playlistMetaSubtitle,
                            playlistPermalink = playlistPermalink,
                            playlistPermalinkUrl = playlistPermalinkUrl,
                            playlistUrn = playlistUrn,
                            tracks = newTracks.toList(),
                            playlistLikes = playlistLikes,
                            playlistReposts = playlistReposts,
                            playlistUpdated = playlistUpdated,
                        )
                    )
                }
            }

            if (playlistId == "downloads") {
                downloadedPlaylists.clear()
                downloadedPlaylists.addAll(newDownloadedPlaylists)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            isLoading = false
        }
    }

    if (playlistId.startsWith("yt_radio:") && !hasSavedRadio) {
        playlistTitle = youtubeRadioViewModel.playlistTitle
        playlistCover = youtubeRadioViewModel.playlistCover
        playlistUser = youtubeRadioViewModel.playlistUser
        tracks.clear()
        tracks.addAll(youtubeRadioViewModel.tracks)
        isLoading = youtubeRadioViewModel.isLoading
    }

    // ---------------------------------------------------------------- dialogs

    if (showDeleteDialog) {
        EscapableAlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(str(if (isUserCreated) "dialog_delete_playlist_title" else "dialog_delete_playlist_from_lib_title")) },
            text = { Text(str("dialog_delete_playlist_msg")) },
            confirmButton = {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = {
                    if (stableId != 0L) {
                        DownloadManager.deletePlaylist(
                            playlistId = stableId,
                            forceUserCreated = isUserCreated,
                            forcePermalink = playlistPermalinkUrl
                        )
                    }
                    showDeleteDialog = false
                    onBackClick()
                }) { Text(str("btn_confirm"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { showDeleteDialog = false }) { Text(str("btn_cancel")) } }
        )
    }

    if (showRemoveDownloadDialog) {
        EscapableAlertDialog(
            onDismissRequest = { showRemoveDownloadDialog = false },
            title = { Text(str("dialog_remove_download_title")) },
            text = { Text(str("dialog_remove_download_msg")) },
            confirmButton = {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = {
                    if (playlistId == "likes") {
                        // Full list, not tracksToDisplay — an active search must not
                        // limit the removal to the visible subset.
                        DownloadManager.removeDownloads(rawTracks.toList())
                    } else if (stableId != 0L) {
                        DownloadManager.removePlaylistDownloads(stableId, rawTracks.toList())
                    }
                    showRemoveDownloadDialog = false
                    if (isDownloadedView) onBackClick()
                }) { Text(str("btn_delete"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { showRemoveDownloadDialog = false }) { Text(str("btn_cancel")) } }
        )
    }

    if (showRenameDialog) {
        var newTitle by remember { mutableStateOf(playlistTitle) }
        EscapableAlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(str("profile_edit")) },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().trackTextInput()
                )
            },
            confirmButton = {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = {
                    if (currentIdLong != 0L && newTitle.isNotBlank()) {
                        DownloadManager.editPlaylistMetadata(currentIdLong, newTitle)
                        playlistTitle = newTitle
                    }
                    showRenameDialog = false
                }) { Text(str("btn_confirm")) }
            },
            dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { showRenameDialog = false }) { Text(str("btn_cancel")) } }
        )
    }

    if (showDetailsSheet) {
        BackHandler(onBack = { showDetailsSheet = false })
        Dialog(onDismissRequest = { showDetailsSheet = false }) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.width(620.dp).heightIn(max = 680.dp)
            ) {
                PlaylistDetailsSheet(
                    // system_playlist: / spotify ids are urns, not numeric — pass them verbatim
                    playlistId = when {
                        playlistId.startsWith("system_playlist:") || playlistId.startsWith("spotify:") || playlistId.startsWith("spotify_") -> playlistId
                        currentIdLong > 0L -> currentIdLong.toString()
                        else -> playlistId
                    },
                    onDismiss = { showDetailsSheet = false },
                    onViewAll = { tabIndex ->
                        showDetailsSheet = false
                        onNavigate("playlist_fans/$currentIdLong?tab=$tabIndex")
                    },
                    onNavigate = { dest -> showDetailsSheet = false; onNavigate(dest) },
                    onMentionClick = { username ->
                        showDetailsSheet = false
                        playerViewModel.resolveAndNavigateToArtist(username)
                    }
                )
            }
        }
    }

    if (showEditDialog) {
        EditPlaylistScreen(
            initialTitle = playlistTitle ?: "",
            initialDescription = playlistDescription,
            initialSharing = playlistSharing,
            initialTagList = playlistTagList,
            initialGenre = playlistGenre,
            initialSetType = playlistSetType,
            initialReleaseDate = playlistReleaseDate,
            initialPermalink = playlistPermalink,
            playlistUser = playlistUser,
            cover = playlistCover,
            onChangeCover = { onPicked ->
                com.alananasss.kittytune.core.NativeFileDialog.launch {
                    val file = openFile(
                        str("storage_change_btn"),
                        com.alananasss.kittytune.core.NativeFileDialog.FileType("Images", listOf("png", "jpg", "jpeg", "webp")),
                    )
                    if (file != null && currentIdLong != 0L) {
                        DownloadManager.updatePlaylistCover(currentIdLong, file, title = playlistTitle, artist = playlistUser?.username)
                        onPicked(file)
                    }
                }
            },
            onDismissRequest = { showEditDialog = false },
            onSave = { title, description, sharing, tagList, genre, setType, releaseDate, permalink ->
                showEditDialog = false
                // Routes through DownloadManager so the local DB stays in sync and the
                // online track list is preserved (trackUrns re-fetched) — same path as
                // Android.
                DownloadManager.editPlaylistMetadata(
                    playlistId = currentIdLong,
                    newTitle = title,
                    newDescription = description,
                    newSharing = sharing,
                    newTagList = tagList,
                    newPermalink = permalink,
                    newGenre = genre,
                    newSetType = setType,
                    newReleaseDate = releaseDate
                )
                playlistTitle = title
                playlistDescription = description
                playlistSharing = sharing
                playlistTagList = tagList
                playlistGenre = genre
                playlistSetType = setType
                playlistReleaseDate = releaseDate
                playlistPermalink = permalink
            }
        )
    }

    val playbackContext = remember(playlistId, playlistTitle, playlistCover, playlistUser, isAlbum) {
        val creatorName = playlistUser?.username
        val isVerified = playlistUser?.verified == true
        when {
            // Named for what they are: "Playlist · Liked tracks" called a list of likes a playlist (issue #66).
            // Only playlists somebody made keep the word.
            playlistId == "likes" -> PlaybackContext(str("lib_liked_tracks"), "likes", null, artistName = null)
            playlistId == "downloads" -> PlaybackContext(str("lib_downloads"), "downloads", null, artistName = null)
            playlistId == "local_files" -> PlaybackContext(str("local_media_title"), "local_files", null, artistName = null)
            playlistId.startsWith("station") || playlistId.startsWith("yt_radio:") ->
                PlaybackContext(str("context_station", playlistTitle), playlistId, playlistCover, artistName = null, isVerified = isVerified)
            isAlbum -> PlaybackContext(str("context_album", playlistTitle), playlistId, playlistCover, artistName = creatorName, isVerified = isVerified)
            else -> PlaybackContext(str("context_playlist", playlistTitle), playlistId, playlistCover, artistName = creatorName, isVerified = isVerified)
        }
    }

    // ---------------------------------------------------------------- layout

    val backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow

    Box(modifier = Modifier.fillMaxSize()) {

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // -------- header: cover + meta + actions
            item {
                if (isLoading && rawTracks.isEmpty() && playlistId != "likes" && playlistTitle.isBlank() && defaultIcon == null) {
                    PlaylistHeroShimmer(
                        isArtistView = isArtistView,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 20.dp),
                    )
                } else {
                PlaylistHeroFrame(
                    cover = playlistCover,
                    defaultIcon = defaultIcon,
                    isArtistView = isArtistView,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 20.dp),
                    identityContent = { compactTitle ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = playlistTitle,
                                style = if (compactTitle) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (playlistSharing == "private" || playlistSharing == "secret") {
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (isArtistView) {
                            val providerBadge = when {
                                isQobuzArtist -> str("generic_artist") + " • Qobuz"
                                isDeezerArtist -> str("generic_artist") + " • Deezer"
                                isTidalArtist -> str("generic_artist") + " • TIDAL"
                                else -> str("generic_artist")
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = providerBadge,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        } else if (playlistUser != null && playlistUser!!.id > 0) {
                            val ownerInteraction = remember { MutableInteractionSource() }
                            val ownerHovered by ownerInteraction.collectIsHoveredAsState()
                            // Username: same Cyrillic-safe hand-drawn rule as the lyrics.
                            var ownerLayout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
                            val ownerStyle = MaterialTheme.typography.titleMedium
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .hoverable(ownerInteraction)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable(interactionSource = ownerInteraction, indication = null) {
                                        val owner = playlistUser!!
                                        val ownerUrn = owner.urn ?: ""
                                        val uniqueArtists = playlistArtists.distinctBy { it.id.ifBlank { it.name } }
                                        when {
                                            // A record credited to several artists asks which one to open.
                                            uniqueArtists.count { it.id.isNotBlank() } > 1 ->
                                                playerViewModel.navigateToArtistChoice(uniqueArtists, owner.id)
                                            ownerUrn.startsWith("spotify:artist:") ->
                                                playerViewModel.navigateToSpotifyArtist(ownerUrn.removePrefix("spotify:artist:"))
                                            else -> playerViewModel.navigateToArtist(owner.id)
                                        }
                                    }
                            ) {
                                // The tracks' own credit when they agree on one: the account's name can be a
                                // shared one, "Kai Angel & 9mice" on a record only one of them sings.
                                val credit = remember(tracks.size, playlistUser) {
                                    albumCreditFor(tracks)?.takeIf { playlistUser?.urn?.startsWith("spotify") != true }
                                }
                                Text(
                                    str("playlist_by_user", credit ?: playlistUser!!.username ?: ""),
                                    style = ownerStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                    onTextLayout = { ownerLayout = it },
                                    modifier = Modifier.lyricUnderline(
                                        layout = { ownerLayout },
                                        visible = ownerHovered,
                                        fontSizeSp = ownerStyle.fontSize.value,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                )
                                if (playlistUser?.verified == true) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Rounded.Verified, null, tint = if (playlistUser?.urn?.startsWith("spotify") == true) androidx.compose.ui.graphics.Color(0xFF1DB954) else MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        } else if (playlistUser?.username != null) {
                            Text(
                                str("playlist_by_user", playlistUser?.username ?: str("me_artist")),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                        Spacer(Modifier.height(4.dp))

                        // Catalog subtitle ("2025 • Album" / follower count)
                        if (!playlistMetaSubtitle.isNullOrBlank()) {
                            Text(
                                text = playlistMetaSubtitle!!,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                            Spacer(Modifier.height(2.dp))
                        }

                        // The page of downloads says what there is in all, whatever its filter leaves.
                        val countedTracks = if (playlistId == "downloads") rawTracks else tracksToDisplay
                        val totalDurationMs = countedTracks.sumOf { it.effectiveFullDurationMs ?: it.durationMs ?: 0L }
                        val durationText = formatPlaylistTotalDuration(totalDurationMs)

                        val trackCountText = when {
                            isArtistView -> {
                                val count = tracksToDisplay.size
                                if (count == 0 && playlistSearchQuery.isNotEmpty()) {
                                    str("no_tracks_found_filter")
                                } else {
                                    val base = str("new_releases_popular_tracks") + " • " + pluralStr("playlist_num_tracks", count)
                                    if (durationText.isNotEmpty()) "$base • $durationText" else base
                                }
                            }
                            isYoutubeRadio -> str("radio") + " • YouTube"
                            isSpotifyRadioRoute -> str("radio") + " • Spotify"
                            isLoading && playlistId != "likes" -> "..."
                            else -> {
                                val count = countedTracks.size
                                if (count == 0 && playlistSearchQuery.isNotEmpty()) {
                                    str("no_tracks_found_filter")
                                } else {
                                    val base = pluralStr("playlist_num_tracks", count)
                                    if (durationText.isNotEmpty()) "$base • $durationText" else base
                                }
                            }
                        }
                        if (trackCountText.isNotEmpty()) {
                            Text(trackCountText, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
                        }
                    },
                    actionsContent = {
                        // Action row
                        val isThisContextActive = playerViewModel.currentContext?.navigationId == playbackContext.navigationId
                        val isThisContextPlaying = isThisContextActive && playerViewModel.uiIsPlaying
                        val isPlayActive = isThisContextActive && !playerViewModel.shuffleEnabled
                        val isShuffleActive = isThisContextActive && playerViewModel.shuffleEnabled
                        if (tracksToDisplay.isNotEmpty()) {
                            if (isMixMode) {
                                MixCdjPlayButton(onClick = { playerViewModel.playPlaylist(tracksToDisplay.toList(), 0, playbackContext) })
                            } else Button(
                                shapes = ButtonDefaults.shapes(),
                                onClick = {
                                    if (isPlayActive) {
                                        playerViewModel.togglePlayPause()
                                    } else {
                                        if (playerViewModel.shuffleEnabled) playerViewModel.toggleShuffle()
                                        playerViewModel.playPlaylist(tracksToDisplay.toList(), 0, playbackContext, respectShuffle = false)
                                    }
                                },
                                modifier = Modifier.height(44.dp)
                            ) {
                                if (isPlayActive) {
                                    com.alananasss.kittytune.ui.common.PlayingBars(
                                        isPlaying = isThisContextPlaying,
                                        color = LocalContentColor.current,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(Icons.Default.PlayArrow, null)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    when {
                                        !isPlayActive -> str("btn_play")
                                        isThisContextPlaying -> str("btn_playing")
                                        else -> str("btn_resume")
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                            FilledTonalButton(
                                shapes = ButtonDefaults.shapes(),
                                colors = if (isShuffleActive) {
                                    ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                } else {
                                    ButtonDefaults.filledTonalButtonColors()
                                },
                                onClick = {
                                    if (isShuffleActive) {
                                        playerViewModel.togglePlayPause()
                                    } else {
                                        playerViewModel.playPlaylistShuffled(tracksToDisplay.toList(), context = playbackContext)
                                    }
                                },
                                modifier = Modifier.height(44.dp)
                            ) {
                                if (isShuffleActive) {
                                    com.alananasss.kittytune.ui.common.PlayingBars(
                                        isPlaying = isThisContextPlaying,
                                        color = LocalContentColor.current,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(Icons.Default.Shuffle, null)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    when {
                                        !isShuffleActive -> str("btn_shuffle")
                                        isThisContextPlaying -> str("btn_shuffling")
                                        else -> str("btn_resume")
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }

                        // Play and shuffle are the page's two buttons; the heart is the one thing about a
                        // playlist you flip often. Editing, the cover, downloading and deleting are rarer
                        // and live in the menu, where a row of five mismatched icons used to sit (issue #66).
                        val canEdit = (isLocalPlaylist || isUserCreated) && !isYoutubeRadio
                        val canDownload = !isYoutubeRadio && playlistId != "downloads" && tracksToDisplay.isNotEmpty()
                        val canDelete = !isYoutubeRadio && stableId != 0L &&
                            playlistId != "likes" && playlistId != "downloads" && playlistId != "local_files"

                        // Your own playlists and albums: editing is a button of its own, not a line in the menu
                        // (tester's list, 69).
                        if (canEdit) {
                            FilledTonalButton(
                                shapes = ButtonDefaults.shapes(),
                                onClick = { if (isUserCreated) showEditDialog = true else showRenameDialog = true },
                                modifier = Modifier.height(44.dp),
                            ) {
                                Icon(Icons.Outlined.Edit, null)
                                Spacer(Modifier.width(8.dp))
                                Text(str("profile_edit"), fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                        if (playlistId != "downloads" && playlistId != "likes" && playlistId != "local_files" && !isUserCreated) {
                            val isPlaylistLiked = likedPlaylistsRepo.contains(stableId) ||
                                (legacyStableId != stableId && likedPlaylistsRepo.contains(legacyStableId))
                            FilledTonalIconButton(
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(44.dp),
                                onClick = {
                                    if (!isPlaylistLiked) {
                                        val savedPermalink = radioRoutePermalink ?: playlistPermalinkUrl
                                        val targetPlaylist = Playlist(
                                            id = stableId,
                                            title = playlistTitle,
                                            artworkUrl = playlistCover,
                                            calculatedArtworkUrl = null,
                                            // Everything in it, not what a search or a filter leaves; unknown while loading.
                                            trackCount = unfilteredTracks.size.takeIf { it > 0 },
                                            user = playlistUser ?: User(0, playlistUser?.username ?: "", null),
                                            tracks = unfilteredTracks.toList(),
                                            isAlbum = isAlbum,
                                            permalinkUrl = savedPermalink ?: shareUrl,
                                            urn = playlistUrn
                                        )
                                        DownloadManager.importPlaylistToLibrary(
                                            playlist = targetPlaylist,
                                            tracks = unfilteredTracks.toList(),
                                            syncToCloud = radioRoutePermalink == null &&
                                                !ExternalPlaylists.isExternalPermalink(savedPermalink ?: shareUrl) &&
                                                !(playlistId.startsWith("spotify") || playlistId.startsWith("station_spotify") || playlistUrn?.startsWith("spotify:") == true || playlistPermalinkUrl?.contains("spotify") == true),
                                            likePlaylist = true
                                        )
                                    } else {
                                        LikeRepository.togglePlaylistLike(
                                            stableId,
                                            false,
                                            radioRoutePermalink ?: playlistPermalinkUrl,
                                            playlistUrn
                                        )
                                        if (legacyStableId != stableId) {
                                            LikeRepository.togglePlaylistLike(
                                                legacyStableId,
                                                false,
                                                playlistPermalinkUrl,
                                                playlistUrn
                                            )
                                        }
                                    }
                                },
                            ) {
                                if (isPlaylistLiked) Icon(Icons.Rounded.Favorite, str("lib_liked_tracks"), tint = MaterialTheme.colorScheme.primary)
                                else Icon(Icons.Outlined.FavoriteBorder, str("menu_add_playlist"))
                            }
                        }

                        if (canDownload && playlistId != "local_files") {
                            DownloadSplitButton(
                                title = playlistTitle.orEmpty(),
                                shown = tracksToDisplay,
                                savedIds = downloadedIds,
                                batch = downloadBatch,
                                isFullyDownloaded = isFullyDownloaded,
                                // Whole or in part: fetching some songs or stopping early leaves a list half saved.
                                canRemove = isFullyDownloaded || (tracksToDisplay.any { it.id in downloadedIds } &&
                                    (playlistId == "likes" || playlistInDb?.isDownloaded == true)),
                                start = { chosen ->
                                    if (playlistId == "likes") {
                                        DownloadManager.downloadBatch(chosen, DownloadManager.LIKES_BATCH_ID, playlistTitle.orEmpty(), chosen.first().artworkUrl)
                                    } else if (stableId != 0L) {
                                        val playlist = Playlist(
                                            id = stableId,
                                            title = playlistTitle,
                                            artworkUrl = playlistCover,
                                            calculatedArtworkUrl = null,
                                            trackCount = tracks.size,
                                            user = playlistUser,
                                            tracks = null,
                                            permalinkUrl = playlistPermalinkUrl ?: shareUrl.takeIf { "-stations:" in it },
                                            urn = playlistUrn,
                                            isAlbum = isAlbum
                                        )
                                        DownloadManager.downloadPlaylist(playlist, tracks.toList(), chosen)
                                    }
                                },
                                onRemove = { showRemoveDownloadDialog = true },
                                onOpenSettings = { playerViewModel.navigateToPlaylistId = "download_settings" },
                                auto = when {
                                    playlistId == "likes" -> autoLikes
                                    // Radios and other services' lists change by themselves, or cannot be read again.
                                    isAlbumOrPlaylist -> stableId in autoPlaylists
                                    else -> null
                                },
                                onAutoChange = { on ->
                                    if (playlistId == "likes") AutoDownloadLibrary.setLikes(on)
                                    else if (on) AutoDownloadLibrary.keepPlaylist(Playlist(stableId, playlistTitle, playlistCover, null, tracks.size, playlistUser, null, permalinkUrl = playlistPermalinkUrl, urn = playlistUrn, isAlbum = isAlbum))
                                    else AutoDownloadLibrary.setPlaylist(stableId, on = false)
                                },
                            )
                        }

                        Box {
                            FilledTonalIconButton(
                                onClick = { showOptionsMenu = true },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(Icons.Default.MoreVert, str("btn_options"))
                            }
                            if (showOptionsMenu) com.alananasss.kittytune.ui.common.MenuAtPointer(onDismiss = { showOptionsMenu = false }, width = 360.dp) { _ ->
                            Column(Modifier.padding(vertical = 12.dp)) {
                                // What the menu is about, then the four things done to it most, as tiles; the rest as
                                // plain rows, without an icon each (tester's list, 37: "too much junk and icons").
                                PlaylistMenuHeader(
                                    cover = playlistCover,
                                    title = playlistTitle,
                                    subtitle = listOfNotNull(
                                        if (isAlbum) str("release_kind_album") else null,
                                        playlistUser?.username?.takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                )
                                if (!isYoutubeRadio && tracksToDisplay.isNotEmpty()) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        PlaylistMenuTile(Icons.Rounded.Waves, str("wave_title"), Modifier.weight(1f)) {
                                            playerViewModel.startWaveFrom(tracksToDisplay.toList(), playlistTitle)
                                            showOptionsMenu = false
                                        }
                                        PlaylistMenuTile(Icons.AutoMirrored.Rounded.PlaylistPlay, str("menu_play_next"), Modifier.weight(1f)) {
                                            playerViewModel.insertNext(tracksToDisplay.toList()); showOptionsMenu = false
                                        }
                                        PlaylistMenuTile(Icons.AutoMirrored.Rounded.QueueMusic, str("menu_add_queue"), Modifier.weight(1f)) {
                                            playerViewModel.addToQueue(tracksToDisplay.toList()); showOptionsMenu = false
                                        }
                                        PlaylistMenuTile(Icons.Default.Add, str("menu_add_playlist"), Modifier.weight(1f)) {
                                            playerViewModel.prepareBulkAdd(tracksToDisplay.toList()); showOptionsMenu = false
                                        }
                                    }
                                }
                                val togetherCode by com.alananasss.kittytune.data.together.Together.active.collectAsState()
                                togetherCode?.takeIf { tracksToDisplay.isNotEmpty() }?.let { code ->
                                    PlaylistMenuRow(onClick = {
                                            com.alananasss.kittytune.data.together.Together.proposePlaylist(code, tracksToDisplay.toList())
                                            showOptionsMenu = false
                                        }) { Text(str("together_propose_playlist")) }
                                }
                                if (tracksToDisplay.isNotEmpty() && !isAlbum) {
                                    PlaylistMenuRow(onClick = {
                                            showOptionsMenu = false
                                            SnakeGameLauncher.launch(
                                                SnakeGameRequest(playlistTitle, SnakeGameMode.PLAYLIST, tracksToDisplay.toList(), playbackContext)
                                            )
                                        }) { Text(str("game_eat_playlist")) }
                                }
                                if (isAlbum && tracksToDisplay.isNotEmpty() && !isYoutubeRadio) {
                                    PlaylistMenuRow(onClick = {
                                            showOptionsMenu = false
                                            LikeAllPrompt.ask(tracksToDisplay.toList())
                                        }) { Text(str("menu_like_all_songs")) }
                                }
                                if (canEdit) {
                                    HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                                    PlaylistMenuRow(onClick = {
                                            showOptionsMenu = false
                                            if (isUserCreated) showEditDialog = true else showRenameDialog = true
                                        }) { Text(str("profile_edit")) }
                                    PlaylistMenuRow(onClick = {
                                            showOptionsMenu = false
                                            com.alananasss.kittytune.core.NativeFileDialog.launch {
                                                val file = openFile(
                                                    str("storage_change_btn"),
                                                    com.alananasss.kittytune.core.NativeFileDialog.FileType("Images", listOf("png", "jpg", "jpeg", "webp")),
                                                )
                                                if (file != null && currentIdLong != 0L) DownloadManager.updatePlaylistCover(currentIdLong, file, title = playlistTitle, artist = playlistUser?.username)
                                            }
                                        }) { Text(str("playlist_menu_change_cover")) }
                                }
                                val isSystemPlaylist = playlistId.startsWith("system_playlist:")
                                if (!isLocalPlaylist && (currentIdLong > 0 || isSystemPlaylist) && !isYoutubeRadio &&
                                    !playlistId.startsWith("station") && playlistId != "likes" &&
                                    playlistId != "downloads" && playlistId != "local_files"
                                ) {
                                    PlaylistMenuRow(onClick = { showOptionsMenu = false; showDetailsSheet = true }) { Text(str("menu_playlist_details")) }
                                }
                                playlistUser?.id?.takeIf { it > 0 }?.let { ownerId ->
                                    PlaylistMenuRow(onClick = { showOptionsMenu = false; playerViewModel.navigateToArtist(ownerId) }) { Text(str("menu_go_artist")) }
                                }
                                if (shareUrl.isNotEmpty()) {
                                    PlaylistMenuRow(onClick = {
                                            // A real SoundCloud playlist gets the copy dialog; stations, likes and radios are copied as is.
                                            val soundCloudPlaylist = currentIdLong > 0 && !isLocalPlaylist && !isYoutubeRadio &&
                                                !isSystemPlaylist && !playlistId.startsWith("station") &&
                                                !playlistId.startsWith("liked_by:") && playlistId != "likes" &&
                                                com.alananasss.kittytune.data.sharing.ShareLinks.isSoundCloudLink(shareUrl)
                                            if (soundCloudPlaylist) {
                                                com.alananasss.kittytune.ui.share.CopyLink.request(
                                                    com.alananasss.kittytune.data.sharing.ShareLinks.Shareable(
                                                        com.alananasss.kittytune.data.sharing.ShareLinks.Kind.PLAYLIST,
                                                        currentIdLong,
                                                        shareUrl,
                                                        playlistUser?.numericId,
                                                        com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.getForId(currentIdLong),
                                                        title = playlistTitle,
                                                        artist = playlistUser?.username,
                                                    ),
                                                    shareUrl,
                                                )
                                            } else {
                                                com.alananasss.kittytune.core.AppClipboard.set(StringSelection(shareUrl))
                                                com.alananasss.kittytune.core.Toaster.confirm(str("artist_link_copied"))
                                            }
                                            showOptionsMenu = false
                                        }) { Text(str("cover_copy_link")) }
                                }
                                val repostable = !isLocalPlaylist && !isUserCreated && !isYoutubeRadio && !isSystemPlaylist && currentIdLong > 0 &&
                                    !playlistId.startsWith("station") && !playlistId.startsWith("liked_by:") && playerViewModel.currentUserId != 0L &&
                                    playlistUser?.id != playerViewModel.currentUserId &&
                                    com.alananasss.kittytune.data.sharing.ShareLinks.isSoundCloudLink(shareUrl)
                                if (repostable) {
                                    val reposted = isPlaylistReposted(currentIdLong)
                                    PlaylistMenuRow(onClick = {
                                            showOptionsMenu = false
                                            PlaylistRepost.ask(currentIdLong, reposted)
                                        }) { Text(str(if (reposted) "menu_reposted" else "menu_repost")) }
                                    PlaylistMenuRow(onClick = {
                                            showOptionsMenu = false
                                            com.alananasss.kittytune.core.openUrl(
                                                com.alananasss.kittytune.ui.player.reportUrl(
                                                    playerViewModel.currentUserId,
                                                    "soundcloud:playlists:$currentIdLong",
                                                    com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.getForId(currentIdLong),
                                                )
                                            )
                                        }) { Text(str("menu_report")) }
                                }
                                // The account's own SoundCloud playlists: the playlists linked as their parts (issue #128).
                                if (isUserCreated && currentIdLong > 0 && !isLocalPlaylist && !isSystemPlaylist) {
                                    PlaylistMenuRow(onClick = { showOptionsMenu = false; showLinkedPlaylists = true }) { Text(str("linked_playlists_title")) }
                                }
                                if (canCopy) {
                                    PlaylistMenuRow(onClick = { showOptionsMenu = false; showCopyDialog = true }) { Text(str("playlist_copy")) }
                                }
                                if (canDelete) {
                                    HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                                    PlaylistMenuRow(onClick = {
                                            showOptionsMenu = false
                                            showDeleteDialog = true
                                        }) { Text(str(if (isUserCreated) "menu_delete_playlist" else "dialog_delete_playlist_from_lib_title"), color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                        }
                    },
                    detailsContent = {
                        if (!isArtistView) {
                            val isExternalCatalog = playlistId.startsWith("spotify") ||
                                playlistId.startsWith("station_spotify") ||
                                playlistId.startsWith("deezer") ||
                                playlistId.startsWith("tidal") ||
                                playlistId.startsWith("qobuz") ||
                                isYoutubeRadio
                            val canOpenFans = !isLocalPlaylist && !isExternalCatalog && currentIdLong > 0L &&
                                !playlistId.startsWith("system_playlist:") &&
                                !playlistId.startsWith("station") &&
                                playlistId != "likes" &&
                                playlistId != "downloads" &&
                                playlistId != "local_files"
                            PlaylistHeaderDetails(
                                likes = playlistLikes,
                                reposts = playlistReposts,
                                updated = playlistUpdated,
                                releaseDate = playlistReleaseDate.takeIf { isAlbum },
                                description = playlistDescription,
                                genre = playlistGenre,
                                tagList = playlistTagList,
                                onTag = { tag -> playerViewModel.navigateToPlaylistId = "tag:$tag" },
                                onLikesClick = { onNavigate("playlist_fans/$currentIdLong?tab=0") }.takeIf { canOpenFans },
                                onRepostsClick = { onNavigate("playlist_fans/$currentIdLong?tab=1") }.takeIf { canOpenFans },
                            )
                        }
                    },
                )
                }
            }

            if (playlistCountdown != null) item(key = "release_countdown") {
                com.alananasss.kittytune.ui.release.AlbumReleaseCountdown(playlistCountdown, playlistCover, Modifier.padding(horizontal = 24.dp).padding(bottom = 16.dp).widthIn(max = 560.dp))
            }

            // -------- playlist download progress
            item {
                if (playlistId == "downloads") {
                    DownloadsInProgress(Modifier.padding(horizontal = 24.dp).padding(bottom = 16.dp))
                } else {
                    // Kept while it folds away, when there is no batch to draw any more.
                    var lastBatch by remember { mutableStateOf(downloadBatch) }
                    if (downloadBatch != null) lastBatch = downloadBatch
                    AnimatedVisibility(
                        visible = isPlaylistDownloading,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        lastBatch?.let {
                            DownloadBatchCard(it, downloadProgress, Modifier.padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 16.dp))
                        }
                    }
                }
            }

            // -------- track list
            if (isLoading && playlistId != "likes") {
                item(key = "tracks_shimmer") {
                    PlaylistTrackListShimmer(
                        compact = TrackViewModePref.mode == TrackViewMode.COMPACT,
                        showAlbum = !isAlbum,
                        showDate = showDateColumn,
                    )
                }
            } else {
                val isReallyEmpty = rawTracks.isEmpty() &&
                    (playlistId != "downloads" || downloadedPlaylists.isEmpty()) &&
                    !isYoutubeRadio

                if (isReallyEmpty) {
                    item {
                        EmptyPlaylistView(
                            playlistId = playlistId,
                            isUserCreated = isUserCreated,
                            isEmptySearch = playlistSearchQuery.isNotEmpty(),
                            isPlaybackUnavailable = isPlaybackUnavailable,
                        )
                    }
                } else {
                    if (isYoutubeRadio && rawTracks.isEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                                CircularWavyProgressIndicator()
                            }
                        }
                    }
                    if (rawTracks.isNotEmpty() || playlistId == "downloads") {
                        item(key = "search_and_sort") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = playlistSearchQuery,
                                    onValueChange = { playlistSearchQuery = it },
                                    placeholder = {
                                        Text(str(playlistSearchHintKey(playlistId)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    },
                                    leadingIcon = { Icon(Icons.Default.Search, null) },
                                    trailingIcon = {
                                        if (playlistSearchQuery.isNotEmpty()) {
                                            IconButton(shapes = IconButtonDefaults.shapes(), onClick = {
                                                playlistSearchQuery = ""
                                                focusManager.clearFocus()
                                            }) { Icon(Icons.Rounded.Close, null) }
                                        }
                                    },
                                    singleLine = true,
                                    shape = CircleShape,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .trackTextInput()
                                        .escapeDismisses {
                                            playlistSearchQuery = ""
                                            focusManager.clearFocus()
                                        }
                                )
                                // The same buttons every list's sort and view use: the icon of what is chosen, its name
                                // in the tooltip, the options with their icons in the menu (issue #66).
                                if (vibeChoices.isNotEmpty()) LikesVibeButton(showVibes, selectedChoice, onToggle = { showVibes = !showVibes })
                                if (playlistId == "downloads") DownloadsFilterButton(showDownloadsFilter, downloadsFilter, onToggle = { showDownloadsFilter = !showDownloadsFilter })
                                val sortOptions = listOf(
                                    Triple(TrackSortBy.FIRST_ADDED, str("sort_first_added"), Icons.Rounded.ArrowUpward),
                                    Triple(TrackSortBy.RECENTLY_ADDED, str("sort_recently_added"), Icons.Rounded.ArrowDownward),
                                    Triple(TrackSortBy.TITLE_AZ, str("sort_title_az"), Icons.Rounded.SortByAlpha),
                                    Triple(TrackSortBy.ARTIST_AZ, str("sort_artist_az"), Icons.Rounded.Person),
                                )
                                com.alananasss.kittytune.ui.common.IconChoiceButton(
                                    options = sortOptions,
                                    selected = sortOptions.firstOrNull { it.first == playlistSortBy } ?: sortOptions.first(),
                                    onSelect = {
                                        playlistSortBy = it.first
                                        if (playlistId == "downloads") DownloadsChoices.save(it.first)
                                    },
                                    icon = { it.third },
                                    label = { it.second },
                                    tooltip = { str("lib_sort_by_title") + ": " + it.second },
                                )
                                val viewModes = listOf(
                                    Triple(TrackViewMode.COMPACT, str("view_mode_compact"), Icons.Rounded.Menu),
                                    Triple(TrackViewMode.LIST, str("view_mode_list"), Icons.AutoMirrored.Rounded.FormatListBulleted),
                                )
                                if (isMixMode) MixSmartSortButton(onClick = applySmartMixSort)
                                com.alananasss.kittytune.ui.common.IconChoiceButton(
                                    options = viewModes,
                                    selected = viewModes.firstOrNull { it.first == TrackViewModePref.mode } ?: viewModes.first(),
                                    onSelect = { TrackViewModePref.set(it.first) },
                                    icon = { it.third },
                                    label = { it.second },
                                    tooltip = { str("lib_view_mode") + ": " + it.second },
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        if (playlistId == "downloads") {
                            item(key = "downloads_filter") {
                                DownloadsFilterPanel(showDownloadsFilter, downloadsFilter, downloads.counts, chooseDownloadsFilter, Modifier.padding(horizontal = 24.dp))
                            }
                            if (downloads.state == DownloadsState.NOTHING_OF_KIND) {
                                item(key = "downloads_nothing") { DownloadsFilteredNote(downloadsFilter, nothing = true, onClear = { chooseDownloadsFilter(DownloadsFilter.ALL) }) }
                            }
                        }
                        if (vibeChoices.isNotEmpty()) {
                            item(key = "likes_vibes") {
                                LikesVibePanel(showVibes, vibeChoices, selectedVibeId, { selectedVibeId = it }, Modifier.padding(horizontal = 24.dp))
                            }
                        }
                        if (if (playlistId == "downloads") downloads.state == DownloadsState.NO_RESULTS else tracksToDisplay.isEmpty() && playlistSearchQuery.isNotEmpty()) {
                            item { EmptyPlaylistView(playlistId = playlistId, isUserCreated = isUserCreated, isEmptySearch = true) }
                        }
                    }

                    // -------- "downloads" root: the liked songs, then the playlist grid
                    if (playlistId == "downloads" && downloads.showLikes) {
                        item(key = "downloaded_likes") {
                            DownloadedLikesRow(pluralStr("playlist_num_tracks", downloadedLikes), { onNavigate("likes") }, Modifier.padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 12.dp))
                        }
                    }
                    if (playlistId == "downloads" && downloads.playlists.isNotEmpty()) {
                        item {
                            Text(
                                str(if (downloadsFilter == DownloadsFilter.ALL) "lib_playlists" else downloadsFilter.label),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                            )
                        }
                        val chunkedPlaylists = downloads.playlists.chunked(4)
                        items(chunkedPlaylists.size) { index ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                for (playlist in chunkedPlaylists[index]) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        PlaylistSquareCard(playlist, onOptions = { playerViewModel.showPlaylistOptions(playlist) }) {
                                            val id = if (playlist.id < 0) "local_playlist:${playlist.id}" else playlist.id.toString()
                                            onNavigate("downloaded_section:$id")
                                        }
                                    }
                                }
                                repeat(4 - chunkedPlaylists[index].size) { Spacer(modifier = Modifier.weight(1f)) }
                            }
                        }
                        if (tracksToDisplay.isNotEmpty()) {
                            item {
                                Text(
                                    str("profile_tracks"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                                )
                            }
                        }
                    }

                    if (tracksToDisplay.isNotEmpty()) {
                        item(key = "table_header") {
                            if (TrackViewModePref.mode == TrackViewMode.COMPACT) {
                                TrackCompactHeaderRow(showAlbum = !isAlbum, showDate = showDateColumn, releaseDateMode = useReleaseDate)
                            } else {
                                TrackTableHeaderRow(showAlbum = !isAlbum, showDate = showDateColumn, releaseDateMode = useReleaseDate)
                            }
                        }
                    }

                    itemsIndexed(
                        items = tracksToDisplay,
                        key = { index, t -> getPlaylistTrackStableKey(index, t.id, tracksToDisplay) }
                    ) { index, track ->
                        if (index >= tracksToDisplay.size - 5 && isYoutubeRadio) {
                            LaunchedEffect(Unit) { youtubeRadioViewModel.loadMore() }
                        }

                        val progress = downloadProgress[track.id]
                        val isDownloading = progress != null
                        val isDownloaded = remember(track.id, downloadedIds) {
                            (track.id < 0 && track.source != "youtube") || downloadedIds.contains(track.id)
                        }

                        val itemKey = getPlaylistTrackStableKey(index, track.id, tracksToDisplay)
                        // Mix Mode: the row's tempo and key, coloured against the track playing now. The flow also warms
                        // the analysis cache the smart sort reads.
                        val mixBadge = if (isMixMode) {
                            remember(track.id) {
                                com.alananasss.kittytune.data.mix.MixPlaylistAnalyzer.profileFlow(track)
                            }.collectAsState(initial = null).value?.let { profile ->
                                    MixBadgeUi(
                                        bpm = profile.bpm,
                                        camelot = profile.camelot,
                                        fit = com.alananasss.kittytune.data.mix.MixPlaylistAnalyzer.keyFit(profile.camelot, mixReferenceProfile?.camelot),
                                    )
                                }
                        } else null
                        ReorderableItem(reorderableState, key = itemKey) { isDraggingThis ->
                            val dragHandleModifier = if (canReorder)
                                Modifier.draggableHandle()
                            else Modifier

                            Column {
                            if (TrackViewModePref.mode == TrackViewMode.COMPACT) {
                                TrackCompactItem(
                                    track = track,
                                    currentlyPlayingTrack = playerViewModel.uiCurrentTrack,
                                    index = index,
                                    isDownloading = isDownloading,
                                    isDownloaded = isDownloaded,
                                    downloadProgress = progress ?: 0,
                                    showLikeIndicator = playlistId != "likes",
                                    onClick = {
                                        val playQueue = if (playlistSearchQuery.isNotBlank()) {
                                            listOf(track) + rawTracks.filter { it.id != track.id }
                                        } else {
                                            tracksToDisplay.toList()
                                        }
                                        val playStartIndex = if (playlistSearchQuery.isNotBlank()) 0 else index
                                        playerViewModel.playPlaylist(playQueue, playStartIndex, playbackContext)
                                    },
                                    onOptionClick = {
                                        val contextId = if (isUserCreated || isDownloadedView) currentIdLong else null
                                        playerViewModel.showTrackOptions(track, contextId)
                                    },
                                    onAlbumClick = { onNavigate(it) },
                                    onArtistClick = playerViewModel::navigateToTrackArtist,
                                    showAlbum = !isAlbum,
                                    showDate = showDateColumn,
                                    dragHandleModifier = dragHandleModifier,
                                    isDragging = isDraggingThis,
                                    mixMode = isMixMode,
                                    mixBadge = mixBadge,
                                )
                            } else {
                                TrackTableItem(
                                    track = track,
                                    currentlyPlayingTrack = playerViewModel.uiCurrentTrack,
                                    index = index,
                                    isDownloading = isDownloading,
                                    isDownloaded = isDownloaded,
                                    downloadProgress = progress ?: 0,
                                    showVerifiedBadge = false,
                                    showLikeIndicator = playlistId != "likes",
                                    onClick = {
                                        val playQueue = if (playlistSearchQuery.isNotBlank()) {
                                            listOf(track) + rawTracks.filter { it.id != track.id }
                                        } else {
                                            tracksToDisplay.toList()
                                        }
                                        val playStartIndex = if (playlistSearchQuery.isNotBlank()) 0 else index
                                        playerViewModel.playPlaylist(playQueue, playStartIndex, playbackContext)
                                    },
                                    onOptionClick = {
                                        val contextId = if (isUserCreated || isDownloadedView) currentIdLong else null
                                        playerViewModel.showTrackOptions(track, contextId)
                                    },
                                    onAlbumClick = { onNavigate(it) },
                                    onArtistClick = playerViewModel::navigateToTrackArtist,
                                    showAlbum = !isAlbum,
                                    showDate = showDateColumn,
                                    useReleaseDate = useReleaseDate,
                                    dragHandleModifier = dragHandleModifier,
                                    isDragging = isDraggingThis,
                                    mixMode = isMixMode,
                                    mixBadge = mixBadge,
                                )
                            }
                            // The transition into the next row; clicking it opens the editor for that pair.
                            if (isMixMode && index < tracksToDisplay.lastIndex && !isDraggingThis) {
                                val nextTrack = tracksToDisplay[index + 1]
                                val plan = remember(track.id, nextTrack.id, mixPlansVersion) {
                                    com.alananasss.kittytune.audio.automix.TransitionStore.loadAny(playlistId, track.id, nextTrack.id, currentIdLong)
                                        ?: com.alananasss.kittytune.audio.automix.TransitionPlan()
                                }
                                MixTransitionConnector(plan = plan, onClick = { transitionEditor = track to nextTrack })
                            }
                            }
                        }
                    }
                    if (playlistId == "downloads" && downloadsFilter != DownloadsFilter.ALL && downloads.state == DownloadsState.CONTENT) {
                        item(key = "downloads_filtered") { DownloadsFilteredNote(downloadsFilter, nothing = false, onClear = { chooseDownloadsFilter(DownloadsFilter.ALL) }) }
                    }
                    if (isUserCreated && !isLocalPlaylist && !isAlbum && !isDownloadedView && currentIdLong > 0 &&
                        playlistSearchQuery.isBlank() && tracksToDisplay.isNotEmpty() && playerViewModel.currentUserId != 0L
                    ) {
                        item(key = "playlist_suggestions") {
                            PlaylistSuggestionsSection(
                                suggestions,
                                inPlaylist = rawTracks,
                                onPlay = { tracks, index -> playerViewModel.playPlaylist(tracks, index) },
                                onAdd = { track -> playerViewModel.addToPlaylist(currentIdLong, track, playlistTitle) },
                            )
                        }
                    }
                    if (isYoutubeRadio && youtubeRadioViewModel.isLoadingMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularWavyProgressIndicator()
                            }
                        }
                    }
                }
            }
        }

        // The transition editor for one connector. Save stores the plan under every route key the pair can be
        // played from; Cancel just closes it.
        transitionEditor?.let { (trackA, trackB) ->
            com.alananasss.kittytune.ui.player.mix.EditTransitionScreen(
                trackA = trackA,
                trackB = trackB,
                initialPlan = com.alananasss.kittytune.audio.automix.TransitionStore.loadAny(playlistId, trackA.id, trackB.id, currentIdLong)
                    ?: com.alananasss.kittytune.audio.automix.TransitionPlan(),
                playlistKey = playlistId,
                onSave = { savedPlan ->
                    com.alananasss.kittytune.audio.automix.TransitionStore.saveAll(playlistId, currentIdLong, trackA.id, trackB.id, savedPlan)
                    mixPlansVersion++
                    com.alananasss.kittytune.core.Toaster.show(str("transition_saved"))
                },
                onDismiss = { transitionEditor = null },
            )
        }

    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun PlaylistSquareCard(playlist: Playlist, onOptions: () -> Unit, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary), onClick = onOptions)
            .clickable { onClick() }
    ) {
        AsyncImage(
            model = playlist.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = playlist.title ?: str("generic_title"),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = pluralStr("playlist_num_tracks", playlist.trackCount ?: 0),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun TrackListItem(
    track: Track,
    currentlyPlayingTrack: Track? = null,
    index: Int,
    isDownloading: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Int,
    modifier: Modifier = Modifier,
    showVerifiedBadge: Boolean = true,
    /**
     * Off for the liked-tracks list, where every row is liked and the heart says nothing
     * (issue #33).
     */
    showLikeIndicator: Boolean = true,
    onClick: () -> Unit,
    onOptionClick: () -> Unit,
    onArtistClick: TrackArtistClick? = null
) {
    val isCurrent = currentlyPlayingTrack?.id == track.id
    val titleColor = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val titleWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold

    androidx.compose.material3.TextButton(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .padding(horizontal = 16.dp)
            .onClick(
                matcher = PointerMatcher.mouse(PointerButton.Secondary),
                onClick = onOptionClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth().height(64.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .alpha(if (isDownloading) 0.3f else 1f),
                    contentScale = ContentScale.Crop
                )
                if (isDownloading) {
                    CircularWavyProgressIndicator(
                        progress = { downloadProgress / 100f },
                        modifier = Modifier.size(28.dp),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.3f)
                    )
                }
                if (isCurrent && !isDownloading) {
                    Box(
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.GraphicEq, str("player_playing_now"), tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                    }
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = track.title ?: str("untitled_track"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = titleWeight,
                        color = titleColor,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (track.isGoPlus) {
                        Spacer(Modifier.width(6.dp))
                        com.alananasss.kittytune.ui.common.GoPlusBadge(compact = true)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isDownloaded && !isDownloading) {
                        Icon(Icons.Rounded.DownloadDone, str("btn_downloaded"), modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(4.dp))
                    }
                    ArtistLinkText(
                        track = track,
                        onArtistClick = onArtistClick,
                        // Truncates rather than pushing the markers after it off the row.
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (showVerifiedBadge && track.user?.verified == true) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                    }
                    com.alananasss.kittytune.ui.common.TrackRowSocialMarkers(track, showLikeIndicator)
                }
            }
        }
    }
}

@Composable
fun TrackTableHeaderRow(
    modifier: Modifier = Modifier,
    showAlbum: Boolean = true,
    showDate: Boolean = true,
    releaseDateMode: Boolean = false,
    showPlays: Boolean = false
) {
    var weightedWidthPx by remember { mutableStateOf(0f) }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = str("table_header_index"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(48.dp),
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Spacer(Modifier.width(16.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { weightedWidthPx = it.size.width.toFloat() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = str("table_header_title"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(TrackTableColumns.title),
                    maxLines = 1
                )
                if (showAlbum || showDate) {
                    ColumnDragHandle(divider = 0, weightedWidthPx = { weightedWidthPx }, albumVisible = showAlbum, dateVisible = showDate)
                }
                if (showAlbum) {
                    Text(
                        text = str("table_header_album"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(TrackTableColumns.album),
                        maxLines = 1
                    )
                    if (showDate) {
                        ColumnDragHandle(divider = 1, weightedWidthPx = { weightedWidthPx }, albumVisible = true, dateVisible = true)
                    }
                }
                if (showDate) {
                    val headerText = when {
                        releaseDateMode -> str("table_header_release_date")
                        else -> str("table_header_date_added")
                    }
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(TrackTableColumns.date),
                        maxLines = 1
                    )
                }
            }
            // The plays have a column of their own: they used to take the date's place, so an artist's songs showed
            // no date at all.
            if (showPlays) {
                Text(
                    text = str("table_header_plays"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = COLUMN_GAP).width(PLAYS_COLUMN_WIDTH),
                    textAlign = TextAlign.End,
                    maxLines = 1
                )
            }
            Box(modifier = Modifier.width(60.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

/** Spotify-style draggable column divider in the track table header. */
@Composable
private fun ColumnDragHandle(divider: Int, weightedWidthPx: () -> Float, albumVisible: Boolean, dateVisible: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val dragState = rememberDraggableState { deltaPx ->
        val w = weightedWidthPx()
        if (w > 0f) TrackTableColumns.drag(divider, deltaPx / w * TrackTableColumns.total(albumVisible, dateVisible), albumVisible, dateVisible)
    }
    Box(
        modifier = Modifier
            .width(COLUMN_GAP)
            .height(20.dp)
            .hoverable(interaction)
            .pointerHoverIcon(dev.nucleusframework.window.tao.TaoPointerIcons.ResizeEastWest)
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStopped = { TrackTableColumns.save() }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .width(if (hovered) 2.dp else 1.dp)
                .fillMaxHeight()
                .background(
                    if (hovered) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                )
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TrackTableItem(
    track: Track,
    currentlyPlayingTrack: Track? = null,
    index: Int,
    isDownloading: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Int,
    modifier: Modifier = Modifier,
    showVerifiedBadge: Boolean = true,
    /** Off for the liked-tracks list, where every row is liked (issue #33). */
    showLikeIndicator: Boolean = true,
    onClick: () -> Unit,
    onOptionClick: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: TrackArtistClick? = null,
    showAlbum: Boolean = true,
    showDate: Boolean = true,
    useReleaseDate: Boolean = false,
    showPlays: Boolean = false,
    onPlayCountClick: (() -> Unit)? = null,
    dragHandleModifier: Modifier = Modifier,
    isDragging: Boolean = false,
    /** Mix Mode adds a tempo/key column before the duration; [mixBadge] is null until the track is analysed. */
    mixMode: Boolean = false,
    mixBadge: MixBadgeUi? = null,
    /** Tighter left edge padding and larger rank numeral for artist track sections. */
    compactIndexLeading: Boolean = false,
) {
    val isCurrent = currentlyPlayingTrack?.id == track.id
    val titleColor = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val titleWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold

    val albumState by AlbumResolver.stateFor(track).collectAsState()
    LaunchedEffect(track.id, showAlbum) { if (showAlbum) AlbumResolver.requestResolve(track) }

    androidx.compose.material3.TextButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .padding(horizontal = if (compactIndexLeading) 8.dp else 16.dp)
            .background(
                if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
            .onClick(
                matcher = PointerMatcher.mouse(PointerButton.Secondary),
                onClick = onOptionClick
            )
    ) {
        Row(
            modifier = Modifier
                .padding(
                    start = if (compactIndexLeading) 8.dp else 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = 6.dp,
                )
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.width(if (compactIndexLeading) 28.dp else 48.dp), contentAlignment = Alignment.Center) {
                if (dragHandleModifier != Modifier) {
                    Icon(
                        Icons.Rounded.DragHandle,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp).then(dragHandleModifier).pointerHoverIcon(PointerIcon.Hand)
                    )
                } else if (isCurrent && !isDownloading) {
                    Icon(Icons.Rounded.GraphicEq, str("player_playing_now"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                } else {
                    Text(
                        text = (index + 1).toString(),
                        style = if (compactIndexLeading) {
                            MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            )
                        } else {
                            MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Visible
                    )
                }
            }
            Spacer(Modifier.width(if (compactIndexLeading) 12.dp else 16.dp))
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Row(modifier = Modifier.weight(TrackTableColumns.title), verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .alpha(if (isDownloading) 0.3f else 1f),
                        contentScale = ContentScale.Crop
                    )
                    if (isDownloading) {
                        CircularWavyProgressIndicator(
                            progress = { downloadProgress / 100f },
                            modifier = Modifier.size(24.dp),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.3f)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = track.title ?: str("untitled_track"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = titleWeight,
                            color = titleColor,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (track.isGoPlus) {
                            Spacer(Modifier.width(6.dp))
                            com.alananasss.kittytune.ui.common.GoPlusBadge(compact = true)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isDownloaded && !isDownloading) {
                            Icon(Icons.Rounded.DownloadDone, str("btn_downloaded"), modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                        }
                        ArtistLinkText(
                            track = track,
                            onArtistClick = onArtistClick,
                            // Truncates rather than pushing the markers after it off the row.
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (showVerifiedBadge && track.user?.verified == true) {
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                        }
                        com.alananasss.kittytune.ui.common.TrackRowSocialMarkers(track, showLikeIndicator)
                    }
                }
            }
            if (showAlbum) {
                Spacer(Modifier.width(COLUMN_GAP))
                Box(modifier = Modifier.weight(TrackTableColumns.album).padding(end = 8.dp), contentAlignment = Alignment.CenterStart) {
                // Catalog tracks know their album upfront: link it directly.
                val spotifyAlbumId = if (track.source == "spotify") track.publisherMetadata?.albumId?.takeIf { it.isNotBlank() } else null
                val spotifyAlbumTitle = track.publisherMetadata?.albumTitle
                when {
                    spotifyAlbumId != null -> {
                        AlbumHoverLink(
                            text = spotifyAlbumTitle ?: str("profile_tab_albums"),
                            onClick = { onAlbumClick("spotify:album:$spotifyAlbumId") }
                        )
                    }
                    else -> {
                val resolved = albumState as? AlbumResolver.AlbumUiState.Resolved
                if (resolved != null) {
                    val albumId = resolved.info.playlistId
                    if (albumId != null) {
                        AlbumHoverLink(
                            text = resolved.info.title,
                            onClick = { onAlbumClick(albumId.toString()) }
                        )
                    } else {
                        Text(
                            text = resolved.info.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                }
                }
                }
            }
            if (showDate) {
                Spacer(Modifier.width(COLUMN_GAP))
                // Resolved per visible row: Spotify omits the date from list payloads.
                val releaseDate = rememberReleaseDate(track)
                val dateStr = remember(track.likedAt, releaseDate, track.createdAt, useReleaseDate) {
                    track.likedAt?.let {
                        java.text.SimpleDateFormat("dd MMM yyyy", com.alananasss.kittytune.core.Strings.locale()).format(java.util.Date(it))
                    } ?: formatApiDate(if (useReleaseDate) (releaseDate ?: track.createdAt) else (track.createdAt ?: releaseDate))
                }
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(TrackTableColumns.date),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            }
            if (showPlays) {
                val playsCount = track.playbackCount
                val interaction = remember { MutableInteractionSource() }
                val hovered by interaction.collectIsHoveredAsState()
                val formattedPlays = remember(playsCount) {
                    playsCount?.takeIf { it > 0 }?.let { java.text.NumberFormat.getNumberInstance(com.alananasss.kittytune.core.Strings.locale()).format(it) }.orEmpty()
                }
                Text(
                    text = formattedPlays,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (hovered) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = if (hovered) TextDecoration.Underline else null,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .padding(start = COLUMN_GAP)
                        .width(PLAYS_COLUMN_WIDTH)
                        .hoverable(interaction)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(interactionSource = interaction, indication = null) {
                            onPlayCountClick?.invoke()
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val displayDurationMs = track.effectiveFullDurationMs ?: track.durationMs
            val durationStr = remember(displayDurationMs) {
                displayDurationMs?.let {
                    val totalSecs = it / 1000
                    val m = totalSecs / 60
                    val s = totalSecs % 60
                    String.format("%d:%02d", m, s)
                } ?: ""
            }
            if (mixMode) MixTrackMeta(badge = mixBadge)
            Text(
                text = durationStr,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(60.dp),
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
fun TrackCompactHeaderRow(
    modifier: Modifier = Modifier,
    showAlbum: Boolean = true,
    showDate: Boolean = true,
    releaseDateMode: Boolean = false
) {
    var weightedWidthPx by remember { mutableStateOf(0f) }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = str("table_header_index"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(48.dp),
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Spacer(Modifier.width(16.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { weightedWidthPx = it.size.width.toFloat() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = str("table_header_title"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(TrackCompactColumns.title),
                    maxLines = 1
                )
                CompactColumnDragHandle(divider = 0, weightedWidthPx = { weightedWidthPx }, albumVisible = showAlbum, dateVisible = showDate)
                Text(
                    text = str("table_header_artist"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(TrackCompactColumns.artist),
                    maxLines = 1
                )
                if (showAlbum || showDate) {
                    CompactColumnDragHandle(divider = 1, weightedWidthPx = { weightedWidthPx }, albumVisible = showAlbum, dateVisible = showDate)
                }
                if (showAlbum) {
                    Text(
                        text = str("table_header_album"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(TrackCompactColumns.album),
                        maxLines = 1
                    )
                    if (showDate) {
                        CompactColumnDragHandle(divider = 2, weightedWidthPx = { weightedWidthPx }, albumVisible = true, dateVisible = true)
                    }
                }
                if (showDate) {
                    Text(
                        text = str(if (releaseDateMode) "table_header_release_date" else "table_header_date_added"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(TrackCompactColumns.date),
                        maxLines = 1
                    )
                }
            }
            Box(modifier = Modifier.width(60.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

/** Draggable column divider in the compact table header; see [ColumnDragHandle]. */
@Composable
private fun CompactColumnDragHandle(divider: Int, weightedWidthPx: () -> Float, albumVisible: Boolean, dateVisible: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val dragState = rememberDraggableState { deltaPx ->
        val w = weightedWidthPx()
        if (w > 0f) TrackCompactColumns.drag(divider, deltaPx / w * TrackCompactColumns.total(albumVisible, dateVisible), albumVisible, dateVisible)
    }
    Box(
        modifier = Modifier
            .width(COLUMN_GAP)
            .height(20.dp)
            .hoverable(interaction)
            .pointerHoverIcon(dev.nucleusframework.window.tao.TaoPointerIcons.ResizeEastWest)
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStopped = { TrackCompactColumns.save() }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .width(if (hovered) 2.dp else 1.dp)
                .fillMaxHeight()
                .background(
                    if (hovered) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                )
        )
    }
}

/**
 * Spotify-style compact row: no artwork, artist in its own column, half the
 * height of [TrackTableItem]. Shares the [TrackCompactColumns] weights with
 * [TrackCompactHeaderRow] so header and rows stay aligned.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TrackCompactItem(
    track: Track,
    currentlyPlayingTrack: Track? = null,
    index: Int,
    isDownloading: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Int,
    modifier: Modifier = Modifier,
    /** Off for the liked-tracks list, where every row is liked (issue #33). */
    showLikeIndicator: Boolean = true,
    onClick: () -> Unit,
    onOptionClick: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: TrackArtistClick? = null,
    showAlbum: Boolean = true,
    showDate: Boolean = true,
    dragHandleModifier: Modifier = Modifier,
    isDragging: Boolean = false,
    /** Mix Mode adds a tempo/key column before the duration; [mixBadge] is null until the track is analysed. */
    mixMode: Boolean = false,
    mixBadge: MixBadgeUi? = null,
) {
    val isCurrent = currentlyPlayingTrack?.id == track.id
    val titleColor = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val titleWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium

    val albumState by AlbumResolver.stateFor(track).collectAsState()
    LaunchedEffect(track.id, showAlbum) { if (showAlbum) AlbumResolver.requestResolve(track) }

    androidx.compose.material3.TextButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .padding(horizontal = 16.dp)
            .background(
                if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
            .onClick(
                matcher = PointerMatcher.mouse(PointerButton.Secondary),
                onClick = onOptionClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp).fillMaxWidth().height(32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                when {
                    dragHandleModifier != Modifier -> Icon(
                        Icons.Rounded.DragHandle,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp).then(dragHandleModifier).pointerHoverIcon(PointerIcon.Hand)
                    )
                    isDownloading -> CircularWavyProgressIndicator(
                        progress = { downloadProgress / 100f },
                        modifier = Modifier.size(18.dp)
                    )
                    isCurrent -> Icon(Icons.Rounded.GraphicEq, str("player_playing_now"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    else -> Text(
                        text = (index + 1).toString(),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Visible
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Row(modifier = Modifier.weight(TrackCompactColumns.title), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = track.title ?: str("untitled_track"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = titleWeight,
                        color = titleColor,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (track.isGoPlus) {
                        Spacer(Modifier.width(6.dp))
                        com.alananasss.kittytune.ui.common.GoPlusBadge(compact = true)
                    }
                    if (isDownloaded && !isDownloading) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.DownloadDone, str("btn_downloaded"), modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    // In the compact table the artist has its own fixed column, so the markers ride
                    // at the end of the title cell instead of after the artist name.
                    com.alananasss.kittytune.ui.common.TrackRowSocialMarkers(track, showLikeIndicator)
                }
                Spacer(Modifier.width(COLUMN_GAP))
                Box(modifier = Modifier.weight(TrackCompactColumns.artist), contentAlignment = Alignment.CenterStart) {
                    ArtistLinkText(track = track, onArtistClick = onArtistClick)
                }
                if (showAlbum) {
                    Spacer(Modifier.width(COLUMN_GAP))
                    Box(modifier = Modifier.weight(TrackCompactColumns.album).padding(end = 8.dp), contentAlignment = Alignment.CenterStart) {
                        val spotifyAlbumId = if (track.source == "spotify") track.publisherMetadata?.albumId?.takeIf { it.isNotBlank() } else null
                        when {
                            spotifyAlbumId != null -> {
                                AlbumHoverLink(
                                    text = track.publisherMetadata?.albumTitle ?: str("profile_tab_albums"),
                                    onClick = { onAlbumClick("spotify:album:$spotifyAlbumId") }
                                )
                            }
                            else -> {
                        val resolved = albumState as? AlbumResolver.AlbumUiState.Resolved
                        if (resolved != null) {
                            val albumId = resolved.info.playlistId
                            if (albumId != null) {
                                AlbumHoverLink(
                                    text = resolved.info.title,
                                    onClick = { onAlbumClick(albumId.toString()) }
                                )
                            } else {
                                Text(
                                    text = resolved.info.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                            }
                        }
                    }
                }
                if (showDate) {
                    val releaseDate = rememberReleaseDate(track)
                    val dateStr = remember(track.likedAt, releaseDate, track.createdAt) {
                        track.likedAt?.let {
                            java.text.SimpleDateFormat("dd MMM yyyy", com.alananasss.kittytune.core.Strings.locale()).format(java.util.Date(it))
                        } ?: formatApiDate(releaseDate ?: track.createdAt)
                    }
                    Spacer(Modifier.width(COLUMN_GAP))
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(TrackCompactColumns.date),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            val displayDurationMs = track.effectiveFullDurationMs ?: track.durationMs
            val durationStr = remember(displayDurationMs) {
                displayDurationMs?.let {
                    val totalSecs = it / 1000
                    val m = totalSecs / 60
                    val s = totalSecs % 60
                    String.format("%d:%02d", m, s)
                } ?: ""
            }
            if (mixMode) MixTrackMeta(badge = mixBadge)
            Text(
                text = durationStr,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(60.dp),
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
fun EmptyPlaylistView(
    playlistId: String,
    isUserCreated: Boolean,
    isEmptySearch: Boolean = false,
    isPlaybackUnavailable: Boolean = false,
) {
    val (kaomoji, title, subtitle) = when {
        isEmptySearch -> Triple(str("empty_playlist_search_kaomoji"), str("empty_playlist_search_title"), str("empty_playlist_search_subtitle"))
        isPlaybackUnavailable -> Triple(str("empty_playlist_generic_kaomoji"), str("yearly_playback_playlist_404_title"), str("yearly_playback_playlist_404_desc"))
        playlistId == "downloads" -> Triple(str("empty_downloads_kaomoji"), str("empty_downloads_title"), str("empty_downloads_subtitle"))
        isUserCreated -> Triple(str("empty_user_playlist_kaomoji"), str("empty_user_playlist_title"), str("empty_user_playlist_subtitle"))
        else -> Triple(str("empty_playlist_generic_kaomoji"), str("empty_playlist_generic"), "")
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(48.dp))
        Text(
            text = kaomoji,
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
            modifier = Modifier.padding(bottom = 16.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (subtitle.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(48.dp))
    }
}

private fun getPlaylistTrackStableKey(index: Int, trackId: Long, trackList: List<Track>): String {
    var occurrence = 0
    val max = index.coerceAtMost(trackList.size)
    for (i in 0 until max) {
        if (trackList[i].id == trackId) occurrence++
    }
    return "${trackId}_dup$occurrence"
}

internal fun formatPlaylistTotalDuration(ms: Long): String {
    if (ms <= 0L) return ""
    val totalSeconds = (ms + 500) / 1000
    val totalMinutes = totalSeconds / 60
    val totalHours = totalMinutes / 60
    val totalDays = totalHours / 24

    return when {
        totalDays >= 365 -> {
            val years = totalDays / 365
            val remDays = totalDays % 365
            val months = remDays / 30
            val days = remDays % 30
            when {
                months > 0 -> if (years == 1L) str("playlist_duration_year_months", years, months) else str("playlist_duration_years_months", years, months)
                days > 0 -> if (years == 1L) str("playlist_duration_year_days", years, days) else str("playlist_duration_years_days", years, days)
                else -> if (years == 1L) str("playlist_duration_year", years) else str("playlist_duration_years", years)
            }
        }
        totalDays >= 30 -> {
            val months = totalDays / 30
            val days = totalDays % 30
            if (days > 0) {
                str("playlist_duration_months_days", months, days)
            } else {
                str("playlist_duration_months", months)
            }
        }
        totalDays >= 1 -> {
            val days = totalDays
            val hours = totalHours % 24
            if (hours > 0) {
                str("listening_stats_duration_days_hrs", days, hours)
            } else {
                str("playlist_duration_days", days)
            }
        }
        totalHours >= 1 -> {
            val hours = totalHours
            val minutes = totalMinutes % 60
            if (minutes > 0) {
                str("listening_stats_duration_hr_min", hours, minutes)
            } else {
                str("playlist_duration_hours", hours)
            }
        }
        totalMinutes >= 1 -> {
            str("listening_stats_duration_min", totalMinutes)
        }
        else -> {
            str("listening_stats_duration_sec", totalSeconds)
        }
    }
}

/** The top of a playlist's or album's menu: its sleeve, its name and what it is. */
@Composable
private fun PlaylistMenuHeader(cover: String?, title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = cover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** One of the four quick actions: a tonal tile with its icon over a short label. */
@Composable
private fun PlaylistMenuTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier,
    ) {
        Column(Modifier.padding(vertical = 12.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
        }
    }
}

/** A plain row of the menu: just its words. */
@Composable
private fun PlaylistMenuRow(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.bodyLarge,
        ) { content() }
    }
}

@Composable
internal fun PlaylistHeroFrame(
    cover: String?,
    defaultIcon: ImageVector?,
    isArtistView: Boolean,
    modifier: Modifier = Modifier,
    identityContent: @Composable (compactTitle: Boolean) -> Unit,
    actionsContent: @Composable FlowRowScope.() -> Unit,
    detailsContent: @Composable () -> Unit,
) {
    CoverHeroCard(cover = cover, modifier = modifier) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val availableWidth = maxWidth
            val isCompact = availableWidth < 500.dp
            val coverSize = when {
                availableWidth < 460.dp -> 124.dp
                availableWidth < 640.dp -> 156.dp
                else -> 176.dp
            }
            val outerPad = if (isCompact) 18.dp else 22.dp
            val coverShape = when {
                isArtistView -> MaterialShapes.Cookie12Sided.toShape()
                coverSize < 140.dp -> RoundedCornerShape(18.dp)
                else -> RoundedCornerShape(22.dp)
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(outerPad),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlaylistHeroArtwork(
                        cover = cover,
                        defaultIcon = defaultIcon,
                        isArtistView = isArtistView,
                        size = coverSize,
                        shape = coverShape,
                    )
                    Spacer(Modifier.width(if (isCompact) 16.dp else 22.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        identityContent(availableWidth < 600.dp)
                        Spacer(Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            content = actionsContent,
                        )
                    }
                }
                detailsContent()
            }
        }
    }
}

@Composable
private fun PlaylistHeroArtwork(
    cover: String?,
    defaultIcon: ImageVector?,
    isArtistView: Boolean,
    size: Dp,
    shape: Shape,
) {
    val scheme = MaterialTheme.colorScheme
    val fallbackTint = if (defaultIcon != null) scheme.primary else scheme.onSurfaceVariant
    val fallbackBg = if (defaultIcon != null) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh
    Box(
        modifier = Modifier
            .size(size)
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.22f),
                spotColor = Color.Black.copy(alpha = 0.28f),
            )
            .clip(shape)
            .background(fallbackBg)
            .border(1.5.dp, scheme.onSurface.copy(alpha = 0.12f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (!cover.isNullOrEmpty()) {
            AsyncImage(
                model = cover,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().viewableCover(cover),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                imageVector = defaultIcon ?: if (isArtistView) Icons.Rounded.Person else Icons.Default.MusicNote,
                contentDescription = null,
                modifier = Modifier.size((size.value * 0.42f).dp),
                tint = fallbackTint,
            )
        }
    }
}

/**
 * The header of a playlist or album as a Material 3 Expressive card (tester's list, 39): a tonal surface from a scheme
 * generated from the sleeve, with large rounded corners and margins so it touches neither the toolbar nor the panels
 * beside the page, and two of Material's shapes, crisp and large, spilling from its corner and cut by it, in the
 * scheme's container colours. It replaces a band of colour that began on a hard line under the toolbar. The colours
 * wash in once the sleeve's is known, cached by address so a page seen before has them at once.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CoverHeroCard(cover: String?, modifier: Modifier, content: @Composable () -> Unit) {
    val app = MaterialTheme.colorScheme
    val dark = 0.2126f * app.surface.red + 0.7152f * app.surface.green + 0.0722f * app.surface.blue < 0.5f
    var seed by remember(cover) { mutableStateOf<Color?>(null) }
    LaunchedEffect(cover) {
        seed = cover?.takeIf { it.isNotBlank() }?.let { url ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.alananasss.kittytune.ui.player.ArtworkPalette.dominantColorCached(url, preferLight = false)
            }
        }
    }
    val scheme = com.materialkolor.rememberDynamicColorScheme(
        seedColor = seed ?: app.primary,
        isDark = dark,
        isAmoled = false,
        style = com.materialkolor.PaletteStyle.Fidelity,
        specVersion = com.materialkolor.dynamiccolor.ColorSpec.SpecVersion.SPEC_2025,
        platform = com.materialkolor.scheme.DynamicScheme.Platform.PHONE,
    )
    val spec = androidx.compose.animation.core.tween<Color>(HERO_WASH_MS)
    // The card is the user's theme; only its shapes carry the sleeve, and only a sleeve with a colour of its own: a
    // black and white one made the whole card grey, out of keeping with the rest of the app.
    val colourful = seed?.let { chroma(it) >= MIN_SLEEVE_CHROMA } == true
    val container by androidx.compose.animation.animateColorAsState(app.surfaceContainerHigh, spec, label = "heroContainer")
    val big by androidx.compose.animation.animateColorAsState(
        if (colourful) androidx.compose.ui.graphics.lerp(app.primaryContainer, scheme.primaryContainer, 0.65f) else app.primaryContainer,
        spec,
        label = "heroShape",
    )
    val small by androidx.compose.animation.animateColorAsState(
        if (colourful) androidx.compose.ui.graphics.lerp(app.secondaryContainer, scheme.secondaryContainer, 0.65f) else app.secondaryContainer,
        spec,
        label = "heroShape2",
    )
    val cookie = androidx.compose.material3.MaterialShapes.Cookie9Sided.toPath()
    val sunny = androidx.compose.material3.MaterialShapes.Sunny.toPath()
    Box(modifier.clip(RoundedCornerShape(HERO_CORNER)).background(container)) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            fun place(path: androidx.compose.ui.graphics.Path, cx: Float, cy: Float, side: Float, degrees: Float): androidx.compose.ui.graphics.Path {
                val b = path.getBounds()
                val m = androidx.compose.ui.graphics.Matrix()
                m.translate(cx, cy)
                m.rotateZ(degrees)
                m.scale(side / b.width.coerceAtLeast(1e-3f), side / b.height.coerceAtLeast(1e-3f))
                m.translate(-b.center.x, -b.center.y)
                return androidx.compose.ui.graphics.Path().apply { addPath(path); transform(m) }
            }
            val h = size.height
            // Cap shape scale so taller metadata cards do not inflate the backdrop shapes behind text.
            val shapeScale = h.coerceAtMost(220.dp.toPx())
            drawPath(
                place(cookie, size.width - shapeScale * 0.16f, shapeScale * 0.14f, shapeScale * 1.15f, 12f),
                big.copy(alpha = 0.72f),
            )
            drawPath(
                place(sunny, size.width - shapeScale * 0.85f, h - shapeScale * 0.04f, shapeScale * 0.56f, -8f),
                small.copy(alpha = 0.55f),
            )
        }
        content()
    }
}

@Composable
private fun PlaylistHeroShimmer(
    isArtistView: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    ShimmerHost(modifier) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(HERO_CORNER))
                .background(scheme.surfaceContainerHigh),
        ) {
            val availableWidth = maxWidth
            val isCompact = availableWidth < 500.dp
            val coverSize = when {
                availableWidth < 460.dp -> 124.dp
                availableWidth < 640.dp -> 156.dp
                else -> 176.dp
            }
            val outerPad = if (isCompact) 18.dp else 22.dp
            val coverShape = when {
                isArtistView -> MaterialShapes.Cookie12Sided.toShape()
                coverSize < 140.dp -> RoundedCornerShape(18.dp)
                else -> RoundedCornerShape(22.dp)
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(outerPad),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShimmerBox(
                        modifier = Modifier.size(coverSize),
                        shape = coverShape,
                        tone = ShimmerTone.OnContainer,
                    )
                    Spacer(Modifier.width(if (isCompact) 16.dp else 22.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ShimmerLine(
                            Modifier.fillMaxWidth(0.58f).height(if (availableWidth < 600.dp) 26.dp else 34.dp),
                            tone = ShimmerTone.OnContainer,
                        )
                        ShimmerLine(
                            Modifier.width(148.dp).height(15.dp),
                            tone = ShimmerTone.Accent,
                        )
                        ShimmerLine(
                            Modifier.width(184.dp).height(13.dp),
                            tone = ShimmerTone.OnContainer,
                        )
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ShimmerConnectedButtons(height = 44.dp, leadingWidth = 104.dp, trailingWidth = 112.dp)
                            ShimmerCircle(size = 44.dp, tone = ShimmerTone.OnContainer)
                            ShimmerCircle(size = 44.dp, tone = ShimmerTone.OnContainer)
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ShimmerPill(width = 96.dp, height = 30.dp, tone = ShimmerTone.Container)
                    ShimmerPill(width = 108.dp, height = 30.dp, tone = ShimmerTone.Container)
                    ShimmerPill(width = 132.dp, height = 30.dp, tone = ShimmerTone.Container)
                }
            }
        }
    }
}

@Composable
private fun PlaylistTrackListShimmer(
    compact: Boolean,
    showAlbum: Boolean,
    showDate: Boolean,
) {
    val columnGap = 16.dp
    ShimmerHost(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ShimmerBox(
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    tone = ShimmerTone.Container,
                )
                ShimmerPill(width = 116.dp, height = 40.dp)
                ShimmerCircle(size = 40.dp)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                    ShimmerLine(Modifier.width(12.dp).height(10.dp))
                }
                Spacer(Modifier.width(16.dp))
                Box(Modifier.weight(TrackTableColumns.title)) {
                    ShimmerLine(Modifier.width(46.dp).height(10.dp))
                }
                if (showAlbum) {
                    Spacer(Modifier.width(columnGap))
                    Box(Modifier.weight(TrackTableColumns.album)) {
                        ShimmerLine(Modifier.width(52.dp).height(10.dp))
                    }
                }
                if (showDate) {
                    Spacer(Modifier.width(columnGap))
                    Box(Modifier.weight(TrackTableColumns.date)) {
                        ShimmerLine(Modifier.width(68.dp).height(10.dp))
                    }
                }
                Spacer(Modifier.width(columnGap))
                Box(Modifier.width(60.dp), contentAlignment = Alignment.CenterEnd) {
                    ShimmerLine(Modifier.width(24.dp).height(10.dp))
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 24.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            repeat(10) { idx ->
                if (compact) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .padding(horizontal = 32.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                            ShimmerLine(Modifier.width(16.dp).height(11.dp))
                        }
                        Spacer(Modifier.width(16.dp))
                        Box(Modifier.weight(TrackTableColumns.title)) {
                            ShimmerLine(Modifier.fillMaxWidth(shimmerTitleFraction(idx)).height(12.dp))
                        }
                        if (showAlbum) {
                            Spacer(Modifier.width(columnGap))
                            Box(Modifier.weight(TrackTableColumns.album)) {
                                ShimmerLine(Modifier.fillMaxWidth(shimmerSubtitleFraction(idx + 1)).height(11.dp))
                            }
                        }
                        if (showDate) {
                            Spacer(Modifier.width(columnGap))
                            Box(Modifier.weight(TrackTableColumns.date)) {
                                ShimmerLine(Modifier.width(64.dp).height(11.dp))
                            }
                        }
                        Spacer(Modifier.width(columnGap))
                        Box(Modifier.width(60.dp), contentAlignment = Alignment.CenterEnd) {
                            ShimmerLine(Modifier.width(34.dp).height(11.dp))
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 32.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                            ShimmerLine(Modifier.width(18.dp).height(12.dp))
                        }
                        Spacer(Modifier.width(16.dp))
                        Row(
                            modifier = Modifier.weight(TrackTableColumns.title),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ShimmerBox(
                                modifier = Modifier.size(40.dp),
                                shape = RoundedCornerShape(4.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ShimmerLine(Modifier.fillMaxWidth(shimmerTitleFraction(idx)).height(13.dp))
                                ShimmerLine(Modifier.fillMaxWidth(shimmerSubtitleFraction(idx)).height(10.dp))
                            }
                        }
                        if (showAlbum) {
                            Spacer(Modifier.width(columnGap))
                            Box(Modifier.weight(TrackTableColumns.album)) {
                                ShimmerLine(Modifier.fillMaxWidth(shimmerSubtitleFraction(idx + 2)).height(11.dp))
                            }
                        }
                        if (showDate) {
                            Spacer(Modifier.width(columnGap))
                            Box(Modifier.weight(TrackTableColumns.date)) {
                                ShimmerLine(Modifier.width(68.dp).height(11.dp))
                            }
                        }
                        Spacer(Modifier.width(columnGap))
                        Box(Modifier.width(60.dp), contentAlignment = Alignment.CenterEnd) {
                            ShimmerLine(Modifier.width(34.dp).height(11.dp))
                        }
                    }
                }
            }
        }
    }
}

private val HERO_CORNER = 32.dp

/** Below this the sleeve is taken for black and white, and the card keeps to the theme's own colours. */
private const val MIN_SLEEVE_CHROMA = 0.12f

private fun chroma(color: Color): Float = maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)
private const val HERO_WASH_MS = 450
