@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.alananasss.kittytune.ui.messages

import com.alananasss.kittytune.data.messages.MessageDrafts
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Block
import com.alananasss.kittytune.ui.player.reportUrl
import com.alananasss.kittytune.ui.main.CommentActionGroups
import com.alananasss.kittytune.ui.main.CommentAction
import com.alananasss.kittytune.ui.common.FirstMessageNotice
import com.alananasss.kittytune.ui.common.BlockedConversationNotice
import com.alananasss.kittytune.ui.common.BlockPersonDialog
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.AccountBlocks
import androidx.compose.animation.core.tween
import androidx.compose.foundation.PointerMatcher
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.messages.ChatMessage
import com.alananasss.kittytune.data.messages.MessageAttachment
import com.alananasss.kittytune.data.messages.MessagePart
import com.alananasss.kittytune.data.messages.MessageUser
import com.alananasss.kittytune.data.messages.MessagesNotifier
import com.alananasss.kittytune.data.messages.MessagesRepository
import com.alananasss.kittytune.data.messages.SendResult
import com.alananasss.kittytune.ui.common.PlayingBars
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.profile.ARTIST_GUTTER
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One line of the conversation as drawn: a message with its place in its group, or the day it was sent. */
internal sealed interface ChatEntry {
    val key: String
    data class Bubble(val message: ChatMessage, val mine: Boolean, val joinedAbove: Boolean, val joinedBelow: Boolean) : ChatEntry {
        override val key get() = message.urn
    }
    data class Day(val label: String, override val key: String) : ChatEntry
}

private const val GROUP_WINDOW_MS = 5 * 60_000L

/**
 * A conversation, newest at the bottom: messages from the same person within a few minutes of each other are one
 * group of bubbles (round on the outside, tight where they meet), yours on the right in the theme's primary colour,
 * theirs on the left in a tonal surface with their picture by the last one. A day starts with its date in a pill.
 * A shared song, playlist or profile is drawn as the thing itself, with a play button for a song. Enter sends,
 * Shift+Enter starts a new line, and the note button shares what is playing.
 *
 * [target] is the conversation id ("me:them") or the other person's user id: both work for reading and sending,
 * which is what SoundCloud's own app does when a conversation is opened from a profile.
 */
