package com.alananasss.kittytune.ui.main

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.History

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment

import com.alananasss.kittytune.utils.SoundCloudLocalizationUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import androidx.compose.material3.toShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.alananasss.kittytune.data.local.HistoryItem
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.BlockManager
import com.alananasss.kittytune.data.HistoryRepository
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.home.ChartsViewModel
import com.alananasss.kittytune.ui.home.HomeViewModel
import com.alananasss.kittytune.ui.player.PlayerViewModel
import java.util.Calendar

/**
 * The home page (issue #66).
 *
 * It was a grid of nine recently played things, a mix card and SoundCloud's own shelves, and two days of steady
 * listening used none of it but the statistics. It leads with My Wave now, one press for music picked for this
 * listener that keeps going and learns; then what was playing lately as one scrolling row instead of a grid that
 * lost a row whenever the side panel opened; the statistics; the country's chart; new songs from the artists
 * already liked; and SoundCloud's shelves last. The mix card is off unless it is switched on: My Wave does that
 * job, and a second card for it at the foot of the page only repeated it (round 2, item 10.1).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HomeFeed(
    vm: HomeViewModel,
    chartsViewModel: ChartsViewModel,
    playerViewModel: PlayerViewModel,
    navController: NavController,
) {
    val history by vm.historyFlow.collectAsState(initial = emptyList())
    val online by com.alananasss.kittytune.core.NetworkMonitor.isOnline.collectAsState()
    val prefs = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
    val showHomeYourMix by prefs.showHomeYourMixFlow().collectAsState(initial = prefs.getShowHomeYourMix())
    val showHomeListeningStats by prefs.showHomeListeningStatsFlow().collectAsState(initial = prefs.getShowHomeListeningStats())
    val showHomeMyWave by prefs.showHomeMyWaveFlow().collectAsState(initial = prefs.getShowHomeMyWave())
    val showHomeCharts by prefs.showHomeChartsFlow().collectAsState(initial = prefs.getShowHomeCharts())
    val layoutConfig by prefs.homeLayoutConfigFlow().collectAsState(initial = prefs.getHomeLayoutConfig())

    val homeClips by com.alananasss.kittytune.data.artist.ArtistClips.homeClips.collectAsState()
    val likes by com.alananasss.kittytune.data.LikeRepository.likedTracks.collectAsState()
    // Content filtering (issue #41): collected so shelves recompose when a block lands;
    // the guards below read the matching BlockManager checks.
    val blockedTrackIds by BlockManager.blockedTrackIdsFlow.collectAsState()
    val blockedArtistIds by BlockManager.blockedArtistIdsFlow.collectAsState()

    val clipArtists = remember(likes) { com.alananasss.kittytune.data.artist.ArtistClips.homeClipArtists(likes) }
    LaunchedEffect(clipArtists) {
        com.alananasss.kittytune.data.artist.ArtistClips.loadHomeClips(likes)
    }

    val contextHistory = remember(history) {
        history.filter { it.id != "playlist:0" && !it.title.equals("history", ignoreCase = true) }
            .distinctBy { it.id }
    }
    // SoundCloud's "get back in" grid goes up beside the greeting, as on their app; everything else is a shelf.
    val shortcuts = vm.homeSections.firstOrNull { it.layout == com.alananasss.kittytune.ui.home.HomeLayout.SHORTCUTS }
    val shelves = remember(vm.homeSections.toList()) {
        vm.homeSections.filter { it.layout != com.alananasss.kittytune.ui.home.HomeLayout.SHORTCUTS }
    }
    // This app's own song shelves alternate between a row of covers and a wall of rows (see HomeShelf).
    // The same for its station shelves, counted apart.
    val variants = remember(shelves) {
        val counters = HashMap<com.alananasss.kittytune.ui.home.SectionType, Int>()
        shelves.associate { s ->
            s.key to if (s.layout == null) {
                val n = counters[s.type] ?: 0
                counters[s.type] = n + 1
                n
            } else 0
        }
    }

    val hasUpload = com.alananasss.kittytune.ui.studio.hasLatestUpload(playerViewModel)

    val orderedEntries = remember(
        layoutConfig,
        showHomeMyWave,
        showHomeListeningStats,
        showHomeCharts,
        showHomeYourMix,
        contextHistory.isNotEmpty(),
        hasUpload,
        homeClips.isNotEmpty(),
        vm.artistReleases.isNotEmpty(),
        shelves,
    ) {
        val defaults = buildList {
            if (showHomeMyWave) add(DesktopFeedEntry.BuiltIn(com.alananasss.kittytune.data.local.HomeBuiltInSection.MY_WAVE))
            if (contextHistory.isNotEmpty() && com.alananasss.kittytune.data.local.HomeBuiltInSection.CONTINUE.key !in layoutConfig.hidden) {
                add(DesktopFeedEntry.BuiltIn(com.alananasss.kittytune.data.local.HomeBuiltInSection.CONTINUE))
            }
            if (hasUpload && com.alananasss.kittytune.data.local.HomeBuiltInSection.LATEST_UPLOAD.key !in layoutConfig.hidden) add(DesktopFeedEntry.BuiltIn(com.alananasss.kittytune.data.local.HomeBuiltInSection.LATEST_UPLOAD))
            if (showHomeListeningStats) add(DesktopFeedEntry.BuiltIn(com.alananasss.kittytune.data.local.HomeBuiltInSection.LISTENING_STATS))
            if (showHomeCharts) add(DesktopFeedEntry.BuiltIn(com.alananasss.kittytune.data.local.HomeBuiltInSection.CHARTS))
            if (homeClips.isNotEmpty() && com.alananasss.kittytune.data.local.HomeBuiltInSection.HOME_CLIPS.key !in layoutConfig.hidden) {
                add(DesktopFeedEntry.BuiltIn(com.alananasss.kittytune.data.local.HomeBuiltInSection.HOME_CLIPS))
            }
            if (vm.artistReleases.isNotEmpty() && com.alananasss.kittytune.data.local.HomeBuiltInSection.FROM_ARTISTS.key !in layoutConfig.hidden) {
                add(DesktopFeedEntry.BuiltIn(com.alananasss.kittytune.data.local.HomeBuiltInSection.FROM_ARTISTS))
            }
            if (showHomeYourMix) add(DesktopFeedEntry.BuiltIn(com.alananasss.kittytune.data.local.HomeBuiltInSection.YOUR_MIX))
            shelves.forEachIndexed { idx, section ->
                val canonical = com.alananasss.kittytune.data.local.canonicalHomeSectionKey(section.urn, section.id, section.title)
                val isSc = com.alananasss.kittytune.data.local.isSoundCloudDynamicKey(canonical) || section.layout != null
                if (canonical !in layoutConfig.hidden && (!isSc || layoutConfig.showSoundCloudShelves)) {
                    add(DesktopFeedEntry.Shelf(section, idx, canonical, isSc))
                }
            }
        }
        com.alananasss.kittytune.data.local.HomeLayoutResolver.resolveOrder(
            defaults = defaults,
            keyOf = { it.canonicalKey },
            isSoundCloudOf = { it.isSoundCloud },
            config = layoutConfig,
        )
    }

    val sectionSpacing = if (layoutConfig.density == com.alananasss.kittytune.data.local.HomeFeedDensity.COMPACT) 18.dp else 30.dp

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 0.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(sectionSpacing),
    ) {
        item(key = "greeting") {
            HomeHeroBanner(
                user = vm.userProfile,
                shortcuts = shortcuts,
                playerViewModel = playerViewModel,
                onCustomize = { navController.navigate("home_design") },
            )
            Spacer(Modifier.height(if (layoutConfig.density == com.alananasss.kittytune.data.local.HomeFeedDensity.COMPACT) 8.dp else 12.dp))
        }

        if (!online) {
            item(key = "offline_backup") { OfflineShelf(playerViewModel) { navController.navigate("playlist_detail/downloads") } }
        }

        orderedEntries.forEach { entry ->
            when (entry) {
                is DesktopFeedEntry.BuiltIn -> when (entry.section) {
                    com.alananasss.kittytune.data.local.HomeBuiltInSection.MY_WAVE -> {
                        if (showHomeMyWave) {
                            item(key = "my_wave") { MyWaveCard(playerViewModel, Modifier.padding(horizontal = HOME_PADDING)) }
                        }
                    }
                    com.alananasss.kittytune.data.local.HomeBuiltInSection.CONTINUE -> {
                        item(key = "continue") {
                            ShelfHeader(
                                str("home_continue"),
                                null,
                                Icons.Rounded.History,
                                shelfAccent(2),
                                showBadge = layoutConfig.showSectionBadges,
                            )
                            ContinueGrid(contextHistory.take(CONTINUE_COUNT), playerViewModel)
                        }
                    }
                    com.alananasss.kittytune.data.local.HomeBuiltInSection.LATEST_UPLOAD -> {
                        item(key = "latest_upload") {
                            ShelfHeader(
                                str("studio_latest_upload"),
                                null,
                                Icons.Rounded.CloudUpload,
                                shelfAccent(1),
                                onSeeAll = { navController.navigate("studio_tracks/all") },
                                showBadge = layoutConfig.showSectionBadges,
                            )
                            Box(Modifier.padding(horizontal = HOME_PADDING)) {
                                com.alananasss.kittytune.ui.studio.StudioRoute(playerViewModel, null, navController::navigate) { studio, links ->
                                    com.alananasss.kittytune.ui.studio.LatestUpload(studio, links)
                                }
                            }
                        }
                    }
                    com.alananasss.kittytune.data.local.HomeBuiltInSection.LISTENING_STATS -> {
                        if (showHomeListeningStats) {
                            item(key = "stats") { Box(Modifier.padding(horizontal = HOME_PADDING)) { ListeningStatsCard(navController, playerViewModel) } }
                        }
                    }
                    com.alananasss.kittytune.data.local.HomeBuiltInSection.CHARTS -> {
                        if (showHomeCharts) {
                            item(key = "chart") {
                                com.alananasss.kittytune.ui.home.HomeChartSection(
                                    viewModel = chartsViewModel,
                                    playerViewModel = playerViewModel,
                                    onOpenCharts = { navController.navigate("charts") },
                                )
                            }
                        }
                    }
                    com.alananasss.kittytune.data.local.HomeBuiltInSection.HOME_CLIPS -> {
                        item(key = "clips") {
                            com.alananasss.kittytune.ui.profile.HomeClipsShelf(
                                playerViewModel = playerViewModel,
                                clips = homeClips,
                                onSeeAll = { navController.navigate("home_clips") },
                            )
                        }
                    }
                    com.alananasss.kittytune.data.local.HomeBuiltInSection.FROM_ARTISTS -> {
                        item(key = "from_artists") {
                            com.alananasss.kittytune.ui.home.FromYourArtistsSection(
                                releases = vm.artistReleases,
                                playerViewModel = playerViewModel,
                                onSeeAll = { navController.navigate("artist_releases") },
                            )
                        }
                    }
                    com.alananasss.kittytune.data.local.HomeBuiltInSection.YOUR_MIX -> {
                        if (showHomeYourMix) {
                            item(key = "mix") { Box(Modifier.padding(horizontal = HOME_PADDING)) { StartMixingCard(playerViewModel) } }
                        }
                    }
                }
                is DesktopFeedEntry.Shelf -> {
                    val section = entry.section
                    val index = entry.shelfIndex
                    item(key = "shelf:${section.key}#$index") {
                        // Content filtering (issue #41) drops blocked songs and artists, and their notes with them.
                        val visible = remember(section, blockedTrackIds, blockedArtistIds) {
                            val keep = section.content.map { item ->
                                when (item) {
                                    is Track -> !BlockManager.isBlocked(item)
                                    is User -> !BlockManager.isArtistBlocked(item.id)
                                    else -> true
                                }
                            }
                            if (keep.all { it }) section else section.copy(
                                content = section.content.filterIndexed { i, _ -> keep[i] },
                                notes = section.notes?.filterIndexed { i, _ -> keep.getOrElse(i) { true } },
                            )
                        }
                        if (visible.content.isNotEmpty()) {
                            Box(Modifier.shelfEntrance(section.key, index)) {
                                HomeShelf(
                                    section = visible,
                                    index = index,
                                    variant = variants[section.key] ?: 0,
                                    vm = vm,
                                    playerViewModel = playerViewModel,
                                    showSubtitles = layoutConfig.showSubtitles,
                                    showSectionBadges = layoutConfig.showSectionBadges,
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "customize_footer") {
            HomeCustomizeCard(
                onClick = { navController.navigate("home_design") },
                modifier = Modifier.padding(horizontal = HOME_PADDING).padding(top = 8.dp),
            )
        }
    }
}

private sealed interface DesktopFeedEntry {
    val canonicalKey: String
    val isSoundCloud: Boolean

    data class BuiltIn(val section: com.alananasss.kittytune.data.local.HomeBuiltInSection) : DesktopFeedEntry {
        override val canonicalKey: String get() = section.key
        override val isSoundCloud: Boolean get() = false
    }

    data class Shelf(
        val section: com.alananasss.kittytune.ui.home.HomeSection,
        val shelfIndex: Int,
        override val canonicalKey: String,
        override val isSoundCloud: Boolean,
    ) : DesktopFeedEntry
}

/** A shelf's title and, under it, what it is, both inset like the page. */
@Composable
private fun HomeShelfTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(horizontal = HOME_PADDING).padding(bottom = 12.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (!subtitle.isNullOrBlank()) {
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "Good evening", by the hour and in the app's language. */
@Composable
private fun homeGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> str("home_greeting_morning")
        in 12..17 -> str("home_greeting_afternoon")
        else -> str("home_greeting_evening")
    }
}

