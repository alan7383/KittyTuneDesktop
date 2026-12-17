@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.alananasss.kittytune.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.ui.common.LocalMainNavigationVisible
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.track.GroupedUserListShimmer
import com.alananasss.kittytune.ui.track.DetailConnectedTabs
import com.alananasss.kittytune.ui.track.DetailTab
import com.alananasss.kittytune.ui.track.UserList
import kotlinx.coroutines.launch

@Composable
fun PlaylistFansScreen(
    playlistId: String,
    initialTab: Int = 0,
    onBackClick: () -> Unit,
    onNavigate: (String) -> Unit,
    viewModel: PlaylistInfoViewModel = viewModel(key = "playlist_fans_$playlistId") { PlaylistInfoViewModel(AppInstance.application) }
) {
    val pagerState = rememberPagerState(initialPage = initialTab.coerceIn(0, 1)) { 2 }
    val scope = rememberCoroutineScope()
    val mainNavVisible = LocalMainNavigationVisible.current
    val playlist = viewModel.playlistDetails

    LaunchedEffect(playlistId) {
        viewModel.loadPlaylistDetails(playlistId)
    }

    val tabs = listOf(
        DetailTab(Icons.Rounded.Favorite, str("detail_likers"), playlist?.likesCount),
        DetailTab(Icons.Rounded.Repeat, str("detail_reposters"), playlist?.repostsCount),
    )

    Scaffold(
        topBar = {
            if (!mainNavVisible) {
                TopAppBar(
                    title = {
                        Text(
                            text = playlist?.title ?: str("menu_details"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    navigationIcon = {
                        IconButton(shapes = IconButtonDefaults.shapes(), onClick = onBackClick) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str("btn_back"))
                        }
                    },
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(top = if (mainNavVisible) 10.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (playlist != null) {
                PlaylistFansContextHeader(playlist = playlist)
            } else if (viewModel.isLoading) {
                ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ShimmerBox(
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                tone = ShimmerTone.OnContainer,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ShimmerLine(Modifier.width(180.dp).height(14.dp), tone = ShimmerTone.OnContainer)
                                ShimmerLine(Modifier.width(116.dp).height(11.dp), tone = ShimmerTone.OnContainer)
                            }
                        }
                    }
                }
            }

            DetailConnectedTabs(
                selected = pagerState.currentPage,
                tabs = tabs,
                onSelect = { page -> scope.launch { pagerState.animateScrollToPage(page) } },
                horizontalPadding = 16.dp,
            )

            if (viewModel.isLoading) {
                GroupedUserListShimmer(
                    horizontalPadding = 16.dp,
                    count = 10,
                    modifier = Modifier.weight(1f),
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f),
                ) { page ->
                    when (page) {
                        0 -> UserList(
                            users = viewModel.likers,
                            onNavigate = onNavigate,
                            onLoadMore = { viewModel.loadMoreLikers() },
                            isLoadingMore = viewModel.isLikersLoadingMore,
                            isSortedByFollowers = viewModel.isUsersSortedByFollowers,
                            onToggleSort = { viewModel.toggleUsersSort() },
                            onSelectSortByFollowers = { viewModel.setUsersSortByFollowers(it) },
                            isSortLoading = viewModel.isUsersSortLoading,
                            sortStartedAtMs = viewModel.usersSortStartedAtMs,
                            sortScannedCount = viewModel.usersSortScannedCount,
                            horizontalPadding = 16.dp,
                        )
                        1 -> UserList(
                            users = viewModel.reposters,
                            onNavigate = onNavigate,
                            onLoadMore = { viewModel.loadMoreReposters() },
                            isLoadingMore = viewModel.isRepostersLoadingMore,
                            isSortedByFollowers = viewModel.isUsersSortedByFollowers,
                            onToggleSort = { viewModel.toggleUsersSort() },
                            onSelectSortByFollowers = { viewModel.setUsersSortByFollowers(it) },
                            isSortLoading = viewModel.isUsersSortLoading,
                            sortStartedAtMs = viewModel.usersSortStartedAtMs,
                            sortScannedCount = viewModel.usersSortScannedCount,
                            horizontalPadding = 16.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistFansContextHeader(playlist: Playlist) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (playlist.fullResArtwork.isNotBlank()) {
                AsyncImage(
                    model = playlist.fullResArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = scheme.onSurfaceVariant)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            playlist.user?.username?.takeIf { it.isNotBlank() }?.let { creator ->
                Text(
                    text = str("playlist_by_user", creator),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