@Composable
fun ConversationScreen(
    target: String,
    playerViewModel: PlayerViewModel,
    onBack: () -> Unit,
) {
    val myId = playerViewModel.currentUserId
    if (!com.alananasss.kittytune.data.messages.messagingAvailable(myId)) {
        MessagesSignedOut()
        return
    }
    val otherId = remember(target, myId) {
        if (':' in target) target.split(':').mapNotNull { it.toLongOrNull() }.firstOrNull { it != myId } else target.toLongOrNull()
    }
    val messages = remember(target) { mutableStateListOf<ChatMessage>() }
    var next by remember(target) { mutableStateOf<String?>(null) }
    var loading by remember(target) { mutableStateOf(true) }
    var loadingOlder by remember(target) { mutableStateOf(false) }
    var hasFirstPage by remember(target) { mutableStateOf(false) }
    var lastMarkedRead by remember(target) { mutableStateOf<String?>(null) }
    var other by remember(target) { mutableStateOf<MessageUser?>(null) }
    var canSend by remember(target) { mutableStateOf<Boolean?>(null) }
    val draftKey = otherId?.toString() ?: target
    var draft by remember(target) { mutableStateOf(MessageDrafts.read(myId, draftKey)) }
    // Kept a moment after the last key, so closing the app loses nothing, and at once on leaving.
    LaunchedEffect(target, draft) {
        delay(500)
        MessageDrafts.keep(myId, draftKey, draft)
    }
    DisposableEffect(target) { onDispose { MessageDrafts.keep(myId, draftKey, draft) } }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val conversationId by remember(target) {
        derivedStateOf { messages.firstOrNull { it.conversationId != null }?.conversationId ?: target.takeIf { ':' in it } }
    }

    DisposableEffect(otherId) {
        MessagesNotifier.openConversation.value = otherId?.toString() ?: target
        onDispose { MessagesNotifier.openConversation.value = null }
    }

    fun merge(newest: List<ChatMessage>) {
        val known = messages.mapTo(HashSet()) { it.urn }
        val fresh = MessagesRepository.deduplicateMessages(newest).filter { it.urn !in known }
        if (fresh.isEmpty()) return
        // The send response, not matching prose, owns removal of its specific pending bubble.
        messages.addAll(0, fresh)
        messages.sortByDescending { it.sentAtMs }
    }

    suspend fun markLatestRead(page: com.alananasss.kittytune.data.messages.Page<ChatMessage>) {
        val latest = page.items.firstOrNull() ?: return
        val id = latest.conversationId ?: conversationId ?: return
        if (latest.urn != lastMarkedRead) {
            if (MessagesRepository.markRead(id)) lastMarkedRead = latest.urn
        }
    }

    val blocked = AccountBlocks.isBlocked(otherId)
    var askBlock by remember(target) { mutableStateOf(false) }
    if (askBlock && otherId != null) BlockPersonDialog(otherId, other?.username) { askBlock = false }
    val links = LocalUriHandler.current
    val report = { if (otherId != null) links.openUri(reportUrl(myId, "soundcloud:users:$otherId")) }
    // Asked again after unblocking: SoundCloud answers no while they are blocked.
    LaunchedEffect(otherId, blocked) {
        if (otherId != null && !blocked) canSend = MessagesRepository.canSend(otherId)
    }

    LaunchedEffect(target, myId) {
        otherId?.let { id ->
            launch { other = MessagesRepository.user(id) }
        }
        // Every successful first snapshot, including recovery after a failed open, seeds the older cursor.
        while (true) {
            val page = try {
                MessagesRepository.messages(target)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            loading = false
            if (page != null) {
                merge(page.items)
                if (!hasFirstPage) {
                    next = page.next
                    hasFirstPage = true
                }
                markLatestRead(page)
            }
            delay(8_000)
        }
    }

    // Older messages as the top is reached (the list is reversed: its end is the top of the screen).
    val nearTop by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= listState.layoutInfo.totalItemsCount - 3 } == true } }
    LaunchedEffect(nearTop, next) {
        val more = next
        if (nearTop && more != null && !loadingOlder) {
            loadingOlder = true
            runCatching { MessagesRepository.messages(target, more) }.onSuccess { page ->
                val known = messages.mapTo(HashSet()) { it.urn }
                messages.addAll(MessagesRepository.deduplicateMessages(page.items).filter { it.urn !in known }); next = page.next?.takeIf { it != more }
            }
            loadingOlder = false
        }
    }

    fun send(text: String, replacing: ChatMessage? = null) {
        val words = text.trim()
        if (words.isEmpty()) return
        replacing?.let { r -> messages.removeAll { it.urn == r.urn } }
        val standIn = ChatMessage("pending:${System.nanoTime()}", words, conversationId, myId, System.currentTimeMillis(), pending = true)
        messages.add(0, standIn)
        scope.launch { listState.animateScrollToItem(0) }
        scope.launch {
            when (val result = MessagesRepository.send(otherId?.toString() ?: target, words)) {
                is SendResult.Sent -> {
                    val sentUrn = result.urn
                    if (sentUrn != null) {
                        messages.removeAll { it.urn == sentUrn && it.urn != standIn.urn }
                    }
                    val i = messages.indexOfFirst { it.urn == standIn.urn }
                    if (i >= 0) messages[i] = standIn.copy(urn = sentUrn ?: standIn.urn, pending = sentUrn == null)
                    if (sentUrn == null) {
                        // Sent, but the answer had no urn: the next refresh brings the real one.
                        messages.removeAll { it.urn == standIn.urn }
                        runCatching { MessagesRepository.messages(target) }.onSuccess { merge(it.items) }
                    }
                }
                SendResult.NotAllowed -> {
                    canSend = false
                    val i = messages.indexOfFirst { it.urn == standIn.urn }
                    if (i >= 0) messages[i] = standIn.copy(pending = false, failed = true)
                }
                SendResult.Failed -> {
                    val i = messages.indexOfFirst { it.urn == standIn.urn }
                    if (i >= 0) messages[i] = standIn.copy(pending = false, failed = true)
                }
            }
        }
    }

    // Null until the library has answered, so the notice never flashes for somebody who is followed.
    val followed by produceState<Boolean?>(null, otherId) { value = otherId?.let { DownloadManager.isArtistSaved(it) } }
    var firstMessageSeen by remember(target) { mutableStateOf(target in dismissedFirstMessages) }
    val firstMessage by remember(target, myId) {
        derivedStateOf { hasFirstPage && next == null && isFirstMessage(messages, myId) }
    }

    val entries by remember(target) { derivedStateOf { buildEntries(messages, myId) } }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ConversationHeader(other, onBack, blocked, onBlock = { askBlock = true }, onReport = report, onProfile = { other?.let { playerViewModel.navigateToPlaylistId = it.profileNavId } })
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(56.dp)) }
                messages.isEmpty() -> ConversationStart(other)
                else -> LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(horizontal = ARTIST_GUTTER, vertical = 16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(entries, key = { it.key }) { entry ->
                        when (entry) {
                            is ChatEntry.Day -> DayPill(entry.label)
                            is ChatEntry.Bubble -> MessageGroupMember(entry, other, playerViewModel, onRetry = { send(it.text, replacing = it) })
                        }
                    }
                    if (loadingOlder) item(key = "older") {
                        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(32.dp)) }
                    }
                }
            }
        }
        if (firstMessage && !blocked && followed == false && !firstMessageSeen) {
            FirstMessageNotice(
                other?.username ?: str("messages_unknown_user"),
                onBlock = { askBlock = true },
                onReport = report,
                onClose = { dismissedFirstMessages += target; firstMessageSeen = true },
                modifier = Modifier.padding(horizontal = ARTIST_GUTTER, vertical = 8.dp),
            )
        }
        if (blocked) {
            BlockedConversationNotice(onUnblock = { askBlock = true }, modifier = Modifier.padding(ARTIST_GUTTER))
        } else if (canSend == false) {
            NotAllowedNotice(other)
        } else {
            Composer(
                draft = draft,
                onDraft = { draft = it },
                onSend = {
                    send(draft)
                    draft = ""
                    MessageDrafts.keep(myId, draftKey, "")
                },
                onShareNowPlaying = {
                    val link = playerViewModel.currentTrack?.permalinkUrl
                    if (!link.isNullOrBlank()) draft = if (draft.isBlank()) link else "${draft.trimEnd()} $link"
                },
                canShareNowPlaying = !playerViewModel.currentTrack?.permalinkUrl.isNullOrBlank(),
            )
        }
    }
}

