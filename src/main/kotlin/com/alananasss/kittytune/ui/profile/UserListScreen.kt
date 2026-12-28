@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.profile

import com.alananasss.kittytune.ui.common.ShimmerCircle
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerPill
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.shimmerSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerTitleFraction

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.User
import java.text.NumberFormat
import java.util.Locale
import androidx.compose.material3.IconButtonDefaults

enum class UserFilterType {
    ALL,
    ARTISTS,
    PROFILES
}

@Composable
private fun UserFilterChips(
    users: List<User>,
    selectedFilter: UserFilterType,
    onSelect: (UserFilterType) -> Unit,
) {
    val artistsCount = remember(users) { users.count { it.isArtist } }
    val profilesCount = remember(users) { users.count { !it.isArtist } }

    val chipsState = androidx.compose.foundation.lazy.rememberLazyListState()
    com.alananasss.kittytune.ui.common.ScrollableLazyRow(
        state = chipsState,
        showsArrows = false,
        fadeLength = 24.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = selectedFilter == UserFilterType.ALL,
                onClick = { onSelect(UserFilterType.ALL) },
                label = { Text("${str("filter_all")} (${users.size})") },
                shape = RoundedCornerShape(12.dp)
            )
        }
        item {
            FilterChip(
                selected = selectedFilter == UserFilterType.ARTISTS,
                onClick = { onSelect(UserFilterType.ARTISTS) },
                label = { Text("${str("filter_artists")} ($artistsCount)") },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                shape = RoundedCornerShape(12.dp)
            )
        }
        item {
            FilterChip(
                selected = selectedFilter == UserFilterType.PROFILES,
                onClick = { onSelect(UserFilterType.PROFILES) },
                label = { Text("${str("filter_profiles")} ($profilesCount)") },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Person,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                shape = RoundedCornerShape(12.dp)
            )
        }
    }
}

@Composable
fun UserListDialog(
    userId: Long,
    type: String,
    onDismiss: () -> Unit,
    onUserClick: (Long) -> Unit,
    onFriends: () -> Unit = {},
    viewModel: UserListViewModel = viewModel(key = "user_list_${userId}_$type") { UserListViewModel(AppInstance.application) }
) {
    BackHandler(onBack = onDismiss)

    LaunchedEffect(userId, type) {
        viewModel.loadUsers(userId, type)
    }

    val listState = rememberLazyListState()

    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { lastIndex ->
                if (lastIndex != null && lastIndex >= viewModel.users.size - 5) {
                    viewModel.loadMore()
                }
            }
    }

    val mine = userId == com.alananasss.kittytune.data.TokenManager.activeAccountId()
    val title = userListTitle(type, mine)

    var selectedFilter by remember { mutableStateOf(UserFilterType.ALL) }
    val filteredUsers = remember(viewModel.users, selectedFilter) {
        when (selectedFilter) {
            UserFilterType.ALL -> viewModel.users
            UserFilterType.ARTISTS -> viewModel.users.filter { it.isArtist }
            UserFilterType.PROFILES -> viewModel.users.filter { !it.isArtist }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .width(440.dp)
                .heightIn(max = 580.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = str("btn_close"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                if (viewModel.isLoading && viewModel.users.isEmpty()) {
                    UserListShimmer(
                        count = 7,
                        tone = ShimmerTone.OnContainer,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (viewModel.users.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = str(if (type == FRIENDS) "friends_empty" else "no_results_title"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    // SoundCloud only gives friends' names and pictures: nothing to sort artists from profiles with.
                    if (type != FRIENDS) UserFilterChips(
                        users = viewModel.users,
                        selectedFilter = selectedFilter,
                        onSelect = { selectedFilter = it }
                    )
                    if (type == "followings" && mine) TrueFriendsRow(onFriends)
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredUsers) { user ->
                            UserRow(user = user, onClick = { onUserClick(user.numericId) })
                        }

                        if (viewModel.isLoadingMore) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularWavyProgressIndicator(modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UserListScreen(
    userId: Long,
    type: String,
    onBack: () -> Unit,
    onUserClick: (Long) -> Unit,
    viewModel: UserListViewModel = viewModel { UserListViewModel(AppInstance.application) }
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LaunchedEffect(userId, type) {
        viewModel.loadUsers(userId, type)
    }

    val listState = rememberLazyListState()

    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { lastIndex ->
                if (lastIndex != null && lastIndex >= viewModel.users.size - 5) {
                    viewModel.loadMore()
                }
            }
    }

    val mine = userId == com.alananasss.kittytune.data.TokenManager.activeAccountId()
    val title = userListTitle(type, mine)

    var selectedFilter by remember { mutableStateOf(UserFilterType.ALL) }
    val filteredUsers = remember(viewModel.users, selectedFilter) {
        when (selectedFilter) {
            UserFilterType.ALL -> viewModel.users
            UserFilterType.ARTISTS -> viewModel.users.filter { it.isArtist }
            UserFilterType.PROFILES -> viewModel.users.filter { !it.isArtist }
        }
    }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold) },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (viewModel.isLoading && viewModel.users.isEmpty()) {
            UserListShimmer(
                count = 10,
                tone = ShimmerTone.Surface,
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
            )
        } else {
            UserFilterChips(
                users = viewModel.users,
                selectedFilter = selectedFilter,
                onSelect = { selectedFilter = it }
            )
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 120.dp),
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
            ) {
                items(filteredUsers) { user ->
                    UserRow(user = user, onClick = { onUserClick(user.numericId) })
                }

                if (viewModel.isLoadingMore) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularWavyProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UserRow(user: User, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(56.dp)
        ) {
            ArtistAvatar(
                avatarUrl = user.avatarUrl,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = user.username ?: str("unknown_artist"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (user.verified) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Rounded.Verified,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            if (user.followersCount > 0) {
                val formattedFollowers = NumberFormat.getNumberInstance(Locale.US).format(user.followersCount)
                Text(
                    text = "$formattedFollowers ${str("profile_followers")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}


@Composable
private fun UserListShimmer(
    count: Int,
    tone: ShimmerTone,
    modifier: Modifier = Modifier,
) {
    ShimmerHost(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize().padding(bottom = 16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShimmerPill(width = 64.dp, height = 32.dp, tone = ShimmerTone.Accent)
                ShimmerPill(width = 82.dp, height = 32.dp, tone = tone)
                ShimmerPill(width = 80.dp, height = 32.dp, tone = tone)
            }
            repeat(count) { index ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShimmerCircle(size = 56.dp, tone = tone)
                    Spacer(Modifier.width(16.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ShimmerLine(Modifier.fillMaxWidth(shimmerTitleFraction(index) * 0.72f).height(15.dp), tone = tone)
                        ShimmerLine(Modifier.fillMaxWidth(shimmerSubtitleFraction(index)).height(11.dp), tone = tone)
                    }
                }
            }
        }
    }
}
