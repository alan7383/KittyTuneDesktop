@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.main

import com.alananasss.kittytune.ui.home.searchSourceName
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerCircle
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerPill
import com.alananasss.kittytune.ui.common.ShimmerShape
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.shimmerCardTitleFraction
import com.alananasss.kittytune.ui.common.shimmerSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerTitleFraction
import com.alananasss.kittytune.ui.common.rememberFilteredArtists
import com.alananasss.kittytune.ui.common.rememberFilteredTracks

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.utils.SoundCloudLocalizationUtils
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.toShape

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import com.alananasss.kittytune.ui.common.horizontalMouseSwipe
import com.alananasss.kittytune.ui.utils.fadedHorizontalEdges
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.onClick
import androidx.compose.foundation.PointerMatcher
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import com.alananasss.kittytune.data.search.TrackVerification
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.TopResult
import com.alananasss.kittytune.domain.TopResultKind
import com.alananasss.kittytune.domain.TopResultRanker
import com.alananasss.kittytune.ui.home.SearchTopResultHeroCard
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.FilledIconButton
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import com.alananasss.kittytune.ui.common.Tip
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import com.alananasss.kittytune.data.local.HistoryItem
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.alananasss.kittytune.ui.modifiers.squish
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import androidx.compose.ui.graphics.graphicsLayer
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.common.pressScale
import com.alananasss.kittytune.ui.common.ArtistLinkText
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.home.HomeViewModel
import com.alananasss.kittytune.ui.home.closesSuggestionsOnScroll
import com.alananasss.kittytune.ui.home.SearchFilter
import com.alananasss.kittytune.ui.home.SearchSource
import com.alananasss.kittytune.ui.home.YandexNotice
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.ui.home.ChartsViewModel
import com.alananasss.kittytune.ui.player.PlayerViewModel
import java.util.Calendar

/** Carries the verified row identities down to [SearchTrackRow] without threading them through every list composable. */
private val LocalVerifiedTrackKeys = compositionLocalOf<Set<String>> { emptySet() }
private val LocalVerifiedFilterOn = compositionLocalOf { false }

/**
 * Home feed: greeting, recently-played quick tiles (2x3 grid like the reference)
 * and the SoundCloud personalized section carousels from HomeViewModel.
 * When a search is active, results replace the feed (embedded search, like Android).
 */
@Composable
fun HomeContent(
    homeViewModel: HomeViewModel,
    chartsViewModel: ChartsViewModel,
    playerViewModel: PlayerViewModel,
    navController: NavController,
) {
    com.alananasss.kittytune.ui.debug.TraceRecompositions("HomeContent")
    val vm = homeViewModel
    val mode = when {
        vm.isSearching -> HomeMode.SEARCH
        vm.isLoading && vm.homeSections.isEmpty() -> HomeMode.LOADING
        else -> HomeMode.FEED
    }

    // The three used to replace one another in a single frame; they cross-fade now.
    androidx.compose.animation.AnimatedContent(
        targetState = mode,
        transitionSpec = {
            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, delayMillis = 60)) togetherWith
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
        },
        label = "homeMode",
    ) { shown ->
        when (shown) {
            HomeMode.SEARCH -> CompositionLocalProvider(
                LocalVerifiedTrackKeys provides vm.verifiedTrackKeys,
                LocalVerifiedFilterOn provides (vm.verifiedFilterEnabled && vm.verifiedOnly),
            ) {
                SearchResults(vm, playerViewModel, navController)
            }
            HomeMode.LOADING -> HomeScreenShimmer()
            HomeMode.FEED -> HomeFeed(vm, chartsViewModel, playerViewModel, navController)
        }
    }
}

private enum class HomeMode { SEARCH, LOADING, FEED }