/** One recently played thing: a playlist, an artist, a station or a track, opened the way it was played. */
@Composable
private fun HistoryEntryTile(
    entry: com.alananasss.kittytune.data.local.HistoryItem,
    playerViewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
) {
    val isLikes = HistoryRepository.isLikesEntry(entry.id, entry.title, entry.numericId)
    val isDownloads = entry.id == "downloads" || entry.numericId == -2L || entry.id == "pin_downloads" ||
            entry.title.equals(str("lib_downloads"), ignoreCase = true) ||
            entry.title.equals(str("history_title_downloads"), ignoreCase = true) ||
            entry.title.equals("Downloads", ignoreCase = true)
    val isLocalFiles = entry.id == "local_files" || entry.id == "pin_local" ||
            entry.title.equals(str("lib_local_media"), ignoreCase = true)

    QuickTile(
        title = entry.title,
        imageUrl = if (isLikes || isDownloads || isLocalFiles) null else entry.imageUrl,
        isLikes = isLikes,
        isDownloads = isDownloads,
        isLocalFiles = isLocalFiles,
        modifier = modifier,
        // Right-click on tile = playlist/track options sheet.
        onRightClick = when {
            entry.id.startsWith("playlist:") -> {
                {
                    playerViewModel.showPlaylistOptions(
                        Playlist(
                            id = entry.numericId,
                            title = entry.title,
                            artworkUrl = entry.imageUrl,
                            calculatedArtworkUrl = null,
                            trackCount = null,
                            user = null,
                            tracks = null,
                        )
                    )
                }
            }
            entry.type == "TRACK" || entry.id.startsWith("track:") -> {
                {
                    playerViewModel.showTrackOptions(
                        Track(
                            id = entry.numericId,
                            title = entry.title,
                            artworkUrl = entry.imageUrl,
                            durationMs = null,
                            user = User(0, entry.subtitle ?: "", null),
                            source = entry.source,
                            permalinkUrl = entry.originalUrl
                        )
                    )
                }
            }
            else -> null
        },
    ) {
        openHistoryEntry(entry, playerViewModel)
    }
}