/** Conversations whose first-message notice was closed, until the app is closed. */
private val dismissedFirstMessages = HashSet<String>()

/** They wrote, and this account has never answered. */
internal fun isFirstMessage(messages: List<ChatMessage>, myId: Long): Boolean = messages.isNotEmpty() && messages.none { it.senderId == myId }

private fun dayOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

private fun dayLabel(day: LocalDate): String {
    val today = LocalDate.now()
    return when (day) {
        today -> str("messages_today")
        today.minusDays(1) -> str("messages_yesterday")
        else -> day.format(
            DateTimeFormatter.ofPattern(
                if (day.year == today.year) "EEEE d MMMM" else "d MMMM yyyy",
                com.alananasss.kittytune.core.Strings.locale(),
            )
        ).replaceFirstChar { it.titlecase(com.alananasss.kittytune.core.Strings.locale()) }
    }
}

/** Newest first, as the reversed list wants it: each message knows whether its neighbours belong to its group. */
internal fun buildEntries(messages: List<ChatMessage>, myId: Long): List<ChatEntry> {
    val deduped = MessagesRepository.deduplicateMessages(messages)
    val out = ArrayList<ChatEntry>(deduped.size + 8)
    val seenDays = HashSet<LocalDate>()
    deduped.forEachIndexed { i, m ->
        val newer = deduped.getOrNull(i - 1)
        val older = deduped.getOrNull(i + 1)
        fun together(a: ChatMessage?, b: ChatMessage) = a != null && a.senderId == b.senderId &&
            kotlin.math.abs(a.sentAtMs - b.sentAtMs) < GROUP_WINDOW_MS && dayOf(a.sentAtMs) == dayOf(b.sentAtMs)
        out += ChatEntry.Bubble(m, m.senderId == myId, joinedAbove = together(older, m), joinedBelow = together(newer, m))
        if (m.sentAtMs > 0 && (older == null || dayOf(older.sentAtMs) != dayOf(m.sentAtMs))) {
            val day = dayOf(m.sentAtMs)
            if (seenDays.add(day)) out += ChatEntry.Day(dayLabel(day), "day:$day")
        }
    }
    return out
}