/** Hover highlights ease in and out instead of snapping. */
private const val HOVER_FADE_MS = 120

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QuickTile(
    title: String,
    imageUrl: String?,
    isLikes: Boolean = false,
    isDownloads: Boolean = false,
    isLocalFiles: Boolean = false,
    modifier: Modifier = Modifier,
    onRightClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        unselectedColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = androidx.compose.animation.core.tween(HOVER_FADE_MS),
        label = "quickTileHover",
    )

    Row(
        modifier = modifier
            .pressScale(interaction, pressedScale = 0.98f)
            .height(56.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .hoverable(interaction)
            .let { m ->
                if (onRightClick != null) {
                    m.onClick(
                        matcher = PointerMatcher.mouse(PointerButton.Secondary),
                        onClick = onRightClick
                    ).clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = onClick
                    )
                } else {
                    m.clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = onClick
                    )
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The same rule as the sidebar's library tiles: palette colours while the dynamic theme is on.
        val tilePrefs = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
        val themedTiles by tilePrefs.dynamicThemeFlow().collectAsState(initial = tilePrefs.getDynamicTheme())
        when {
            isLikes -> {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .then(
                            if (themedTiles) Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                            else Modifier.background(Brush.linearGradient(listOf(Color(0xFF7C4DFF), Color(0xFFB388FF))))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = if (themedTiles) MaterialTheme.colorScheme.onPrimaryContainer else Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            isDownloads -> {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .then(
                            if (themedTiles) Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                            else Modifier.background(Brush.linearGradient(listOf(Color(0xFF00C853), Color(0xFF69F0AE))))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DownloadForOffline,
                        contentDescription = null,
                        tint = if (themedTiles) MaterialTheme.colorScheme.onSecondaryContainer else Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            isLocalFiles -> {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .then(
                            if (themedTiles) Modifier.background(MaterialTheme.colorScheme.tertiaryContainer)
                            else Modifier.background(Brush.linearGradient(listOf(Color(0xFF0091EA), Color(0xFF40C4FF))))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = if (themedTiles) MaterialTheme.colorScheme.onTertiaryContainer else Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            !imageUrl.isNullOrBlank() -> {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp),
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    round: Boolean,
    onRightClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val hoverFill = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unselectedColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0f),
        animationSpec = androidx.compose.animation.core.tween(HOVER_FADE_MS),
        label = "mediaCardHover",
    )

    androidx.compose.material3.TextButton(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
            containerColor = hoverFill,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        contentPadding = PaddingValues(6.dp),
        modifier = Modifier
            .width(160.dp)
            .pressScale(interactionSource)
            .let { m ->
                if (onRightClick != null) {
                    m.onClick(
                        matcher = PointerMatcher.mouse(PointerButton.Secondary),
                        onClick = onRightClick
                    )
                } else m
            }
    ) {
        Column {
            AsyncImage(
                model = if (round && artworkUrl.isDefaultAvatar()) null else artworkUrl,
                contentDescription = null,
                error = if (round) com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter() else null,
                fallback = if (round) com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter() else null,
                modifier = Modifier
                    .size(148.dp)
                    .clip(if (round) CircleShape else RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ──────────────────────────────────────────────────────────────────────
//  Full Search Experience — mirrors Android KittyTune's SearchScreen
// ──────────────────────────────────────────────────────────────────────

/**
 * Which platform to search, as one button rather than one button each (issue #33).
 *
 * "Only after them make the platform selection button, again 1 button, and when you click on it you can
 * switch to another one."
 *
 * A menu rather than a button that cycles, for the reason he gave in the same message: he wants Apple
 * Music and Yandex Music adding. Cycling through three is a shortcut; cycling through five is a puzzle,
 * and a menu is the same single button either way.
 */
@Composable
private fun SearchSourceButton(vm: HomeViewModel) {
    var expanded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    // The order and what is hidden come from the reader's settings; see SearchSourceOrder.
    val sources = remember(expanded, editing) { com.alananasss.kittytune.data.local.SearchSourceOrder.visible() }

    Box {
        com.alananasss.kittytune.ui.common.Tip(str("search_source_tooltip")) {
            androidx.compose.material3.OutlinedButton(
                onClick = { expanded = true },
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Text(
                    text = if (vm.searchAllPlatforms) str("search_all_sources") else searchSourceName(vm.activeSearchSource),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
                Icon(
                    Icons.Rounded.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        androidx.compose.material3.DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(str("search_all_sources")) },
                leadingIcon = {
                    if (vm.searchAllPlatforms) Icon(Icons.Rounded.Check, contentDescription = null)
                    else Spacer(Modifier.size(24.dp))
                },
                onClick = {
                    expanded = false
                    vm.onSearchAllPlatforms()
                },
            )
            sources.forEach { source ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(searchSourceName(source)) },
                    leadingIcon = {
                        // The current one is marked rather than merely styled: a menu of three names with
                        // no indication of which is live reads as three actions, not as a choice.
                        if (source == vm.activeSearchSource && !vm.searchAllPlatforms) {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                        } else {
                            Spacer(Modifier.size(24.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        if (source != vm.activeSearchSource) vm.onSearchSourceChanged(source)
                    },
                )
            }
            androidx.compose.material3.HorizontalDivider()
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(str("search_sources_edit")) },
                leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                onClick = {
                    expanded = false
                    editing = true
                },
            )
        }
        if (editing) {
            com.alananasss.kittytune.ui.home.SearchSourceOrderDialog(
                onDismiss = { editing = false },
                onSaved = {
                    val fixed = com.alananasss.kittytune.data.local.SearchSourceOrder.fallbackFor(vm.activeSearchSource)
                    if (fixed != vm.activeSearchSource) vm.onSearchSourceChanged(fixed)
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun VerifiedFilterButton(vm: HomeViewModel) {
    val statusDescription = when {
        !vm.verifiedOnly -> null
        vm.trackVerificationStatus == TrackVerification.Status.VERIFIED && vm.verifiedTrackKeys.isNotEmpty() ->
            str("search_verified_count", vm.verifiedTrackKeys.size)
        vm.trackVerificationStatus == TrackVerification.Status.NO_MATCHES ->
            str("search_verified_no_matches")
        vm.trackVerificationStatus == TrackVerification.Status.UNAVAILABLE ->
            str("search_verified_unavailable")
        vm.trackVerificationStatus == TrackVerification.Status.INCONCLUSIVE ->
            str("search_verified_inconclusive")
        else -> null
    }
    com.alananasss.kittytune.ui.common.Tip(
        statusDescription ?: str("pref_verified_filter")
    ) {
        IconButton(
            onClick = { vm.onVerifiedFilterChanged(!vm.verifiedOnly) },
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = if (vm.verifiedOnly) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    Color.Transparent
                },
                contentColor = if (vm.verifiedOnly) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                },
            ),
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                Icons.Rounded.Verified,
                contentDescription = str("pref_verified_filter"),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SearchResults(
    vm: HomeViewModel,
    playerViewModel: PlayerViewModel,
    navController: NavController,
) {
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    com.alananasss.kittytune.core.BackHandler(enabled = vm.isSearching) {
        if (vm.canReturnToSearchOverview) {
            vm.returnToSearchOverview()
        } else {
            vm.clearSearch()
        }
        focusManager.clearFocus()
    }

    val hasQuery = vm.searchQuery.isNotBlank()
    // A fresh list for each source, for All, and for each query: it used to keep its scroll from the last one, which
    // opened the new results half way down.
    val listState = remember(vm.activeSearchSource, vm.searchAllPlatforms, vm.searchQuery) {
        androidx.compose.foundation.lazy.LazyListState()
    }

    // Detect end-of-list for load-more
    val shouldLoadMore by remember(listState) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalItems = listState.layoutInfo.totalItemsCount
            lastVisible >= totalItems - 3 && totalItems > 0
        }
    }
    LaunchedEffect(shouldLoadMore) {
        val canLoadMore = vm.activeSearchSource == SearchSource.YOUTUBE_MUSIC || vm.activeFilter != SearchFilter.ALL
        if (shouldLoadMore && hasQuery && canLoadMore && !vm.isSearchLoadingMore) {
            vm.loadMoreSearchResults()
        }
    }

    Column(
        Modifier.fillMaxSize().closesSuggestionsOnScroll(vm.suggester)
    ) {
        // ── Top bar: Source toggle + Filter chips ──
        val searchFilterScrollState = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(searchFilterScrollState)
                .horizontalMouseSwipe(searchFilterScrollState)
                .fadedHorizontalEdges(searchFilterScrollState, fadeLength = 24.dp)
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The platform first, so it stays put. It used to come after the filters, which some platforms do
            // not have, and jumped across the row whenever they appeared or went (issue #66). The filters now
            // slide in and out beside it.
            SearchSourceButton(vm)

            if (vm.verifiedFilterEnabled &&
                (vm.activeFilter == SearchFilter.ALL ||
                    vm.activeFilter == SearchFilter.TRACKS ||
                    vm.activeSearchSource == SearchSource.YOUTUBE ||
                    vm.activeSearchSource == SearchSource.YOUTUBE_MUSIC)
            ) {
                Spacer(Modifier.width(12.dp))
                VerifiedFilterButton(vm)
            }

            val hasFilters = vm.activeSearchSource in listOf(
                SearchSource.SOUNDCLOUD, SearchSource.SPOTIFY, SearchSource.DEEZER, SearchSource.TIDAL, SearchSource.QOBUZ,
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = hasFilters,
                enter = androidx.compose.animation.fadeIn(tween(220, delayMillis = 60)) +
                    androidx.compose.animation.expandHorizontally(tween(260, easing = FastOutSlowInEasing), expandFrom = Alignment.Start),
                exit = androidx.compose.animation.fadeOut(tween(140)) +
                    androidx.compose.animation.shrinkHorizontally(tween(240, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Start),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VerticalDivider(
                        modifier = Modifier.height(20.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    val filters = listOf(
                        SearchFilter.ALL,
                        SearchFilter.TRACKS,
                        SearchFilter.ARTISTS,
                        SearchFilter.PLAYLISTS,
                    )
                    com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup(
                        options = filters,
                        selectedOption = vm.activeFilter,
                        onOptionSelected = { vm.onFilterChanged(it) },
                        fillMaxWidth = false,
                        labelProvider = { filter ->
                            val label = when (filter) {
                                SearchFilter.ALL -> str("search_filter_all")
                                SearchFilter.TRACKS -> str("search_filter_tracks")
                                SearchFilter.ARTISTS -> str("lib_artists")
                                SearchFilter.PLAYLISTS -> str("lib_playlists")
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    )
                }
            }
        }

        val verifiedStatusText = when {
            !vm.verifiedFilterEnabled || !vm.verifiedOnly -> null
            vm.trackVerificationStatus == TrackVerification.Status.NO_MATCHES ->
                str("search_verified_no_matches")
            vm.trackVerificationStatus == TrackVerification.Status.UNAVAILABLE ->
                str("search_verified_unavailable")
            else -> null
        }
        if (verifiedStatusText != null) {
            Text(
                text = verifiedStatusText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
            )
        }

        // ── What is being typed, completed ──
        com.alananasss.kittytune.ui.home.SearchSuggestions(
            suggester = vm.suggester,
            sidePadding = 20.dp,
            onHit = { com.alananasss.kittytune.ui.home.openLibraryHit(it, vm, playerViewModel); focusManager.clearFocus() },
            onProposal = { vm.runRecentSearch(it); focusManager.clearFocus() },
        )

        // ── Loading bar ──
        val noSearchResultsYet =
            vm.searchResultsTracks.isEmpty() &&
                vm.searchResultsArtists.isEmpty() &&
                vm.searchResultsAlbums.isEmpty() &&
                vm.searchResultsPlaylists.isEmpty() &&
                vm.searchResultsYoutube.isEmpty() &&
                vm.searchResultsYoutubeMusic.isEmpty() &&
                vm.searchResultsSpotify.isEmpty() &&
                vm.searchResultsSpotifyAlbums.isEmpty() &&
                vm.searchResultsApple.isEmpty() &&
                vm.searchResultsDeezerTracks.isEmpty() &&
                vm.searchResultsDeezerAlbums.isEmpty() &&
                vm.searchResultsTidalTracks.isEmpty() &&
                vm.searchResultsTidalAlbums.isEmpty() &&
                vm.searchResultsQobuzTracks.isEmpty() &&
                vm.searchResultsQobuzAlbums.isEmpty()

        AnimatedVisibility(
            visible = vm.isSearchLoading && hasQuery && !noSearchResultsYet,
            enter = androidx.compose.animation.fadeIn(tween(180)) + androidx.compose.animation.expandVertically(tween(200)),
            exit = androidx.compose.animation.fadeOut(tween(180)) + androidx.compose.animation.shrinkVertically(tween(200)),
        ) {
            LinearWavyProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp)
                    .height(4.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }

        // What was searched for instead, when what was typed found nothing like itself (issue #66).
        val corrected = vm.searchCorrectedQuery
        if (hasQuery && corrected != null && vm.activeSearchSource == SearchSource.SOUNDCLOUD) {
            Text(
                text = str("search_showing_results_for", corrected),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }

        // ── Content ──
        if (!hasQuery) {
            // With an empty field: recent searches, a chart, and what the liked artists have
            // published — instead of the mood and genre chip walls this used to show (issue #56).
            com.alananasss.kittytune.ui.home.SearchLanding(
                vm = vm,
                playerViewModel = playerViewModel,
                onOpenCharts = { navController.navigate("charts") },
                onOpenNewReleases = { navController.navigate("new_releases") },
                onOpenTag = { tag -> navController.navigate("tag/${java.net.URLEncoder.encode(tag, "UTF-8")}") },
            )
        } else if (vm.isSearchLoading && noSearchResultsYet) {
            SearchResultsShimmer(
                filter = vm.activeFilter,
                source = vm.activeSearchSource,
                allPlatforms = vm.searchAllPlatforms,
            )
        } else {
            // Actual results
            if (vm.searchAllPlatforms) {
                AllPlatformsResults(vm, playerViewModel, listState)
            } else when (vm.activeSearchSource) {
                SearchSource.YOUTUBE -> YoutubeResults(vm, playerViewModel, listState)
                SearchSource.YOUTUBE_MUSIC -> YoutubeMusicResults(vm, playerViewModel, listState)
                SearchSource.SPOTIFY -> SpotifyResults(vm, playerViewModel, navController)
                // One list for both catalogues, because they produce the same type and behave the same way:
                // press a row, it goes and finds the song on a source that can play it (issue #33).
                SearchSource.APPLE_MUSIC, SearchSource.YANDEX_MUSIC ->
                    CatalogResults(vm, playerViewModel, listState)
                SearchSource.DEEZER -> ProviderResults(
                    tracks = vm.searchResultsDeezerTracks,
                    artists = vm.searchResultsDeezerArtists,
                    albums = vm.searchResultsDeezerAlbums,
                    playlists = vm.searchResultsDeezerPlaylists,
                    vm = vm,
                    playerViewModel = playerViewModel,
                    listState = listState
                )
                SearchSource.TIDAL -> ProviderResults(
                    tracks = vm.searchResultsTidalTracks,
                    artists = vm.searchResultsTidalArtists,
                    albums = vm.searchResultsTidalAlbums,
                    playlists = vm.searchResultsTidalPlaylists,
                    vm = vm,
                    playerViewModel = playerViewModel,
                    listState = listState
                )
                SearchSource.QOBUZ -> ProviderResults(
                    tracks = vm.searchResultsQobuzTracks,
                    artists = vm.searchResultsQobuzArtists,
                    albums = vm.searchResultsQobuzAlbums,
                    playlists = vm.searchResultsQobuzPlaylists,
                    vm = vm,
                    playerViewModel = playerViewModel,
                    listState = listState
                )
                SearchSource.SOUNDCLOUD -> SoundCloudResults(vm, playerViewModel, navController, listState)
            }
        }
    }
}

@Composable
private fun SourceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.Button(
        onClick = onClick,
        shapes = androidx.compose.material3.ButtonDefaults.shapes(),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
        ),
        border = if (!selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        modifier = Modifier.height(32.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/**
 * "All": one group per source that found something, each with its first few songs and a way into the full list of that
 * source. The source's name is the group's heading, so the reader sees where each song is from.
 */
@Composable
private fun AllPlatformsResults(
    vm: HomeViewModel,
    playerViewModel: PlayerViewModel,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val scTracks = rememberFilteredTracks(vm.searchResultsTracks)
    val spTracks = rememberFilteredTracks(vm.searchResultsSpotify)
    val dzTracks = rememberFilteredTracks(vm.searchResultsDeezerTracks)
    val tdTracks = rememberFilteredTracks(vm.searchResultsTidalTracks)
    val qbTracks = rememberFilteredTracks(vm.searchResultsQobuzTracks)
    val ymTracks = rememberFilteredTracks(vm.searchResultsYoutubeMusic)
    val groups = listOf(
        SearchSource.SOUNDCLOUD to scTracks,
        SearchSource.SPOTIFY to spTracks,
        SearchSource.DEEZER to dzTracks,
        SearchSource.TIDAL to tdTracks,
        SearchSource.QOBUZ to qbTracks,
        SearchSource.YOUTUBE_MUSIC to ymTracks,
    ).filter { it.second.isNotEmpty() }

    if (groups.isEmpty() && !vm.isSearchLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(str("search_no_results"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        groups.forEach { (source, tracks) ->
            item(key = "all-head-${source.name}") {
                com.alananasss.kittytune.ui.common.InlineSectionHeader(
                    title = searchSourceName(source),
                    titleStyle = MaterialTheme.typography.titleMedium,
                    actionTooltip = str("search_all_show_source"),
                    arrowSize = 22.dp,
                    onAction = { vm.onSearchSourceChanged(source) },
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
            }
            items(tracks.take(ALL_PER_SOURCE), key = { "all-${source.name}-${it.id}" }) { track ->
                SearchTrackRow(track, playerViewModel)
            }
        }
    }
}

private const val ALL_PER_SOURCE = 5

// ──────────────────────────────────────────────────────────────────────
//  SoundCloud Search Results
// ──────────────────────────────────────────────────────────────────────

@Composable
private fun SoundCloudResults(
    vm: HomeViewModel,
    playerViewModel: PlayerViewModel,
    navController: NavController,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val tracks = rememberFilteredTracks(vm.searchResultsTracks)
    val artists = rememberFilteredArtists(vm.searchResultsArtists)
    val rawAlbums = vm.searchResultsAlbums.toList()
    val rawPlaylists = vm.searchResultsPlaylists.toList()
    val albums = remember(rawAlbums, rawPlaylists) {
        TopResultRanker.selectSearchAlbums(albums = rawAlbums, extraPlaylists = rawPlaylists)
    }
    val nonAlbumPlaylists = remember(rawPlaylists, albums) {
        TopResultRanker.filterNonAlbumPlaylists(playlists = rawPlaylists, excludedAlbums = albums)
    }
    val allPlaylistsAndAlbums = remember(albums, rawPlaylists) {
        (albums + rawPlaylists).distinctBy { it.id }
    }

    val topResult = remember(artists, tracks, albums, nonAlbumPlaylists, vm.searchQuery) {
        TopResultRanker.findTopResult(
            query = vm.searchQuery,
            artists = artists,
            tracks = tracks,
            albums = albums,
            playlists = nonAlbumPlaylists,
            timesPicked = { key ->
                com.alananasss.kittytune.data.search.SearchPicks.timesPickedKey(vm.searchQuery, key)
            },
        )
    }

    val soundCloudPlaylistNavId: (Playlist) -> String = { playlist ->
        when {
            playlist.isTrackStation || playlist.permalinkUrl?.contains("track-stations") == true || playlist.urn?.contains("track-stations") == true -> "station:${playlist.numericId}"
            playlist.isArtistStation || playlist.permalinkUrl?.contains("artist-stations") == true || playlist.urn?.contains("artist-stations") == true -> "station_artist:${playlist.numericId}"
            playlist.urn?.startsWith("soundcloud:system-playlists:") == true -> "system_playlist:${playlist.urn}"
            playlist.id < 0 -> "local_playlist:${playlist.id}"
            else -> playlist.id.toString()
        }
    }

    if (tracks.isEmpty() && artists.isEmpty() && albums.isEmpty() && nonAlbumPlaylists.isEmpty() && !vm.isSearchLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = str("search_no_results"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val isArtistSearch = topResult is TopResult.Artist
    val topCollectionId = when (topResult) {
        is TopResult.Album -> topResult.playlist.id
        is TopResult.PlaylistMatch -> topResult.playlist.id
        else -> null
    }
    val remainingArtists = remember(artists, topResult) {
        artists.filter { it.id != (topResult as? TopResult.Artist)?.user?.id }
    }
    val artistAlbums = remember(albums, topResult) {
        if (isArtistSearch) {
            TopResultRanker.selectSearchAlbums(
                albums = albums,
                preferFullAlbums = true,
                artistHint = (topResult as TopResult.Artist).user,
            )
        } else {
            emptyList()
        }
    }
    val sideTracks = remember(tracks, artistAlbums, topResult) {
        when (topResult) {
            is TopResult.Artist -> TopResultRanker.filterArtistSearchTracks(
                tracks = tracks,
                albums = artistAlbums,
                isArtistSearch = true,
            )
            is TopResult.TrackMatch -> tracks.filter { it.id != topResult.track.id }.ifEmpty { tracks }
            else -> tracks
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availableWidth = maxWidth
        val isNarrow = maxWidth < 660.dp

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // ── ALL mode: grouped sections ──
            if (vm.activeFilter == SearchFilter.ALL) {
                if (topResult != null) {
                    searchTopResultSectionItems(
                        topResult = topResult,
                        allTracks = tracks,
                        sideTracks = sideTracks,
                        remainingArtists = remainingArtists,
                        artistAlbums = artistAlbums,
                        isNarrow = isNarrow,
                        isSpotify = false,
                        vm = vm,
                        playerViewModel = playerViewModel,
                        artistNavId = { it.profileNavId },
                        playlistNavId = soundCloudPlaylistNavId,
                    )

                    if (!isArtistSearch) {
                        if (remainingArtists.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                SectionHeader(
                                    title = str("search_filter_artists"),
                                    icon = Icons.Rounded.Person,
                                    onSeeAll = { vm.onFilterChanged(SearchFilter.ARTISTS) }
                                )
                                Spacer(Modifier.height(6.dp))
                                SearchArtistsShelf(remainingArtists) { user ->
                                    vm.noteOpenedArtist(user)
                                    playerViewModel.navigateToPlaylistId = user.profileNavId
                                }
                            }
                        }
                    }

                    val remainingPlaylists = (if (isArtistSearch) nonAlbumPlaylists else allPlaylistsAndAlbums)
                        .filter { it.id != topCollectionId }
                    if (remainingPlaylists.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(8.dp))
                            SectionHeader(
                                title = str("search_filter_playlists"),
                                icon = Icons.Rounded.QueueMusic,
                                onSeeAll = { vm.onFilterChanged(SearchFilter.PLAYLISTS) }
                            )
                            Spacer(Modifier.height(6.dp))
                            remainingPlaylists.take(4).forEach { playlist ->
                                SearchPlaylistRow(
                                    playlist,
                                    onRightClick = { playerViewModel.showPlaylistOptions(playlist) },
                                ) {
                                    val dest = soundCloudPlaylistNavId(playlist)
                                    vm.noteOpenedPlaylist(playlist, dest)
                                    playerViewModel.navigateToPlaylistId = dest
                                }
                            }
                        }
                    }
                } else {
                    if (isNarrow) {
                        if (tracks.isNotEmpty()) {
                            item {
                                SectionHeader(
                                    title = str("search_filter_tracks"),
                                    icon = Icons.Rounded.MusicNote,
                                    onSeeAll = { vm.onFilterChanged(SearchFilter.TRACKS) }
                                )
                                Spacer(Modifier.height(8.dp))
                                tracks.take(5).forEach { track ->
                                    SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
                                }
                            }
                        }
                        if (allPlaylistsAndAlbums.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(14.dp))
                                SectionHeader(
                                    title = str("search_filter_playlists"),
                                    icon = Icons.Rounded.QueueMusic,
                                    onSeeAll = { vm.onFilterChanged(SearchFilter.PLAYLISTS) }
                                )
                                Spacer(Modifier.height(8.dp))
                                allPlaylistsAndAlbums.take(4).forEach { playlist ->
                                    SearchPlaylistRow(
                                        playlist,
                                        onRightClick = { playerViewModel.showPlaylistOptions(playlist) },
                                    ) {
                                        val dest = soundCloudPlaylistNavId(playlist)
                                        vm.noteOpenedPlaylist(playlist, dest)
                                        playerViewModel.navigateToPlaylistId = dest
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    if (tracks.isNotEmpty()) {
                                        SectionHeader(
                                            title = str("search_filter_tracks"),
                                            icon = Icons.Rounded.MusicNote,
                                            onSeeAll = { vm.onFilterChanged(SearchFilter.TRACKS) }
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        tracks.take(5).forEach { track ->
                                            SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    if (allPlaylistsAndAlbums.isNotEmpty()) {
                                        SectionHeader(
                                            title = str("search_filter_playlists"),
                                            icon = Icons.Rounded.QueueMusic,
                                            onSeeAll = { vm.onFilterChanged(SearchFilter.PLAYLISTS) }
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        allPlaylistsAndAlbums.take(4).forEach { playlist ->
                                            SearchPlaylistRow(
                                                playlist,
                                                onRightClick = { playerViewModel.showPlaylistOptions(playlist) },
                                            ) {
                                                val dest = soundCloudPlaylistNavId(playlist)
                                                vm.noteOpenedPlaylist(playlist, dest)
                                                playerViewModel.navigateToPlaylistId = dest
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        // ── TRACKS filter ──
        else if (vm.activeFilter == SearchFilter.TRACKS) {
            items(tracks) { track ->
                SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
            }
            if (vm.isSearchLoadingMore) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularWavyProgressIndicator(Modifier.size(28.dp))
                    }
                }
            }
        }
        // ── ARTISTS filter ──
        else if (vm.activeFilter == SearchFilter.ARTISTS) {
            searchArtistsGridSection(
                artists = artists,
                availableWidth = availableWidth,
                keyPrefix = "sc-artist",
            ) { user ->
                vm.noteOpenedArtist(user)
                playerViewModel.navigateToPlaylistId = user.profileNavId
            }
            if (vm.isSearchLoadingMore) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularWavyProgressIndicator(Modifier.size(28.dp))
                    }
                }
            }
        }
        // ── PLAYLISTS filter (albums + playlists combined) ──
        else if (vm.activeFilter == SearchFilter.PLAYLISTS) {
            items(allPlaylistsAndAlbums) { playlist ->
                SearchPlaylistRow(
                    playlist,
                    onRightClick = { playerViewModel.showPlaylistOptions(playlist) },
                ) {
                    val dest = soundCloudPlaylistNavId(playlist)
                    vm.noteOpenedPlaylist(playlist, dest)
                    playerViewModel.navigateToPlaylistId = dest
                }
            }
            if (vm.isSearchLoadingMore) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularWavyProgressIndicator(Modifier.size(28.dp))
                    }
                }
            }
        }
    }
    }
}

// ──────────────────────────────────────────────────────────────────────
//  Audio Provider (Deezer, Tidal, Qobuz) Search Results
// ──────────────────────────────────────────────────────────────────────

@Composable
private fun ProviderResults(
    tracks: List<com.alananasss.kittytune.domain.Track>,
    artists: List<com.alananasss.kittytune.domain.User>,
    albums: List<com.alananasss.kittytune.domain.Playlist>,
    playlists: List<com.alananasss.kittytune.domain.Playlist>,
    vm: HomeViewModel,
    playerViewModel: PlayerViewModel,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val tracks = rememberFilteredTracks(tracks)
    val artists = rememberFilteredArtists(artists)
    val rawAlbums = albums.toList()
    val rawPlaylists = playlists.toList()
    val albumsList = remember(rawAlbums, rawPlaylists) {
        TopResultRanker.selectSearchAlbums(albums = rawAlbums, extraPlaylists = rawPlaylists)
    }
    val playlistsList = remember(rawPlaylists, albumsList) {
        TopResultRanker.filterNonAlbumPlaylists(playlists = rawPlaylists, excludedAlbums = albumsList)
    }
    val allPlaylistsAndAlbums = remember(albumsList, rawPlaylists) {
        (albumsList + rawPlaylists).distinctBy { it.id }
    }
    val topResult = remember(artists, tracks, albumsList, playlistsList, vm.searchQuery) {
        TopResultRanker.findTopResult(
            query = vm.searchQuery,
            artists = artists,
            tracks = tracks,
            albums = albumsList,
            playlists = playlistsList,
            timesPicked = { key ->
                com.alananasss.kittytune.data.search.SearchPicks.timesPickedKey(vm.searchQuery, key)
            },
        )
    }

    if (tracks.isEmpty() && artists.isEmpty() && albumsList.isEmpty() && playlistsList.isEmpty() && !vm.isSearchLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = str("search_no_results"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val isArtistSearch = topResult is TopResult.Artist
    val topCollectionId = when (topResult) {
        is TopResult.Album -> topResult.playlist.id
        is TopResult.PlaylistMatch -> topResult.playlist.id
        else -> null
    }
    val remainingArtists = remember(artists, topResult) {
        artists.filter { it.id != (topResult as? TopResult.Artist)?.user?.id }
    }
    val artistAlbums = remember(albumsList, topResult) {
        if (isArtistSearch) {
            TopResultRanker.selectSearchAlbums(
                albums = albumsList,
                preferFullAlbums = true,
                artistHint = (topResult as TopResult.Artist).user,
            )
        } else {
            emptyList()
        }
    }
    val sideTracks = remember(tracks, artistAlbums, topResult) {
        when (topResult) {
            is TopResult.Artist -> TopResultRanker.filterArtistSearchTracks(
                tracks = tracks,
                albums = artistAlbums,
                isArtistSearch = true,
            )
            is TopResult.TrackMatch -> tracks.filter { it.id != topResult.track.id }.ifEmpty { tracks }
            else -> tracks
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availableWidth = maxWidth
        val isNarrow = maxWidth < 660.dp

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (vm.activeFilter == SearchFilter.ALL) {
                if (topResult != null) {
                    searchTopResultSectionItems(
                        topResult = topResult,
                        allTracks = tracks,
                        sideTracks = sideTracks,
                        remainingArtists = remainingArtists,
                        artistAlbums = artistAlbums,
                        isNarrow = isNarrow,
                        isSpotify = false,
                        vm = vm,
                        playerViewModel = playerViewModel,
                        artistNavId = { it.urn ?: it.id.toString() },
                        playlistNavId = { it.urn ?: it.id.toString() },
                    )

                    if (!isArtistSearch) {
                        if (remainingArtists.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                SectionHeader(
                                    title = str("search_filter_artists"),
                                    icon = Icons.Rounded.Person,
                                    onSeeAll = { vm.onFilterChanged(SearchFilter.ARTISTS) }
                                )
                                Spacer(Modifier.height(6.dp))
                                SearchArtistsShelf(remainingArtists) { user ->
                                    vm.noteOpenedArtist(user)
                                    playerViewModel.navigateToPlaylistId = user.urn ?: user.id.toString()
                                }
                            }
                        }
                    }

                    val remainingPlaylists = (if (isArtistSearch) playlistsList else allPlaylistsAndAlbums)
                        .filter { it.id != topCollectionId }
                    if (remainingPlaylists.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(8.dp))
                            SectionHeader(
                                title = str("search_filter_playlists"),
                                icon = Icons.Rounded.QueueMusic,
                                onSeeAll = { vm.onFilterChanged(SearchFilter.PLAYLISTS) }
                            )
                            Spacer(Modifier.height(6.dp))
                            remainingPlaylists.take(4).forEach { playlist ->
                                SearchPlaylistRow(
                                    playlist,
                                    onRightClick = { playerViewModel.showPlaylistOptions(playlist) },
                                ) {
                                    val dest = playlist.urn ?: playlist.id.toString()
                                    vm.noteOpenedPlaylist(playlist, dest)
                                    playerViewModel.navigateToPlaylistId = dest
                                }
                            }
                        }
                    }
                } else {
                    if (isNarrow) {
                        if (tracks.isNotEmpty()) {
                            item {
                                SectionHeader(
                                    title = str("search_filter_tracks"),
                                    icon = Icons.Rounded.MusicNote,
                                    onSeeAll = { vm.onFilterChanged(SearchFilter.TRACKS) }
                                )
                                Spacer(Modifier.height(8.dp))
                                tracks.take(5).forEach { track ->
                                    SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
                                }
                            }
                        }
                        if (allPlaylistsAndAlbums.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(14.dp))
                                SectionHeader(
                                    title = str("search_filter_playlists"),
                                    icon = Icons.Rounded.QueueMusic,
                                    onSeeAll = { vm.onFilterChanged(SearchFilter.PLAYLISTS) }
                                )
                                Spacer(Modifier.height(8.dp))
                                allPlaylistsAndAlbums.take(4).forEach { playlist ->
                                    SearchPlaylistRow(
                                        playlist,
                                        onRightClick = { playerViewModel.showPlaylistOptions(playlist) },
                                    ) {
                                        val dest = playlist.urn ?: playlist.id.toString()
                                        vm.noteOpenedPlaylist(playlist, dest)
                                        playerViewModel.navigateToPlaylistId = dest
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    if (tracks.isNotEmpty()) {
                                        SectionHeader(
                                            title = str("search_filter_tracks"),
                                            icon = Icons.Rounded.MusicNote,
                                            onSeeAll = { vm.onFilterChanged(SearchFilter.TRACKS) }
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        tracks.take(5).forEach { track ->
                                            SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    if (allPlaylistsAndAlbums.isNotEmpty()) {
                                        SectionHeader(
                                            title = str("search_filter_playlists"),
                                            icon = Icons.Rounded.QueueMusic,
                                            onSeeAll = { vm.onFilterChanged(SearchFilter.PLAYLISTS) }
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        allPlaylistsAndAlbums.take(4).forEach { playlist ->
                                            SearchPlaylistRow(
                                                playlist,
                                                onRightClick = { playerViewModel.showPlaylistOptions(playlist) },
                                            ) {
                                                val dest = playlist.urn ?: playlist.id.toString()
                                                vm.noteOpenedPlaylist(playlist, dest)
                                                playerViewModel.navigateToPlaylistId = dest
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (vm.activeFilter == SearchFilter.TRACKS) {
            items(tracks) { track ->
                SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
            }
        } else if (vm.activeFilter == SearchFilter.ARTISTS) {
            searchArtistsGridSection(
                artists = artists,
                availableWidth = availableWidth,
                keyPrefix = "prov-artist",
            ) { user ->
                vm.noteOpenedArtist(user)
                playerViewModel.navigateToPlaylistId = user.urn ?: user.id.toString()
            }
        } else if (vm.activeFilter == SearchFilter.PLAYLISTS) {
            items(allPlaylistsAndAlbums) { playlist ->
                SearchPlaylistRow(
                    playlist,
                    onRightClick = { playerViewModel.showPlaylistOptions(playlist) },
                ) {
                    val dest = playlist.urn ?: playlist.id.toString()
                    vm.noteOpenedPlaylist(playlist, dest)
                    playerViewModel.navigateToPlaylistId = dest
                }
            }
        }
    }
    }
}

// ──────────────────────────────────────────────────────────────────────
//  YouTube Search Results
// ──────────────────────────────────────────────────────────────────────

@Composable
private fun YoutubeResults(
    vm: HomeViewModel,
    playerViewModel: PlayerViewModel,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val tracks = rememberFilteredTracks(vm.searchResultsYoutube)

    if (tracks.isEmpty() && !vm.isSearchLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = str(if (vm.youtubeSearchFailed) "search_youtube_refused" else "search_no_results"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(tracks) { track ->
            SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
        }
    }
}

@Composable
private fun YoutubeMusicResults(
    vm: HomeViewModel,
    playerViewModel: PlayerViewModel,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val tracks = rememberFilteredTracks(vm.searchResultsYoutubeMusic)

    if (tracks.isEmpty() && !vm.isSearchLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = str(if (vm.youtubeSearchFailed) "search_youtube_refused" else "search_no_results"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(tracks) { track ->
            SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
        }
        if (vm.isSearchLoadingMore) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularWavyProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────
//  Spotify Search Results
// ──────────────────────────────────────────────────────────────────────

@Composable
private fun CatalogResults(
    vm: HomeViewModel,
    playerViewModel: PlayerViewModel,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    if (vm.searchResultsApple.isEmpty() && !vm.isSearchLoading) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                // "Nothing matched" and "this is not available where you are" look identical as an empty
                // list and are not the same thing to read. Yandex has two such states — no token, and a
                // country it does not serve — so it says which (issue #33).
                text = when (vm.yandexNotice) {
                    YandexNotice.NOT_CONNECTED -> str("yandex_not_connected")
                    YandexNotice.REGION_BLOCKED -> str("yandex_region_blocked")
                    YandexNotice.FAILED -> str("yandex_failed")
                    null -> str("search_no_results")
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    ) {
        // Said once at the top rather than on every row: these results come from a catalogue, and pressing
        // one goes looking for the same song somewhere it can be played. Better to explain the rule than to
        // decorate forty rows with the same badge (issue #33).
        item {
            Text(
                text = when (vm.activeSearchSource) {
                    SearchSource.YANDEX_MUSIC -> str("search_yandex_notice")
                    else -> str("search_apple_music_notice")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        items(vm.searchResultsApple, key = { it.key }) { song ->
            CatalogSongRow(
                song = song,
                resolving = vm.resolvingAppleSongId == song.key,
                onClick = {
                    vm.resolveAppleSong(song) { track ->
                        if (track != null) {
                            playerViewModel.playPlaylist(listOf(track), 0)
                        } else {
                            playerViewModel.notify(str("search_apple_music_unplayable"))
                        }
                    }
                },
            )
        }
    }
}

/**
 * One catalogue entry.
 *
 * Shaped like the other search rows on purpose — artwork, title, artist — because it is the same kind of
 * thing to the person reading it. What is different is only what happens on a press, and the spinner in
 * place of nothing is what says so: this press is a search, and it takes as long as a search does.
 */
@Composable
private fun CatalogSongRow(
    song: com.alananasss.kittytune.data.catalog.CatalogSong,
    resolving: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = !resolving, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        coil3.compose.AsyncImage(
            model = song.artworkUrl,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(song.artist, song.album).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (resolving) {
            CircularWavyProgressIndicator(modifier = Modifier.size(20.dp))
        } else if (song.durationMs > 0L) {
            Text(
                text = com.alananasss.kittytune.utils.makeTimeString(song.durationMs),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SpotifyResults(
    vm: HomeViewModel,
    playerViewModel: PlayerViewModel,
    navController: NavController,
) {
    val spotifyTracks = rememberFilteredTracks(vm.searchResultsSpotify)
    val rawSpotifyUsers = remember(vm.searchResultsSpotifyArtists.toList()) {
        vm.searchResultsSpotifyArtists.map { it.toUser() }
    }
    val spotifyUsers = rememberFilteredArtists(rawSpotifyUsers)
    val spotifyAlbumsRaw = vm.searchResultsSpotifyAlbums.toList()
    val spotifyAlbums = remember(spotifyAlbumsRaw) { spotifyAlbumsRaw.map { it.toPlaylist() } }
    val spotifyAlbumArtists = remember(spotifyAlbumsRaw, spotifyAlbums) {
        spotifyAlbums.zip(spotifyAlbumsRaw).associate { (pl, raw) -> pl.id to raw.artistName }
    }
    val spotifyPlaylists = remember(vm.searchResultsSpotifyPlaylists.toList()) {
        vm.searchResultsSpotifyPlaylists.map { it.toPlaylist() }
    }
    val spotifyTopUris = vm.searchResultsSpotifyTopUris.toList()

    val hasTracks = spotifyTracks.isNotEmpty()
    val hasArtists = spotifyUsers.isNotEmpty()
    val hasPlaylistsOrAlbums = spotifyPlaylists.isNotEmpty() || spotifyAlbums.isNotEmpty()

    val topResult = remember(spotifyUsers, spotifyTracks, spotifyAlbums, spotifyPlaylists, spotifyTopUris, vm.searchQuery) {
        TopResultRanker.findTopResult(
            query = vm.searchQuery,
            artists = spotifyUsers,
            tracks = spotifyTracks,
            albums = spotifyAlbums,
            playlists = spotifyPlaylists,
            albumArtistResolver = { spotifyAlbumArtists[it.id] ?: it.user?.username },
            providerTopUris = spotifyTopUris,
            timesPicked = { key ->
                com.alananasss.kittytune.data.search.SearchPicks.timesPickedKey(vm.searchQuery, key)
            },
        )
    }

    val spotifyArtistNavId: (User) -> String = { user ->
        val cleanId = user.permalink ?: user.urn?.removePrefix("spotify:artist:") ?: user.id.toString()
        "spotify_artist:$cleanId"
    }
    val spotifyPlaylistNavId: (Playlist) -> String = { playlist ->
        playlist.urn ?: if (playlist.isRealAlbum) "spotify:album:${playlist.permalink ?: playlist.id}" else "spotify:playlist:${playlist.permalink ?: playlist.id}"
    }

    if (!hasTracks && !hasArtists && !hasPlaylistsOrAlbums && !vm.isSearchLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = str("search_no_results"),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val isArtistSearch = topResult is TopResult.Artist
    val remainingSpotifyArtists = remember(spotifyUsers, topResult) {
        spotifyUsers.filter { it.id != (topResult as? TopResult.Artist)?.user?.id }
    }
    val artistSpotifyAlbums = remember(spotifyAlbums, spotifyAlbumArtists, topResult) {
        if (isArtistSearch) {
            TopResultRanker.selectSearchAlbums(
                albums = spotifyAlbums,
                preferFullAlbums = true,
                artistHint = (topResult as TopResult.Artist).user,
                albumArtistResolver = { spotifyAlbumArtists[it.id] ?: it.user?.username },
            )
        } else {
            emptyList()
        }
    }
    val sideTracks = remember(spotifyTracks, artistSpotifyAlbums, topResult) {
        when (topResult) {
            is TopResult.Artist -> TopResultRanker.filterArtistSearchTracks(
                tracks = spotifyTracks,
                albums = artistSpotifyAlbums,
                isArtistSearch = true,
            )
            is TopResult.TrackMatch -> spotifyTracks.filter { it.id != topResult.track.id }.ifEmpty { spotifyTracks }
            else -> spotifyTracks
        }
    }
    val allSpotifyCollections = remember(spotifyAlbums, spotifyPlaylists) {
        (spotifyAlbums + spotifyPlaylists).distinctBy { it.id }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availableWidth = maxWidth
        val isNarrow = maxWidth < 660.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val topCollectionId = if (vm.activeFilter == SearchFilter.ALL) {
                when (topResult) {
                    is TopResult.Album -> topResult.playlist.id
                    is TopResult.PlaylistMatch -> topResult.playlist.id
                    else -> null
                }
            } else null

            if (vm.activeFilter == SearchFilter.ALL) {
                if (topResult != null) {
                    searchTopResultSectionItems(
                        topResult = topResult,
                        allTracks = spotifyTracks,
                        sideTracks = sideTracks,
                        remainingArtists = remainingSpotifyArtists,
                        artistAlbums = artistSpotifyAlbums,
                        albumSubtitleResolver = { album ->
                            listOfNotNull(
                                spotifyAlbumArtists[album.id]?.takeIf { it.isNotBlank() },
                                album.releaseDate?.take(4)?.takeIf { it.isNotBlank() },
                            ).joinToString(" · ").ifBlank { album.user?.username.orEmpty() }
                        },
                        isNarrow = isNarrow,
                        isSpotify = true,
                        vm = vm,
                        playerViewModel = playerViewModel,
                        artistNavId = spotifyArtistNavId,
                        playlistNavId = spotifyPlaylistNavId,
                    )

                    if (!isArtistSearch) {
                        if (remainingSpotifyArtists.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                SectionHeader(
                                    title = str("lib_artists"),
                                    icon = Icons.Rounded.Person,
                                    onSeeAll = { vm.onFilterChanged(SearchFilter.ARTISTS) }
                                )
                                Spacer(Modifier.height(6.dp))
                                SearchArtistsShelf(remainingSpotifyArtists) { artist ->
                                    vm.noteOpenedArtist(artist)
                                    playerViewModel.navigateToPlaylistId = spotifyArtistNavId(artist)
                                }
                            }
                        }
                    }
                }
            } else if (hasArtists && vm.activeFilter == SearchFilter.ARTISTS) {
                searchArtistsGridSection(
                    artists = spotifyUsers,
                    availableWidth = availableWidth,
                    keyPrefix = "sp-artist",
                ) { artist ->
                    vm.noteOpenedArtist(artist)
                    playerViewModel.navigateToPlaylistId = spotifyArtistNavId(artist)
                }
            }

            // TRACKS SECTION (when no top result was shown in ALL, or when in TRACKS filter)
            if (hasTracks && (vm.activeFilter == SearchFilter.TRACKS || (topResult == null && vm.activeFilter == SearchFilter.ALL))) {
                if (vm.activeFilter == SearchFilter.ALL) {
                    item {
                        SectionHeader(
                            title = str("search_filter_tracks"),
                            icon = Icons.Rounded.MusicNote,
                            onSeeAll = { vm.onFilterChanged(SearchFilter.TRACKS) }
                        )
                    }
                    item {
                        spotifyTracks.take(5).forEach { track ->
                            SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
                        }
                    }
                } else {
                    items(spotifyTracks.size) { index ->
                        val track = spotifyTracks[index]
                        SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
                    }
                }
            }

            // PLAYLISTS SECTION (albums + playlists combined, except artist-search ALL where Albums shelf already renders albums)
            if (vm.activeFilter == SearchFilter.ALL || vm.activeFilter == SearchFilter.PLAYLISTS) {
                val basePlaylists = when {
                    vm.activeFilter == SearchFilter.PLAYLISTS -> allSpotifyCollections
                    isArtistSearch -> spotifyPlaylists
                    else -> allSpotifyCollections
                }
                val visiblePlaylists = basePlaylists.filter { it.id != topCollectionId }

                if (visiblePlaylists.isNotEmpty()) {
                    if (vm.activeFilter == SearchFilter.ALL) {
                        item {
                            Spacer(Modifier.height(8.dp))
                            SectionHeader(
                                title = str("lib_playlists"),
                                icon = Icons.Rounded.QueueMusic,
                                onSeeAll = { vm.onFilterChanged(SearchFilter.PLAYLISTS) }
                            )
                        }
                        item {
                            visiblePlaylists.take(4).forEach { playlist ->
                                SearchPlaylistRow(
                                    playlist,
                                    onRightClick = { playerViewModel.showPlaylistOptions(playlist) },
                                ) {
                                    val navId = spotifyPlaylistNavId(playlist)
                                    vm.noteOpenedPlaylist(playlist, navId)
                                    playerViewModel.navigateToPlaylistId = navId
                                }
                            }
                        }
                    } else {
                        items(visiblePlaylists.size) { index ->
                            val playlist = visiblePlaylists[index]
                            SearchPlaylistRow(
                                playlist,
                                onRightClick = { playerViewModel.showPlaylistOptions(playlist) },
                            ) {
                                val navId = spotifyPlaylistNavId(playlist)
                                vm.noteOpenedPlaylist(playlist, navId)
                                playerViewModel.navigateToPlaylistId = navId
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Same station-marker resolution as the Android home screen. */
internal fun getStationNavId(playlist: Playlist): String {
    val isLikedBy = playlist.permalinkUrl == "liked_by_marker"
    val isArtistStation = playlist.permalinkUrl == "artist_station_marker"
    val isTrackStation = playlist.permalinkUrl == "track_station_marker"
    val isYoutubeRadio = playlist.permalinkUrl?.startsWith("yt_radio:") == true
    val isSpotifyRadio = playlist.permalinkUrl?.startsWith("spotify_radio:") == true || playlist.permalinkUrl?.startsWith("spotify:") == true
    val isSystemPlaylist = playlist.urn?.startsWith("soundcloud:system-playlists:") == true

    return when {
        isSystemPlaylist -> "system_playlist:${playlist.urn}"
        isLikedBy -> "liked_by:${playlist.id}"
        isArtistStation -> "station_artist:${playlist.id}"
        isYoutubeRadio -> playlist.permalinkUrl!!
        isSpotifyRadio -> playlist.permalinkUrl!!
        isTrackStation -> "station:${playlist.id}"
        else -> playlist.id.toString()
    }
}

// ──────────────────────────────────────────────────────────────────────
//  Search Result Row Components
// ──────────────────────────────────────────────────────────────────────

/**
 * A section's title, which is also the way to see all of it: the title and an arrow right after it. "See all" sat
 * at the far right of the row, a long way from where the eye and the pointer were (issue #66).
 */
@Composable
private fun SectionHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onSeeAll: () -> Unit,
) {
    com.alananasss.kittytune.ui.common.InlineSectionHeader(
        title = title,
        icon = icon,
        titleStyle = MaterialTheme.typography.titleSmall,
        actionTooltip = str("search_see_all"),
        arrowSize = 20.dp,
        onAction = onSeeAll,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchTrackRow(track: Track, playerViewModel: PlayerViewModel, onOpened: () -> Unit = {}) {
    val isVerifiedMatch = LocalVerifiedFilterOn.current &&
        TrackVerification.keyOf(track) in LocalVerifiedTrackKeys.current
    val durationMs = track.effectiveFullDurationMs ?: track.durationMs ?: 0L
    val minutes = durationMs / 60000
    val seconds = (durationMs % 60000) / 1000
    val durationText = if (durationMs > 0) "${minutes}:${seconds.toString().padStart(2, '0')}" else ""

    TextButton(
        onClick = {
            onOpened()
            playerViewModel.playPlaylist(listOf(track), 0)
        },
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .onClick(
                matcher = PointerMatcher.mouse(PointerButton.Secondary),
                onClick = { playerViewModel.showTrackOptions(track) }
            )
    ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = track.fullResArtwork,
            contentDescription = null,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = track.title ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (track.isGoPlus) {
                    Spacer(Modifier.width(6.dp))
                    com.alananasss.kittytune.ui.common.GoPlusBadge(compact = true)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtistLinkText(
                    track = track,
                    onArtistClick = playerViewModel::navigateToTrackArtist,
                    text = track.displayArtist.ifBlank { track.user?.username.orEmpty() },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isVerifiedMatch) {
                    Spacer(Modifier.width(3.dp))
                    Icon(
                        Icons.Rounded.Verified,
                        str("search_verified_track"),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(12.dp),
                    )
                } else if (track.user?.verified == true) {
                    Spacer(Modifier.width(3.dp))
                    Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                }
                // A search result is exactly where you cannot tell whether you already have the
                // track, which is what the markers are for (issue #33).
                com.alananasss.kittytune.ui.common.TrackRowSocialMarkers(track)
            }
        }
        if (durationText.isNotEmpty()) {
            Text(
                text = durationText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
    }
}

/**
 * Shared Top Result hero layout block used across SoundCloud, Spotify, Deezer, Tidal, and Qobuz.
 *
 * When the winning top result is an [TopResult.Artist], applies the dedicated artist-search
 * arrangement:
 *  - Left column: Top Result hero card + horizontal scrollable Artists shelf aligned to the card width.
 *  - Right column: Horizontal scrollable Albums shelf (strictly albums, never playlists) + Tracks
 *    underneath (excluding tracks that already belong to an album).
 *
 * For Track, Album, and Playlist top results, preserves the standard Top Result + Tracks side-by-side block.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.searchTopResultSectionItems(
    topResult: TopResult,
    allTracks: List<Track>,
    sideTracks: List<Track>,
    remainingArtists: List<User> = emptyList(),
    artistAlbums: List<Playlist> = emptyList(),
    albumSubtitleResolver: ((Playlist) -> String)? = null,
    isNarrow: Boolean,
    isSpotify: Boolean,
    vm: HomeViewModel,
    playerViewModel: PlayerViewModel,
    artistNavId: (User) -> String,
    playlistNavId: (Playlist) -> String,
) {
    val headerIcon = when (topResult.kind) {
        TopResultKind.ARTIST -> Icons.Rounded.Person
        TopResultKind.TRACK -> Icons.Rounded.MusicNote
        TopResultKind.ALBUM -> Icons.Rounded.Album
        TopResultKind.PLAYLIST -> Icons.Rounded.QueueMusic
    }
    val headerFilter = when (topResult.kind) {
        TopResultKind.ARTIST -> SearchFilter.ARTISTS
        TopResultKind.TRACK -> SearchFilter.TRACKS
        TopResultKind.ALBUM, TopResultKind.PLAYLIST -> SearchFilter.PLAYLISTS
    }
    val isArtistLayout = topResult is TopResult.Artist

    @Composable
    fun HeroCardContent() {
        val isCurrentTrackPlaying = topResult is TopResult.TrackMatch &&
            playerViewModel.uiCurrentTrack?.id == topResult.track.id &&
            playerViewModel.isPlaying

        val onPrimaryClick: () -> Unit = {
            when (topResult) {
                is TopResult.Artist -> {
                    vm.noteOpenedArtist(topResult.user)
                    playerViewModel.navigateToPlaylistId = artistNavId(topResult.user)
                }
                is TopResult.TrackMatch -> {
                    if (isCurrentTrackPlaying) {
                        playerViewModel.togglePlayPause()
                    } else {
                        vm.noteOpenedTrack(topResult.track)
                        val queue = listOf(topResult.track) + allTracks.filter { it.id != topResult.track.id }
                        playerViewModel.playPlaylist(queue, 0)
                    }
                }
                is TopResult.Album -> {
                    val dest = playlistNavId(topResult.playlist)
                    vm.noteOpenedPlaylist(topResult.playlist, dest)
                    playerViewModel.navigateToPlaylistId = dest
                }
                is TopResult.PlaylistMatch -> {
                    val dest = playlistNavId(topResult.playlist)
                    vm.noteOpenedPlaylist(topResult.playlist, dest)
                    playerViewModel.navigateToPlaylistId = dest
                }
            }
        }

        val onPlayClick: () -> Unit = {
            when (topResult) {
                is TopResult.Artist -> {
                    vm.noteOpenedArtist(topResult.user)
                    val normArtist = TopResultRanker.normalize(topResult.user.username.orEmpty())
                    val matchingArtistTracks = allTracks.filter { t ->
                        TopResultRanker.normalize(t.displayArtist) == normArtist ||
                            TopResultRanker.normalize(t.user?.username.orEmpty()) == normArtist
                    }
                    val toPlay = matchingArtistTracks.ifEmpty { allTracks }
                    if (toPlay.isNotEmpty()) {
                        playerViewModel.playPlaylist(toPlay, 0)
                    } else {
                        playerViewModel.navigateToPlaylistId = artistNavId(topResult.user)
                    }
                }
                is TopResult.TrackMatch -> onPrimaryClick()
                is TopResult.Album -> {
                    val dest = playlistNavId(topResult.playlist)
                    vm.noteOpenedPlaylist(topResult.playlist, dest)
                    val preloaded = topResult.playlist.tracks
                    if (!preloaded.isNullOrEmpty()) {
                        playerViewModel.playPlaylist(preloaded, 0)
                    } else {
                        playerViewModel.navigateToPlaylistId = dest
                    }
                }
                is TopResult.PlaylistMatch -> {
                    val dest = playlistNavId(topResult.playlist)
                    vm.noteOpenedPlaylist(topResult.playlist, dest)
                    val preloaded = topResult.playlist.tracks
                    if (!preloaded.isNullOrEmpty()) {
                        playerViewModel.playPlaylist(preloaded, 0)
                    } else {
                        playerViewModel.navigateToPlaylistId = dest
                    }
                }
            }
        }

        val onSecondaryAction: (() -> Unit)? = when (topResult) {
            is TopResult.Artist -> ({
                vm.noteOpenedArtist(topResult.user)
                playerViewModel.navigateToPlaylistId = artistNavId(topResult.user)
            })
            is TopResult.TrackMatch -> ({ playerViewModel.showTrackOptions(topResult.track) })
            is TopResult.Album -> ({ playerViewModel.showPlaylistOptions(topResult.playlist) })
            is TopResult.PlaylistMatch -> ({ playerViewModel.showPlaylistOptions(topResult.playlist) })
        }

        val onRightClick: (() -> Unit)? = when (topResult) {
            is TopResult.Artist -> null
            is TopResult.TrackMatch -> ({ playerViewModel.showTrackOptions(topResult.track) })
            is TopResult.Album -> ({ playerViewModel.showPlaylistOptions(topResult.playlist) })
            is TopResult.PlaylistMatch -> ({ playerViewModel.showPlaylistOptions(topResult.playlist) })
        }

        SearchTopResultHeroCard(
            result = topResult,
            onPrimaryClick = onPrimaryClick,
            onPlayClick = onPlayClick,
            onSecondaryAction = onSecondaryAction,
            onRightClick = onRightClick,
            isCurrentlyPlaying = isCurrentTrackPlaying,
            isSpotify = isSpotify,
            showTopResultBadge = false,
        )
    }

    if (isNarrow) {
        item {
            SectionHeader(
                title = str("search_top_result"),
                icon = headerIcon,
                onSeeAll = { vm.onFilterChanged(headerFilter) }
            )
            Spacer(Modifier.height(6.dp))
            HeroCardContent()
        }
        if (isArtistLayout && remainingArtists.isNotEmpty()) {
            item {
                Spacer(Modifier.height(14.dp))
                SectionHeader(
                    title = str("search_filter_artists"),
                    icon = Icons.Rounded.Person,
                    onSeeAll = { vm.onFilterChanged(SearchFilter.ARTISTS) }
                )
                Spacer(Modifier.height(6.dp))
                SearchArtistsShelf(remainingArtists) { user ->
                    vm.noteOpenedArtist(user)
                    playerViewModel.navigateToPlaylistId = artistNavId(user)
                }
            }
        }
        if (isArtistLayout && artistAlbums.isNotEmpty()) {
            item {
                Spacer(Modifier.height(14.dp))
                SectionHeader(
                    title = str("lib_albums"),
                    icon = Icons.Rounded.Album,
                    onSeeAll = { vm.onFilterChanged(SearchFilter.PLAYLISTS) }
                )
                Spacer(Modifier.height(6.dp))
                SearchAlbumsShelf(
                    albums = artistAlbums,
                    subtitleResolver = albumSubtitleResolver,
                    onAlbumRightClick = { playerViewModel.showPlaylistOptions(it) },
                    onAlbumClick = { album ->
                        val dest = playlistNavId(album)
                        vm.noteOpenedPlaylist(album, dest)
                        playerViewModel.navigateToPlaylistId = dest
                    },
                )
            }
        }
        if (sideTracks.isNotEmpty()) {
            item {
                Spacer(Modifier.height(14.dp))
                SectionHeader(
                    title = str("search_filter_tracks"),
                    icon = Icons.Rounded.MusicNote,
                    onSeeAll = { vm.onFilterChanged(SearchFilter.TRACKS) }
                )
                Spacer(Modifier.height(6.dp))
                sideTracks.take(4).forEach { track ->
                    SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
                }
            }
        }
    } else if (isArtistLayout) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Left column: Top Result card + horizontal Artists shelf aligned to the card's width
                Column(modifier = Modifier.weight(1f)) {
                    SectionHeader(
                        title = str("search_top_result"),
                        icon = headerIcon,
                        onSeeAll = { vm.onFilterChanged(headerFilter) }
                    )
                    Spacer(Modifier.height(6.dp))
                    HeroCardContent()

                    if (remainingArtists.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        SectionHeader(
                            title = str("search_filter_artists"),
                            icon = Icons.Rounded.Person,
                            onSeeAll = { vm.onFilterChanged(SearchFilter.ARTISTS) }
                        )
                        Spacer(Modifier.height(6.dp))
                        SearchArtistsShelf(
                            artists = remainingArtists,
                            cardWidth = 136.dp,
                        ) { user ->
                            vm.noteOpenedArtist(user)
                            playerViewModel.navigateToPlaylistId = artistNavId(user)
                        }
                    }
                }
                // Right column: Horizontal Albums shelf (strictly albums) + non-album Tracks underneath
                if (artistAlbums.isNotEmpty() || sideTracks.isNotEmpty()) {
                    Column(modifier = Modifier.weight(1.15f)) {
                        if (artistAlbums.isNotEmpty()) {
                            SectionHeader(
                                title = str("lib_albums"),
                                icon = Icons.Rounded.Album,
                                onSeeAll = { vm.onFilterChanged(SearchFilter.PLAYLISTS) }
                            )
                            Spacer(Modifier.height(6.dp))
                            SearchAlbumsShelf(
                                albums = artistAlbums,
                                cardWidth = 144.dp,
                                subtitleResolver = albumSubtitleResolver,
                                onAlbumRightClick = { playerViewModel.showPlaylistOptions(it) },
                                onAlbumClick = { album ->
                                    val dest = playlistNavId(album)
                                    vm.noteOpenedPlaylist(album, dest)
                                    playerViewModel.navigateToPlaylistId = dest
                                },
                            )
                            if (sideTracks.isNotEmpty()) {
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                        if (sideTracks.isNotEmpty()) {
                            SectionHeader(
                                title = str("search_filter_tracks"),
                                icon = Icons.Rounded.MusicNote,
                                onSeeAll = { vm.onFilterChanged(SearchFilter.TRACKS) }
                            )
                            Spacer(Modifier.height(6.dp))
                            sideTracks.take(5).forEach { track ->
                                SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
                            }
                        }
                    }
                }
            }
        }
    } else {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    SectionHeader(
                        title = str("search_top_result"),
                        icon = headerIcon,
                        onSeeAll = { vm.onFilterChanged(headerFilter) }
                    )
                    Spacer(Modifier.height(6.dp))
                    HeroCardContent()
                }
                if (sideTracks.isNotEmpty()) {
                    Column(modifier = Modifier.weight(1.15f)) {
                        SectionHeader(
                            title = str("search_filter_tracks"),
                            icon = Icons.Rounded.MusicNote,
                            onSeeAll = { vm.onFilterChanged(SearchFilter.TRACKS) }
                        )
                        Spacer(Modifier.height(6.dp))
                        sideTracks.take(4).forEach { track ->
                            SearchTrackRow(track, playerViewModel, onOpened = { vm.noteOpenedTrack(track) })
                        }
                    }
                }
            }
        }
    }
}

/**
 * Convenience overload for Artist-only callers & layout tests; delegates to the Material 3 Expressive
 * [SearchTopResultHeroCard].
 */
@Composable
internal fun SearchTopMatchHeroCard(
    user: User,
    onArtistClick: () -> Unit,
    onPlayClick: (() -> Unit)? = null,
    isSpotify: Boolean = false,
    modifier: Modifier = Modifier,
) {
    SearchTopResultHeroCard(
        result = TopResult.Artist(user = user, score = 0.0),
        onPrimaryClick = onArtistClick,
        onPlayClick = onPlayClick ?: onArtistClick,
        onSecondaryAction = onArtistClick,
        isSpotify = isSpotify,
        modifier = modifier,
    )
}

internal fun searchTopMatchAvatarSize(maxWidth: Dp): Dp = when {
    maxWidth < 280.dp -> 96.dp
    maxWidth < 360.dp -> 124.dp
    else -> 148.dp
}

internal fun searchArtistGridColumns(availableWidth: Dp): Int {
    val contentWidth = (availableWidth - 40.dp).coerceAtLeast(160.dp)
    return ((contentWidth + 14.dp) / (172.dp + 14.dp)).toInt().coerceIn(2, 6)
}

@Composable
private fun SearchArtistsShelf(
    artists: List<User>,
    cardWidth: Dp = 164.dp,
    onArtistClick: (User) -> Unit,
) {
    com.alananasss.kittytune.ui.common.ScrollableLazyRow(
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        fadeColor = MaterialTheme.colorScheme.surface,
    ) {
        items(artists.take(12)) { user ->
            SearchArtistCard(
                user = user,
                onClick = { onArtistClick(user) },
                modifier = Modifier.width(cardWidth),
            )
        }
    }
}

@Composable
private fun SearchAlbumsShelf(
    albums: List<Playlist>,
    cardWidth: Dp = 152.dp,
    subtitleResolver: ((Playlist) -> String)? = null,
    onAlbumRightClick: ((Playlist) -> Unit)? = null,
    onAlbumClick: (Playlist) -> Unit,
) {
    com.alananasss.kittytune.ui.common.ScrollableLazyRow(
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        fadeColor = MaterialTheme.colorScheme.surface,
    ) {
        items(albums.take(14)) { album ->
            SearchAlbumCard(
                album = album,
                subtitleOverride = subtitleResolver?.invoke(album),
                onRightClick = onAlbumRightClick?.let { handler -> { handler(album) } },
                onClick = { onAlbumClick(album) },
                modifier = Modifier.width(cardWidth),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SearchAlbumCard(
    album: Playlist,
    onClick: () -> Unit,
    onRightClick: (() -> Unit)? = null,
    subtitleOverride: String? = null,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val hoverFill = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unselectedColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0f),
        animationSpec = tween(HOVER_FADE_MS),
        label = "searchAlbumCardHover",
    )

    val subtitleText = subtitleOverride?.takeIf { it.isNotBlank() } ?: run {
        val year = album.releaseDate?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
        val artist = album.user?.username?.takeIf { it.isNotBlank() }
        val count = album.trackCount?.takeIf { it > 0 }?.let { n ->
            if (n == 1) "1 ${str("release_kind_track").lowercase()}" else "$n ${str("profile_tracks").lowercase()}"
        }
        listOfNotNull(year, artist, count.takeIf { year == null || artist == null })
            .joinToString(" · ")
            .ifBlank { str("release_kind_album") }
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(hoverFill)
            .hoverable(interactionSource)
            .pressScale(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .then(
                if (onRightClick != null) {
                    Modifier.onClick(
                        matcher = PointerMatcher.mouse(PointerButton.Secondary),
                        onClick = onRightClick,
                    )
                } else Modifier
            )
            .padding(10.dp),
    ) {
        AsyncImage(
            model = album.fullResArtwork,
            contentDescription = album.title,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.height(9.dp))
        Text(
            text = album.title ?: "",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitleText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.searchArtistsGridSection(
    artists: List<User>,
    availableWidth: Dp,
    keyPrefix: String,
    onArtistClick: (User) -> Unit,
) {
    val columns = searchArtistGridColumns(availableWidth)
    val rows = artists.chunked(columns)
    items(rows.size, key = { rowIndex -> "$keyPrefix-$rowIndex" }) { rowIndex ->
        val rowArtists = rows[rowIndex]
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            rowArtists.forEach { user ->
                SearchArtistCard(
                    user = user,
                    onClick = { onArtistClick(user) },
                    modifier = Modifier.weight(1f),
                )
            }
            repeat(columns - rowArtists.size) {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun SearchArtistCard(
    user: User,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val hoverFill = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unselectedColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0f),
        animationSpec = tween(HOVER_FADE_MS),
        label = "searchArtistCardHover",
    )
    // Verified on SoundCloud, or the artist's own streaming profile by that exact name is: the real
    // artist among the copies that share their name (issue #66).
    val profile = com.alananasss.kittytune.ui.common.rememberArtistProfile(user.username)
        ?.takeIf { com.alananasss.kittytune.data.artist.ArtistReach.plausibleFor(user) }
    val isVerified = user.verified || profile?.isVerified == true
    val followersCount = user.followersCount
    val subtitleText = listOfNotNull(
        profile?.monthlyListeners?.let { com.alananasss.kittytune.ui.common.monthlyListenersLabel(it) },
        followersCount.takeIf { it > 0 }?.let {
            java.text.NumberFormat.getCompactNumberInstance(Strings.locale(), java.text.NumberFormat.Style.SHORT)
                .format(it) + " " + str("profile_followers")
        },
        user.trackCount.takeIf { it > 0 }?.let { "$it ${str("search_filter_tracks").lowercase()}" },
    ).joinToString(" · ").ifBlank { str("lib_artists") }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(hoverFill)
            .hoverable(interactionSource)
            .pressScale(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(10.dp),
    ) {
        val avatarUrl = if (user.avatarUrl.isDefaultAvatar()) null else (user.avatarUrl.getHighResAvatarUrl() ?: user.avatarUrl)
        AsyncImage(
            model = avatarUrl,
            contentDescription = user.username,
            error = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
            fallback = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = user.username ?: "",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (isVerified) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Rounded.Verified,
                    contentDescription = null,
                    tint = if (user.urn?.startsWith("spotify") == true) Color(0xFF1DB954) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitleText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchPlaylistRow(playlist: Playlist, onRightClick: (() -> Unit)? = null, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .let { m ->
                if (onRightClick != null) {
                    m.onClick(
                        matcher = PointerMatcher.mouse(PointerButton.Secondary),
                        onClick = onRightClick
                    )
                } else m
            }
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = playlist.fullResArtwork,
            contentDescription = null,
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title ?: "",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = playlist.user?.username ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (playlist.user?.verified == true) {
                    Spacer(Modifier.width(3.dp))
                    Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                }
                val trackCount = playlist.trackCount ?: 0
                if (trackCount > 0) {
                    Text(
                        text = " · $trackCount ${str("search_filter_tracks").lowercase()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    }
}

/**
 * "Start mixing" — the button, what it is built from, and what happens when it is not that simple (issue #33).
 *
 * "Just click the start mixing button, which, according to your interests, gives out songs that you like (these
 * are not your favorite songs), you can also customize your mix, select a genre or artist's songs, for example,
 * in the Yeat style."
 *
 * Two controls, because there are two things somebody wants from this. The big one is *press and go* — no
 * choices, no dialog, it reads your listening and plays. The small one beside it opens the customisation, for
 * when you already know what you are in the mood for.
 *
 * ## Why the card names its own sources
 *
 * "Qu'est-ce que ça fait quand on fait start mix tout seul ? Ça se base sur quoi ?" A button that reads your
 * history and then says nothing about what it read is indistinguishable from a shuffle, so the card carries the
 * answer: the three artists it is leaning on, their faces, and how many more are behind them. Nobody should have
 * to ask a recommender what it is recommending from.
 *
 * Four states worth showing plainly rather than as a spinner and a silence:
 *
 *  - **Building.** It is five or six requests deep and takes a couple of seconds, so it says so.
 *  - **Done.** A hundred tracks went into the queue, from something: the card says what, because the queue is on
 *    the far side of the window and a press with no visible consequence reads as a press that failed.
 *  - **Nothing to go on.** A fresh install has no listening to profile. "Play something first" is the honest
 *    answer and it is better than an empty mix that looks like a bug.
 *  - **Found nothing.** Seeds existed and every expansion came back empty, which in practice means the network.
 */
private var lastMixBasis: com.alananasss.kittytune.data.mix.MixEngine.Basis? = null

private data class VibeStation(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val recipe: com.alananasss.kittytune.data.mix.MixEngine.Recipe
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StartMixingCard(playerViewModel: PlayerViewModel) {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<MixState>(MixState.Idle) }
    var showOptions by remember { mutableStateOf(false) }

    // Seeded with the last answer: the card is composed again every time it scrolls back into the list, and
    // starting from nothing each time made it grow by the artist chip and the basis row after a moment, which
    // showed as the card's lower edge jumping (issue #66).
    val basis by produceState<com.alananasss.kittytune.data.mix.MixEngine.Basis?>(initialValue = lastMixBasis) {
        value = com.alananasss.kittytune.data.mix.MixEngine.basis()?.also { lastMixBasis = it }
    }

    val topArtist = basis?.topArtists?.firstOrNull()
    val stations = remember(topArtist) {
        buildList {
            add(
                VibeStation(
                    id = "my_vibe",
                    title = str("mix_vibe_my_taste"),
                    subtitle = str("mix_vibe_my_taste_sub"),
                    icon = Icons.Rounded.AutoAwesome,
                    recipe = com.alananasss.kittytune.data.mix.MixEngine.Recipe.MyTaste
                )
            )
            add(
                VibeStation(
                    id = "official",
                    title = str("mix_vibe_official"),
                    subtitle = str("mix_vibe_official_sub"),
                    icon = Icons.Rounded.Verified,
                    recipe = com.alananasss.kittytune.data.mix.MixEngine.Recipe.Official
                )
            )
            add(
                VibeStation(
                    id = "rock",
                    title = str("mix_vibe_rock"),
                    subtitle = str("mix_vibe_rock_sub"),
                    icon = Icons.Rounded.ElectricBolt,
                    recipe = com.alananasss.kittytune.data.mix.MixEngine.Recipe.InGenre("rock")
                )
            )
            add(
                VibeStation(
                    id = "sad",
                    title = str("mix_vibe_sad"),
                    subtitle = str("mix_vibe_sad_sub"),
                    icon = Icons.Rounded.WaterDrop,
                    recipe = com.alananasss.kittytune.data.mix.MixEngine.Recipe.InGenre("sad")
                )
            )
            add(
                VibeStation(
                    id = "rap",
                    title = str("mix_vibe_rap"),
                    subtitle = str("mix_vibe_rap_sub"),
                    icon = Icons.Rounded.Mic,
                    recipe = com.alananasss.kittytune.data.mix.MixEngine.Recipe.InGenre("hiphop")
                )
            )
            add(
                VibeStation(
                    id = "dance",
                    title = str("mix_vibe_dance"),
                    subtitle = str("mix_vibe_dance_sub"),
                    icon = Icons.Rounded.MusicNote,
                    recipe = com.alananasss.kittytune.data.mix.MixEngine.Recipe.InGenre("electronic")
                )
            )
            add(
                VibeStation(
                    id = "pop",
                    title = str("mix_vibe_pop"),
                    subtitle = str("mix_vibe_pop_sub"),
                    icon = Icons.Filled.Favorite,
                    recipe = com.alananasss.kittytune.data.mix.MixEngine.Recipe.InGenre("pop")
                )
            )
            if (topArtist != null) {
                add(
                    VibeStation(
                        id = "artist",
                        title = str("mix_vibe_artist", topArtist.artistName),
                        // The chip already names the artist; repeating the card's title said nothing.
                        subtitle = "",
                        icon = Icons.Rounded.Person,
                        recipe = com.alananasss.kittytune.data.mix.MixEngine.Recipe.LikeArtist(topArtist.artistId, topArtist.artistName)
                    )
                )
            }
        }
    }

    var selectedStationIndex by remember { mutableStateOf(0) }
    var playingStationIndex by remember { mutableStateOf<Int?>(null) }
    val currentStation = stations.getOrElse(selectedStationIndex) { stations.first() }

    val isMixActive = playerViewModel.isYourMixActive
    val isMixPlaying = isMixActive && playerViewModel.uiIsPlaying

    fun start(recipe: com.alananasss.kittytune.data.mix.MixEngine.Recipe) {
        if (state is MixState.Building) return
        state = MixState.Building
        scope.launch {
            val result = com.alananasss.kittytune.data.mix.MixEngine.mix(recipe)
            state = when (result) {
                is com.alananasss.kittytune.data.mix.MixEngine.Result.Mixed -> {
                    val mixContext = com.alananasss.kittytune.ui.player.PlaybackContext(
                        displayText = str("mix_title"),
                        navigationId = "your_mix",
                        imageUrl = null,
                        artistName = null
                    )
                    playerViewModel.playPlaylist(result.tracks, 0, context = mixContext)
                    MixState.Done(result.tracks.size, result.describedBy.takeIf { it.isNotBlank() })
                }
                com.alananasss.kittytune.data.mix.MixEngine.Result.NotEnoughHistory ->
                    MixState.Empty(str("mix_needs_history"))
                is com.alananasss.kittytune.data.mix.MixEngine.Result.NothingFound -> MixState.Empty(
                    when (result.stage) {
                        com.alananasss.kittytune.data.mix.MixEngine.Result.Stage.NO_SEEDS ->
                            str("mix_no_seeds")
                        com.alananasss.kittytune.data.mix.MixEngine.Result.Stage.NO_CANDIDATES ->
                            str("mix_nothing_found")
                        com.alananasss.kittytune.data.mix.MixEngine.Result.Stage.ALL_FILTERED ->
                            str("mix_all_known")
                    }
                )
            }
        }
    }

    if (showOptions) {
        MixOptionsDialog(
            onDismiss = { showOptions = false },
            onPick = { recipe ->
                showOptions = false
                start(recipe)
            },
        )
    }

    // The button restarts the mix when another mood has been picked since it began; otherwise it
    // pauses and resumes the one playing.
    val controlsPlayingMix = isMixActive && (playingStationIndex == null || playingStationIndex == selectedStationIndex)
    val statusText = when (val current = state) {
        is MixState.Empty -> current.message
        is MixState.Done ->
            if (current.from == null) pluralStr("mix_track_count", current.count)
            else pluralStr("mix_done", current.count, current.count, current.from)
        MixState.Building -> str("mix_building")
        MixState.Idle -> if (isMixActive) {
            if (isMixPlaying) str("mix_playing") else str("mix_resume")
        } else str("mix_card_subtitle")
    }
    val statusIsNews = state is MixState.Done || (state is MixState.Idle && isMixActive)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            // The artists row arrives after the card does; grow into it rather than jump.
            modifier = Modifier.animateContentSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = str("mix_title"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (statusIsNews) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Tip(str("mix_customise")) {
                    FilledTonalIconButton(
                        onClick = { showOptions = true },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = str("mix_customise"))
                    }
                }
            }

            // Every mood at once. They used to sit in a 140 dp list that scrolled without a scrollbar,
            // so four of the seven were never found.
            // Without the phone-sized 48 dp touch target Material adds to every chip: with a mouse it was
            // only an invisible margin, and it is what left a 24 dp gap between the rows.
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalMinimumInteractiveComponentSize provides androidx.compose.ui.unit.Dp.Unspecified,
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    stations.forEachIndexed { index, station ->
                        val chipInteraction = remember { MutableInteractionSource() }
                        FilterChip(
                            selected = index == selectedStationIndex,
                            onClick = { selectedStationIndex = index },
                            interactionSource = chipInteraction,
                            modifier = Modifier.pressScale(chipInteraction),
                            shape = RoundedCornerShape(10.dp),
                            label = { Text(station.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = {
                                Icon(
                                    station.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            },
                        )
                    }
                }

            }

            basis?.takeIf { it.topArtists.isNotEmpty() }?.let { MixBasisRow(it) }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Button(
                    onClick = {
                        if (controlsPlayingMix) {
                            playerViewModel.togglePlayPause()
                        } else {
                            playingStationIndex = selectedStationIndex
                            start(currentStation.recipe)
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                    enabled = state !is MixState.Building,
                ) {
                    when {
                        state is MixState.Building -> CircularWavyProgressIndicator(
                            modifier = Modifier.size(ButtonDefaults.IconSize),
                            color = androidx.compose.material3.LocalContentColor.current,
                        )
                        controlsPlayingMix && isMixPlaying ->
                            Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        else ->
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    }
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(
                        when {
                            !controlsPlayingMix -> str("mix_enable")
                            isMixPlaying -> str("mix_playing")
                            else -> str("mix_resume")
                        }
                    )
                }
                if (currentStation.subtitle.isNotBlank()) Text(
                    text = currentStation.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * The artists the mix is leaning on: three faces, overlapped, and the names.
 *
 * Overlapped rather than spaced because three separated avatars read as three things to press, while a stack
 * reads as one fact about the mix — which is what it is. The ring is the card's own colour, so a photo with a
 * dark edge still separates from the one behind it.
 */
@Composable
private fun MixBasisRow(basis: com.alananasss.kittytune.data.mix.MixEngine.Basis) {
    val ring = MaterialTheme.colorScheme.surfaceContainer
    val names = basis.topArtists.joinToString(", ") { it.artistName }
    val rest = (basis.artistCount - basis.topArtists.size).coerceAtLeast(0)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box {
            basis.topArtists.forEachIndexed { index, artist ->
                Box(
                    modifier = Modifier
                        .padding(start = (index * 15).dp)
                        .size(24.dp)
                        .border(2.dp, ring, CircleShape)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (artist.artworkUrl.isNullOrBlank()) {
                        Icon(
                            Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp),
                        )
                    } else {
                        AsyncImage(
                            model = artist.artworkUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = str("mix_basis", names).let {
                if (rest > 0) "$it · ${str("mix_basis_more", rest)}" else it
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** What the card is doing. Not an enum, because two of the four carry something to say. */
private sealed interface MixState {
    data object Idle : MixState
    data object Building : MixState

    /** A mix went into the queue: how many tracks, and what it was built around when that can be named. */
    data class Done(val count: Int, val from: String?) : MixState
    data class Empty(val message: String) : MixState
}

/**
 * Choosing an artist or a genre to build around.
 *
 * The artist field is free text rather than a picker on purpose: "in the Yeat style" is something you type, and
 * the name you have in mind is very often not somebody in your own history — which is the whole point of asking.
 * It is resolved by search when the mix is built.
 *
 * ## Why the genres are searched rather than listed
 *
 * "On peut chercher des genres dans la recherche ?" You could not. The dialog showed the first twelve of the
 * app's fifty-odd categories in alphabetical order — Afro through Celtic, a list with no relationship to anybody's
 * taste and no way at all to reach the other forty-five. So there is a field, and it does two things: it filters
 * every category the app knows, and anything typed that matches none of them is offered as a tag in its own
 * right. SoundCloud's tags are not a fixed vocabulary, "sigilkore" is a real thing to want a mix of, and the
 * genre expansion takes whatever word it is given (issue #33).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MixOptionsDialog(
    onDismiss: () -> Unit,
    onPick: (com.alananasss.kittytune.data.mix.MixEngine.Recipe) -> Unit,
) {
    val playerPrefs = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
    var prioritizeTrusted by remember { mutableStateOf(playerPrefs.getMixPrioritizeTrusted()) }
    var artist by remember { mutableStateOf("") }
    var genreQuery by remember { mutableStateOf("") }

    val all = remember { com.alananasss.kittytune.data.GenreData.getGenres() }
    val needle = genreQuery.trim()
    val matches = remember(needle, all) {
        if (needle.isEmpty()) all
        else all.filter { it.title.contains(needle, true) || it.query.contains(needle, true) }
    }
    // Typed something the app has no chip for? It is still a tag SoundCloud may well know, so it is offered as one.
    val custom = needle.takeIf {
        it.isNotEmpty() && all.none { known -> known.title.equals(it, true) || known.query.equals(it, true) }
    }

    fun startArtist() {
        if (artist.isNotBlank()) {
            onPick(
                com.alananasss.kittytune.data.mix.MixEngine.Recipe.LikeArtist(
                    artistId = null,
                    artistName = artist.trim(),
                )
            )
        }
    }

    com.alananasss.kittytune.core.BackHandler(onBack = onDismiss)
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.width(520.dp).padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            str("mix_customise"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            str("mix_customise_sub"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // The only way out that the dialog needs: a "Cancel" button at the bottom of a panel whose
                    // every other control starts something was one press too many and read as the primary action.
                    IconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
                    }
                }

                Spacer(Modifier.height(18.dp))
                val cardShape = RoundedCornerShape(18.dp)
                androidx.compose.material3.Card(
                    onClick = {
                        val next = !prioritizeTrusted
                        prioritizeTrusted = next
                        playerPrefs.setMixPrioritizeTrusted(next)
                    },
                    shape = cardShape,
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = if (prioritizeTrusted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = str("mix_trusted_sources_title"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = str("mix_trusted_sources_sub"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        androidx.compose.material3.Switch(
                            checked = prioritizeTrusted,
                            onCheckedChange = null,
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                MixSectionLabel(Icons.Rounded.Person, str("mix_in_the_style_of"))
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    placeholder = { Text(str("mix_artist_hint")) },
                    // Where the "Start mixing" button used to sit beside the field, at half the width of the one
                    // on the card and doing the same thing. Enter does it too, which is what a text field implies.
                    trailingIcon = {
                        if (artist.isNotBlank()) {
                            IconButton(onClick = { startArtist() }, shapes = IconButtonDefaults.shapes()) {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = str("mix_start"),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .trackTextInput()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyUp &&
                                (event.key == Key.Enter || event.key == Key.NumPadEnter)
                            ) {
                                startArtist()
                                true
                            } else false
                        },
                )

                Spacer(Modifier.height(24.dp))
                MixSectionLabel(Icons.Rounded.MusicNote, str("mix_by_genre"))
                Spacer(Modifier.height(10.dp))
                com.alananasss.kittytune.ui.common.AppSearchField(
                    query = genreQuery,
                    onQueryChange = { genreQuery = it },
                    placeholder = str("mix_genre_search_hint"),
                    onSearch = {
                        val target = custom ?: matches.firstOrNull()?.query
                        if (target != null) {
                            onPick(com.alananasss.kittytune.data.mix.MixEngine.Recipe.InGenre(target))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(14.dp))
                // Every category, scrolled, rather than the twelve that fit: the list is fifty-odd long and the
                // field above it is what makes that a feature instead of a wall.
                Box(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        custom?.let { tag ->
                            AssistChip(
                                onClick = {
                                    onPick(com.alananasss.kittytune.data.mix.MixEngine.Recipe.InGenre(tag))
                                },
                                label = { Text(str("mix_genre_custom", tag)) },
                                // A hash, not the sparkles the start controls use: this chip's whole point is that
                                // the word is being taken as a raw tag rather than as one of the app's categories.
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Tag,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    labelColor = MaterialTheme.colorScheme.primary,
                                    leadingIconContentColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                        matches.forEach { genre ->
                            AssistChip(
                                onClick = {
                                    onPick(
                                        com.alananasss.kittytune.data.mix.MixEngine.Recipe.InGenre(genre.query)
                                    )
                                },
                                label = { Text(genre.title) },
                                leadingIcon = {
                                    Icon(genre.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A heading inside the customisation dialog: an icon, a label, and a rule running out to the edge. */
@Composable
private fun MixSectionLabel(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(12.dp))
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        )
    }
}

/**
 * Listening time at a glance: hours once there are hours, minutes below that.
 *
 * Never seconds. A card is read in passing and "4 h 12" tells you what you wanted; the exact figure
 * is on the screen behind it.
 */
internal fun listenedLabel(ms: Long): String {
    val totalMinutes = ms / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) {
        str("listening_stats_duration_hr_min", hours, minutes)
    } else {
        str("listening_stats_duration_min", totalMinutes)
    }
}


@Composable
private fun SearchResultsShimmer(
    filter: SearchFilter,
    source: SearchSource,
    allPlatforms: Boolean,
) {
    val tracksOnly = allPlatforms ||
        source == SearchSource.YOUTUBE ||
        source == SearchSource.YOUTUBE_MUSIC ||
        source == SearchSource.APPLE_MUSIC ||
        source == SearchSource.YANDEX_MUSIC
    val effectiveFilter = if (tracksOnly) SearchFilter.TRACKS else filter
    ShimmerHost(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            val isNarrow = maxWidth < 660.dp
            when {
                effectiveFilter == SearchFilter.ARTISTS -> {
                    val columns = ((maxWidth + 14.dp) / 168.dp).toInt().coerceIn(2, 6)
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        repeat(3) { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                repeat(columns) { col ->
                                    val idx = row * columns + col
                                    Column(
                                        modifier = Modifier.weight(1f).padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        ShimmerBox(
                                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                            shape = CircleShape,
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        ShimmerLine(Modifier.fillMaxWidth(shimmerCardTitleFraction(idx).coerceAtMost(0.76f)).height(13.dp))
                                        Spacer(Modifier.height(5.dp))
                                        ShimmerLine(Modifier.fillMaxWidth(0.46f).height(10.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                effectiveFilter == SearchFilter.ALL && !isNarrow -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                ShimmerLine(Modifier.padding(bottom = 10.dp).width(116.dp).height(18.dp))
                                Surface(
                                    shape = RoundedCornerShape(32.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth().height(220.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(20.dp),
                                        verticalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ShimmerPill(width = 86.dp, height = 24.dp, tone = ShimmerTone.Accent)
                                            ShimmerPill(width = 62.dp, height = 24.dp, tone = ShimmerTone.OnContainer)
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ShimmerShape(
                                                shape = androidx.compose.material3.MaterialShapes.Cookie12Sided.toShape(),
                                                modifier = Modifier.size(100.dp),
                                                tone = ShimmerTone.OnContainer,
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                ShimmerLine(Modifier.fillMaxWidth(0.82f).height(24.dp), tone = ShimmerTone.OnContainer)
                                                ShimmerLine(Modifier.fillMaxWidth(0.50f).height(14.dp), tone = ShimmerTone.OnContainer)
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ShimmerPill(width = 108.dp, height = 38.dp, tone = ShimmerTone.Accent)
                                            ShimmerCircle(size = 38.dp, tone = ShimmerTone.OnContainer)
                                        }
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1.15f)) {
                                ShimmerLine(Modifier.padding(bottom = 10.dp).width(92.dp).height(18.dp))
                                repeat(4) { index ->
                                    SearchTrackRowShimmer(index = index)
                                }
                            }
                        }
                        ShimmerLine(Modifier.padding(top = 6.dp, bottom = 12.dp).width(96.dp).height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            repeat(6) { index ->
                                Column(
                                    modifier = Modifier.width(136.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    ShimmerCircle(size = 120.dp)
                                    Spacer(Modifier.height(8.dp))
                                    ShimmerLine(Modifier.fillMaxWidth(shimmerCardTitleFraction(index).coerceAtMost(0.76f)).height(13.dp))
                                }
                            }
                        }
                        ShimmerLine(Modifier.padding(bottom = 10.dp).width(112.dp).height(18.dp))
                        repeat(4) { index ->
                            SearchTrackRowShimmer(index = index + 4, showDuration = false)
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ShimmerLine(Modifier.padding(start = 8.dp, top = 4.dp, bottom = 10.dp).width(118.dp).height(18.dp))
                        repeat(10) { index ->
                            SearchTrackRowShimmer(
                                index = index,
                                showDuration = effectiveFilter != SearchFilter.PLAYLISTS,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchTrackRowShimmer(index: Int, showDuration: Boolean = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShimmerBox(
            modifier = Modifier.size(48.dp),
            shape = RoundedCornerShape(6.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ShimmerLine(Modifier.fillMaxWidth(shimmerTitleFraction(index)).height(14.dp))
            ShimmerLine(Modifier.fillMaxWidth(shimmerSubtitleFraction(index)).height(11.dp))
        }
        if (showDuration) {
            ShimmerLine(
                Modifier
                    .padding(horizontal = 8.dp)
                    .width(34.dp)
                    .height(11.dp),
            )
        }
    }
}
