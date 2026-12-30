package com.alananasss.kittytune.ui.profile

import androidx.compose.material3.Surface
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerPill
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.shimmerCardSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerCardTitleFraction

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.onClick
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import com.alananasss.kittytune.ui.common.horizontalMouseSwipe
import com.alananasss.kittytune.ui.utils.fadedHorizontalEdges
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.common.pressScale

/**
 * One row of chips to choose the order of a list by (round 2 of the tester's list, item 8). Scrolls sideways when
 * the window is too narrow for all of them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> SortChips(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    sidePadding: androidx.compose.ui.unit.Dp = 24.dp,
) {
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .horizontalMouseSwipe(scrollState)
            .fadedHorizontalEdges(scrollState, fadeLength = 24.dp)
            .padding(horizontal = sidePadding, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(labelOf(option), maxLines = 1) },
            )
        }
    }
}

/**
 * Releases of an artist laid out as covers: all of their albums, or singles, or whatever [title] says, in the order
 * the chips ask for (round 2 of the tester's list, item 8.1). A row of five covers on the page said little about a
 * record count of thirty; this is all of them at once.
 *
 * @param hasMore a catalogue pages its discography: more is asked for at the foot of the grid.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun ReleaseGridScreen(
    title: String,
    releases: List<Playlist>,
    initialSort: ArtistOrder.ReleaseSort,
    onBack: () -> Unit,
    onOpen: (Playlist) -> Unit,
    onOptions: (Playlist) -> Unit,
    hasMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    isLoading: Boolean = false,
) {
    var sort by remember { mutableStateOf(initialSort) }
    val ordered = remember(releases, sort) {
        ArtistOrder.sortReleases(sort, releases.distinctBy { it.urn ?: it.permalink ?: it.id.toString() })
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
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 180.dp),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "sort") {
                SortChips(
                    options = ArtistOrder.ReleaseSort.entries,
                    selected = sort,
                    labelOf = { str(it.labelKey) },
                    onSelect = { sort = it },
                    sidePadding = 0.dp,
                )
            }
            if (isLoading && ordered.isEmpty()) {
                items(10, key = { "release_shimmer_$it" }) { index ->
                    ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                ShimmerBox(
                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    tone = ShimmerTone.OnContainer,
                                )
                                Spacer(Modifier.height(10.dp))
                                ShimmerLine(Modifier.fillMaxWidth(shimmerCardTitleFraction(index)).height(14.dp), tone = ShimmerTone.OnContainer)
                                Spacer(Modifier.height(6.dp))
                                ShimmerLine(Modifier.fillMaxWidth(shimmerCardSubtitleFraction(index)).height(11.dp), tone = ShimmerTone.OnContainer)
                            }
                        }
                    }
                }
            } else {
                items(ordered, key = { it.urn ?: it.permalink ?: it.id.toString() }) { release -> ReleaseCard(release, { onOpen(release) }, { onOptions(release) }) }
                if (ordered.isEmpty() && !hasMore) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                        Text(
                            text = str("no_results"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 32.dp),
                        )
                    }
                }
            }
            if (hasMore) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "more") {
                    OutlinedButton(
                        onClick = onLoadMore,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(str("btn_load_more")) }
                }
            }
        }
    }
}

/** A release's cover with its name, and under it what it is and when it came out. */
@Composable
private fun ReleaseCard(release: Playlist, onClick: () -> Unit, onOptions: () -> Unit) {
    ReleaseTile(release.title.orEmpty(), release.fullResArtwork, releaseDetails(release), onClick, onOptions)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReleaseTile(title: String, artworkUrl: String?, details: String, onClick: () -> Unit, onOptions: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val background = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unselectedColor = MaterialTheme.colorScheme.surfaceContainer,
        label = "releaseCard",
    )
    Column(
        Modifier
            .pressScale(interaction, pressedScale = 0.98f)
            .clip(RoundedCornerShape(20.dp))
            .background(background)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick)
            .onClick(matcher = androidx.compose.foundation.PointerMatcher.mouse(androidx.compose.ui.input.pointer.PointerButton.Secondary), onClick = onOptions)
            .padding(10.dp)
    ) {
        AsyncImage(
            model = artworkUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.height(10.dp))
        // Two lines reserved, so a row of cards is one height whether or not a name wraps.
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (details.isNotBlank()) {
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Release year for artist albums cleanly (Spotify-style: artwork, title, year). */
@Composable
private fun releaseDetails(release: Playlist): String =
    ReleaseDate.year(release.releaseDate ?: release.createdAt).orEmpty()

/** Albums and standalone tracks, ordered by release date. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun AllReleasesScreen(
    title: String,
    releases: List<ArtistRelease>,
    onBack: () -> Unit,
    onOpen: (ArtistRelease) -> Unit,
    onOptions: (ArtistRelease) -> Unit,
    hasMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    isLoading: Boolean = false,
) {
    var newestFirst by remember { mutableStateOf(true) }
    val ordered = remember(releases, newestFirst) { orderReleases(releases, newestFirst) }
    val today = java.time.LocalDate.now()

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
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 180.dp),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "sort") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExpressiveConnectedButtonGroup(
                        options = listOf(true, false),
                        selectedOption = newestFirst,
                        onOptionSelected = { newestFirst = it },
                        modifier = Modifier.wrapContentWidth(Alignment.Start).widthIn(max = 360.dp),
                        fillMaxWidth = true,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        labelProvider = { Text(str(if (it) "sort_newest" else "sort_oldest")) },
                    )
                    if (newestFirst && ordered.size > 1) {
                        Text(
                            text = str("all_releases_scroll_hint"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (isLoading && ordered.isEmpty()) {
                items(10, key = { "all_release_shimmer_$it" }) { index ->
                    ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                ShimmerBox(
                                    modifier = Modifier.fillMaxWidth().aspectRatio(1.15f),
                                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                                    tone = ShimmerTone.OnContainer,
                                )
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ShimmerLine(Modifier.fillMaxWidth(shimmerCardTitleFraction(index)).height(14.dp), tone = ShimmerTone.OnContainer)
                                    ShimmerPill(width = 72.dp, height = 18.dp, tone = ShimmerTone.OnContainer)
                                }
                            }
                        }
                    }
                }
            } else {
                items(ordered, key = { it.key }) { release ->
                    ArtistReleaseTile(release, today, { onOpen(release) }, { onOptions(release) })
                }
            }
            if (hasMore) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "more") {
                    OutlinedButton(
                        onClick = onLoadMore,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(str("btn_load_more")) }
                }
            }
        }
    }
}
