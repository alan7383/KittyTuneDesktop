@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)
package com.alananasss.kittytune.ui.profile

import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material3.IconButtonDefaults

import androidx.compose.material3.ButtonDefaults

import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import com.alananasss.kittytune.ui.utils.fadedHorizontalEdges
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import com.alananasss.kittytune.ui.common.horizontalMouseSwipe
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import coil3.PlatformContext
import com.alananasss.kittytune.data.cover.AppleMusicArtistBackgroundProvider
import com.alananasss.kittytune.ui.player.cover.CanvasVideo
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.domain.Comment
import com.alananasss.kittytune.domain.CountryCatalog
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.ProfileSocialLink
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.ui.common.GroupedTrackRowShimmer
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerCircle
import com.alananasss.kittytune.ui.common.ShimmerConnectedButtons
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerPill
import com.alananasss.kittytune.ui.common.ShimmerShape
import com.alananasss.kittytune.ui.common.ShimmerShelfHeader
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.SquareCardShimmer
import com.alananasss.kittytune.ui.common.shimmerGroupShape
import com.alananasss.kittytune.ui.common.shimmerSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerTitleFraction
import com.alananasss.kittytune.ui.common.rememberFilteredArtists
import com.alananasss.kittytune.ui.common.rememberFilteredTracks
import com.alananasss.kittytune.ui.common.viewableCover
import com.alananasss.kittytune.ui.common.TrackListItemShimmer
import com.alananasss.kittytune.ui.library.TrackListItem
import com.alananasss.kittytune.ui.player.PlaybackContext
import com.alananasss.kittytune.ui.player.PlayerViewModel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.regex.Pattern