@Composable
internal fun ConversationHeader(other: MessageUser?, onBack: () -> Unit, blocked: Boolean, onBlock: () -> Unit, onReport: () -> Unit, onProfile: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = ARTIST_GUTTER - 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!com.alananasss.kittytune.ui.common.LocalMainNavigationVisible.current) {
            IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str("btn_back"))
            }
        }
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).clickable(enabled = other != null, onClick = onProfile).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MessageAvatar(other?.avatarUrl, 48.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        other?.username ?: " ",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (other?.verified == true) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.Verified, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
                other?.let {
                    Text(
                        listOfNotNull(it.permalink?.let { p -> "@$p" }, it.followersCount.takeIf { c -> c > 0 }?.let { c -> pluralStr("home_followers_count", c, c) })
                            .joinToString("  ·  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
        if (other != null) {
            com.alananasss.kittytune.ui.common.Tip(str("messages_view_profile")) {
                FilledTonalIconButton(onClick = onProfile, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = str("messages_view_profile"))
                }
            }
            Spacer(Modifier.width(6.dp))
            Box {
                com.alananasss.kittytune.ui.common.Tip(str("messages_more")) {
                    FilledTonalIconButton(onClick = { menuOpen = true }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = str("messages_more"))
                    }
                }
                DropdownMenuPopup(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    CommentActionGroups(
                        listOf(
                            listOf(
                                CommentAction(str(if (blocked) "comment_unblock_user" else "comment_block_user"), if (blocked) Icons.Rounded.PersonAdd else Icons.Rounded.Block, danger = !blocked, onClick = onBlock),
                                CommentAction(str("menu_report"), Icons.Rounded.Flag, onClick = onReport),
                            )
                        )
                    ) { menuOpen = false }
                }
            }
        }
    }
    androidx.compose.material3.HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
}

