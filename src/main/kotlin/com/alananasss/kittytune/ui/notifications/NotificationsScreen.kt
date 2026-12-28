@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.alananasss.kittytune.ui.notifications

import com.alananasss.kittytune.data.AccountBlocks
import com.alananasss.kittytune.data.followed
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerPill
import com.alananasss.kittytune.ui.common.ShimmerShape
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.shimmerGroupShape
import com.alananasss.kittytune.ui.common.shimmerTitleFraction
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.messages.messagingAvailable
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.fetchTrackByIdMobile
import com.alananasss.kittytune.data.notifications.Activity
import com.alananasss.kittytune.data.notifications.ActivityFilter
import com.alananasss.kittytune.data.notifications.ActivityKind
import com.alananasss.kittytune.data.notifications.ActivityNotifier
import com.alananasss.kittytune.data.notifications.NotificationsRepository
import com.alananasss.kittytune.data.notifications.filter
import com.alananasss.kittytune.data.notifications.reactionEmoji
import com.alananasss.kittytune.data.notifications.sentence
import com.alananasss.kittytune.ui.messages.MessageAvatar
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.profile.ARTIST_GUTTER
import com.alananasss.kittytune.ui.profile.GROUP_GAP
import com.alananasss.kittytune.ui.profile.agoLabel
import com.alananasss.kittytune.ui.profile.artistGroupShape
import kotlinx.coroutines.launch
import java.util.Calendar

/** When an activity happened, as the app groups them: today, yesterday, this week, this month, before. */
private enum class DayGroup(val labelKey: String) { TODAY("messages_today"), YESTERDAY("messages_yesterday"), WEEK("notifications_this_week"), MONTH("notifications_this_month"), OLDER("notifications_older") }

private fun dayGroup(ms: Long): DayGroup {
    val start = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    val day = 86_400_000L
    return when {
        ms >= start -> DayGroup.TODAY
        ms >= start - day -> DayGroup.YESTERDAY
        ms >= start - 7 * day -> DayGroup.WEEK
        ms >= start - 30 * day -> DayGroup.MONTH
        else -> DayGroup.OLDER
    }
}

private sealed interface FeedEntry {
    val key: String
    data class Header(val group: DayGroup) : FeedEntry { override val key get() = "h:${group.name}" }
    data class Row(val activity: Activity, val index: Int, val count: Int) : FeedEntry { override val key get() = activity.key }
}

private fun ActivityFilter.labelKey(): String = when (this) {
    ActivityFilter.ALL -> "messages_filter_all"
    ActivityFilter.LIKE -> "notifications_filter_likes"
    ActivityFilter.REPOST -> "notifications_filter_reposts"
    ActivityFilter.FOLLOW -> "notifications_filter_follows"
    ActivityFilter.COMMENT -> "notifications_filter_comments"
    ActivityFilter.REACTION -> "notifications_filter_reactions"
}

/** Each kind's icon and the theme colour its badge wears, so a page of activity reads at a glance. */
@Composable
private fun ActivityKind.look(): Triple<ImageVector, Color, Color> {
    val s = MaterialTheme.colorScheme
    return when (filter()) {
        ActivityFilter.LIKE -> Triple(Icons.Rounded.Favorite, s.primary, s.onPrimary)
        ActivityFilter.REPOST -> Triple(Icons.Rounded.Repeat, s.tertiary, s.onTertiary)
        ActivityFilter.FOLLOW -> Triple(Icons.Rounded.PersonAdd, s.secondary, s.onSecondary)
        ActivityFilter.COMMENT -> Triple(if (this == ActivityKind.MENTION) Icons.Rounded.AlternateEmail else Icons.AutoMirrored.Rounded.Comment, s.primaryContainer, s.onPrimaryContainer)
        else -> Triple(Icons.Rounded.EmojiEmotions, s.tertiaryContainer, s.onTertiaryContainer)
    }
}

/**
 * SoundCloud's notifications, in the app's language (the messages' inbox is its twin): a large title with what is
 * new, filters as chips (all, likes, reposts, follows, comments, reactions, the app's own five), and the activity
 * grouped by when it happened, each group one block of rows with wide outer corners. A row is the person's
 * picture cut to a cookie with the kind's badge on it, what they did in a sentence, how long ago, and what it was
 * about: a song's cover with a play button, a playlist's, or "Follow back" for a follower one does not follow. A
 * comment shows its words in a bubble with the moment of the song it points at. What came in since the last visit
 * is marked; opening the page is what counts as seeing it, as in SoundCloud's app.
 */
