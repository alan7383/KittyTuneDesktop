@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.track

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.onClick
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Copyright
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerCircle
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerPill
import com.alananasss.kittytune.ui.common.ShimmerShape
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.shimmerGroupShape
import com.alananasss.kittytune.ui.common.shimmerSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerTitleFraction
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.common.ArtistLinkText
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.common.GoPlusBadge
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import com.alananasss.kittytune.ui.common.pressScale
import com.alananasss.kittytune.ui.common.rememberFilteredArtists
import com.alananasss.kittytune.ui.common.rememberFilteredTracks
import com.alananasss.kittytune.ui.common.viewableCover
import com.alananasss.kittytune.ui.library.TrackListItem
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.profile.ArtistAvatar
import com.alananasss.kittytune.ui.profile.ReleaseDate
import com.alananasss.kittytune.ui.theme.animatePaletteColor
import com.alananasss.kittytune.utils.makeTimeString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val SLOW_SORT_THRESHOLD_MS = 5_000L
private val TWO_COLUMN_BREAKPOINT = 760.dp

@Composable
fun TrackDetailScreen(
    trackId: Long,
    initialTab: Int = 0,
    onBackClick: () -> Unit,
    onNavigate: (String) -> Unit,
    playerViewModel: PlayerViewModel,
    detailViewModel: TrackDetailViewModel = viewModel(key = "track_detail_$trackId") { TrackDetailViewModel(AppInstance.application) }
) {
    val pagerState = rememberPagerState(initialPage = initialTab.coerceIn(0, 3)) { 4 }
    val scope = rememberCoroutineScope()
    val tabs = listOf(
        str("detail_likers"),
        str("detail_reposters"),
        str("detail_in_playlists"),
        str("detail_related"),
    )

    LaunchedEffect(trackId) {
        detailViewModel.loadTrackDetails(trackId)
    }

    val track = detailViewModel.track
    val mainNavVisible = com.alananasss.kittytune.ui.common.LocalMainNavigationVisible.current

    Scaffold(
        topBar = {
            // Avoid wasting vertical height with a redundant "Info" bar when Desktop's main top bar is already visible.
            if (!mainNavVisible) {
                TopAppBar(
                    title = {
                        Text(
                            str("detail_track_title"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    navigationIcon = {
                        IconButton(shapes = IconButtonDefaults.shapes(), onClick = onBackClick) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str("btn_back"))
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = detailViewModel.isLoading,
            transitionSpec = {
                (fadeIn(tween(280)) + scaleIn(tween(280), initialScale = 0.97f))
                    .togetherWith(fadeOut(tween(180)))
            },
            label = "trackDetailContent",
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        ) { isLoadingState ->
            if (isLoadingState) {
                TrackDetailShimmer()
            } else if (track == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        str("no_tracks_found"),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val detailTabs = listOf(
                    DetailTab(Icons.Rounded.Favorite, tabs[0], track.likesCount),
                    DetailTab(Icons.Rounded.Repeat, tabs[1], track.repostsCount),
                    DetailTab(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        tabs[2],
                        detailViewModel.inPlaylists.size.takeIf { it > 0 },
                    ),
                    DetailTab(Icons.Rounded.AutoAwesome, tabs[3], null),
                )
                val selectTab: (Int) -> Unit = { index ->
                    scope.launch { pagerState.animateScrollToPage(index) }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isTwoColumn = maxWidth >= TWO_COLUMN_BREAKPOINT

                    if (isTwoColumn) {
                        val leftPaneWidth = when {
                            maxWidth >= 1120.dp -> 372.dp
                            maxWidth >= 920.dp -> 340.dp
                            else -> 304.dp
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 16.dp, end = 16.dp, top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            // ── Left Dossier Pane: Vertical Expressive Hero Card + Expanded About Info ──
                            Column(
                                modifier = Modifier
                                    .width(leftPaneWidth)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TrackDetailVerticalHeroCard(
                                    track = track,
                                    trackAlbum = detailViewModel.trackAlbum,
                                    playerViewModel = playerViewModel,
                                    onNavigate = onNavigate,
                                    onSelectTab = selectTab,
                                )
                                TrackAboutSection(
                                    track = track,
                                    trackAlbum = detailViewModel.trackAlbum,
                                    onNavigate = onNavigate,
                                    initialExpanded = true,
                                    horizontalPadding = 0.dp,
                                )
                            }

                            // ── Right Pane: Connected Tabs + Full-Height Lists ──
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            ) {
                                DetailConnectedTabs(
                                    selected = pagerState.currentPage,
                                    tabs = detailTabs,
                                    onSelect = selectTab,
                                    horizontalPadding = 0.dp,
                                )

                                TrackDetailPager(
                                    pagerState = pagerState,
                                    detailViewModel = detailViewModel,
                                    playerViewModel = playerViewModel,
                                    onNavigate = onNavigate,
                                    listHorizontalPadding = 0.dp,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    } else {
                        // ── Narrow Fallback: Collapsing/Scrollable Hero Header + Pinned Tabs ──
                        var headerHeightPx by remember(track.id) { mutableIntStateOf(0) }
                        var headerOffsetPx by remember(track.id) { mutableFloatStateOf(0f) }

                        val nestedScrollConnection = remember {
                            object : NestedScrollConnection {
                                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                    if (available.y < 0f && headerHeightPx > 0) {
                                        val prev = headerOffsetPx
                                        val next = (prev + available.y).coerceIn(-headerHeightPx.toFloat(), 0f)
                                        val consumed = next - prev
                                        if (consumed != 0f) {
                                            headerOffsetPx = next
                                            return Offset(0f, consumed)
                                        }
                                    }
                                    return Offset.Zero
                                }

                                override fun onPostScroll(
                                    consumed: Offset,
                                    available: Offset,
                                    source: NestedScrollSource,
                                ): Offset {
                                    if (available.y > 0f && headerOffsetPx < 0f) {
                                        val prev = headerOffsetPx
                                        val next = (prev + available.y).coerceIn(-headerHeightPx.toFloat(), 0f)
                                        val used = next - prev
                                        if (used != 0f) {
                                            headerOffsetPx = next
                                            return Offset(0f, used)
                                        }
                                    }
                                    return Offset.Zero
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(nestedScrollConnection),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clipToBounds()
                                    .layout { measurable, constraints ->
                                        val placeable = measurable.measure(constraints)
                                        val visibleH = (placeable.height + headerOffsetPx.roundToInt()).coerceAtLeast(0)
                                        layout(placeable.width, visibleH) {
                                            placeable.placeRelative(0, headerOffsetPx.roundToInt())
                                        }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onSizeChanged { size ->
                                            headerHeightPx = size.height
                                            headerOffsetPx = headerOffsetPx.coerceIn(-size.height.toFloat(), 0f)
                                        }
                                ) {
                                    TrackDetailCompactHeroCard(
                                        track = track,
                                        trackAlbum = detailViewModel.trackAlbum,
                                        playerViewModel = playerViewModel,
                                        onNavigate = onNavigate,
                                        onSelectTab = selectTab,
                                    )
                                    TrackAboutSection(
                                        track = track,
                                        trackAlbum = detailViewModel.trackAlbum,
                                        onNavigate = onNavigate,
                                        initialExpanded = false,
                                        horizontalPadding = 16.dp,
                                    )
                                }
                            }

                            DetailConnectedTabs(
                                selected = pagerState.currentPage,
                                tabs = detailTabs,
                                onSelect = selectTab,
                                horizontalPadding = 16.dp,
                            )

                            TrackDetailPager(
                                pagerState = pagerState,
                                detailViewModel = detailViewModel,
                                playerViewModel = playerViewModel,
                                onNavigate = onNavigate,
                                listHorizontalPadding = 16.dp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackDetailPager(
    pagerState: androidx.compose.foundation.pager.PagerState,
    detailViewModel: TrackDetailViewModel,
    playerViewModel: PlayerViewModel,
    onNavigate: (String) -> Unit,
    listHorizontalPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    HorizontalPager(
        state = pagerState,
        modifier = modifier,
    ) { page ->
        when (page) {
            0 -> UserList(
                users = detailViewModel.likers,
                onNavigate = onNavigate,
                onLoadMore = { detailViewModel.loadMoreLikers() },
                isLoadingMore = detailViewModel.isLikersLoadingMore,
                isSortedByFollowers = detailViewModel.isUsersSortedByFollowers,
                onToggleSort = { detailViewModel.toggleUsersSort() },
                onSelectSortByFollowers = { detailViewModel.setUsersSortByFollowers(it) },
                isSortLoading = detailViewModel.isUsersSortLoading,
                sortStartedAtMs = detailViewModel.usersSortStartedAtMs,
                sortScannedCount = detailViewModel.usersSortScannedCount,
                horizontalPadding = listHorizontalPadding,
            )
            1 -> UserList(
                users = detailViewModel.reposters,
                onNavigate = onNavigate,
                onLoadMore = { detailViewModel.loadMoreReposters() },
                isLoadingMore = detailViewModel.isRepostersLoadingMore,
                isSortedByFollowers = detailViewModel.isUsersSortedByFollowers,
                onToggleSort = { detailViewModel.toggleUsersSort() },
                onSelectSortByFollowers = { detailViewModel.setUsersSortByFollowers(it) },
                isSortLoading = detailViewModel.isUsersSortLoading,
                sortStartedAtMs = detailViewModel.usersSortStartedAtMs,
                sortScannedCount = detailViewModel.usersSortScannedCount,
                horizontalPadding = listHorizontalPadding,
            )
            2 -> PlaylistList(
                playlists = detailViewModel.inPlaylists,
                onNavigate = onNavigate,
                onPlaylistRightClick = { playerViewModel.showPlaylistOptions(it) },
                onLoadMore = { detailViewModel.loadMorePlaylists() },
                isLoadingMore = detailViewModel.isPlaylistsLoadingMore,
                isSortedByLikes = detailViewModel.isPlaylistsSortedByLikes,
                onToggleSort = { detailViewModel.toggleSortPlaylists() },
                onSelectSortByLikes = { detailViewModel.setPlaylistsSortByLikes(it) },
                isSortLoading = detailViewModel.isPlaylistsSortLoading,
                sortStartedAtMs = detailViewModel.playlistsSortStartedAtMs,
                sortScannedCount = detailViewModel.playlistsSortScannedCount,
                horizontalPadding = listHorizontalPadding,
            )
            3 -> TrackList(
                tracks = detailViewModel.relatedTracks,
                playerViewModel = playerViewModel,
                onLoadMore = { detailViewModel.loadMoreRelated() },
                isLoadingMore = detailViewModel.isRelatedLoadingMore,
                horizontalPadding = listHorizontalPadding,
            )
        }
    }
}

/**
 * Vertical Material 3 Expressive Hero Card designed for the left pane in the two-column Desktop
 * split layout: big artwork showcase, title & verified artist, metadata chips, and a recessed
 * action + stats tray.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TrackDetailVerticalHeroCard(
    track: Track,
    trackAlbum: Playlist?,
    playerViewModel: PlayerViewModel,
    onNavigate: (String) -> Unit,
    onSelectTab: (Int) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val likedTracks by LikeRepository.likedTracks.collectAsState()
    val isLiked = remember(track.id, likedTracks) { LikeRepository.isTrackLiked(track.id) }
    val isThisPlaying = playerViewModel.uiCurrentTrack?.id == track.id && playerViewModel.uiIsPlaying

    val releaseDateText = remember(track.id, track.releaseDate, track.createdAt) {
        ReleaseDate.text(track.releaseDate ?: track.createdAt)
    }
    val durationText = remember(track.id, track.effectiveFullDurationMs) {
        val ms = track.effectiveFullDurationMs ?: 0L
        if (ms > 0L) makeTimeString(ms) else ""
    }
    val genre = track.genre?.trim()?.takeIf { it.isNotEmpty() }
    val albumTitle = trackAlbum?.title?.takeIf { it.isNotBlank() }
        ?: track.publisherMetadata?.albumTitle?.takeIf { it.isNotBlank() }
        ?: track.publisherMetadata?.releaseTitle?.takeIf { it.isNotBlank() && !it.equals(track.title, ignoreCase = true) }
    val albumNavTarget = trackAlbum?.id?.toString()
        ?: track.publisherMetadata?.albumId?.takeIf { it.isNotBlank() }

    val cardShape = RoundedCornerShape(30.dp)
    val gradientStart = cs.secondaryContainer
    val gradientEnd = lerp(cs.secondaryContainer, cs.surfaceContainerHigh, 0.48f)
    val watermarkShape = MaterialShapes.SoftBurst.toShape()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(Brush.linearGradient(listOf(gradientStart, gradientEnd)))
            .onClick(
                matcher = PointerMatcher.mouse(PointerButton.Secondary),
                onClick = { playerViewModel.showTrackOptions(track) },
            )
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 46.dp, y = (-40).dp)
                .size(164.dp)
                .clip(watermarkShape)
                .background(cs.onSecondaryContainer.copy(alpha = 0.08f))
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ── Artwork + Identity ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val coverShape = RoundedCornerShape(22.dp)
                AsyncImage(
                    model = track.fullResArtwork,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(104.dp)
                        .clip(coverShape)
                        .border(2.dp, cs.onSecondaryContainer.copy(alpha = 0.14f), coverShape)
                        .background(cs.surfaceContainerLow)
                        .viewableCover(track.fullResArtwork),
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = track.title.orEmpty(),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.35).sp,
                        ),
                        color = cs.onSecondaryContainer,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ArtistLinkText(
                            track = track,
                            onArtistClick = playerViewModel::navigateToTrackArtist,
                            text = track.displayArtist.ifBlank { track.user?.username.orEmpty() },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onSecondaryContainer.copy(alpha = 0.85f),
                            hoverColor = cs.onSecondaryContainer,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (track.user?.verified == true) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = str("artist_verified_badge"),
                                tint = cs.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }

            // ── Metadata Chips ──
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (releaseDateText.isNotEmpty()) {
                    HeroMetaPill(icon = Icons.Rounded.Event, label = releaseDateText)
                }
                if (durationText.isNotEmpty()) {
                    HeroMetaPill(icon = Icons.Rounded.Schedule, label = durationText)
                }
                if (genre != null) {
                    HeroMetaPill(
                        icon = Icons.Rounded.MusicNote,
                        label = genre,
                        accentIcon = true,
                        onClick = { onNavigate("tag:$genre") },
                    )
                }
                if (albumTitle != null) {
                    HeroMetaPill(
                        icon = Icons.Rounded.Album,
                        label = albumTitle,
                        accentIcon = albumNavTarget != null,
                        onClick = albumNavTarget?.let { dest -> { onNavigate(dest) } },
                    )
                }
                if (track.publisherMetadata?.explicit == true) {
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceContainerLow,
                        contentColor = cs.onSurface,
                    ) {
                        Text(
                            text = "E",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
                if (track.isGoPlus) {
                    GoPlusBadge(compact = true)
                }
            }

            // ── Recessed Action + Stats Tray ──
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cs.surfaceContainerLow,
                contentColor = cs.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SplitButtonLayout(
                            leadingButton = {
                                SplitButtonDefaults.LeadingButton(
                                    onClick = {
                                        if (isThisPlaying) playerViewModel.togglePlayPause()
                                        else playerViewModel.playPlaylist(listOf(track), 0)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = cs.primary,
                                        contentColor = cs.onPrimary,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isThisPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isThisPlaying) str("update_btn_pause") else str("btn_play"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            },
                            trailingButton = {
                                SplitButtonDefaults.TrailingButton(
                                    checked = false,
                                    onCheckedChange = { playerViewModel.showTrackOptions(track) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = cs.primary,
                                        contentColor = cs.onPrimary,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                        )

                        val likeBg = animatePaletteColor(
                            selected = isLiked,
                            selectedColor = cs.primaryContainer,
                            unselectedColor = cs.surfaceContainerHigh,
                            label = "heroLikeBgVertical",
                        )
                        val likeFg = animatePaletteColor(
                            selected = isLiked,
                            selectedColor = cs.onPrimaryContainer,
                            unselectedColor = cs.onSurfaceVariant,
                            label = "heroLikeFgVertical",
                        )
                        FilledTonalIconButton(
                            onClick = { playerViewModel.toggleTrackLike(track) },
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = likeBg,
                                contentColor = likeFg,
                            ),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = if (isLiked) str("action_unlike") else str("player_like_action"),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (track.playbackCount > 0) {
                            TrayStatChip(
                                icon = Icons.Rounded.PlayArrow,
                                value = compactCount(track.playbackCount.toLong()),
                            )
                        }
                        if (track.likesCount > 0) {
                            TrayStatChip(
                                icon = Icons.Rounded.Favorite,
                                value = compactCount(track.likesCount.toLong()),
                                onClick = { onSelectTab(0) },
                            )
                        }
                        if (track.repostsCount > 0) {
                            TrayStatChip(
                                icon = Icons.Rounded.Repeat,
                                value = compactCount(track.repostsCount.toLong()),
                                onClick = { onSelectTab(1) },
                            )
                        }
                        if (track.commentCount > 0) {
                            TrayStatChip(
                                icon = Icons.Rounded.ChatBubble,
                                value = compactCount(track.commentCount.toLong()),
                                onClick = { playerViewModel.openComments(track) },
                            )
                        }
                        com.alananasss.kittytune.ui.main.TrackSupportPill(playerViewModel, track)
                    }
                }
            }
        }
    }
}

/**
 * Compact horizontal Hero Card used in narrow single-column windows (scrolls away cleanly
 * via [NestedScrollConnection] as soon as the user scrolls the list).
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TrackDetailCompactHeroCard(
    track: Track,
    trackAlbum: Playlist?,
    playerViewModel: PlayerViewModel,
    onNavigate: (String) -> Unit,
    onSelectTab: (Int) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val likedTracks by LikeRepository.likedTracks.collectAsState()
    val isLiked = remember(track.id, likedTracks) { LikeRepository.isTrackLiked(track.id) }
    val isThisPlaying = playerViewModel.uiCurrentTrack?.id == track.id && playerViewModel.uiIsPlaying

    val releaseDateText = remember(track.id, track.releaseDate, track.createdAt) {
        ReleaseDate.shortText(track.releaseDate ?: track.createdAt)
    }
    val durationText = remember(track.id, track.effectiveFullDurationMs) {
        val ms = track.effectiveFullDurationMs ?: 0L
        if (ms > 0L) makeTimeString(ms) else ""
    }
    val genre = track.genre?.trim()?.takeIf { it.isNotEmpty() }
    val albumTitle = trackAlbum?.title?.takeIf { it.isNotBlank() }
        ?: track.publisherMetadata?.albumTitle?.takeIf { it.isNotBlank() }
        ?: track.publisherMetadata?.releaseTitle?.takeIf { it.isNotBlank() && !it.equals(track.title, ignoreCase = true) }
    val albumNavTarget = trackAlbum?.id?.toString()
        ?: track.publisherMetadata?.albumId?.takeIf { it.isNotBlank() }

    val cardShape = RoundedCornerShape(28.dp)
    val gradientStart = cs.secondaryContainer
    val gradientEnd = lerp(cs.secondaryContainer, cs.surfaceContainerHigh, 0.48f)
    val watermarkShape = MaterialShapes.SoftBurst.toShape()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(cardShape)
            .background(Brush.linearGradient(listOf(gradientStart, gradientEnd)))
            .onClick(
                matcher = PointerMatcher.mouse(PointerButton.Secondary),
                onClick = { playerViewModel.showTrackOptions(track) },
            )
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 42.dp, y = (-38).dp)
                .size(148.dp)
                .clip(watermarkShape)
                .background(cs.onSecondaryContainer.copy(alpha = 0.08f))
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (releaseDateText.isNotEmpty()) {
                    HeroMetaPill(icon = Icons.Rounded.Event, label = releaseDateText)
                }
                if (durationText.isNotEmpty()) {
                    HeroMetaPill(icon = Icons.Rounded.Schedule, label = durationText)
                }
                if (genre != null) {
                    HeroMetaPill(
                        icon = Icons.Rounded.MusicNote,
                        label = genre,
                        accentIcon = true,
                        onClick = { onNavigate("tag:$genre") },
                    )
                }
                if (albumTitle != null) {
                    HeroMetaPill(
                        icon = Icons.Rounded.Album,
                        label = albumTitle,
                        accentIcon = albumNavTarget != null,
                        onClick = albumNavTarget?.let { dest -> { onNavigate(dest) } },
                    )
                }
                if (track.isGoPlus) GoPlusBadge(compact = true)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val coverShape = RoundedCornerShape(20.dp)
                AsyncImage(
                    model = track.fullResArtwork,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(88.dp)
                        .clip(coverShape)
                        .border(2.dp, cs.onSecondaryContainer.copy(alpha = 0.14f), coverShape)
                        .background(cs.surfaceContainerLow)
                        .viewableCover(track.fullResArtwork),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = track.title.orEmpty(),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.35).sp,
                        ),
                        color = cs.onSecondaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ArtistLinkText(
                            track = track,
                            onArtistClick = playerViewModel::navigateToTrackArtist,
                            text = track.displayArtist.ifBlank { track.user?.username.orEmpty() },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onSecondaryContainer.copy(alpha = 0.85f),
                            hoverColor = cs.onSecondaryContainer,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (track.user?.verified == true) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = str("artist_verified_badge"),
                                tint = cs.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = cs.surfaceContainerLow,
                contentColor = cs.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (track.playbackCount > 0) {
                            TrayStatChip(icon = Icons.Rounded.PlayArrow, value = compactCount(track.playbackCount.toLong()))
                        }
                        if (track.likesCount > 0) {
                            TrayStatChip(
                                icon = Icons.Rounded.Favorite,
                                value = compactCount(track.likesCount.toLong()),
                                onClick = { onSelectTab(0) },
                            )
                        }
                        if (track.repostsCount > 0) {
                            TrayStatChip(
                                icon = Icons.Rounded.Repeat,
                                value = compactCount(track.repostsCount.toLong()),
                                onClick = { onSelectTab(1) },
                            )
                        }
                        if (track.commentCount > 0) {
                            TrayStatChip(
                                icon = Icons.Rounded.ChatBubble,
                                value = compactCount(track.commentCount.toLong()),
                                onClick = { playerViewModel.openComments(track) },
                            )
                        }
                        com.alananasss.kittytune.ui.main.TrackSupportPill(playerViewModel, track)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val likeBg = animatePaletteColor(
                            selected = isLiked,
                            selectedColor = cs.primaryContainer,
                            unselectedColor = cs.surfaceContainerHigh,
                            label = "heroLikeBgCompact",
                        )
                        val likeFg = animatePaletteColor(
                            selected = isLiked,
                            selectedColor = cs.onPrimaryContainer,
                            unselectedColor = cs.onSurfaceVariant,
                            label = "heroLikeFgCompact",
                        )
                        FilledTonalIconButton(
                            onClick = { playerViewModel.toggleTrackLike(track) },
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = likeBg,
                                contentColor = likeFg,
                            ),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = if (isLiked) str("action_unlike") else str("player_like_action"),
                                modifier = Modifier.size(19.dp),
                            )
                        }

                        SplitButtonLayout(
                            leadingButton = {
                                SplitButtonDefaults.LeadingButton(
                                    onClick = {
                                        if (isThisPlaying) playerViewModel.togglePlayPause()
                                        else playerViewModel.playPlaylist(listOf(track), 0)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = cs.primary,
                                        contentColor = cs.onPrimary,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isThisPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (isThisPlaying) str("update_btn_pause") else str("btn_play"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            },
                            trailingButton = {
                                SplitButtonDefaults.TrailingButton(
                                    checked = false,
                                    onCheckedChange = { playerViewModel.showTrackOptions(track) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = cs.primary,
                                        contentColor = cs.onPrimary,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetaPill(
    icon: ImageVector,
    label: String,
    accentIcon: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = cs.surfaceContainerLow.copy(alpha = 0.92f),
        contentColor = cs.onSurface,
        modifier = Modifier
            .clip(CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onClick)
                } else Modifier
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (accentIcon) cs.primary else cs.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TrayStatChip(
    icon: ImageVector,
    value: String,
    onClick: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = cs.surfaceContainerHigh,
        contentColor = cs.onSurface,
        modifier = Modifier
            .clip(CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onClick)
                } else Modifier
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(14.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * M3 Expressive "About this track" panel holding description, tags, release/upload dates, label,
 * license, ISRC, and copyright. Defaults to expanded in the 2-column Desktop dossier pane and
 * collapsed in narrow single-column windows.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackAboutSection(
    track: Track,
    trackAlbum: Playlist?,
    onNavigate: (String) -> Unit,
    initialExpanded: Boolean = false,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
) {
    val tags = remember(track.id, track.tagList) { parseTrackTags(track.tagList) }
    val description = track.description?.trim()?.takeIf { it.isNotEmpty() }
    val label = track.labelName?.trim()?.takeIf { it.isNotEmpty() }
        ?: track.publisherMetadata?.publisher?.trim()?.takeIf { it.isNotEmpty() }
    val isrc = track.publisherMetadata?.isrc?.trim()?.takeIf { it.isNotEmpty() }
    val copyright = track.publisherMetadata?.pLine?.trim()?.takeIf { it.isNotEmpty() }
        ?: track.publisherMetadata?.cLine?.trim()?.takeIf { it.isNotEmpty() }
    val license = remember(track.id, track.license) { formatTrackLicense(track.license) }
    val releasedText = remember(track.id, track.releaseDate) { ReleaseDate.text(track.releaseDate) }
    val uploadedText = remember(track.id, track.createdAt) { ReleaseDate.text(track.createdAt) }
    val showSeparateUploadDate = uploadedText.isNotEmpty() && uploadedText != releasedText && releasedText.isNotEmpty()

    val hasExtraInfo = description != null || tags.isNotEmpty() || label != null ||
        isrc != null || copyright != null || license != null || showSeparateUploadDate
    if (!hasExtraInfo) return

    var expanded by remember(track.id, initialExpanded) { mutableStateOf(initialExpanded) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
        label = "aboutChevron",
    )

    val previewHint = remember(tags, label, description, license) {
        when {
            tags.isNotEmpty() -> tags.take(3).joinToString(" · ") { "#$it" }
            label != null -> label
            description != null -> description.lineSequence().firstOrNull { it.isNotBlank() }?.take(64).orEmpty()
            license != null -> license
            else -> ""
        }
    }

    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 2.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = str("detail_about_track"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                )
                if (!expanded && previewHint.isNotEmpty()) {
                    Text(
                        text = previewHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp).rotate(chevronRotation),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(spring(dampingRatio = 0.8f, stiffness = 420f)) + fadeIn(tween(180)),
                exit = shrinkVertically(spring(dampingRatio = 0.85f, stiffness = 480f)) + fadeOut(tween(140)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (description != null) {
                        SelectionContainer {
                            Text(
                                text = description,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurface.copy(alpha = 0.88f),
                                maxLines = 12,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    val facts = buildList {
                        if (releasedText.isNotEmpty()) add(Triple(Icons.Rounded.Event, str("detail_released"), releasedText))
                        if (showSeparateUploadDate) add(Triple(Icons.Rounded.Schedule, str("detail_uploaded"), uploadedText))
                        trackAlbum?.title?.takeIf { it.isNotBlank() }?.let {
                            add(Triple(Icons.Rounded.Album, str("detail_album"), it))
                        }
                        label?.let { add(Triple(Icons.Rounded.MusicNote, str("detail_label"), it)) }
                        license?.let { add(Triple(Icons.Rounded.Copyright, str("detail_license"), it)) }
                        isrc?.let { add(Triple(Icons.Rounded.Tag, "ISRC", it)) }
                    }
                    if (facts.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            facts.forEach { (icon, title, value) ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = cs.surfaceContainerLow,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant,
                                        )
                                        SelectionContainer {
                                            Text(
                                                text = value,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = cs.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (copyright != null) {
                        Text(
                            text = copyright,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }

                    if (tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            tags.take(14).forEach { tag ->
                                Surface(
                                    shape = CircleShape,
                                    color = cs.secondaryContainer.copy(alpha = 0.72f),
                                    contentColor = cs.onSecondaryContainer,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable { onNavigate("tag:$tag") },
                                ) {
                                    Text(
                                        text = "#$tag",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal data class DetailTab(val icon: ImageVector, val label: String, val count: Int?)

@Composable
internal fun DetailConnectedTabs(
    selected: Int,
    tabs: List<DetailTab>,
    onSelect: (Int) -> Unit,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
) {
    val scrollState = rememberScrollState()
    val indices = remember(tabs.size) { List(tabs.size) { it } }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = horizontalPadding, vertical = 4.dp),
    ) {
        ExpressiveConnectedButtonGroup(
            options = indices,
            selectedOption = selected,
            onOptionSelected = onSelect,
            fillMaxWidth = false,
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
            uncheckedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            uncheckedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            iconSpacing = 6.dp,
            iconProvider = { idx ->
                Icon(tabs[idx].icon, contentDescription = null, modifier = Modifier.size(17.dp))
            },
            labelProvider = { idx ->
                val tab = tabs[idx]
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (idx == selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    if (tab.count != null && tab.count > 0) {
                        Text(
                            text = compactCount(tab.count.toLong()),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun SlowSortNoticeCard(
    visible: Boolean,
    bodyText: String,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    onSwitchToRecent: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spring(dampingRatio = 0.8f, stiffness = 400f)) + fadeIn(tween(220)),
        exit = shrinkVertically(spring(dampingRatio = 0.85f, stiffness = 460f)) + fadeOut(tween(150)),
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = 4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = cs.secondaryContainer,
                    contentColor = cs.onSecondaryContainer,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = str("detail_slow_sort_title"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                    )
                    Text(
                        text = bodyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = onSwitchToRecent,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = str("detail_slow_sort_switch_recent"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun groupedCardShape(index: Int, totalCount: Int): RoundedCornerShape = when {
    totalCount <= 1 -> RoundedCornerShape(22.dp)
    index == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    index == totalCount - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
    else -> RoundedCornerShape(6.dp)
}

@Composable
fun UserList(
    users: List<User>,
    onNavigate: (String) -> Unit,
    onLoadMore: () -> Unit,
    isLoadingMore: Boolean,
    /** Whether the list is by followers; null where it is not offered a choice of order. */
    isSortedByFollowers: Boolean? = null,
    onToggleSort: () -> Unit = {},
    isSortLoading: Boolean = false,
    onSelectSortByFollowers: ((Boolean) -> Unit)? = null,
    sortStartedAtMs: Long? = null,
    sortScannedCount: Int = 0,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
) {
    val visibleUsers = rememberFilteredArtists(users)
    var showSlowNotice by remember { mutableStateOf(false) }

    LaunchedEffect(isSortLoading, sortStartedAtMs) {
        if (!isSortLoading) {
            showSlowNotice = false
            return@LaunchedEffect
        }
        val elapsed = sortStartedAtMs?.let { System.currentTimeMillis() - it } ?: 0L
        val remaining = (SLOW_SORT_THRESHOLD_MS - elapsed).coerceAtLeast(0L)
        if (remaining > 0L) delay(remaining)
        showSlowNotice = true
    }

    if (visibleUsers.isEmpty() && !isLoadingMore && !isSortLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(str("detail_no_one_yet"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else Column(Modifier.fillMaxSize()) {
        if (isSortedByFollowers != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExpressiveConnectedButtonGroup(
                    options = listOf(true, false),
                    selectedOption = isSortedByFollowers,
                    onOptionSelected = { target ->
                        if (onSelectSortByFollowers != null) onSelectSortByFollowers(target)
                        else if (target != isSortedByFollowers) onToggleSort()
                    },
                    fillMaxWidth = false,
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    uncheckedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    uncheckedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    iconSpacing = 6.dp,
                    iconProvider = { byFollowers ->
                        Icon(
                            if (byFollowers) Icons.AutoMirrored.Rounded.TrendingUp else Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    labelProvider = { byFollowers ->
                        Text(
                            text = if (byFollowers) str("detail_sort_followers") else str("detail_sort_recent"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    },
                )
                if (isSortLoading) {
                    CircularWavyProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            SlowSortNoticeCard(
                visible = showSlowNotice && isSortLoading && isSortedByFollowers,
                bodyText = str("detail_slow_sort_users_body", maxOf(sortScannedCount, visibleUsers.size)),
                horizontalPadding = horizontalPadding,
                onSwitchToRecent = {
                    if (onSelectSortByFollowers != null) onSelectSortByFollowers(false)
                    else if (isSortedByFollowers) onToggleSort()
                },
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(start = horizontalPadding, end = horizontalPadding, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.weight(1f),
        ) {
            itemsIndexed(visibleUsers, key = { _, user -> user.id }) { index, user ->
                if (index >= visibleUsers.size - 5) {
                    LaunchedEffect(visibleUsers.size, isLoadingMore) { onLoadMore() }
                }

                val shape = groupedCardShape(index, visibleUsers.size)
                val interactionSource = remember { MutableInteractionSource() }
                val hovered by interactionSource.collectIsHoveredAsState()
                val rowBg = animatePaletteColor(
                    selected = hovered,
                    selectedColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unselectedColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    animationSpec = tween(140),
                    label = "detailUserRowBg",
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(rowBg)
                        .hoverable(interactionSource)
                        .pressScale(interactionSource, pressedScale = 0.992f)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(interactionSource = interactionSource, indication = null) {
                            onNavigate("profile:${user.numericId}")
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (isSortedByFollowers == true && index < 3) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }

                    ArtistAvatar(avatarUrl = user.avatarUrl, modifier = Modifier.size(46.dp).clip(CircleShape))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = user.username ?: str("unknown_artist"),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (user.verified) {
                                Icon(
                                    Icons.Rounded.Verified,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Text(
                            text = "${compactCount(user.followersCount.toLong())} ${str("profile_followers")}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }

                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (isLoadingMore) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularWavyProgressIndicator(modifier = Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistList(
    playlists: List<Playlist>,
    onNavigate: (String) -> Unit,
    onLoadMore: () -> Unit,
    isLoadingMore: Boolean,
    isSortedByLikes: Boolean,
    onToggleSort: () -> Unit,
    isSortLoading: Boolean = false,
    onSelectSortByLikes: ((Boolean) -> Unit)? = null,
    onPlaylistRightClick: ((Playlist) -> Unit)? = null,
    sortStartedAtMs: Long? = null,
    sortScannedCount: Int = 0,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
) {
    var showSlowNotice by remember { mutableStateOf(false) }

    LaunchedEffect(isSortLoading, sortStartedAtMs) {
        if (!isSortLoading) {
            showSlowNotice = false
            return@LaunchedEffect
        }
        val elapsed = sortStartedAtMs?.let { System.currentTimeMillis() - it } ?: 0L
        val remaining = (SLOW_SORT_THRESHOLD_MS - elapsed).coerceAtLeast(0L)
        if (remaining > 0L) delay(remaining)
        showSlowNotice = true
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExpressiveConnectedButtonGroup(
                options = listOf(false, true),
                selectedOption = isSortedByLikes,
                onOptionSelected = { target ->
                    if (onSelectSortByLikes != null) onSelectSortByLikes(target)
                    else if (target != isSortedByLikes) onToggleSort()
                },
                fillMaxWidth = false,
                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                uncheckedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                uncheckedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                iconSpacing = 6.dp,
                iconProvider = { byLikes ->
                    Icon(
                        if (byLikes) Icons.Rounded.LocalFireDepartment else Icons.Rounded.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                labelProvider = { byLikes ->
                    Text(
                        text = if (byLikes) str("detail_sort_popular") else str("detail_sort_recent"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                },
            )
            if (isSortLoading) {
                CircularWavyProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        SlowSortNoticeCard(
            visible = showSlowNotice && isSortLoading && isSortedByLikes,
            bodyText = str("detail_slow_sort_playlists_body", maxOf(sortScannedCount, playlists.size)),
            horizontalPadding = horizontalPadding,
            onSwitchToRecent = {
                if (onSelectSortByLikes != null) onSelectSortByLikes(false)
                else if (isSortedByLikes) onToggleSort()
            },
        )

        if (playlists.isEmpty() && !isLoadingMore && !isSortLoading) {
            Box(Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                Text(str("detail_no_public_playlist"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = horizontalPadding, end = horizontalPadding, top = 6.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(playlists, key = { _, playlist -> playlist.id }) { index, playlist ->
                    if (index >= playlists.size - 5) {
                        LaunchedEffect(playlists.size, isLoadingMore, isSortLoading) { onLoadMore() }
                    }

                    val shape = groupedCardShape(index, playlists.size)
                    val interactionSource = remember { MutableInteractionSource() }
                    val hovered by interactionSource.collectIsHoveredAsState()
                    val rowBg = animatePaletteColor(
                        selected = hovered,
                        selectedColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unselectedColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        animationSpec = tween(140),
                        label = "detailPlaylistRowBg",
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(rowBg)
                            .hoverable(interactionSource)
                            .pressScale(interactionSource, pressedScale = 0.992f)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(interactionSource = interactionSource, indication = null) {
                                onNavigate("${playlist.id}")
                            }
                            .then(
                                if (onPlaylistRightClick != null) {
                                    Modifier.onClick(
                                        matcher = PointerMatcher.mouse(PointerButton.Secondary),
                                        onClick = { onPlaylistRightClick(playlist) },
                                    )
                                } else Modifier
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncImage(
                            model = playlist.fullResArtwork,
                            contentDescription = null,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentScale = ContentScale.Crop,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.title ?: str("lib_playlists"),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = pluralStr("playlist_num_tracks", playlist.trackCount ?: 0) +
                                    " · " + str("playlist_by_user", playlist.user?.username ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val likes = playlist.likesCount ?: 0
                        if (likes > 0) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = compactCount(likes.toLong()),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
                if (isLoadingMore || (isSortLoading && playlists.isEmpty())) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularWavyProgressIndicator(modifier = Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrackList(
    tracks: List<Track>,
    playerViewModel: PlayerViewModel,
    onLoadMore: () -> Unit,
    isLoadingMore: Boolean,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
) {
    val downloadProgress by DownloadManager.downloadProgress.collectAsState()
    val downloadedIds by DownloadManager.downloadedIds.collectAsState()

    val visibleTracks = rememberFilteredTracks(tracks)
    if (visibleTracks.isEmpty() && !isLoadingMore) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(str("detail_no_similar"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
            item {
                Row(
                    modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    Button(
                        onClick = { playerViewModel.playPlaylist(visibleTracks, 0) },
                        shapes = ButtonDefaults.shapes(
                            shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                            pressedShape = ButtonGroupDefaults.connectedLeadingButtonPressShape,
                        ),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str("artist_listen"), fontWeight = FontWeight.SemiBold)
                    }
                    FilledTonalButton(
                        onClick = { playerViewModel.playPlaylist(visibleTracks.shuffled(), 0) },
                        shapes = ButtonDefaults.shapes(
                            shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                            pressedShape = ButtonGroupDefaults.connectedTrailingButtonPressShape,
                        ),
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str("btn_shuffle"), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            itemsIndexed(visibleTracks) { index, track ->
                if (index >= visibleTracks.size - 5) {
                    LaunchedEffect(visibleTracks.size, isLoadingMore) { onLoadMore() }
                }

                val progress = downloadProgress[track.id]
                val isDownloading = progress != null
                val isDownloaded = remember(track.id, downloadedIds) {
                    (track.id < 0 && track.source != "youtube") || downloadedIds.contains(track.id)
                }

                TrackListItem(
                    track = track,
                    currentlyPlayingTrack = playerViewModel.uiCurrentTrack,
                    index = index,
                    isDownloading = isDownloading,
                    isDownloaded = isDownloaded,
                    downloadProgress = progress ?: 0,
                    onClick = { playerViewModel.playPlaylist(visibleTracks, index) },
                    onOptionClick = { playerViewModel.showTrackOptions(track) },
                    onArtistClick = playerViewModel::navigateToTrackArtist,
                )
            }
            if (isLoadingMore) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularWavyProgressIndicator(modifier = Modifier.size(28.dp), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private val QUOTED_TAG_REGEX = Regex("\"([^\"]+)\"|(\\S+)")

internal fun parseTrackTags(tagList: String?): List<String> {
    if (tagList.isNullOrBlank()) return emptyList()
    return QUOTED_TAG_REGEX.findAll(tagList)
        .map { match -> match.groupValues[1].ifEmpty { match.groupValues[2] }.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .toList()
}

internal fun formatTrackLicense(raw: String?): String? {
    val clean = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    return when (clean) {
        "all-rights-reserved" -> "All rights reserved"
        "cc-by" -> "CC BY"
        "cc-by-sa" -> "CC BY-SA"
        "cc-by-nd" -> "CC BY-ND"
        "cc-by-nc" -> "CC BY-NC"
        "cc-by-nc-sa" -> "CC BY-NC-SA"
        "cc-by-nc-nd" -> "CC BY-NC-ND"
        "no-rights-reserved" -> "CC0 Public Domain"
        else -> raw.trim().replace('-', ' ').replaceFirstChar { it.uppercase() }
    }
}

private fun compactCount(value: Long): String =
    java.text.NumberFormat.getCompactNumberInstance(
        com.alananasss.kittytune.core.Strings.locale(),
        java.text.NumberFormat.Style.SHORT,
    ).format(value)


@Composable
private fun TrackDetailShimmer() {
    ShimmerHost(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTwoColumn = maxWidth >= 760.dp
            if (isTwoColumn) {
                val leftPaneWidth = when {
                    maxWidth >= 1200.dp -> 372.dp
                    maxWidth >= 980.dp -> 340.dp
                    else -> 304.dp
                }
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .width(leftPaneWidth)
                            .padding(top = 6.dp),
                    ) {
                        TrackDetailHeroShimmer(horizontalPadding = 0.dp)
                    }
                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        TrackDetailTabsShimmer(horizontalPadding = 0.dp)
                        GroupedUserListShimmer(horizontalPadding = 0.dp, count = 9, showRankOnTop = true)
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    TrackDetailHeroShimmer(horizontalPadding = 16.dp)
                    TrackDetailTabsShimmer(horizontalPadding = 16.dp)
                    GroupedUserListShimmer(horizontalPadding = 16.dp, count = 8)
                }
            }
        }
    }
}

@Composable
private fun TrackDetailHeroShimmer(horizontalPadding: androidx.compose.ui.unit.Dp) {
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth().clipToBounds()) {
            ShimmerShape(
                shape = MaterialShapes.SoftBurst.toShape(),
                modifier = Modifier
                    .size(156.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 42.dp, y = (-38).dp),
                tone = ShimmerTone.Accent,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShimmerPill(width = 76.dp, height = 24.dp, tone = ShimmerTone.OnContainer)
                    ShimmerPill(width = 58.dp, height = 24.dp, tone = ShimmerTone.OnContainer)
                    ShimmerPill(width = 84.dp, height = 24.dp, tone = ShimmerTone.OnContainer)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShimmerBox(
                        modifier = Modifier.size(104.dp),
                        shape = RoundedCornerShape(22.dp),
                        tone = ShimmerTone.OnContainer,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ShimmerLine(Modifier.fillMaxWidth(0.86f).height(22.dp), tone = ShimmerTone.OnContainer)
                        ShimmerLine(Modifier.fillMaxWidth(0.56f).height(14.dp), tone = ShimmerTone.OnContainer)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShimmerPill(width = 68.dp, height = 26.dp)
                            ShimmerPill(width = 74.dp, height = 26.dp)
                            ShimmerPill(width = 62.dp, height = 26.dp)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ShimmerCircle(size = 38.dp)
                            ShimmerPill(width = 122.dp, height = 40.dp, tone = ShimmerTone.Accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackDetailTabsShimmer(horizontalPadding: androidx.compose.ui.unit.Dp) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        val count = 4
        repeat(count) { idx ->
            val shape = when (idx) {
                0 -> RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 6.dp, bottomEnd = 6.dp)
                count - 1 -> RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp)
                else -> RoundedCornerShape(6.dp)
            }
            ShimmerBox(
                modifier = Modifier.weight(1f).height(40.dp),
                shape = shape,
                tone = if (idx == 0) ShimmerTone.Accent else ShimmerTone.Surface,
            )
        }
    }
}

@Composable
internal fun GroupedUserListShimmer(
    horizontalPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    count: Int = 9,
    showRankOnTop: Boolean = false,
) {
    ShimmerHost(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = horizontalPadding, end = horizontalPadding, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            repeat(count) { index ->
                Surface(
                    shape = shimmerGroupShape(index, count),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showRankOnTop && index < 3) {
                            ShimmerCircle(size = 26.dp, tone = if (index == 0) ShimmerTone.Accent else ShimmerTone.Surface)
                        }
                        ShimmerCircle(size = 46.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ShimmerLine(Modifier.fillMaxWidth(shimmerTitleFraction(index) * 0.72f).height(14.dp))
                            ShimmerLine(Modifier.fillMaxWidth(shimmerSubtitleFraction(index)).height(11.dp))
                        }
                        ShimmerCircle(size = 20.dp)
                    }
                }
            }
        }
    }
}