/** What pressing a history entry does: plays a song, or opens the album, playlist, station or profile it stands for. */
private fun openHistoryEntry(entry: com.alananasss.kittytune.data.local.HistoryItem, playerViewModel: PlayerViewModel) {
    if (entry.type == "TRACK" || entry.id.startsWith("track:")) {
        val trackToPlay = Track(
            id = entry.numericId,
            title = entry.title,
            artworkUrl = entry.imageUrl,
            durationMs = null,
            user = User(0, entry.subtitle ?: "", null),
            source = entry.source,
            permalinkUrl = entry.originalUrl
        )
        playerViewModel.playPlaylist(listOf(trackToPlay), 0)
    } else {
        playerViewModel.navigateToPlaylistId = when {
            entry.id.startsWith("playlist:") -> entry.numericId.toString()
            entry.id.startsWith("spotify_artist:") -> entry.id
            entry.id.startsWith("spotify_radio:") -> entry.id
            entry.id.startsWith("spotify:") -> entry.id
            entry.type == "STATION" && entry.id.contains("spotify") -> {
                val clean = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(entry.id)
                "spotify_radio:$clean"
            }
            entry.type == "PROFILE" -> {
                val clean = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(entry.id)
                if (clean.isNotBlank() && clean != "0" && (entry.id.contains("spotify") || clean.length == 22)) {
                    "spotify_artist:$clean"
                } else if (entry.id == "profile:0" || entry.numericId == 0L) {
                    if (entry.title.isNotBlank()) {
                        "profile:${entry.title}"
                    } else {
                        entry.id
                    }
                } else {
                    entry.id
                }
            }
            else -> entry.id
        }
    }
}