@Composable
fun ProfileScreen(
    userId: String,
    onBackClick: () -> Unit,
    playerViewModel: PlayerViewModel,
    onNavigate: (String) -> Unit = {},
) {
    val profileViewModel: ProfileViewModel = viewModel(key = "profile_$userId") { ProfileViewModel(AppInstance.application) }
    val downloadProgress by DownloadManager.downloadProgress.collectAsState()
    val listState = rememberLazyListState()
    var expandedSection by remember { mutableStateOf<String?>(null) }
    var showEditSheet by remember { mutableStateOf(false) }
    var userListDialogType by remember { mutableStateOf<String?>(null) }
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(profileViewModel, playerViewModel) {
        profileViewModel.onUserUpdated = { updated ->
            if (updated.id == playerViewModel.currentUserId || playerViewModel.currentUserId == 0L) {
                playerViewModel.currentUser = updated
                playerViewModel.currentUserId = updated.id
            }
        }
    }

    LaunchedEffect(userId) {
        // String dispatcher routes SoundCloud ids as before and Spotify
        // artists (base62 ids / spotify_artist: prefixes) to the catalog.
        profileViewModel.loadProfile(userId)
    }

    LaunchedEffect(userId) {
        ProfileViewModel.refreshTrigger.collect { targetUserId ->
            val id = userId.toLongOrNull()
            if (id != null && (targetUserId == 0L || targetUserId == id)) {
                profileViewModel.loadProfile(id, forceReload = true)
            }
        }
    }

    val user = profileViewModel.user
    // Another artist's page, as opposed to the listener's own profile, which keeps its own header and sections.
    val isArtistPage = user != null && !profileViewModel.isCurrentUser
    var showAbout by remember { mutableStateOf(false) }
    val artistMixes = if (user != null && isArtistPage) rememberArtistMixes(user, profileViewModel) else emptyList()
    // Content filtering (issue #41): every rendered track/artist list below reads
    // these, so blocked tracks — and tracks of blocked artists — stay hidden and
    // the playback queues built from the same lists skip them too.
    val popularTracks = rememberFilteredTracks(profileViewModel.popularTracks)
    val allTracks = rememberFilteredTracks(profileViewModel.allTracks)
    val likedTracks = rememberFilteredTracks(profileViewModel.likedTracks)
    val repostedTracks = rememberFilteredTracks(profileViewModel.repostedTracks)
    val similarArtists = rememberFilteredArtists(profileViewModel.similarArtists)

    val artistText = str("generic_artist")
    val artistPlaybackContext = remember(user, artistText) {
        user?.let {
            // Route playback history back to the right catalog: Spotify
            // artists must not be recorded as SoundCloud profiles.
            val navId = it.profileNavId
            PlaybackContext(
                displayText = "$artistText • ${it.username}",
                navigationId = navId,
                imageUrl = it.avatarUrl,
                artistName = it.username,
                isVerified = it.verified
            )
        }
    }

    val artistPresets = remember(
        user?.id,
        user?.username,
        profileViewModel.isCurrentUser
    ) {
        if (user == null || profileViewModel.isCurrentUser) emptyList<ArtistPresetItem>()
        else {
            val artistName = user.username ?: str("generic_artist")
            val presets = mutableListOf<ArtistPresetItem>()

            // 1. Radio preset (always immediate)
            presets.add(
                ArtistPresetItem(
                    id = "preset_radio",
                    title = str("artist_preset_radio", artistName),
                    subtitle = str("artist_preset_radio_sub"),
                    badgeLabel = "RADIO",
                    icon = Icons.Rounded.Radio,
                    fallbackGradient = listOf(Color(0xFF2E1065), Color(0xFF4C1D95), Color(0xFF6D28D9)),
                    artworkProvider = { user.avatarUrl },
                    onClick = {
                        if (profileViewModel.isSpotifyProfile) {
                            val spotifyId = user.permalink ?: user.urn?.removePrefix("spotify:artist:") ?: ""
                            val cleanId = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(spotifyId)
                            if (cleanId.isNotBlank()) onNavigate("spotify_radio:$cleanId")
                        } else {
                            onNavigate("station_artist:${user.id}")
                        }
                    }
                )
            )

            // 2. Essentials preset (always immediate, uses #1 popular track artwork)
            presets.add(
                ArtistPresetItem(
                    id = "preset_essentials",
                    title = str("artist_preset_essentials"),
                    subtitle = str("artist_preset_essentials_sub"),
                    badgeLabel = "ESSENTIALS",
                    icon = Icons.Rounded.LocalFireDepartment,
                    fallbackGradient = listOf(Color(0xFF431407), Color(0xFF9A3412), Color(0xFFC2410C)),
                    artworkProvider = { profileViewModel.popularTracks.firstOrNull()?.fullResArtwork ?: user.avatarUrl },
                    onClick = {
                        val tracks = if (profileViewModel.popularTracks.isNotEmpty()) {
                            profileViewModel.popularTracks.toList()
                        } else if (profileViewModel.allTracks.isNotEmpty()) {
                            profileViewModel.allTracks.take(10).toList()
                        } else {
                            emptyList()
                        }
                        if (tracks.isNotEmpty()) {
                            playerViewModel.playPlaylist(tracks, 0, context = artistPlaybackContext)
                        } else {
                            if (profileViewModel.isSpotifyProfile) {
                                val spotifyId = user.permalink ?: user.urn?.removePrefix("spotify:artist:") ?: ""
                                val cleanId = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(spotifyId)
                                if (cleanId.isNotBlank()) onNavigate("spotify_radio:$cleanId")
                            } else {
                                onNavigate("station_artist:${user.id}")
                            }
                        }
                    }
                )
            )

            // 3. Artist Mix preset (always immediate, uses 2nd track artwork)
            presets.add(
                ArtistPresetItem(
                    id = "preset_mix",
                    title = str("artist_preset_mix", artistName),
                    subtitle = str("artist_preset_mix_sub"),
                    badgeLabel = "MIX",
                    icon = Icons.Rounded.AutoAwesome,
                    fallbackGradient = listOf(Color(0xFF022C22), Color(0xFF065F46), Color(0xFF0D9488)),
                    artworkProvider = { profileViewModel.popularTracks.getOrNull(1)?.fullResArtwork ?: profileViewModel.allTracks.getOrNull(1)?.fullResArtwork ?: user.avatarUrl },
                    onClick = {
                        val tracks = (profileViewModel.popularTracks + profileViewModel.allTracks + profileViewModel.likedTracks)
                            .distinctBy { it.id }
                            .shuffled()
                        if (tracks.isNotEmpty()) {
                            playerViewModel.playPlaylist(tracks, 0, context = artistPlaybackContext)
                        } else {
                            if (profileViewModel.isSpotifyProfile) {
                                val cleanId = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(user.permalink ?: user.urn ?: "")
                                if (cleanId.isNotBlank()) onNavigate("spotify_radio:$cleanId")
                            } else {
                                onNavigate("station_artist:${user.id}")
                            }
                        }
                    }
                )
            )

            // 4. Discovery & Deep Cuts preset (always immediate, uses deep track artwork)
            presets.add(
                ArtistPresetItem(
                    id = "preset_discovery",
                    title = str("artist_preset_discovery"),
                    subtitle = str("artist_preset_discovery_sub"),
                    badgeLabel = "DEEP CUTS",
                    icon = Icons.Rounded.Explore,
                    fallbackGradient = listOf(Color(0xFF0F172A), Color(0xFF1E3A8A), Color(0xFF2563EB)),
                    artworkProvider = { profileViewModel.allTracks.getOrNull(5)?.fullResArtwork ?: profileViewModel.popularTracks.getOrNull(2)?.fullResArtwork ?: user.avatarUrl },
                    onClick = {
                        val pool = if (profileViewModel.allTracks.size > 5) {
                            profileViewModel.allTracks.drop(5) + profileViewModel.repostedTracks
                        } else if (profileViewModel.repostedTracks.isNotEmpty()) {
                            profileViewModel.repostedTracks.toList()
                        } else if (profileViewModel.allTracks.isNotEmpty()) {
                            profileViewModel.allTracks.shuffled()
                        } else {
                            profileViewModel.popularTracks.shuffled()
                        }
                        val tracks = pool.distinctBy { it.id }.shuffled()
                        if (tracks.isNotEmpty()) {
                            playerViewModel.playPlaylist(tracks, 0, context = artistPlaybackContext)
                        } else {
                            if (profileViewModel.isSpotifyProfile) {
                                val cleanId = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(user.permalink ?: user.urn ?: "")
                                if (cleanId.isNotBlank()) onNavigate("spotify_radio:$cleanId")
                            } else {
                                onNavigate("station_artist:${user.id}")
                            }
                        }
                    }
                )
            )

            // 5. Complete Discography preset (always immediate, uses album artwork)
            presets.add(
                ArtistPresetItem(
                    id = "preset_discography",
                    title = str("artist_preset_discography"),
                    subtitle = str("artist_preset_discography_sub"),
                    badgeLabel = "ALL RELEASES",
                    icon = Icons.Rounded.LibraryMusic,
                    fallbackGradient = listOf(Color(0xFF0F172A), Color(0xFF334155), Color(0xFF475569)),
                    artworkProvider = { profileViewModel.albums.firstOrNull()?.fullResArtwork ?: profileViewModel.popularReleases.firstOrNull()?.fullResArtwork ?: profileViewModel.popularTracks.getOrNull(3)?.fullResArtwork ?: user.avatarUrl },
                    onClick = {
                        val allArtistTracks = (profileViewModel.allTracks + profileViewModel.popularTracks).distinctBy { it.id }
                        if (allArtistTracks.isNotEmpty()) {
                            playerViewModel.playPlaylist(allArtistTracks, 0, context = artistPlaybackContext)
                        } else if (!profileViewModel.isSpotifyProfile) {
                            onNavigate("profile_collection:${user.id}:tracks")
                        } else {
                            val spotifyId = user.permalink ?: user.urn?.removePrefix("spotify:artist:") ?: ""
                            val cleanId = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(spotifyId)
                            if (cleanId.isNotBlank()) onNavigate("spotify_radio:$cleanId")
                            else onNavigate("station_artist:${user.id}")
                        }
                    }
                )
            )

            presets
        }
    }

    val prefs = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
    val animatedProfilesEnabled by prefs.getAnimatedArtistProfilesFlow()
        .collectAsState(initial = prefs.getAnimatedArtistProfilesEnabled())

    val artistVideoUrl by produceState<String?>(initialValue = null, key1 = user?.username, key2 = animatedProfilesEnabled) {
        if (!animatedProfilesEnabled || user?.username.isNullOrBlank() || profileViewModel.isCurrentUser) {
            value = null
        } else {
            value = AppleMusicArtistBackgroundProvider.getByArtistName(user.username)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (profileViewModel.isLoading && user == null) {
            ProfileScreenShimmer(onBackClick)
        } else if (user != null) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 32.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    if (isArtistPage) {
                        ArtistHero(
                            user = user,
                            profileViewModel = profileViewModel,
                            playerViewModel = playerViewModel,
                            artistContext = artistPlaybackContext,
                            onNavigate = onNavigate,
                            onAbout = { showAbout = true },
                        )
                    } else if (profileViewModel.isCurrentUser && !profileViewModel.isSpotifyProfile) {
                        OwnProfileHero(
                            user = user,
                            profileViewModel = profileViewModel,
                            playerViewModel = playerViewModel,
                            onEdit = { showEditSheet = true },
                            onNavigate = onNavigate,
                            onFollowers = { userListDialogType = "followers" },
                            onFollowings = { userListDialogType = "followings" },
                            onAbout = { showAbout = true },
                        )
                    } else {
                        ModernProfileHeader(
                            user = user,
                            isCurrentUser = profileViewModel.isCurrentUser,
                            onEditClick = { showEditSheet = true },
                            playerViewModel = playerViewModel,
                            onNavigate = onNavigate,
                            profileViewModel = profileViewModel,
                            artistContext = artistPlaybackContext,
                            onFollowersClick = { userListDialogType = "followers" },
                            onFollowingClick = { userListDialogType = "followings" },
                            hasMotionVideo = !artistVideoUrl.isNullOrBlank(),
                            artistVideoUrl = artistVideoUrl
                        )
                    }
                }

                if (isArtistPage) {
                    artistPageBody(
                        user = user,
                        profileViewModel = profileViewModel,
                        playerViewModel = playerViewModel,
                        context = artistPlaybackContext,
                        popularTracks = popularTracks,
                        allTracks = allTracks,
                        repostedTracks = repostedTracks,
                        similarArtists = similarArtists,
                        artistMixes = artistMixes,
                        onNavigate = onNavigate,
                    )
                } else if (profileViewModel.isCurrentUser && !profileViewModel.isSpotifyProfile) {
                    ownProfileBody(
                        user = user,
                        profileViewModel = profileViewModel,
                        playerViewModel = playerViewModel,
                        context = artistPlaybackContext,
                        allTracks = allTracks,
                        likedTracks = likedTracks,
                        repostedTracks = repostedTracks,
                        onNavigate = onNavigate,
                    )
                } else {
                // bio section
                if (!isArtistPage && !user.description.isNullOrBlank()) {
                    item {
                        Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                            Text(
                                text = str("profile_about"),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(8.dp))
                            ExpandableDescription(
                                text = user.description,
                                onUrlClick = { url -> uriHandler.openUri(url) },
                                onMentionClick = { username ->
                                    playerViewModel.resolveAndNavigateToArtist(username.removePrefix("@"))
                                }
                            )
                        }
                    }
                }

                if (!isArtistPage && popularTracks.isNotEmpty()) {
                    item { ProfileSectionTitle(title = str("profile_tab_popular"), showMore = popularTracks.size > 5, onMoreClick = { onNavigate("profile_collection:${user.id}:popular") }) }
                    itemsIndexed(popularTracks.take(5)) { index, track ->
                        ProfileTrackItem(track, index, playerViewModel, downloadProgress, popularTracks, artistPlaybackContext, showPlays = true, showDate = false)
                    }
                }

                if (allTracks.isNotEmpty()) {
                    item {
                        if (isArtistPage) {
                            ArtistSectionTitle(
                                str("profile_tab_tracks"),
                                onOpen = { onNavigate("profile_collection:${user.id}:tracks") },
                                modifier = Modifier.padding(top = 16.dp)
                            )
                        } else {
                            ProfileSectionTitle(
                                title = str("profile_latest_tracks"),
                                showMore = true,
                                onMoreClick = { onNavigate("profile_collection:${user.id}:tracks") }
                            )
                        }
                    }
                    val tracksToShow = if (isArtistPage) allTracks.take(8) else allTracks.take(5)
                    itemsIndexed(tracksToShow) { index, track ->
                        ProfileTrackItem(track, index, playerViewModel, downloadProgress, allTracks, artistPlaybackContext, showPlays = true, showDate = true)
                    }
                }

                if (profileViewModel.popularReleases.isNotEmpty()) {
                    item {
                        ProfileHorizontalCarouselRow(
                            title = str("spotify_popular_releases"),
                            items = profileViewModel.popularReleases
                        ) { playlist ->
                            ProfileSquareCard(playlist, isAlbumStyle = true) { onNavigate(if (playlist.urn?.contains("spotify") == true) playlist.urn!! else playlist.id.toString()) }
                        }
                    }
                }

                if (profileViewModel.albums.isNotEmpty()) {
                    item {
                        ProfileHorizontalCarouselRow(
                            title = str("profile_tab_albums"),
                            items = profileViewModel.albums,
                            showMore = profileViewModel.isSpotifyProfile && profileViewModel.hasMoreDiscography(),
                            onMoreClick = { profileViewModel.loadMoreDiscography() },
                            onTitleClick = if (isArtistPage) ({ onNavigate("profile_collection:${user.id}:albums") }) else null,
                        ) { playlist ->
                            ProfileSquareCard(playlist, isAlbumStyle = true) { onNavigate(if (playlist.urn?.contains("spotify") == true) playlist.urn!! else playlist.id.toString()) }
                        }
                    }
                }

                if (profileViewModel.singles.isNotEmpty()) {
                    item {
                        ProfileHorizontalCarouselRow(
                            title = str("spotify_singles_eps"),
                            items = profileViewModel.singles,
                            showMore = profileViewModel.isSpotifyProfile && profileViewModel.hasMoreDiscography(),
                            onMoreClick = { profileViewModel.loadMoreDiscography() },
                            onTitleClick = if (isArtistPage) ({ onNavigate("profile_collection:${user.id}:singles") }) else null,
                        ) { playlist ->
                            ProfileSquareCard(playlist, isAlbumStyle = true) { onNavigate(if (playlist.urn?.contains("spotify") == true) playlist.urn!! else playlist.id.toString()) }
                        }
                    }
                }

                if (profileViewModel.compilations.isNotEmpty()) {
                    item {
                        ProfileHorizontalCarouselRow(
                            title = str("spotify_compilations"),
                            items = profileViewModel.compilations,
                            showMore = profileViewModel.isSpotifyProfile && profileViewModel.hasMoreDiscography(),
                            onMoreClick = { profileViewModel.loadMoreDiscography() },
                            onTitleClick = if (isArtistPage) ({ onNavigate("profile_collection:${user.id}:compilations") }) else null,
                        ) { playlist ->
                            ProfileSquareCard(playlist, isAlbumStyle = true) { onNavigate(if (playlist.urn?.contains("spotify") == true) playlist.urn!! else playlist.id.toString()) }
                        }
                    }
                }

                if (isArtistPage && artistMixes.isNotEmpty()) {
                    item {
                        Column {
                            ArtistSectionTitle(str("artist_mixes_title"), onOpen = null)
                            com.alananasss.kittytune.ui.common.ScrollableLazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                items(artistMixes.size) { index ->
                                    ArtistMixCard(artistMixes[index], accentIndex = index) { tracks ->
                                        playerViewModel.playPlaylist(tracks, 0, artistPlaybackContext, respectShuffle = false)
                                    }
                                }
                            }
                        }
                    }
                } else if (artistPresets.isNotEmpty()) {
                    item {
                        ProfileHorizontalCarouselRow(
                            title = str("artist_presets_title"),
                            items = artistPresets
                        ) { preset ->
                            ArtistPresetCard(preset)
                        }
                    }
                }

                if (isArtistPage) {
                    item(key = "artist_clips") {
                        val artistName = user.username.orEmpty()
                        ArtistClipsSection(
                            artistName = artistName,
                            playerViewModel = playerViewModel,
                            onSeeAll = { onNavigate("artist_clips:$artistName") },
                            owner = user,
                            profileViewModel = profileViewModel,
                        )
                    }
                }

                if (profileViewModel.appearsOn.isNotEmpty()) {
                    item {
                        ProfileHorizontalCarouselRow(
                            title = str("spotify_appears_on"),
                            items = profileViewModel.appearsOn
                        ) { playlist ->
                            ProfileSquareCard(playlist, isAlbumStyle = true) { onNavigate(if (playlist.urn?.contains("spotify") == true) playlist.urn!! else playlist.id.toString()) }
                        }
                    }
                }

                if (profileViewModel.discoveredOn.isNotEmpty()) {
                    item {
                        ProfileHorizontalCarouselRow(
                            title = str("spotify_discovered_on"),
                            items = profileViewModel.discoveredOn
                        ) { playlist ->
                            ProfileSquareCard(playlist) { onNavigate(if (playlist.urn?.contains("spotify") == true) playlist.urn!! else playlist.id.toString()) }
                        }
                    }
                }

                if (!isArtistPage && profileViewModel.playlists.isNotEmpty()) {
                    item {
                        val name = user.username ?: str("generic_artist")
                        ProfileHorizontalCarouselRow(
                            title = str("profile_playlists_by_user", name),
                            items = profileViewModel.playlists
                        ) { playlist ->
                            ProfileSquareCard(playlist) { onNavigate(playlist.id.toString()) }
                        }
                    }
                }

                if (!isArtistPage && likedTracks.isNotEmpty()) {
                    item {
                        val name = user.username ?: str("generic_artist")
                        ProfileSectionTitle(title = str("profile_likes_by_user", name), showMore = true, onMoreClick = { onNavigate("profile_collection:${user.id}:likes") })
                    }
                    itemsIndexed(likedTracks.take(3)) { index, track ->
                        ProfileTrackItem(track, index, playerViewModel, downloadProgress, likedTracks, null, showPlays = false, showDate = true)
                    }
                }

                if (!isArtistPage && repostedTracks.isNotEmpty()) {
                    item {
                        ProfileSectionTitle(title = str("profile_tab_reposts"), showMore = true, onMoreClick = { onNavigate("profile_collection:${user.id}:reposts") })
                    }
                    itemsIndexed(repostedTracks.take(5)) { index, track ->
                        ProfileTrackItem(track, index, playerViewModel, downloadProgress, repostedTracks, null, showPlays = false, showDate = true)
                    }
                }

                if (!isArtistPage && profileViewModel.userComments.isNotEmpty()) {
                    item {
                        ProfileSectionTitle(
                            title = str("profile_tab_comments"),
                            showMore = profileViewModel.userComments.size > 3,
                            onMoreClick = { onNavigate("profile_collection:${user.id}:comments") }
                        )
                    }
                    itemsIndexed(profileViewModel.userComments.take(3)) { _, comment ->
                        UserCommentItem(
                            comment = comment,
                            onTrackClick = {
                                comment.track?.let { track ->
                                    if (comment.trackTimestamp != null && comment.trackTimestamp > 0) {
                                        playerViewModel.playTrackAtPosition(track, comment.trackTimestamp)
                                    } else {
                                        playerViewModel.playPlaylist(listOf(track), 0)
                                    }
                                }
                            }
                        )
                    }
                }

                if (similarArtists.isNotEmpty()) {
                    item { Spacer(Modifier.height(24.dp)) }
                    item {
                        ProfileHorizontalCarouselRow(
                            title = str("profile_similar_artists"),
                            // The biggest neighbours first: the order SoundCloud gave read as random (issue #66).
                            items = similarArtists.sortedByDescending { it.followersCount }
                        ) { artist ->
                            ArtistCircle(artist) { onNavigate(artist.profileNavId) }
                        }
                    }
                }

                // What an artist has made of the platform besides their music (their playlists, what they liked and
                // reposted, what they commented) is rarely what somebody opened their page for: a row of buttons
                // at the foot, not five reposted songs of other people between their music and the artists like them.
                if (isArtistPage) {
                    val entries = listOfNotNull(
                        (if (user.trackCount > 0) user.trackCount else profileViewModel.allTracks.size).takeIf { it > 0 }?.let { ArtistMoreEntry(Icons.Rounded.MusicNote, str("profile_tab_tracks"), it, "tracks") },
                        (if (user.playlistCount > 0) user.playlistCount else profileViewModel.playlists.size).takeIf { it > 0 }?.let { ArtistMoreEntry(Icons.Rounded.QueueMusic, str("artist_more_playlists"), it, "playlists") },
                        (if (user.likesCount > 0) user.likesCount else profileViewModel.likedTracks.size).takeIf { it > 0 }?.let { ArtistMoreEntry(Icons.Rounded.FavoriteBorder, str("profile_tab_likes"), it, "likes") },
                        profileViewModel.repostedTracks.size.takeIf { it > 0 }?.let { ArtistMoreEntry(Icons.Rounded.Repeat, str("profile_tab_reposts"), it, "reposts") },
                        profileViewModel.userComments.size.takeIf { it > 0 }?.let { ArtistMoreEntry(Icons.AutoMirrored.Rounded.Comment, str("profile_tab_comments"), it, "comments") },
                    )
                    if (entries.isNotEmpty()) {
                        item(key = "artist_more") {
                            ArtistMoreRow(entries) { section -> onNavigate("profile_collection:${user.id}:$section") }
                        }
                    }
                }
                }
            }

            // dynamic app bar
            val showBarBackground by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 300 } }
            val barColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
                selected = showBarBackground,
                selectedColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                unselectedColor = Color.Transparent,
                label = "bar",
            )
            val contentColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
                selected = showBarBackground,
                selectedColor = MaterialTheme.colorScheme.onSurface,
                unselectedColor = Color.White,
                label = "content",
            )

            val isArtistSaved by DownloadManager.isArtistSavedFlow(user.id).collectAsState(initial = null)

            CenterAlignedTopAppBar(
                title = {
                    AnimatedVisibility(visible = showBarBackground, enter = fadeIn(), exit = fadeOut()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(user.username ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                             if (user.verified) {
                                 Spacer(Modifier.width(4.dp))
                                 Icon(Icons.Rounded.Verified, null, tint = if (profileViewModel.isSpotifyProfile) Color(0xFF1DB954) else MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                             }
                        }
                    }
                },
                actions = {
                    if (profileViewModel.isCurrentUser) {
                        AnimatedVisibility(visible = showBarBackground, enter = fadeIn(), exit = fadeOut()) {
                            IconButton(shapes = IconButtonDefaults.shapes(), onClick = { showEditSheet = true }) {
                                Icon(Icons.Outlined.Edit, str("profile_edit"), tint = contentColor)
                            }
                        }
                    } else if (showBarBackground && profileViewModel.canFollowArtist) {
                        IconButton(shapes = IconButtonDefaults.shapes(), onClick = { DownloadManager.toggleSaveArtist(user) },
                            colors = IconButtonDefaults.iconButtonColors(containerColor = if (showBarBackground) Color.Transparent else Color.Black.copy(alpha = 0.3f), contentColor = if (isArtistSaved != null) MaterialTheme.colorScheme.primary else contentColor)
                        ) {
                            Icon(if (isArtistSaved != null) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, str("btn_follow"))
                        }
                    }

                    var showShare by remember { mutableStateOf(false) }
                    if (showShare) ArtistShareDialog(rememberArtistShareCard(user, profileViewModel), onDismiss = { showShare = false }, canMessage = com.alananasss.kittytune.data.messages.messagingAvailable(playerViewModel.currentUserId))
                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = { showShare = true },
                        colors = IconButtonDefaults.iconButtonColors(containerColor = if (showBarBackground) Color.Transparent else Color.Black.copy(alpha = 0.3f), contentColor = contentColor)
                    ) {
                        Icon(Icons.Outlined.Share, str("btn_share"))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = barColor, titleContentColor = MaterialTheme.colorScheme.onSurface, actionIconContentColor = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.align(Alignment.TopCenter).zIndex(1f)
            )

            if (showAbout) {
                ArtistAboutDialog(
                    user = user,
                    onDismiss = { showAbout = false },
                    playerViewModel = playerViewModel,
                    socialLinks = profileViewModel.socialMediaLinks.toList(),
                    supportLink = profileViewModel.supportLink,
                    ownTrackTitles = profileViewModel.ownTrackTitles,
                    trustedProfile = profileViewModel.isExternalProfile,
                )
            }

            if (showEditSheet) {
                EditProfileDialog(
                    user = user,
                    profileViewModel = profileViewModel,
                    onDismiss = { showEditSheet = false },
                )
            }

            userListDialogType?.let { type ->
                UserListDialog(
                    userId = user.id,
                    type = type,
                    onDismiss = { userListDialogType = null },
                    onUserClick = { targetUserId ->
                        userListDialogType = null
                        playerViewModel.navigateToArtist(targetUserId)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreenShimmer(onBackClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    val bannerHeight = 300.dp
    val avatarSize = 164.dp
    val avatarRing = 7.dp
    val avatarOverlap = 92.dp
    Box(modifier = Modifier.fillMaxSize()) {
        ShimmerHost(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
                userScrollEnabled = false,
            ) {
                item(key = "artist_hero_shimmer") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ARTIST_GUTTER),
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = avatarOverlap)
                                    .height(bannerHeight),
                                shape = RoundedCornerShape(32.dp),
                                tone = ShimmerTone.Container,
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 20.dp, end = 20.dp),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(avatarSize)
                                        .clip(cookie)
                                        .background(scheme.background),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ShimmerShape(
                                        shape = cookie,
                                        modifier = Modifier.size(avatarSize - avatarRing * 2),
                                        tone = ShimmerTone.Accent,
                                    )
                                }
                                Spacer(Modifier.width(20.dp))
                                Column(
                                    modifier = Modifier.padding(bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ShimmerLine(Modifier.width(108.dp).height(13.dp), tone = ShimmerTone.Accent)
                                    ShimmerLine(Modifier.width(280.dp).height(40.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ShimmerPill(width = 112.dp, height = 32.dp)
                            ShimmerPill(width = 98.dp, height = 32.dp)
                            ShimmerPill(width = 124.dp, height = 32.dp)
                            ShimmerPill(width = 88.dp, height = 32.dp)
                        }
                        Spacer(Modifier.height(12.dp))
                        ShimmerLine(Modifier.fillMaxWidth(0.56f).height(14.dp))
                        Spacer(Modifier.height(18.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ShimmerConnectedButtons(height = 56.dp)
                            ShimmerPill(width = 116.dp, height = 56.dp)
                            ShimmerPill(width = 104.dp, height = 56.dp)
                            ShimmerCircle(size = 56.dp)
                            ShimmerCircle(size = 56.dp)
                        }
                    }
                }
                item(key = "artist_body_shimmer") {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ARTIST_GUTTER),
                    ) {
                        val popularTracks: @Composable (Modifier) -> Unit = { m ->
                            Column(m, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                ShimmerShelfHeader(badgeIndex = 0, titleWidth = 156.dp, showAction = true)
                                Column(verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
                                    repeat(5) { idx ->
                                        GroupedTrackRowShimmer(index = idx, count = 5)
                                    }
                                }
                            }
                        }
                        val releases: @Composable (Modifier) -> Unit = { m ->
                            Column(m, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                ShimmerShelfHeader(badgeIndex = 1, titleWidth = 164.dp, showAction = true)
                                Column(verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
                                    repeat(2) { idx ->
                                        Surface(
                                            shape = shimmerGroupShape(idx, 2, outer = 22.dp, inner = 6.dp),
                                            color = scheme.surfaceContainer,
                                            modifier = Modifier.fillMaxWidth().height(100.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize().padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                ShimmerBox(
                                                    modifier = Modifier.size(80.dp),
                                                    shape = RoundedCornerShape(14.dp),
                                                    tone = ShimmerTone.OnContainer,
                                                )
                                                Spacer(Modifier.width(14.dp))
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    ShimmerLine(
                                                        Modifier.fillMaxWidth(shimmerTitleFraction(idx)).height(15.dp),
                                                        tone = ShimmerTone.OnContainer,
                                                    )
                                                    ShimmerLine(
                                                        Modifier.fillMaxWidth(shimmerSubtitleFraction(idx)).height(11.dp),
                                                        tone = ShimmerTone.OnContainer,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (maxWidth >= 980.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                popularTracks(Modifier.weight(1.45f))
                                releases(Modifier.weight(1f))
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(28.dp)) {
                                popularTracks(Modifier.fillMaxWidth())
                                releases(Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
                item(key = "artist_shelf_shimmer") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        ShimmerShelfHeader(
                            modifier = Modifier.padding(horizontal = ARTIST_GUTTER),
                            badgeIndex = 3,
                            titleWidth = 172.dp,
                            showAction = true,
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = ARTIST_GUTTER),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            userScrollEnabled = false,
                        ) {
                            items(6) { idx ->
                                SquareCardShimmer(width = 172.dp, cornerRadius = 18.dp, index = idx)
                            }
                        }
                    }
                }
            }
        }
        CenterAlignedTopAppBar(
            title = {},
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f)
        )
    }
}

@Composable
fun ArtistAvatar(modifier: Modifier = Modifier, avatarUrl: String?) {
    val isDefault = remember(avatarUrl) { avatarUrl.isDefaultAvatar() }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (!isDefault && !avatarUrl.isNullOrEmpty()) {
            AsyncImage(
                model = avatarUrl.getHighResAvatarUrl() ?: avatarUrl,
                contentDescription = str("profile_avatar"),
                contentScale = ContentScale.Crop,
                error = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                fallback = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                modifier = Modifier.fillMaxSize()
            )
        } else {
            androidx.compose.foundation.Image(
                painter = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
                contentDescription = str("profile_avatar"),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun ModernProfileHeader(
    user: User,
    isCurrentUser: Boolean,
    onEditClick: () -> Unit,
    playerViewModel: PlayerViewModel,
    onNavigate: (String) -> Unit,
    profileViewModel: ProfileViewModel,
    artistContext: PlaybackContext?,
    onFollowersClick: () -> Unit = {},
    onFollowingClick: () -> Unit = {},
    hasMotionVideo: Boolean = false,
    artistVideoUrl: String? = null,
) {
    val bgModel = if (user.bannerUrl != null) user.bannerUrl else if (!user.avatarUrl.isDefaultAvatar()) user.avatarUrl else null
    val showVideo = hasMotionVideo && !artistVideoUrl.isNullOrBlank()

    Box(modifier = Modifier.fillMaxWidth().height(if (isCurrentUser) 560.dp else 420.dp).clipToBounds()) {
        if (bgModel != null || showVideo) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (bgModel != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(PlatformContext.INSTANCE)
                            .data(bgModel)
                            .size(Size(128, 128))
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(if (showVideo) 20.dp else 32.dp)
                            .alpha(0.6f)
                    )
                }
                if (showVideo && !artistVideoUrl.isNullOrBlank()) {
                    CanvasVideo(
                        canvasUrl = artistVideoUrl,
                        isPlaying = playerViewModel.uiIsPlaying,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    if (showVideo) Color.Transparent else MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
                                    MaterialTheme.colorScheme.background.copy(alpha = if (showVideo) 0.7f else 1f),
                                    MaterialTheme.colorScheme.background
                                ),
                                startY = 0f
                            )
                        )
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp).padding(bottom = 24.dp).widthIn(max = 620.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box {
                Surface(shape = CircleShape, shadowElevation = 12.dp, color = Color.Transparent, modifier = Modifier.size(140.dp)) {
                    val coverUrl = if (!user.avatarUrl.isDefaultAvatar()) user.avatarUrl.getHighResAvatarUrl() else null
                    ArtistAvatar(avatarUrl = user.avatarUrl, modifier = Modifier.fillMaxSize().viewableCover(coverUrl))
                }
                if (isCurrentUser) {
                    Surface(
                        onClick = onEditClick,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = (-4).dp)
                    ) {
                        Icon(Icons.Outlined.Edit, str("profile_edit"), tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(8.dp).size(20.dp))
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(text = user.username ?: str("unknown_artist"), style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onBackground)
                if (user.verified) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Rounded.Verified,
                        null,
                        tint = if (profileViewModel.isSpotifyProfile) Color(0xFF1DB954) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            val formattedLocation = remember(user.city, user.countryCode, user.country) {
                CountryCatalog.formatLocation(
                    city = user.city,
                    countryCode = user.countryCode,
                    countryName = user.country,
                    displayLocale = com.alananasss.kittytune.core.Strings.locale(),
                )
            }
            if (!formattedLocation.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.LocationOn, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(text = formattedLocation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(8.dp))
            if (profileViewModel.isSpotifyProfile) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    val count = user.followersCount
                    if (count > 0) {
                        Text(
                            text = str(
                                "spotify_monthly_listeners",
                                NumberFormat.getNumberInstance(Locale.US).format(count)
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val rank = profileViewModel.spotifyArtist?.worldRank
                    if (rank != null) {
                        Text(text = " • ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                        Text(
                            text = str("spotify_world_rank", rank),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Text(
                        text = "${NumberFormat.getNumberInstance(Locale.US).format(user.followersCount)} ${str("profile_followers")}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { onFollowersClick() }.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    Text(text = " • ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                    Text(
                        text = "${NumberFormat.getNumberInstance(Locale.US).format(user.followingsCount)} ${str("profile_followings")}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { onFollowingClick() }.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    Text(text = " • ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                    Text(text = "${NumberFormat.getNumberInstance(Locale.US).format(user.trackCount)} ${str("profile_tracks")}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(32.dp))

            if (profileViewModel.isSpotifyProfile) {
                // Catalog artist: shuffle the top tracks and open the Spotify radio.
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(
                        onClick = {
                            if (profileViewModel.popularTracks.isNotEmpty()) {
                                playerViewModel.playPlaylistShuffled(
                                    tracks = profileViewModel.popularTracks.toList(),
                                    context = artistContext
                                )
                            }
                        },
                        modifier = Modifier.weight(1f).height(56.dp),
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                    ) {
                        Icon(Icons.Default.Shuffle, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                        Text(str("btn_shuffle"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = {
                            val spotifyId = user.permalink
                                ?: user.urn?.removePrefix("spotify:artist:") ?: ""
                            val cleanId = com.alananasss.kittytune.data.spotify.SpotifyRepository.extractId(spotifyId)
                            if (cleanId.isNotBlank()) onNavigate("spotify_radio:$cleanId")
                        },
                        modifier = Modifier.weight(1f).height(56.dp),
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                    ) {
                        Icon(Icons.Default.Radio, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                        Text(str("radio"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else if (isCurrentUser) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onEditClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(str("profile_edit"), fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { onNavigate("upload") },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(str("upload_screen_title"), fontWeight = FontWeight.SemiBold)
                    }
                    FilledTonalButton(
                        onClick = { onNavigate("history") },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(str("history_title"), fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                com.alananasss.kittytune.ui.messages.MessagesButton(onClick = { onNavigate("messages") })
                Spacer(Modifier.height(10.dp))
                com.alananasss.kittytune.ui.profile.passport.MusicPassportButton(
                    onClick = { onNavigate("music_passport") },
                )
                Spacer(Modifier.height(10.dp))
                com.alananasss.kittytune.ui.yearlyplayback.WrappedHubButton(
                    onClick = { onNavigate("wrapped_hub") },
                )
                Spacer(Modifier.height(16.dp))
                // What the listener has, as numbers to open: it was a page of buttons with nothing about the person.
                OwnProfileStats(
                    tracks = user.trackCount,
                    likes = rememberOwnLikesCount(apiCount = if (user.likesCount > 0) user.likesCount else profileViewModel.likedTracks.size),
                    playlists = if (user.playlistCount > 0) user.playlistCount else profileViewModel.playlists.size,
                    reposts = profileViewModel.repostedTracks.size,
                    onOpen = { section -> onNavigate("profile_collection:${user.id}:$section") },
                )
            } else {
                if (user.trackCount > 0) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Button(shapes = ButtonDefaults.shapes(), onClick = {
                                playerViewModel.playPlaylistShuffled(
                                    tracks = profileViewModel.allTracks.toList(),
                                    context = artistContext
                                )
                            },
                            modifier = Modifier.weight(1f).height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                        ) {
                            Icon(Icons.Default.Shuffle, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                            Text(str("btn_shuffle"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(shapes = ButtonDefaults.shapes(), onClick = { onNavigate("station_artist:${user.id}") },
                            modifier = Modifier.weight(1f).height(56.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                        ) {
                            Icon(Icons.Default.Radio, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                            Text(str("radio"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FullListScreen(
    title: String,
    tracks: List<Track>,
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel,
    downloadProgress: Map<Long, Int>,
    context: PlaybackContext?,
    isLoading: Boolean = false,
    showPlays: Boolean = true,
    /** An artist's own songs: the date column says when each came out, not when it was added to a list. */
    releaseDates: Boolean = false,
    /** Orders the list can be put in; none leaves it as given. [initialSort] is the one it opens in. */
    sorts: List<ArtistOrder.TrackSort> = emptyList(),
    initialSort: ArtistOrder.TrackSort? = null,
    /** The songs shown as popular on the page, which the "now" order starts with. */
    cardOrder: List<Track> = emptyList(),
    hasMore: Boolean = false,
    isLoadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
) {
    var searchQuery by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(initialSort ?: sorts.firstOrNull()) }
    // Content filtering (issue #41): the sort, search and queue below all read
    // this, so blocked tracks never surface in full-list pages.
    val visibleTracks = rememberFilteredTracks(tracks)
    val ordered = remember(visibleTracks, sort, cardOrder) {
        sort?.takeIf { sorts.isNotEmpty() }?.let { ArtistOrder.sortTracks(it, visibleTracks, cardOrder) } ?: visibleTracks
    }

    val filteredTracks = remember(ordered, searchQuery) {
        if (searchQuery.isBlank()) ordered else ordered.filter {
            (it.title ?: "").contains(searchQuery, ignoreCase = true) ||
            (it.user?.username ?: "").contains(searchQuery, ignoreCase = true)
        }
    }

    // Spotify artist payloads ship no per-track dates; those rows resolve their own as they
    // scroll into view, so the column stays. Only lists that can never have one lose it.
    val showTrackDates = remember(filteredTracks) {
        filteredTracks.any {
            it.likedAt != null || !it.releaseDate.isNullOrBlank() || !it.createdAt.isNullOrBlank() ||
                it.source == "spotify"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (!com.alananasss.kittytune.ui.common.LocalMainNavigationVisible.current) {
                        IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str("btn_back"))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            modifier = Modifier.padding(innerPadding).fillMaxSize()
        ) {
            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(shapes = ButtonDefaults.shapes(), onClick = { playerViewModel.playPlaylist(filteredTracks, context = context) },
                        modifier = Modifier.weight(1f).height(44.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text(str("btn_play"), fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(shapes = ButtonDefaults.shapes(), onClick = { playerViewModel.playPlaylistShuffled(filteredTracks, context = context) },
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Icon(Icons.Default.Shuffle, null); Spacer(Modifier.width(8.dp)); Text(str("btn_shuffle"), fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (isLoading) {
                item(key = "collection_tracks_shimmer") {
                    ShimmerHost(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            repeat(10) { idx ->
                                TrackListItemShimmer(index = idx, showRank = true, showTrailing = true)
                            }
                        }
                    }
                }
            } else if (visibleTracks.isNotEmpty()) {
                item(key = "search_and_sort") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(str("search_tracks_hint"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = { searchQuery = "" }) { Icon(Icons.Default.Close, null) }
                                }
                            },
                            singleLine = true,
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth().trackTextInput()
                        )
                    }
                    if (sorts.isNotEmpty()) {
                        SortChips(
                            options = sorts,
                            selected = sort ?: sorts.first(),
                            labelOf = { str(it.labelKey) },
                            onSelect = { sort = it },
                            sidePadding = 24.dp,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }

                if (filteredTracks.isEmpty() && searchQuery.isNotEmpty()) {
                    item(key = "empty_search") {
                        com.alananasss.kittytune.ui.library.EmptyPlaylistView(
                            playlistId = "",
                            isUserCreated = false,
                            isEmptySearch = true
                        )
                    }
                } else {
                    item(key = "table_header") {
                        com.alananasss.kittytune.ui.library.TrackTableHeaderRow(
                            showAlbum = false,
                            showDate = showTrackDates,
                            releaseDateMode = releaseDates,
                            showPlays = showPlays
                        )
                    }
                }

                itemsIndexed(filteredTracks) { index, track ->
                    if (hasMore && !isLoadingMore && index >= filteredTracks.size - 5) {
                        LaunchedEffect(filteredTracks.size, isLoadingMore) {
                            onLoadMore()
                        }
                    }

                    val progress = downloadProgress[track.id]
                    val isDownloading = progress != null
                    val isDownloaded by produceState(false, track.id, downloadProgress) {
                        value = DownloadManager.getLocalTrack(track.id)?.localAudioPath?.isNotEmpty() == true
                    }

                    com.alananasss.kittytune.ui.library.TrackTableItem(
                        track = track,
                        currentlyPlayingTrack = playerViewModel.uiCurrentTrack,
                        index = index,
                        isDownloading = isDownloading,
                        isDownloaded = isDownloaded,
                        downloadProgress = progress ?: 0,
                        showVerifiedBadge = true,
                        showAlbum = false,
                        showDate = showTrackDates,
                        useReleaseDate = releaseDates,
                        showPlays = showPlays,
                        onPlayCountClick = {
                            playerViewModel.navigateToTrackDetails(track.id)
                        },
                        onClick = {
                            playerViewModel.playPlaylist(filteredTracks, startIndex = index, context = context)
                        },
                        onOptionClick = { playerViewModel.showTrackOptions(track) },
                        onAlbumClick = { albumId -> playerViewModel.navigateToPlaylistId = albumId },
                        onArtistClick = playerViewModel::navigateToTrackArtist
                    )
                }

                if (isLoadingMore) {
                    item(key = "full_list_loading_more") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularWavyProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }
                }
            } else {
                item(key = "empty_tracks") {
                    com.alananasss.kittytune.ui.library.EmptyPlaylistView(
                        playlistId = "",
                        isUserCreated = false,
                        isEmptySearch = false
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileTrackItem(
    track: Track,
    index: Int,
    playerViewModel: PlayerViewModel,
    downloadProgress: Map<Long, Int>,
    contextList: List<Track>,
    context: PlaybackContext?,
    showPlays: Boolean = true,
    showDate: Boolean = false
) {
    val progress = downloadProgress[track.id]
    val isDownloading = progress != null
    val isDownloaded by produceState(false, track.id, downloadProgress) {
        value = DownloadManager.getLocalTrack(track.id)?.localAudioPath?.isNotEmpty() == true
    }

    com.alananasss.kittytune.ui.library.TrackTableItem(
        track = track,
        currentlyPlayingTrack = playerViewModel.uiCurrentTrack,
        index = index,
        compactIndexLeading = true,
        isDownloading = isDownloading,
        isDownloaded = isDownloaded,
        downloadProgress = progress ?: 0,
        showVerifiedBadge = true,
        showAlbum = false,
        showDate = showDate,
        showPlays = showPlays,
        onPlayCountClick = {
            playerViewModel.navigateToTrackDetails(track.id)
        },
        onClick = {
            playerViewModel.playPlaylist(contextList, startIndex = index, context = context)
        },
        onOptionClick = { playerViewModel.showTrackOptions(track) },
        onAlbumClick = {},
        onArtistClick = playerViewModel::navigateToTrackArtist
    )
}

@Composable
fun ProfileSectionTitle(title: String, showMore: Boolean = false, onMoreClick: () -> Unit = {}) {
    com.alananasss.kittytune.ui.common.InlineSectionHeader(
        title = title,
        titleStyle = MaterialTheme.typography.titleLarge,
        titleFontWeight = FontWeight.Bold,
        actionTooltip = str("btn_see_all"),
        arrowSize = 24.dp,
        onAction = if (showMore) onMoreClick else null,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
fun <T> ProfileHorizontalCarouselRow(
    title: String,
    items: List<T>,
    showMore: Boolean = false,
    onMoreClick: () -> Unit = {},
    /** An artist's page: the title itself opens the section, with an arrow after the words. */
    onTitleClick: (() -> Unit)? = null,
    /** On an artist's page, the shelf header's badge: its icon and which accent it wears. */
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    accentIndex: Int = 0,
    itemContent: @Composable (T) -> Unit
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val surfaceColor = MaterialTheme.colorScheme.background

    val canScrollLeft by remember {
        derivedStateOf { listState.canScrollBackward }
    }
    val canScrollRight by remember {
        derivedStateOf { listState.canScrollForward }
    }

    val alphaLeft by animateFloatAsState(if (canScrollLeft) 1f else 0f, label = "alphaLeft")
    val alphaRight by animateFloatAsState(if (canScrollRight) 1f else 0f, label = "alphaRight")

    val isScrollable by remember {
        derivedStateOf { listState.canScrollBackward || listState.canScrollForward }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (icon != null) {
            ArtistSectionTitle(title, onOpen = onTitleClick ?: onMoreClick.takeIf { showMore }, icon = icon, accentIndex = accentIndex)
        } else if (onTitleClick != null) {
            ArtistSectionTitle(title, onOpen = onTitleClick)
        } else {
            ProfileSectionTitle(
                title = title,
                showMore = showMore,
                onMoreClick = onMoreClick
            )
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = if (icon != null) ARTIST_GUTTER else 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalMouseSwipe(listState, enabled = isScrollable)
                    .fadedHorizontalEdges(listState)
            ) {
                items(items) { item ->
                    itemContent(item)
                }
            }

            Box(Modifier.matchParentSize()) {
                if (alphaLeft > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(72.dp)
                            .align(Alignment.CenterStart)
                            .graphicsLayer { alpha = alphaLeft }
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)
                                )
                            ),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        IconButton(shapes = IconButtonDefaults.shapes(),
                            onClick = {
                                coroutineScope.launch {
                                    val first = listState.firstVisibleItemIndex
                                    listState.animateScrollToItem(maxOf(0, first - 3))
                                }
                            },
                            modifier = Modifier
                                .padding(start = 12.dp)
                                .shadow(4.dp, CircleShape)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (alphaRight > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(72.dp)
                            .align(Alignment.CenterEnd)
                            .graphicsLayer { alpha = alphaRight }
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))
                                )
                            ),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        IconButton(shapes = IconButtonDefaults.shapes(),
                            onClick = {
                                coroutineScope.launch {
                                    val first = listState.firstVisibleItemIndex
                                    listState.animateScrollToItem(minOf(items.size - 1, first + 3))
                                }
                            },
                            modifier = Modifier
                                .padding(end = 16.dp)
                                .shadow(4.dp, CircleShape)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileSquareCard(playlist: Playlist, isAlbumStyle: Boolean = playlist.isRealAlbum, onClick: () -> Unit) {
    val cardSize = if (isAlbumStyle) 180.dp else 140.dp
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val cardBg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isHovered,
        selectedColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
        unselectedColor = Color.Transparent,
        label = "profileCardBg",
    )

    Column(
        modifier = Modifier
            .width(cardSize)
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick
            )
            .hoverable(interactionSource)
            .padding(bottom = 6.dp)
    ) {
        AsyncImage(
            model = playlist.fullResArtwork,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(cardSize).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = playlist.title.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        val subtitle = if (isAlbumStyle) {
            ReleaseDate.year(playlist.releaseDate ?: playlist.createdAt).orEmpty()
        } else {
            // Spotify's artist page does not carry a track count for the "Appears on" /
            // "Discovered on" cards, and printing "0 tracks" there was worse than printing
            // nothing. Fall back to the owner, which is the useful line on those cards anyway.
            val countText = playlist.trackCount?.takeIf { it > 0 }?.let { pluralStr("playlist_num_tracks", it) }
            val likesText = playlist.likesCount?.takeIf { it > 0 }?.let { "$it likes" }
            listOfNotNull(countText, likesText)
                .ifEmpty { listOfNotNull(playlist.user?.username) }
                .joinToString(" • ")
        }
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
fun ArtistCircle(user: User, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(120.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(bottom = 6.dp)
    ) {
        ArtistAvatar(avatarUrl = user.avatarUrl, modifier = Modifier.size(120.dp).clip(CircleShape))
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Text(text = user.username ?: str("generic_artist"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            if (user.verified) {
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
fun ExpandableDescription(
    text: String,
    onUrlClick: (String) -> Unit,
    onMentionClick: (String) -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }

    val urlPattern = remember { Pattern.compile("((https?|ftp|file)://[-a-zA-Z0-9+&@#/%?=~_|!:,.;]*[-a-zA-Z0-9+&@#/%=~_|])") }
    val mentionPattern = remember { Pattern.compile("@[\\w-]+") }
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val annotatedString = remember(text, isExpanded, primaryColor, tertiaryColor) {
        buildAnnotatedString {
            append(text)

            val urlMatcher = urlPattern.matcher(text)
            while (urlMatcher.find()) {
                val url = urlMatcher.group()
                addLink(
                    LinkAnnotation.Clickable(
                        tag = "URL",
                        styles = TextLinkStyles(style = SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold)),
                        linkInteractionListener = { onUrlClick(url) }
                    ),
                    urlMatcher.start(), urlMatcher.end()
                )
            }

            val mentionMatcher = mentionPattern.matcher(text)
            while (mentionMatcher.find()) {
                val mention = mentionMatcher.group()
                addLink(
                    LinkAnnotation.Clickable(
                        tag = "MENTION",
                        styles = TextLinkStyles(style = SpanStyle(color = tertiaryColor, fontWeight = FontWeight.SemiBold)),
                        linkInteractionListener = { onMentionClick(mention) }
                    ),
                    mentionMatcher.start(), mentionMatcher.end()
                )
            }
        }
    }

    SelectionContainer {
        Column(modifier = Modifier.animateContentSize()) {
            Text(
                text = annotatedString,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp
                ),
                maxLines = if (isExpanded) Int.MAX_VALUE else 5,
                overflow = TextOverflow.Ellipsis
            )

            if (text.length > 200) {
                Text(
                    text = if (isExpanded) str("detail_show_less") else str("detail_show_more"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp).clickable { isExpanded = !isExpanded }
                )
            }
        }
    }
}

@Composable
fun UserCommentItem(
    comment: Comment,
    onTrackClick: () -> Unit,
    onMentionClick: (String) -> Unit = {}
) {
    val track = comment.track ?: return

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Surface(
            onClick = onTrackClick,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = track.fullResArtwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(20.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = str("profile_comment_on_track", track.title ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (comment.trackTimestamp != null) {
                        Text(
                            text = " • " + com.alananasss.kittytune.utils.makeTimeString(comment.trackTimestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                var translatedText by remember { mutableStateOf<String?>(null) }
                var showTranslation by remember { mutableStateOf(false) }
                var isTranslating by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()

                val textToDisplay = if (showTranslation && !translatedText.isNullOrEmpty()) translatedText!! else comment.body

                val mentionPattern = remember { """@[\w-]+""".toRegex() }
                val urlPattern = remember { """https?://[^\s]+""".toRegex() }
                val tertiaryColor = MaterialTheme.colorScheme.tertiary
                val primaryColor = MaterialTheme.colorScheme.primary
            
                val annotatedString = remember(textToDisplay, tertiaryColor, primaryColor) {
                    buildAnnotatedString {
                        append(textToDisplay)
                        for (match in mentionPattern.findAll(textToDisplay)) {
                            val username = match.value.removePrefix("@")
                            addLink(
                                LinkAnnotation.Clickable(
                                    tag = "MENTION",
                                    styles = TextLinkStyles(style = SpanStyle(color = tertiaryColor, fontWeight = FontWeight.SemiBold)),
                                    linkInteractionListener = { onMentionClick(username) }
                                ),
                                match.range.first, match.range.last + 1
                            )
                        }
                        for (match in urlPattern.findAll(textToDisplay)) {
                            addLink(
                                LinkAnnotation.Url(
                                    url = match.value,
                                    styles = TextLinkStyles(style = SpanStyle(color = primaryColor, textDecoration = TextDecoration.Underline))
                                ),
                                match.range.first, match.range.last + 1
                            )
                        }
                    }
                }

                SelectionContainer {
                    Text(
                        text = annotatedString,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val appLang = com.alananasss.kittytune.core.Strings.appLanguage
                val langCode = if (appLang == "system" || appLang.isBlank()) java.util.Locale.getDefault().language else appLang
                val langName = remember(langCode) {
                    val loc = Locale.forLanguageTag(langCode)
                    loc.getDisplayLanguage(loc).replaceFirstChar { if (it.isLowerCase()) it.titlecase(loc) else it.toString() }
                }

                // Hidden until the detector has answered, so it never flashes up on a comment already in the reader's language.
                val needsTranslation by androidx.compose.runtime.produceState(false, comment.body, langCode) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.alananasss.kittytune.util.LanguageDetection.needsTranslation(comment.body, langCode)
                    }
                }

                if (translatedText == null && !isTranslating && needsTranslation) {
                    Text(
                        text = str("comment_translate", langName),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                isTranslating = true
                                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    val res = com.alananasss.kittytune.data.network.FreeTranslator.translateMissing(listOf(comment.body), langCode)
                                    val t = res[comment.body.trim()]
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                        if (t != null && t.lowercase() != comment.body.trim().lowercase()) {
                                            translatedText = t
                                            showTranslation = true
                                        } else {
                                            translatedText = ""
                                        }
                                        isTranslating = false
                                    }
                                }
                            }
                            .padding(vertical = 4.dp)
                    )
                } else if (isTranslating) {
                    Text(
                        text = str("comment_translating"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else if (!translatedText.isNullOrEmpty()) {
                    Text(
                        text = if (showTranslation) str("comment_see_original") else str("comment_translate", langName),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { showTranslation = !showTranslation }
                            .padding(vertical = 4.dp)
                    )
                }

                Text(
                    text = getRelativeTime(comment.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.End).padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
fun FullCommentListScreen(
    comments: List<Comment>,
    onBack: () -> Unit,
    playerViewModel: PlayerViewModel,
    profileViewModel: ProfileViewModel
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(str("profile_tab_comments"), fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            modifier = Modifier.padding(innerPadding).fillMaxSize()
        ) {
            itemsIndexed(comments) { index, comment ->
                if (index >= comments.size - 5 && !profileViewModel.isCommentsLoadingMore) {
                    LaunchedEffect(Unit) {
                        profileViewModel.loadMoreUserComments()
                    }
                }
                UserCommentItem(
                    comment = comment,
                    onTrackClick = {
                        comment.track?.let { track ->
                            if (comment.trackTimestamp != null && comment.trackTimestamp > 0) {
                                playerViewModel.playTrackAtPosition(track, comment.trackTimestamp)
                            } else {
                                playerViewModel.playPlaylist(listOf(track), 0)
                            }
                        }
                    }
                )
            }

            if (profileViewModel.isCommentsLoadingMore) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularWavyProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}

fun getRelativeTime(dateStr: String?): String {
    if (dateStr.isNullOrBlank()) return ""
    try {
        val formats = listOf(
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US),
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US),
            SimpleDateFormat("yyyy/MM/dd HH:mm:ss Z", Locale.US),
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US),
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
        )
        val date = formats.firstNotNullOfOrNull { fmt ->
            try { fmt.parse(dateStr) } catch (_: Exception) { null }
        } ?: return ""

        val diff = System.currentTimeMillis() - date.time

        val seconds = diff / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        val days = hours / 24
        val weeks = days / 7
        val months = days / 30
        val years = days / 365

        return when {
            seconds < 60 -> str("time_now")
            minutes < 60 -> str("time_minutes_ago", minutes)
            hours < 24 -> str("time_hours_ago", hours)
            days < 7 -> str("time_days_ago", days)
            weeks < 5 -> str("time_weeks_ago", weeks)
            months < 12 -> str("time_months_ago", months)
            years == 1L -> str("time_one_year_ago")
            else -> str("time_years_ago", years)
        }
    } catch (_: Exception) {
        return ""
    }
}

/** Sections of a profile that open as a grid of releases rather than a list of songs. */
private val RELEASE_SECTIONS = setOf("popular_releases", "albums", "singles", "compilations", "appears_on", "discovered_on", "playlists", "releases")

@Composable
fun ProfileCollectionScreen(
    userId: String,
    section: String,
    onBackClick: () -> Unit,
    playerViewModel: PlayerViewModel
) {
    val profileViewModel: ProfileViewModel = viewModel(key = "profile_$userId") { ProfileViewModel(AppInstance.application) }

    LaunchedEffect(userId) {
        profileViewModel.loadProfile(userId)
    }

    val user = profileViewModel.user
    val downloadProgress by DownloadManager.downloadProgress.collectAsState()

    val artistText = str("generic_artist")
    val artistPlaybackContext = remember(user, artistText) {
        user?.let {
            PlaybackContext(
                displayText = "$artistText • ${it.username}",
                navigationId = it.profileNavId,
                imageUrl = it.avatarUrl,
                artistName = it.username,
                isVerified = it.verified
            )
        }
    }

    val openRelease: (Playlist) -> Unit = { playlist ->
        playerViewModel.navigateToPlaylistId = externalCollectionDestination(playlist)
    }
    when {
        section == "releases_all" || section == "latest" -> {
            AllReleasesScreen(
                title = str("artist_new_releases"),
                releases = rememberArtistReleases(profileViewModel),
                onBack = onBackClick,
                onOpen = { release -> playerViewModel.openArtistRelease(release, artistPlaybackContext) },
                hasMore = profileViewModel.isSpotifyProfile && profileViewModel.hasMoreDiscography(),
                onLoadMore = { profileViewModel.loadMoreDiscography() },
                isLoading = profileViewModel.isLoading,
            )
        }
        // Covers, not a line of five: every album, single or compilation, or all of them as releases.
        section in RELEASE_SECTIONS -> {
            val (title, releases) = when (section) {
                "popular_releases" -> str("spotify_popular_releases") to profileViewModel.popularReleases.toList()
                "albums" -> str("profile_tab_albums") to profileViewModel.albums.toList()
                "singles" -> str("spotify_singles_eps") to profileViewModel.singles.toList()
                "compilations" -> str("spotify_compilations") to profileViewModel.compilations.toList()
                "appears_on" -> str("spotify_appears_on") to profileViewModel.appearsOn.toList()
                "discovered_on" -> str("spotify_discovered_on") to profileViewModel.discoveredOn.toList()
                "playlists" -> str("profile_playlists_by_user", user?.username ?: str("generic_artist")) to profileViewModel.playlists.toList()
                else -> str("artist_new_releases") to (profileViewModel.albums + profileViewModel.singles + profileViewModel.compilations)
                    .distinctBy { it.urn ?: it.permalink ?: it.id.toString() }
            }
            val isDiscographySection = section in setOf("albums", "singles", "compilations", "releases")
            ReleaseGridScreen(
                title = title,
                releases = releases,
                initialSort = if (section == "playlists" || section == "discovered_on") ArtistOrder.ReleaseSort.LIKES else ArtistOrder.ReleaseSort.NEWEST,
                onBack = onBackClick,
                onOpen = openRelease,
                hasMore = profileViewModel.isSpotifyProfile && isDiscographySection && profileViewModel.hasMoreDiscography(),
                onLoadMore = { profileViewModel.loadMoreDiscography() },
                isLoading = profileViewModel.isLoading,
            )
        }
        section == "clips" -> {
            val artistName = user?.username.orEmpty()
            var clips by remember(artistName) { mutableStateOf(com.alananasss.kittytune.data.artist.ArtistClips.cachedClipsFor(artistName)) }
            var loadingClips by remember(artistName) {
                mutableStateOf(artistName.isNotBlank() && !com.alananasss.kittytune.data.artist.ArtistClips.hasAllClipsCached(artistName))
            }
            LaunchedEffect(artistName) {
                if (artistName.isBlank()) {
                    loadingClips = false
                    return@LaunchedEffect
                }
                loadingClips = !com.alananasss.kittytune.data.artist.ArtistClips.hasAllClipsCached(artistName)
                com.alananasss.kittytune.data.artist.ArtistClips.allClipsFlow(artistName).collect { clips = it }
                loadingClips = false
            }
            AllClipsScreen(
                title = str("artist_clips_title"),
                clips = clips,
                playerViewModel = playerViewModel,
                onBack = onBackClick,
                isLoading = profileViewModel.isLoading || loadingClips,
            )
        }
        (section == "reposts" || section == "comments") && profileViewModel.isLoading -> {
            val title = if (section == "reposts") str("profile_tab_reposts") else str("profile_tab_comments")
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(title, fontWeight = FontWeight.Bold) },
                        navigationIcon = {
                            if (!com.alananasss.kittytune.ui.common.LocalMainNavigationVisible.current) {
                                IconButton(onClick = onBackClick, shapes = IconButtonDefaults.shapes()) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str("btn_back"))
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    )
                },
                containerColor = MaterialTheme.colorScheme.background,
            ) { innerPadding ->
                ShimmerHost(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = ARTIST_GUTTER, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(GROUP_GAP),
                    ) {
                        val count = 8
                        repeat(count) { index ->
                            GroupedTrackRowShimmer(index = index, count = count, showRank = false)
                        }
                    }
                }
            }
        }
        section == "reposts" -> ArtistRepostsScreen(
            title = str("profile_tab_reposts"),
            tracks = profileViewModel.repostedTracks.toList(),
            captions = profileViewModel.repostCaptions,
            playerViewModel = playerViewModel,
            onBack = onBackClick,
        )
        section == "comments" -> ArtistCommentsScreen(
            title = str("profile_tab_comments"),
            comments = profileViewModel.userComments,
            profileViewModel = profileViewModel,
            playerViewModel = playerViewModel,
            onBack = onBackClick,
        )
        else -> {
                val (title, list) = when (section) {
                    // Every song of theirs. It opens in the order the card's popular songs are in, then by what is
                    // played now, not by plays of all time, which put the song that had longest to collect them first;
                    // the chips below the search change that (round 2 of the tester's list, item 8).
                    "popular" -> str("profile_tab_popular") to (profileViewModel.popularTracks + profileViewModel.allTracks)
                        .distinctBy { it.id }
                    "tracks" -> str("profile_tab_tracks") to profileViewModel.allTracks.toList()
                    "reposts" -> str("profile_tab_reposts") to profileViewModel.repostedTracks.toList()
                    "likes" -> str("profile_likes_by_user", user?.username ?: "") to profileViewModel.likedTracks.toList()
                    else -> "" to emptyList<Track>()
                }
                FullListScreen(
                    title = title,
                    tracks = list,
                    onBack = onBackClick,
                    playerViewModel = playerViewModel,
                    downloadProgress = downloadProgress,
                    context = if (section == "likes" || section == "reposts") null else artistPlaybackContext,
                    isLoading = profileViewModel.isLoading,
                    showPlays = section != "likes" && section != "reposts",
                    releaseDates = section == "popular" || section == "tracks",
                    sorts = when (section) {
                        "popular" -> ArtistOrder.TrackSort.entries
                        "tracks" -> listOf(ArtistOrder.TrackSort.NEWEST, ArtistOrder.TrackSort.OLDEST, ArtistOrder.TrackSort.NOW, ArtistOrder.TrackSort.ALL_TIME)
                        else -> emptyList()
                    },
                    initialSort = when (section) {
                        "popular" -> ArtistOrder.TrackSort.NOW
                        "tracks" -> ArtistOrder.TrackSort.NEWEST
                        else -> null
                    },
                    cardOrder = if (section == "popular") profileViewModel.popularTracks.toList() else emptyList(),
                    hasMore = when (section) {
                        "likes" -> profileViewModel.hasMoreLikes()
                        "tracks" -> profileViewModel.hasMoreTracks()
                        else -> false
                    },
                    isLoadingMore = when (section) {
                        "likes" -> profileViewModel.isLikesLoadingMore
                        "tracks" -> profileViewModel.isTracksLoadingMore
                        else -> false
                    },
                    onLoadMore = {
                        when (section) {
                            "likes" -> profileViewModel.loadMoreLikes()
                            "tracks" -> profileViewModel.loadMoreTracks()
                        }
                    },
                )
        }
    }
}

/**
 * Data model for artist mixes and stations.
 */
data class ArtistPresetItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val badgeLabel: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val fallbackGradient: List<Color>,
    val artworkProvider: () -> String?,
    val onClick: () -> Unit
)

/**
 * Editorial 140dp square card for artist mixes matching ProfileSquareCard and MediaCard.
 * Uses the artist's real track / album covers with a dark gradient and frosted category badge.
 */
@Composable
fun ArtistPresetCard(preset: ArtistPresetItem) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val cardBg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isHovered,
        selectedColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
        unselectedColor = Color.Transparent,
        label = "artistPresetCardBg",
    )
    val artwork = remember(preset.id) { preset.artworkProvider() }

    Column(
        modifier = Modifier
            .width(140.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = preset.onClick
            )
            .hoverable(interactionSource)
            .padding(bottom = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(140.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            // Real album / song artwork or deep dark gradient fallback
            if (!artwork.isNullOrBlank() && !artwork.isDefaultAvatar()) {
                AsyncImage(
                    model = artwork,
                    contentDescription = preset.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = preset.fallbackGradient
                            )
                        )
                )
            }

            // High-contrast dark gradient overlay for text readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.20f),
                                Color.Black.copy(alpha = 0.65f)
                            )
                        )
                    )
            )

            // Top-left editorial category tag
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.65f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        preset.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = preset.badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            fontSize = 9.sp
                        ),
                        color = Color.White
                    )
                }
            }

            // Bottom-right floating play button on hover
            if (isHovered) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = preset.title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Text(
            text = preset.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}


/** Everything about the artist, from their page's menu or the header's "more". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ArtistAboutDialog(
    user: User,
    onDismiss: () -> Unit,
    playerViewModel: PlayerViewModel,
    socialLinks: List<ProfileSocialLink> = emptyList(),
    supportLink: ProfileSocialLink? = null,
    ownTrackTitles: List<String> = emptyList(),
    trustedProfile: Boolean = false,
) {
    val profile = com.alananasss.kittytune.ui.common.rememberArtistProfileFor(user, ownTrackTitles, trustedProfile)
    val text = user.description?.takeIf { it.isNotBlank() } ?: profile?.biography.orEmpty()
    val uriHandler = LocalUriHandler.current
    val scheme = MaterialTheme.colorScheme
    com.alananasss.kittytune.core.EscapableAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(user.username ?: str("artist_about"), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                profile?.monthlyListeners?.let {
                    Text(
                        com.alananasss.kittytune.ui.common.monthlyListenersLabel(it),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.primary,
                    )
                    Spacer(Modifier.height(12.dp))
                }
                if (text.isNotBlank()) {
                    ExpandableDescription(
                        text = text,
                        onUrlClick = { url -> uriHandler.openUri(url) },
                        onMentionClick = { username -> playerViewModel.resolveAndNavigateToArtist(username.removePrefix("@")) },
                    )
                }
                if (supportLink != null) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = str("profile_support_link").uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                        letterSpacing = 1.2.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        shapes = ButtonDefaults.shapes(),
                        onClick = { runCatching { uriHandler.openUri(supportLink.url) } },
                    ) {
                        Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = supportLink.title?.takeIf { it.isNotBlank() } ?: supportLink.url,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (socialLinks.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = str("profile_social_links").uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                        letterSpacing = 1.2.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        socialLinks.forEach { link ->
                            val label = link.title?.takeIf { it.isNotBlank() }
                                ?: link.network.replaceFirstChar { it.uppercase() }
                            AssistChip(
                                onClick = { runCatching { uriHandler.openUri(link.url) } },
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Link,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                shape = CircleShape,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_close")) } },
    )
}

/** Four numbers for the listener's own page, each one opening what it counts. */
@Composable
private fun OwnProfileStats(tracks: Int, likes: Int, playlists: Int, reposts: Int, onOpen: (String) -> Unit) {
    val items = listOf(
        Triple(tracks, str("profile_tracks"), "tracks"),
        Triple(likes, str("profile_tab_likes"), "likes"),
        Triple(playlists, str("artist_more_playlists"), "playlists"),
        Triple(reposts, str("profile_tab_reposts"), "reposts"),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (count, label, section) ->
            Surface(
                onClick = { onOpen(section) },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.weight(1f),
            ) {
                Column(Modifier.padding(vertical = 14.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        NumberFormat.getIntegerInstance(com.alananasss.kittytune.core.Strings.locale()).format(count),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
