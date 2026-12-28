package com.alananasss.kittytune.data.messages

import com.alananasss.kittytune.core.DesktopNotifications
import com.alananasss.kittytune.core.PendingNavigation
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.getMePreferMobile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/**
 * Watches for new direct messages while the app runs, hidden in the tray or not, and puts each one up as a system
 * notification: who wrote, what they wrote (or only who, if the preview is off), their picture, and a click that
 * opens the conversation. SoundCloud's app is told by push; there is no push for a desktop client, so the unread
 * conversations are asked for every half minute, which is one small request.
 *
 * The first look only learns what is already there: a backlog of old unread messages is not a burst of
 * notifications at start-up. A conversation that is open on screen is not notified, it is being read.
 */
object MessagesNotifier {
    private const val POLL_MS = 30_000L
    private const val IDLE_MS = 90_000L

    /** The conversation on screen, by id ("me:them"), and the other person's id: those are not notified. */
    val openConversation = MutableStateFlow<String?>(null)

    private val prefs by lazy { PlayerPreferences() }
    private val api by lazy { RetrofitClient.create() }
    private val seen = HashMap<String, String>()
    private var seeded = false
    private var myId: Long = 0L

    suspend fun run() {
        while (true) {
            val loggedIn = !TokenManager.isGuestMode() && !TokenManager.getAccessToken().isNullOrBlank()
            if (!loggedIn) {
                seeded = false
                seen.clear()
                myId = 0L
                delay(IDLE_MS)
                continue
            }
            runCatching { check() }
            delay(POLL_MS)
        }
    }

    private suspend fun check() {
        if (myId == 0L) {
            myId = withContext(Dispatchers.IO) { runCatching { api.getMePreferMobile().id }.getOrNull() } ?: return
        }
        val unread = withContext(Dispatchers.IO) { api.getUnreadConversations() }.collection.orEmpty()
        MessagesRepository.setUnread(unread.distinctBy { it.id?.trim()?.takeIf(String::isNotEmpty) ?: System.identityHashCode(it).toString() }.size)
        val fresh = unread.mapNotNull { c ->
            val id = c.id ?: return@mapNotNull null
            val last = c.lastMessage ?: return@mapNotNull null
            val urn = last.urn ?: return@mapNotNull null
            val senderId = (last.senderUrn ?: last.sender?.urn)?.substringAfterLast(':')?.toLongOrNull()
            if (seen[id] == urn || senderId == myId || com.alananasss.kittytune.data.AccountBlocks.isBlocked(senderId)) null else Triple(id, c, last)
        }
        unread.forEach { c -> c.id?.let { id -> c.lastMessage?.urn?.let { seen[id] = it } } }
        if (!seeded) {
            seeded = true
            return
        }
        if (!prefs.getMessageNotificationsEnabled()) return
        val open = openConversation.value
        fresh.forEach { (id, conversation, last) ->
            val sender = last.sender ?: conversation.between.orEmpty().firstOrNull { it.urn?.endsWith(":$myId") == false }
            val otherId = sender?.urn?.substringAfterLast(':')
            if (open != null && (open == id || open == otherId)) return@forEach
            val name = sender?.username?.takeIf { it.isNotBlank() } ?: str("messages_title")
            val body = if (prefs.getMessageNotificationPreview()) previewOf(last.content.orEmpty()) else str("messages_notification_hidden")
            DesktopNotifications.show(
                title = name,
                message = body,
                icon = avatarFile(sender?.avatarUrl),
                onActivated = { PendingNavigation.go("chat:$id") },
            )
        }
    }

    /** The words of a message, with a shared link said in words: "Shared a link" alone reads better than a URL. */
    fun previewOf(text: String): String {
        val words = MessagesRepository.LINK.replace(text, "").trim()
        val hasLink = MessagesRepository.LINK.containsMatchIn(text)
        return when {
            words.isNotEmpty() && hasLink -> "$words  🔗"
            words.isNotEmpty() -> words
            hasLink -> str("messages_shared_link")
            else -> ""
        }
    }

    /** The sender's picture as a local file, for the notification: toasts and freedesktop read files, not URLs. */
    private suspend fun avatarFile(url: String?): java.io.File? = withContext(Dispatchers.IO) {
        val source = url?.takeIf { it.startsWith("http") }?.replace("-large.", "-t200x200.") ?: return@withContext null
        runCatching {
            val dir = java.io.File(com.alananasss.kittytune.core.AppDirs.cacheDir, "message-avatars").apply { mkdirs() }
            val file = java.io.File(dir, Integer.toHexString(source.hashCode()) + ".jpg")
            if (!file.isFile || file.length() == 0L) {
                java.net.URI(source).toURL().openStream().use { input -> file.outputStream().use { input.copyTo(it) } }
            }
            file
        }.getOrNull()
    }
}
