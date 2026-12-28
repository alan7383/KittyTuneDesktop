@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.alananasss.kittytune.ui.messages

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerShape
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.shimmerGroupShape
import com.alananasss.kittytune.ui.common.shimmerSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerTitleFraction
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.messages.Conversation
import com.alananasss.kittytune.data.messages.MessagesNotifier
import com.alananasss.kittytune.data.messages.MessagesRepository
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.profile.ARTIST_GUTTER
import com.alananasss.kittytune.ui.profile.GROUP_GAP
import com.alananasss.kittytune.ui.profile.agoLabel
import com.alananasss.kittytune.ui.profile.artistGroupShape
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class InboxFilter { ALL, UNREAD }

/**
 * SoundCloud's inbox, in the app's language: a large title with the unread count under it, a search, All / Unread
 * as a connected pair, and the conversations as one group of rows (wide outer corners, tight joins), each with the
 * person's picture cut to a cookie, a dot when something is unread, the last message (yours prefixed "You:") and
 * how long ago. The settings (who may write to you, notifications) open in a card under the title.
 */
@Composable
fun InboxScreen(
    playerViewModel: PlayerViewModel,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    val myId = playerViewModel.currentUserId
    if (!com.alananasss.kittytune.data.messages.messagingAvailable(myId)) {
        MessagesSignedOut()
        return
    }
    val conversations = remember { mutableStateListOf<Conversation>() }
    var next by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var reloadGeneration by remember { mutableStateOf(0) }
    var paginationGeneration by remember { mutableStateOf(0) }
    var hasOlderPage by remember(myId) { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(InboxFilter.ALL) }
    var showSettings by remember { mutableStateOf(false) }
    val unread by MessagesRepository.unreadCount.collectAsState()
    val scope = rememberCoroutineScope()

    suspend fun reload(quiet: Boolean) {
        if (!quiet) {
            loading = true
            paginationGeneration++
        }
        val gen = ++reloadGeneration
        runCatching { MessagesRepository.conversations(myId) }
            .onSuccess { page ->
                if (gen != reloadGeneration) return@onSuccess
                val clean = MessagesRepository.deduplicateConversations(page.items)
                val preserveOlder = quiet && (hasOlderPage || loadingMore)
                val merged = if (preserveOlder) mergeInboxRefresh(clean, conversations) else clean
                conversations.clear(); conversations.addAll(merged); failed = false
                if (!preserveOlder) {
                    next = page.next
                    hasOlderPage = false
                }
            }
            .onFailure {
                if (it is CancellationException) throw it
                if (!quiet && gen == reloadGeneration) failed = true
            }
        if (gen == reloadGeneration) loading = false
        if (!quiet) MessagesRepository.refreshUnread()
    }

    LaunchedEffect(myId) {
        reload(quiet = false)
        // Kept fresh while it is on screen; the notifier does the same in the background.
        while (true) {
            delay(20_000)
            reload(quiet = true)
        }
    }

    val shown by remember {
        derivedStateOf {
            visibleInboxConversations(conversations, filter == InboxFilter.UNREAD, query)
        }
    }
    val listState = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= listState.layoutInfo.totalItemsCount - 4 } == true } }
    LaunchedEffect(nearEnd, next) {
        val more = next
        if (nearEnd && more != null && !loadingMore) {
            loadingMore = true
            val gen = paginationGeneration
            runCatching { MessagesRepository.conversations(myId, more) }.onSuccess { page ->
                if (gen == paginationGeneration) {
                    val known = conversations.mapTo(HashSet()) { it.id }
                    conversations.addAll(MessagesRepository.deduplicateConversations(page.items).filter { it.id !in known })
                    next = page.next?.takeIf { it != more }
                    hasOlderPage = true
                }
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
                            Modifier.size(56.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Forum, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(28.dp)) }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(str("messages_title"), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black, maxLines = 1)
                            Text(
                                if (unread > 0) com.alananasss.kittytune.core.pluralStr("messages_unread_count", unread, unread) else str("messages_all_read"),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (unread > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (unread > 0) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                        com.alananasss.kittytune.ui.common.Tip(str("messages_refresh")) {
                            FilledTonalIconButton(onClick = { scope.launch { reload(quiet = false) } }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = str("messages_refresh"))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        com.alananasss.kittytune.ui.common.Tip(str("messages_settings")) {
                            androidx.compose.material3.FilledTonalIconToggleButton(
                                checked = showSettings,
                                onCheckedChange = { showSettings = it },
                                shapes = IconButtonDefaults.toggleableShapes(),
                                modifier = Modifier.size(48.dp),
                            ) { Icon(Icons.Rounded.Tune, contentDescription = str("messages_settings")) }
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(visible = showSettings) {
                        MessagesSettingsCard(onOpenProfile = { playerViewModel.navigateToPlaylistId = "profile:$it" }, modifier = Modifier.padding(top = 16.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(str("messages_search_hint"), maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = "" }, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.Close, null) }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        modifier = Modifier.fillMaxWidth().trackTextInput(),
                    )
                    Spacer(Modifier.height(12.dp))
                    com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup(
                        options = InboxFilter.entries,
                        selectedOption = filter,
                        onOptionSelected = { filter = it },
                        fillMaxWidth = false,
                        labelProvider = { f ->
                            Text(
                                if (f == InboxFilter.ALL) str("messages_filter_all") else str("messages_filter_unread"),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        },
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }

            when {
                loading && conversations.isEmpty() -> item(key = "loading") {
                    ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val count = 8
                            val avatarShape = MaterialShapes.Cookie9Sided.toShape()
                            repeat(count) { index ->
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
                                        ShimmerShape(
                                            shape = avatarShape,
                                            modifier = Modifier.size(54.dp),
                                            tone = ShimmerTone.OnContainer,
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(7.dp),
                                        ) {
                                            ShimmerLine(
                                                Modifier.fillMaxWidth(shimmerTitleFraction(index) * 0.7f).height(15.dp),
                                                tone = ShimmerTone.OnContainer,
                                            )
                                            ShimmerLine(
                                                Modifier.fillMaxWidth((shimmerSubtitleFraction(index) + 0.34f).coerceAtMost(0.88f)).height(12.dp),
                                                tone = ShimmerTone.OnContainer,
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        ShimmerLine(
                                            Modifier.width(38.dp).height(11.dp),
                                            tone = ShimmerTone.OnContainer,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                failed && conversations.isEmpty() -> item(key = "failed") {
                    InboxEmpty(str("messages_load_failed"), str("messages_load_failed_sub"))
                }
                shown.isEmpty() -> item(key = "empty") {
                    if (query.isNotBlank() || filter == InboxFilter.UNREAD) InboxEmpty(str("messages_nothing_found"), null)
                    else InboxEmpty(str("messages_empty"), str("messages_empty_sub"))
                }
                else -> itemsIndexed(shown, key = { _, c -> "conv:${c.id}" }) { index, conversation ->
                    ConversationRow(
                        conversation = conversation,
                        myId = myId,
                        shape = artistGroupShape(index, shown.size),
                        onClick = { onOpen(conversation.id) },
                        modifier = Modifier.padding(horizontal = ARTIST_GUTTER).padding(bottom = GROUP_GAP),
                    )
                }
            }
            if (loadingMore) item(key = "more") {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(36.dp)) }
            }
        }
    }
}

/** Fresh rows replace their old versions, but the quietly refreshed prefix does not discard loaded history. */
internal fun mergeInboxRefresh(fresh: List<Conversation>, loaded: List<Conversation>): List<Conversation> =
    (fresh + loaded).distinctBy { it.id }

internal fun visibleInboxConversations(
    conversations: List<Conversation>,
    unreadOnly: Boolean,
    query: String,
): List<Conversation> = conversations.asSequence()
    .filter { c ->
        (!unreadOnly || !c.read) &&
            (query.isBlank() || c.other?.username?.contains(query, ignoreCase = true) == true ||
                c.lastMessage?.text?.contains(query, ignoreCase = true) == true)
    }
    .distinctBy { it.id }
    .toList()

@Composable
internal fun ConversationRow(conversation: Conversation, myId: Long, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val unread = !conversation.read
    val bg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = scheme.surfaceContainerHighest,
        unselectedColor = if (unread) scheme.surfaceContainerHigh else scheme.surfaceContainer,
        animationSpec = tween(120),
        label = "conversationRow",
    )
    val other = conversation.other
    val last = conversation.lastMessage
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            MessageAvatar(other?.avatarUrl, 54.dp)
            if (unread) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(16.dp).clip(CircleShape).background(bg).padding(3.dp).clip(CircleShape).background(scheme.primary)
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    other?.username ?: str("messages_unknown_user"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (unread) FontWeight.Black else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (other?.verified == true) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.Verified, null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                }
            }
            if (last != null) {
                val mine = last.senderId == myId
                val preview = MessagesNotifier.previewOf(last.text)
                Text(
                    if (mine) str("messages_you_prefix", preview) else preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (unread) scheme.onSurface else scheme.onSurfaceVariant,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            agoLabel(last?.sentAtMs?.takeIf { it > 0 })?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = if (unread) scheme.primary else scheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** The person's picture cut to a cookie, as everywhere else in the app's people. */
@Composable
internal fun MessageAvatar(url: String?, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    AsyncImage(
        model = url?.takeUnless { it.isDefaultAvatar() }?.replace("-large.", "-t200x200."),
        contentDescription = null,
        error = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
        fallback = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = modifier.size(size).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

/** Messages without an account: what they need, in the inbox's own empty-state shape. */
@Composable
internal fun MessagesSignedOut() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        InboxEmpty(str("messages_signed_out"), str("messages_signed_out_sub"))
    }
}

@Composable
private fun InboxEmpty(title: String, subtitle: String?) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(112.dp).clip(MaterialShapes.SoftBurst.toShape()).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Forum, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(48.dp)) }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp))
        }
    }
}
