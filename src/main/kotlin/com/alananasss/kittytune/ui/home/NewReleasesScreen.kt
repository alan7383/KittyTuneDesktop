@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.alananasss.kittytune.ui.home

import androidx.compose.material3.IconButtonDefaults

import androidx.compose.material3.ButtonDefaults

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.onClick
import androidx.compose.foundation.layout.*
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import com.alananasss.kittytune.ui.common.TrackArtistClick
import com.alananasss.kittytune.ui.common.horizontalMouseSwipe
import com.alananasss.kittytune.ui.utils.fadedHorizontalEdges
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.*
import androidx.compose.material3.ContainedLoadingIndicator

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.common.ArtistLinkText
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.shimmerCardSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerCardTitleFraction
import com.alananasss.kittytune.ui.common.shimmerSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerTitleFraction
import com.alananasss.kittytune.ui.common.rememberFilteredTracks
import com.alananasss.kittytune.ui.player.PlayerViewModel
import java.util.Locale

@Composable
fun NewReleasesScreen(
    onBackClick: () -> Unit,
    onPlaylistClick: (Long) -> Unit,
    playerViewModel: PlayerViewModel,
    viewModel: NewReleasesViewModel = viewModel { NewReleasesViewModel(AppInstance.application) }
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    // Hide blocked tracks (issue #41); playback uses the same visible list so the
    // paged index stays aligned. Playlists are never filtered.
    val popularTracks = rememberFilteredTracks(viewModel.popularTracks)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        str("explorer_new_releases"),
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp
                    )
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = com.alananasss.kittytune.ui.theme.pageColor(MaterialTheme.colorScheme.surfaceContainerLow),
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        containerColor = com.alananasss.kittytune.ui.theme.pageColor(MaterialTheme.colorScheme.surfaceContainerLow)
    ) { innerPadding ->
        if (viewModel.isLoading) {
            ShimmerHost(Modifier.fillMaxSize().padding(innerPadding)) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    userScrollEnabled = false
                ) {
                    item {
                        Text(
                            text = str("new_releases_all_playlists"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            userScrollEnabled = false
                        ) {
                            items(6) { idx ->
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.width(160.dp)
                                ) {
                                    Column {
                                        ShimmerBox(
                                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                            shape = RectangleShape,
                                            tone = ShimmerTone.OnContainer
                                        )
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            ShimmerLine(
                                                Modifier.fillMaxWidth(shimmerCardTitleFraction(idx)).height(14.dp),
                                                tone = ShimmerTone.OnContainer
                                            )
                                            ShimmerLine(
                                                Modifier.fillMaxWidth(shimmerCardSubtitleFraction(idx)).height(11.dp),
                                                tone = ShimmerTone.OnContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Text(
                            text = str("new_releases_popular_tracks"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            userScrollEnabled = false
                        ) {
                            items(3) { page ->
                                Column(
                                    modifier = Modifier.width(320.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    repeat(5) { row ->
                                        val idx = page * 5 + row
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                                                ShimmerLine(Modifier.width(16.dp).height(12.dp))
                                            }
                                            ShimmerBox(
                                                modifier = Modifier.size(56.dp),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            Spacer(Modifier.width(16.dp))
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(7.dp)
                                            ) {
                                                ShimmerLine(Modifier.fillMaxWidth(shimmerTitleFraction(idx)).height(14.dp))
                                                ShimmerLine(Modifier.fillMaxWidth(shimmerSubtitleFraction(idx)).height(11.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (viewModel.playlists.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text(str("no_results"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            // main content in a vertically scrollable column
            LazyColumn(
                modifier = Modifier.padding(innerPadding),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // playlists section in a horizontal row
                if (viewModel.playlists.isNotEmpty()) {
                    item {
                        Text(
                            text = str("new_releases_all_playlists"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    item {
                        val playlistsRowState = rememberLazyListState()
                        LazyRow(
                            state = playlistsRowState,
                            modifier = Modifier
                                .horizontalMouseSwipe(playlistsRowState)
                                .fadedHorizontalEdges(playlistsRowState),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(viewModel.playlists, key = { it.id }) { playlist ->
                                NewReleasePlaylistCard(
                                    playlist = playlist,
                                    onClick = { onPlaylistClick(playlist.id) },
                                    onOptions = { playerViewModel.showPlaylistOptions(playlist) }
                                )
                            }
                        }
                    }
                }

                // popular tracks section with horizontal swiping by groups of 5
                if (popularTracks.isNotEmpty()) {
                    item {
                        Text(
                            text = str("new_releases_popular_tracks"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
                        )
                    }

                    // split the list into pages of 5 tracks
                    val pages = popularTracks.chunked(5)
                    item {
                        val popularRowState = rememberLazyListState()
                        LazyRow(
                            state = popularRowState,
                            modifier = Modifier
                                .horizontalMouseSwipe(popularRowState)
                                .fadedHorizontalEdges(popularRowState),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            itemsIndexed(pages) { pageIndex, trackColumn ->
                                Column(
                                    modifier = Modifier.width(320.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    trackColumn.forEachIndexed { itemIndexInColumn, track ->
                                        // calculate the absolute index in the original list for playback
                                        val absoluteIndex = pageIndex * 5 + itemIndexInColumn
                                        PopularTrackRow(
                                            track = track,
                                            rank = absoluteIndex + 1,
                                            currentlyPlayingTrack = playerViewModel.uiCurrentTrack,
                                            onClick = { playerViewModel.playPlaylist(popularTracks, absoluteIndex) },
                                            onOptionClick = { playerViewModel.showTrackOptions(track) },
                                            onArtistClick = playerViewModel::navigateToTrackArtist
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
}

// track row with rank and play count
@Composable
fun PopularTrackRow(
    track: Track,
    rank: Int,
    currentlyPlayingTrack: Track?,
    onClick: () -> Unit,
    onOptionClick: () -> Unit,
    onArtistClick: TrackArtistClick? = null
) {
    val isCurrent = currentlyPlayingTrack?.id == track.id
    val titleColor = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onClick(matcher = androidx.compose.foundation.PointerMatcher.mouse(androidx.compose.ui.input.pointer.PointerButton.Secondary), onClick = onOptionClick)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // rank index
        Text(
            text = "$rank",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.width(32.dp),
            textAlign = TextAlign.Center
        )

        // artwork + playing indicator overlay
        Box(contentAlignment = Alignment.Center) {
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )

            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = str("player_playing_now"),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        Spacer(Modifier.width(16.dp))

        // track details
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title ?: str("untitled_track"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = titleColor
            )
            // artist (a link on its own) and play count
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtistLinkText(
                    track = track,
                    onArtistClick = onArtistClick,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = " • ${formatNumber(track.playbackCount)} ${str("playback_count_formatted")}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun NewReleasePlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    onOptions: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.width(160.dp).onClick(matcher = androidx.compose.foundation.PointerMatcher.mouse(androidx.compose.ui.input.pointer.PointerButton.Secondary), onClick = onOptions)
    ) {
        Column {
            AsyncImage(
                model = playlist.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f) // square image
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Text(
                    text = playlist.title ?: str("lib_playlists"),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = when {
                    !playlist.user?.username.isNullOrBlank() -> playlist.user.username
                    playlist.trackCount != null && playlist.trackCount > 0 -> pluralStr("playlist_num_tracks", playlist.trackCount)
                    else -> str("lib_playlists")
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

// helper to format big numbers (1k, 1M...)
private fun formatNumber(count: Int): String {
    if (count < 1000) return count.toString()
    val k = count / 1000.0
    val m = count / 1000000.0
    return when {
        m >= 1.0 -> String.format(Locale.getDefault(), "%.1fM", m)
        k >= 1.0 -> String.format(Locale.getDefault(), "%.1fk", k)
        else -> count.toString()
    }
}