@Composable
fun NotificationsScreen(playerViewModel: PlayerViewModel, onBack: () -> Unit) {
    val myId = playerViewModel.currentUserId
    if (!messagingAvailable(myId)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            EmptyFeed(str("notifications_signed_out"), str("notifications_signed_out_sub"))
        }
        return
    }
    val prefs = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
    // What was seen before this visit: everything after it is "new" for as long as the page is open.
    // Never opened before: only the last week counts as new, not a year of follows.
    val seenBefore = remember { prefs.getActivitiesSeenAt().takeIf { it > 0 } ?: (System.currentTimeMillis() - 7 * 86_400_000L) }
    var filter by remember { mutableStateOf(ActivityFilter.ALL) }
    val items = remember { mutableStateListOf<Activity>() }
    var next by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val followedBack = remember { mutableStateMapOf<Long, Boolean>() }
    val unread by NotificationsRepository.unreadCount.collectAsState()
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        ActivityNotifier.feedOpen.value = true
        onDispose { ActivityNotifier.feedOpen.value = false }
    }

    suspend fun load() {
        loading = true
        runCatching { NotificationsRepository.page(filter) }
            .onSuccess { page ->
                items.clear(); items.addAll(page.items)
                next = page.endCursor.takeIf { page.hasNext }
                failed = false
                if (filter == ActivityFilter.ALL) NotificationsRepository.markSeen(page.startCursor, page.items.maxOfOrNull { it.createdAtMs } ?: 0L)
            }
            .onFailure { failed = true }
        loading = false
    }
    LaunchedEffect(filter) { load() }

    val entries by remember {
        derivedStateOf {
            val out = ArrayList<FeedEntry>()
            items.filterNot { AccountBlocks.isBlocked(it.actor.id) }.groupBy { dayGroup(it.createdAtMs) }.forEach { (group, list) ->
                out += FeedEntry.Header(group)
                list.forEachIndexed { i, a -> out += FeedEntry.Row(a, i, list.size) }
            }
            out
        }
    }
    val listState = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= listState.layoutInfo.totalItemsCount - 4 } == true } }
    LaunchedEffect(nearEnd, next) {
        val after = next
        if (nearEnd && after != null && !loadingMore && !loading) {
            loadingMore = true
            runCatching { NotificationsRepository.page(filter, after) }.onSuccess { page ->
                val known = items.mapTo(HashSet()) { it.key }
                items.addAll(page.items.filter { it.key !in known })
                next = page.endCursor.takeIf { page.hasNext }
            }
            loadingMore = false
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.fillMaxSize()) {
            item(key = "header") {
                Column(Modifier.fillMaxWidth().padding(horizontal = ARTIST_GUTTER).padding(top = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!com.alananasss.kittytune.ui.common.LocalMainNavigationVisible.current) {
                            IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str("btn_back"))
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        Box(
                            Modifier.size(56.dp).clip(MaterialShapes.Sunny.toShape()).background(MaterialTheme.colorScheme.tertiaryContainer),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Notifications, null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(28.dp)) }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(str("notifications_title"), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black, maxLines = 1)
                            val fresh = items.count { it.createdAtMs > seenBefore }
                            Text(
                                if (fresh > 0) com.alananasss.kittytune.core.pluralStr("notifications_new_count", fresh, fresh) else str("notifications_all_seen"),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (fresh > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (fresh > 0) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                        com.alananasss.kittytune.ui.common.Tip(str("messages_refresh")) {
                            FilledTonalIconButton(onClick = { scope.launch { load() } }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = str("messages_refresh"))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        com.alananasss.kittytune.ui.common.Tip(str("notifications_settings")) {
                            androidx.compose.material3.FilledTonalIconToggleButton(
                                checked = showSettings,
                                onCheckedChange = { showSettings = it },
                                shapes = IconButtonDefaults.toggleableShapes(),
                                modifier = Modifier.size(48.dp),
                            ) { Icon(Icons.Rounded.Tune, contentDescription = str("notifications_settings")) }
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(visible = showSettings) {
                        NotificationsSettings(Modifier.padding(top = 8.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    com.alananasss.kittytune.ui.common.ScrollableLazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        showsArrows = false,
                    ) {
                        items(ActivityFilter.entries.toList(), key = { it.name }) { f ->
                            val selected = filter == f
                            FilterChip(
                                selected = selected,
                                onClick = { filter = f },
                                label = { Text(str(f.labelKey()), fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                                } else null,
                                shape = if (selected) RoundedCornerShape(12.dp) else CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            when {
                loading -> item(key = "loading") {
                    ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val avatarShape = MaterialShapes.Cookie9Sided.toShape()
                            val badgeShape = MaterialShapes.Cookie6Sided.toShape()
                            val groups = listOf(84.dp to 3, 118.dp to 5)
                            var running = 0
                            groups.forEach { (headerWidth, count) ->
                                ShimmerLine(
                                    modifier = Modifier
                                        .padding(horizontal = ARTIST_GUTTER + 6.dp)
                                        .padding(top = 20.dp, bottom = 8.dp)
                                        .width(headerWidth)
                                        .height(16.dp),
                                    tone = ShimmerTone.Accent,
                                )
                                repeat(count) { index ->
                                    val rowIdx = running++
                                    Surface(
                                        shape = shimmerGroupShape(index, count),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = ARTIST_GUTTER)
                                            .padding(bottom = GROUP_GAP),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(modifier = Modifier.size(56.dp)) {
                                                ShimmerShape(
                                                    shape = avatarShape,
                                                    modifier = Modifier
                                                        .size(52.dp)
                                                        .align(Alignment.TopStart),
                                                    tone = ShimmerTone.OnContainer,
                                                )
                                                ShimmerShape(
                                                    shape = badgeShape,
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .align(Alignment.BottomEnd),
                                                    tone = ShimmerTone.Accent,
                                                )
                                            }
                                            Spacer(Modifier.width(14.dp))
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(7.dp),
                                            ) {
                                                ShimmerLine(
                                                    Modifier.fillMaxWidth(shimmerTitleFraction(rowIdx).coerceAtLeast(0.58f)).height(14.dp),
                                                    tone = ShimmerTone.OnContainer,
                                                )
                                                if (rowIdx % 2 == 0) {
                                                    ShimmerLine(
                                                        Modifier.fillMaxWidth(0.52f).height(13.dp),
                                                        tone = ShimmerTone.OnContainer,
                                                    )
                                                }
                                                ShimmerLine(
                                                    Modifier.width(48.dp).height(11.dp),
                                                    tone = ShimmerTone.OnContainer,
                                                )
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            if (rowIdx % 3 == 1) {
                                                ShimmerPill(width = 104.dp, height = 40.dp, tone = ShimmerTone.OnContainer)
                                            } else {
                                                ShimmerBox(
                                                    modifier = Modifier.size(56.dp),
                                                    shape = RoundedCornerShape(if (rowIdx % 4 == 0) 10.dp else 14.dp),
                                                    tone = ShimmerTone.OnContainer,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                failed && items.isEmpty() -> item(key = "failed") { EmptyFeed(str("notifications_load_failed"), str("messages_load_failed_sub")) }
                items.isEmpty() -> item(key = "empty") { EmptyFeed(str("notifications_empty"), str("notifications_empty_sub")) }
                else -> items(entries, key = { it.key }) { entry ->
                    when (entry) {
                        is FeedEntry.Header -> Text(
                            str(entry.group.labelKey),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = ARTIST_GUTTER + 6.dp).padding(top = 20.dp, bottom = 8.dp),
                        )
                        is FeedEntry.Row -> ActivityRow(
                            activity = entry.activity,
                            fresh = entry.activity.createdAtMs > seenBefore,
                            followed = followedBack[entry.activity.actor.id] ?: entry.activity.actor.followed,
                            shape = artistGroupShape(entry.index, entry.count),
                            playerViewModel = playerViewModel,
                            onFollowBack = {
                                val id = entry.activity.actor.id
                                followedBack[id] = true
                                scope.launch {
                                    val ok = runCatching { RetrofitClient.create().followUser(id).followed(entry.activity.actor.username) }.getOrDefault(false)
                                    if (!ok) followedBack[id] = false
                                }
                            },
                            modifier = Modifier.padding(horizontal = ARTIST_GUTTER).padding(bottom = GROUP_GAP),
                        )
                    }
                }
            }
            if (loadingMore) item(key = "more") {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(36.dp)) }
            }
        }
    }
}

/** What clicking an activity does: a song plays (from the commented moment, its comments open), a playlist opens, a person's page opens. */
private fun openActivity(a: Activity, playerViewModel: PlayerViewModel, scope: kotlinx.coroutines.CoroutineScope) {
    val t = a.target
    when {
        t == null -> playerViewModel.navigateToPlaylistId = "profile:${a.actor.id}"
        t.isPlaylist -> t.id?.let { playerViewModel.navigateToPlaylistId = it.toString() }
        else -> t.id?.let { id ->
            scope.launch {
                val track = runCatching { RetrofitClient.create().fetchTrackByIdMobile(id) }.getOrNull() ?: return@launch
                val at = a.comment?.trackTimeMs
                if (at != null && at > 0) playerViewModel.playTrackAtPosition(track, at) else playerViewModel.playPlaylist(listOf(track), 0)
                // To answer it from there.
                if (a.comment != null) playerViewModel.openComments(track)
            }
        }
    }
}

@Composable
private fun ActivityRow(
    activity: Activity,
    fresh: Boolean,
    followed: Boolean,
    shape: Shape,
    playerViewModel: PlayerViewModel,
    onFollowBack: () -> Unit,
    modifier: Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val bg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = scheme.surfaceContainerHighest,
        unselectedColor = if (fresh) scheme.surfaceContainerHigh else scheme.surfaceContainer,
        animationSpec = tween(120),
        label = "activityRow",
    )
    val (kindIcon, badgeBg, badgeFg) = activity.kind.look()
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) { openActivity(activity, playerViewModel, scope) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp)) {
            Box(Modifier.clip(MaterialShapes.Cookie9Sided.toShape()).clickable { playerViewModel.navigateToPlaylistId = "profile:${activity.actor.id}" }) {
                MessageAvatar(activity.actor.avatarUrl, 52.dp)
            }
            Box(
                Modifier.align(Alignment.BottomEnd).size(24.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(bg).padding(2.dp)
                    .clip(MaterialShapes.Cookie6Sided.toShape()).background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                if (activity.kind == ActivityKind.REACTION) Text(reactionEmoji(activity.reaction), style = MaterialTheme.typography.labelSmall)
                else Icon(kindIcon, null, tint = badgeFg, modifier = Modifier.size(12.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(activity.actor.username) }
                    if (activity.actor.verified) append(" ✓")
                    append(" ")
                    append(activity.sentence())
                    if (activity.kind == ActivityKind.REACTION && activity.reactionCount > 1) {
                        append(" · ")
                        append(com.alananasss.kittytune.core.pluralStr("notifications_reaction_count", activity.reactionCount, activity.reactionCount))
                    }
                },
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (fresh) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.primary))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    agoLabel(activity.createdAtMs).orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (fresh) scheme.primary else scheme.onSurfaceVariant,
                    fontWeight = if (fresh) FontWeight.Bold else FontWeight.Normal,
                )
            }
            activity.comment?.takeIf { it.body.isNotBlank() }?.let { c ->
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        com.alananasss.kittytune.ui.profile.decodeHtmlEntities(c.body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSecondaryContainer,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                            .background(scheme.secondaryContainer)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                    c.trackTimeMs?.takeIf { it > 0 }?.let { ms ->
                        Spacer(Modifier.width(8.dp))
                        Row(Modifier.clip(CircleShape).background(scheme.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Schedule, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            val s = ms / 1000
                            Text("%d:%02d".format(s / 60, s % 60), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        val target = activity.target
        when {
            activity.kind == ActivityKind.FOLLOW && !followed -> FilledTonalButton(
                onClick = onFollowBack,
                shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(40.dp),
            ) {
                Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                Text(str("notifications_follow_back"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            activity.kind == ActivityKind.FOLLOW -> Row(
                Modifier.clip(CircleShape).background(scheme.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Check, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp))
                Text(str("artist_following"), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
            }
            target != null -> Box(Modifier.size(56.dp).clip(RoundedCornerShape(if (target.isPlaylist) 10.dp else 14.dp)), contentAlignment = Alignment.Center) {
                AsyncImage(target.artworkUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().background(scheme.surfaceContainerHighest))
                if (hovered && !target.isPlaylist) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyFeed(title: String, subtitle: String?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(112.dp).clip(MaterialShapes.Sunny.toShape()).background(MaterialTheme.colorScheme.tertiaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Notifications, null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(48.dp)) }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp))
        }
    }
}

