@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.messages.MessageUser
import com.alananasss.kittytune.data.messages.MessagesRepository
import com.alananasss.kittytune.data.messages.SendResult
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.ui.profile.artistGroupShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Something to send in a message: what it is called, under what, its picture, its link, and optional SoundCloud share metadata. */
data class ShareInMessage(
    val title: String,
    val subtitle: String?,
    val artworkUrl: String?,
    val link: String,
    val roundArtwork: Boolean = false,
    val shareable: com.alananasss.kittytune.data.sharing.ShareLinks.Shareable? = null,
)

/** The thing waiting to be sent, from any menu; the main screen shows [SendToDialog] while it is set. */
object MessageShare {
    val pending = kotlinx.coroutines.flow.MutableStateFlow<ShareInMessage?>(null)
    fun open(item: ShareInMessage) { pending.value = item }
}

/** One person the link can go to: an existing conversation, or someone found with @ for a first message. */
private data class Recipient(val user: MessageUser, val target: String, val conversation: Boolean)

/** Shown by the main screen while something is waiting to be sent. */
@Composable
fun SendToOverlay(myId: Long) {
    val item by MessageShare.pending.collectAsState()
    item?.let { SendToDialog(it, myId) { MessageShare.pending.value = null } }
}

/**
 * Share in a message: what is being sent at the top, then the people one already talks to, newest first, any of
 * them picked with a tap (several at once). Typing filters them; typing @name looks the name up on SoundCloud to
 * start a new conversation. A few words can go with the link. The link can also simply be copied from here.
 */
@Composable
private fun SendToDialog(item: ShareInMessage, myId: Long, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val conversations = remember { mutableStateListOf<Recipient>() }
    val found = remember { mutableStateListOf<Recipient>() }
    val picked = remember { mutableStateListOf<Recipient>() }
    var query by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var searching by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }

    LaunchedEffect(myId) {
        runCatching { MessagesRepository.conversations(myId) }.onSuccess { page ->
            conversations.addAll(MessagesRepository.deduplicateConversations(page.items).mapNotNull { c -> c.other?.let { Recipient(it, c.id, true) } })
        }
        loading = false
    }
    // "@name": a look-up on SoundCloud, a moment after the typing stops.
    LaunchedEffect(query) {
        found.clear()
        val name = query.trim().removePrefix("@").trim()
        if (!query.trim().startsWith("@") || name.length < 2) return@LaunchedEffect
        delay(300)
        searching = true
        val users = runCatching { RetrofitClient.create().searchUsers(name, limit = 12).collection }.getOrDefault(emptyList())
        val known = conversations.mapTo(HashSet()) { it.user.id }
        found.addAll(
            users.filter { it.id != myId && it.id !in known }
                .distinctBy { it.id }
                .map {
                    Recipient(MessageUser(it.id, it.username.orEmpty(), it.avatarUrl, it.permalink, it.verified, it.followersCount), it.id.toString(), false)
                }
        )
        searching = false
    }

    val filter = query.trim().removePrefix("@").trim()
    val shown = (conversations.filter { filter.isEmpty() || it.user.username.contains(filter, ignoreCase = true) } + found)
        .distinctBy { it.target }

    EscapableAlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = { Text(str("messages_send_to_title"), fontWeight = FontWeight.Black) },
        text = {
            Column(Modifier.width(440.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // What is being shared.
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(scheme.surfaceContainerHigh).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        item.artworkUrl, null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp)
                            .clip(if (item.roundArtwork) MaterialShapes.Cookie9Sided.toShape() else RoundedCornerShape(14.dp))
                            .background(scheme.surfaceContainerHighest),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        item.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(str("messages_send_to_search"), maxLines = 1) },
                    leadingIcon = { Icon(if (query.startsWith("@")) Icons.Rounded.AlternateEmail else Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = scheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth().trackTextInput(),
                )
                Box(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 300.dp)) {
                    when {
                        loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(40.dp)) }
                        shown.isEmpty() && !searching -> Text(
                            str(if (query.startsWith("@")) "messages_send_to_nobody" else "messages_send_to_hint"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            itemsIndexed(shown, key = { _, r -> "recipient:${if (r.conversation) "c" else "u"}:${r.target}" }) { index, r ->
                                val selected = picked.any { it.target == r.target }
                                val firstNew = !r.conversation && (index == 0 || shown[index - 1].conversation)
                                if (firstNew) {
                                    Text(
                                        str("messages_send_to_new"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.primary,
                                        modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 4.dp),
                                    )
                                }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(artistGroupShape(index, shown.size, outer = 18.dp))
                                        .background(if (selected) scheme.secondaryContainer else scheme.surfaceContainer)
                                        .clickable { if (selected) picked.removeAll { it.target == r.target } else picked.add(r) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    MessageAvatar(r.user.avatarUrl, 40.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(r.user.username, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        r.user.permalink?.let { Text("@$it", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1) }
                                    }
                                    Box(
                                        Modifier.size(26.dp).clip(CircleShape).background(if (selected) scheme.primary else scheme.surfaceContainerHighest),
                                        contentAlignment = Alignment.Center,
                                    ) { if (selected) Icon(Icons.Rounded.Check, null, tint = scheme.onPrimary, modifier = Modifier.size(16.dp)) }
                                }
                            }
                            if (searching) item(key = "searching") {
                                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(32.dp)) }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text(str("messages_send_to_note"), maxLines = 1) },
                    maxLines = 3,
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = scheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth().trackTextInput(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            com.alananasss.kittytune.ui.share.CopyLink.request(item.shareable, item.link)
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Link, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(str("artist_share_copy_link"), maxLines = 1)
                    }
                    Button(
                        onClick = {
                            sending = true
                            scope.launch {
                                val text = listOf(note.trim(), item.link).filter { it.isNotEmpty() }.joinToString("\n")
                                val results = picked.map { r -> r to MessagesRepository.send(r.target, text) }
                                sending = false
                                val sent = results.filter { it.second is SendResult.Sent }.map { it.first.user.username }
                                val refused = results.filter { it.second is SendResult.NotAllowed }.map { it.first.user.username }
                                when {
                                    sent.isNotEmpty() -> Toaster.confirm(str("messages_sent_to", sent.joinToString(", ")))
                                    refused.isNotEmpty() -> Toaster.show(str("messages_not_allowed", refused.joinToString(", ")))
                                    else -> Toaster.show(str("messages_send_failed"))
                                }
                                if (sent.isNotEmpty()) onDismiss()
                            }
                        },
                        enabled = picked.isNotEmpty() && !sending,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        if (sending) LoadingIndicator(Modifier.size(24.dp), color = scheme.onPrimary)
                        else {
                            Icon(Icons.AutoMirrored.Rounded.Send, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                            Text(if (picked.size > 1) str("messages_send_to_count", picked.size) else str("chat_send"), maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { if (!sending) onDismiss() }, shapes = ButtonDefaults.shapes()) { Text(str("btn_close")) } },
    )
}