private val HOME_PADDING = 20.dp
private val CONTINUE_TILE_WIDTH = 270.dp
private const val CONTINUE_COUNT = 16

/**
 * "Continue listening" as one row that scrolls sideways: a cover, the name, and what kind of thing it is under it. A row of
 * square tiles could not say a track from an album from a playlist, and two columns of these made the page long.
 */
@Composable
private fun ContinueGrid(entries: List<com.alananasss.kittytune.data.local.HistoryItem>, playerViewModel: PlayerViewModel) {
    com.alananasss.kittytune.ui.common.ScrollableLazyRow(
        contentPadding = PaddingValues(horizontal = HOME_PADDING),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        fadeColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        items(entries, key = { it.id }) { entry ->
            ContinueRow(entry, playerViewModel, Modifier.width(CONTINUE_TILE_WIDTH))
        }
    }
}

@Composable
private fun ContinueRow(
    entry: com.alananasss.kittytune.data.local.HistoryItem,
    playerViewModel: PlayerViewModel,
    modifier: Modifier,
) {
    val isTrack = entry.type == "TRACK" || entry.id.startsWith("track:")
    val isArtist = entry.type == "PROFILE" || entry.id.startsWith("profile:") || entry.id.startsWith("spotify_artist:")
    val isStation = entry.type == "STATION"
    // Collections have no cover of their own; they get the icon they have in the library.
    val collectionIcon = when {
        entry.id == "likes" || entry.numericId == -1L || entry.id == "pin_likes" -> Icons.Rounded.Favorite
        entry.id == "downloads" || entry.numericId == -2L || entry.id == "pin_downloads" -> Icons.Rounded.Download
        entry.id == "local_files" || entry.id == "pin_local" -> Icons.Rounded.FolderOpen
        else -> null
    }
    val kind = when {
        isTrack -> str("release_kind_track")
        isArtist -> str("lib_artists")
        isStation -> str("lib_stations")
        collectionIcon != null -> str("lib_playlists")
        else -> str("lib_playlists")
    }
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { openHistoryEntry(entry, playerViewModel) },
    ) {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            if (collectionIcon != null) {
                Box(Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(collectionIcon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            } else {
                AsyncImage(
                    model = entry.imageUrl,
                    contentDescription = null,
                    contentScale = if (isArtist) ContentScale.Crop else ContentScale.Crop,
                    modifier = Modifier.size(64.dp).background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.Center) {
                Text(entry.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    kind,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