@Composable
private fun DayPill(label: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

private fun bubbleShape(mine: Boolean, joinedAbove: Boolean, joinedBelow: Boolean): Shape {
    val big = 22.dp
    val small = 6.dp
    val top = if (joinedAbove) small else big
    val bottom = if (joinedBelow) small else big
    return if (mine) RoundedCornerShape(topStart = big, topEnd = top, bottomEnd = bottom, bottomStart = big)
    else RoundedCornerShape(topStart = top, topEnd = big, bottomEnd = big, bottomStart = bottom)
}

@Composable
private fun MessageGroupMember(entry: ChatEntry.Bubble, other: MessageUser?, playerViewModel: PlayerViewModel, onRetry: (ChatMessage) -> Unit) {
    val m = entry.message
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val parts = remember(m.text) { MessagesRepository.parts(m.text) }
    Row(
        Modifier.fillMaxWidth().padding(top = if (entry.joinedAbove) 2.dp else 10.dp).hoverable(interaction),
        horizontalArrangement = if (entry.mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!entry.mine) {
            Box(Modifier.width(44.dp)) {
                if (!entry.joinedBelow) MessageAvatar(other?.avatarUrl, 34.dp)
            }
        }
        Column(
            Modifier.widthIn(max = 520.dp).weight(1f, fill = false),
            horizontalAlignment = if (entry.mine) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            parts.forEachIndexed { i, part ->
                val above = entry.joinedAbove || i > 0
                val below = entry.joinedBelow || i < parts.lastIndex
                when (part) {
                    is MessagePart.Words -> SelectionContainer {
                        Text(
                            part.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (entry.mine) scheme.onPrimary else scheme.onSurface,
                            modifier = Modifier
                                .clip(bubbleShape(entry.mine, above, below))
                                .background(if (entry.mine) scheme.primary else scheme.surfaceContainerHigh)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                    is MessagePart.SoundCloudLink -> AttachmentCard(part.url, entry.mine, bubbleShape(entry.mine, above, below), playerViewModel)
                }
            }
            val time = remember(m.sentAtMs) {
                if (m.sentAtMs > 0) Instant.ofEpochMilli(m.sentAtMs).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm")) else ""
            }
            when {
                m.failed -> Row(
                    Modifier.clip(CircleShape).clickable { onRetry(m) }.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = scheme.error, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(str("messages_not_sent_retry"), style = MaterialTheme.typography.labelSmall, color = scheme.error, fontWeight = FontWeight.SemiBold)
                }
                m.pending -> Text(str("messages_sending"), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))
                !entry.joinedBelow || hovered -> Text(time, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))
            }
        }
    }
}

/** A soundcloud.com link in a message, drawn as what it points to once that is known; the link itself until then. */
@Composable
private fun AttachmentCard(url: String, mine: Boolean, shape: Shape, playerViewModel: PlayerViewModel) {
    val attachment by produceState(MessagesRepository.cachedAttachment(url), url) {
        if (value == null) value = MessagesRepository.attachment(url)
    }
    val scheme = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = if (mine) scheme.primaryContainer else scheme.surfaceContainerHighest,
        unselectedColor = if (mine) scheme.primaryContainer.copy(alpha = 0.85f) else scheme.surfaceContainerHigh,
        animationSpec = tween(120),
        label = "attachmentCard",
    )
    val onBg = if (mine) scheme.onPrimaryContainer else scheme.onSurface
    val a = attachment
    if (a == null) {
        Text(
            url,
            style = MaterialTheme.typography.bodyLarge,
            color = if (mine) scheme.onPrimary else scheme.primary,
            textDecoration = TextDecoration.Underline,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(shape)
                .background(if (mine) scheme.primary else scheme.surfaceContainerHigh)
                .clickable { runCatching { uri.openUri(if (url.startsWith("http")) url else "https://$url") } }
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
        return
    }
    val open: () -> Unit = {
        when (a) {
            is MessageAttachment.Song -> playerViewModel.playPlaylist(listOf(a.track), 0)
            is MessageAttachment.Set -> playerViewModel.navigateToPlaylistId = a.playlist.id.toString()
            is MessageAttachment.Person -> playerViewModel.navigateToPlaylistId = "profile:${a.user.id}"
        }
    }
    Row(
        Modifier
            .width(340.dp)
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = open)
            .onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) {
                when (a) {
                    is MessageAttachment.Song -> playerViewModel.showTrackOptions(a.track)
                    is MessageAttachment.Set -> playerViewModel.showPlaylistOptions(a.playlist)
                    is MessageAttachment.Person -> Unit
                }
            }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val (art, artShape) = when (a) {
            is MessageAttachment.Song -> a.track.fullResArtwork to RoundedCornerShape(14.dp)
            is MessageAttachment.Set -> (a.playlist.usableArtwork ?: a.playlist.artworkUrl?.replace("large", "t500x500")) to RoundedCornerShape(14.dp)
            is MessageAttachment.Person -> a.user.avatarUrl?.replace("-large.", "-t200x200.") to MaterialShapes.Cookie9Sided.toShape()
        }
        AsyncImage(
            model = art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(64.dp).clip(artShape).background(scheme.surfaceContainerHighest),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val (kindIcon, kind) = when (a) {
                is MessageAttachment.Song -> Icons.Rounded.MusicNote to str("messages_kind_track")
                is MessageAttachment.Set -> Icons.Rounded.QueueMusic to str("messages_kind_playlist")
                is MessageAttachment.Person -> Icons.Rounded.Verified to str("messages_kind_profile")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(kindIcon, null, tint = onBg.copy(alpha = 0.7f), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(kind.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = onBg.copy(alpha = 0.7f))
            }
            Text(
                when (a) {
                    is MessageAttachment.Song -> a.track.title.orEmpty()
                    is MessageAttachment.Set -> a.playlist.title.orEmpty()
                    is MessageAttachment.Person -> a.user.username.orEmpty()
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = onBg,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when (a) {
                    is MessageAttachment.Song -> a.track.user?.username.orEmpty()
                    is MessageAttachment.Set -> listOfNotNull(a.playlist.user?.username, a.playlist.trackCount?.takeIf { it > 0 }?.let { pluralStr("playlist_num_tracks", it) }).joinToString(" · ")
                    is MessageAttachment.Person -> pluralStr("home_followers_count", a.user.followersCount, a.user.followersCount)
                },
                style = MaterialTheme.typography.bodySmall,
                color = onBg.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (a is MessageAttachment.Song) {
            val playing = playerViewModel.isPlaying && playerViewModel.uiCurrentTrack?.id == a.track.id
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(44.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(scheme.primary).clickable(onClick = open),
                contentAlignment = Alignment.Center,
            ) {
                if (playing) PlayingBars(true, Modifier.size(18.dp), color = scheme.onPrimary)
                else Icon(Icons.Rounded.PlayArrow, contentDescription = str("action_play"), tint = scheme.onPrimary, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun Composer(
    draft: String,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    onShareNowPlaying: () -> Unit,
    canShareNowPlaying: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val canSend = draft.isNotBlank()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = ARTIST_GUTTER, vertical = 14.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(scheme.surfaceContainerHigh).padding(start = 6.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.alananasss.kittytune.ui.common.Tip(str("messages_share_now_playing")) {
                IconButton(onClick = onShareNowPlaying, enabled = canShareNowPlaying, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = str("messages_share_now_playing"))
                }
            }
            Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                if (draft.isEmpty()) Text(str("chat_hint"), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                BasicTextField(
                    value = draft,
                    onValueChange = onDraft,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                    cursorBrush = SolidColor(scheme.primary),
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .trackTextInput()
                        .onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter) && !e.isShiftPressed) {
                                if (canSend) onSend()
                                true
                            } else false
                        },
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        val sendBg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
            selected = canSend,
            selectedColor = scheme.primary,
            unselectedColor = scheme.surfaceContainerHighest,
            animationSpec = tween(150),
            label = "sendButton",
        )
        com.alananasss.kittytune.ui.common.Tip(str("chat_send")) {
            Box(
                Modifier.size(56.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(sendBg).clickable(enabled = canSend, onClick = onSend),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Send,
                    contentDescription = str("chat_send"),
                    tint = if (canSend) scheme.onPrimary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun NotAllowedNotice(other: MessageUser?) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(ARTIST_GUTTER).clip(RoundedCornerShape(24.dp)).background(scheme.errorContainer).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Lock, null, tint = scheme.onErrorContainer)
        Spacer(Modifier.width(12.dp))
        Text(
            str("messages_not_allowed", other?.username ?: str("messages_unknown_user")),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onErrorContainer,
        )
    }
}

/** A conversation with nothing in it yet: who it is with, large, and a word to start. */
@Composable
private fun ConversationStart(other: MessageUser?) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        MessageAvatar(other?.avatarUrl, 120.dp)
        Spacer(Modifier.height(18.dp))
        Text(other?.username.orEmpty(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(6.dp))
        Text(str("messages_start_hint"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

