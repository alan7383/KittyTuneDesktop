package com.alananasss.kittytune.data.messages

import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/*
 * SoundCloud's direct messages, as SoundCloud's own Android app reads and writes them (com.soundcloud.android
 * 2026.12.04, messages/ and api/ApiEndpoints): everything is on api-mobile.soundcloud.com, with the user's session.
 *
 *   GET  /conversations?limit=              the inbox, newest first, `_links.next.href` for more
 *   GET  /conversations/unread              the unread conversations (a list, not a count)
 *   GET  /conversations/{c}/messages?limit= a conversation, newest first; {c} is "me:them" or their user id
 *   POST /conversations/{c}                 {"contents": "..."} sends; {c} may be their user id for a first message
 *   PUT  /conversations/{c}/status          {"read": true}
 *   GET  /conversations/{userId}/can-send   {"send_allowed": bool, "reason": ...}
 *   GET/PUT /configuration/conversations    {"privacy": {"allows_messages_from_unfollowed_users": bool}}
 *
 * A message has no attachments of its own: the app finds soundcloud.com links in the text (MediaAttachmentHelperKt's
 * pattern, below) and draws each as the song, playlist or profile it points to, the words around it as text.
 * Sending a song is sending its link. A refusal whose body mentions "privacy" means the person only takes messages
 * from people they follow (MessagesPoster).
 */

// ── Wire models ─────────────────────────────────────────────────────────────────────────────────────

data class ApiHref(val href: String? = null)
data class ApiLinks(val next: ApiHref? = null)

data class ApiMessageUser(
    val urn: String? = null,
    val permalink: String? = null,
    val username: String? = null,
    @SerializedName("avatar_url") val avatarUrl: String? = null,
    @SerializedName("avatar_url_template") val avatarUrlTemplate: String? = null,
    @SerializedName("followers_count") val followersCount: Int = 0,
    @SerializedName("tracks_count") val tracksCount: Int = 0,
    val verified: Boolean = false,
    @SerializedName("is_pro") val isPro: Boolean = false,
    val city: String? = null,
    @SerializedName("country_code") val countryCode: String? = null,
)

data class ApiMessage(
    val urn: String? = null,
    val content: String? = null,
    @SerializedName("conversation_id") val conversationId: String? = null,
    val sender: ApiMessageUser? = null,
    @SerializedName("sender_urn") val senderUrn: String? = null,
    @SerializedName("sender_type") val senderType: String? = null,
    @SerializedName("sent_at") val sentAt: String? = null,
)

data class ApiConversation(
    val id: String? = null,
    @SerializedName("last_message") val lastMessage: ApiMessage? = null,
    val read: Boolean = true,
    val between: List<ApiMessageUser>? = null,
    @SerializedName("started_at") val startedAt: String? = null,
)

data class ApiConversationPage(val collection: List<ApiConversation>? = null, @SerializedName("_links") val links: ApiLinks? = null)
data class ApiMessagePage(val collection: List<ApiMessage>? = null, @SerializedName("_links") val links: ApiLinks? = null)
data class ApiSendMessage(val contents: String)
data class ApiMessageSent(val urn: String? = null)
data class ApiReadStatus(val read: Boolean = true)
data class ApiCanSend(@SerializedName("send_allowed") val sendAllowed: Boolean = false, val reason: String? = null)
data class ApiPrivacy(@SerializedName("allows_messages_from_unfollowed_users") val allowsMessagesFromAnyone: Boolean = true)
data class ApiConversationSettings(val privacy: ApiPrivacy? = null)

// ── App models ──────────────────────────────────────────────────────────────────────────────────────

/** Someone on the other end of a conversation. */
data class MessageUser(
    val id: Long,
    val username: String,
    val avatarUrl: String?,
    val permalink: String?,
    val verified: Boolean,
    val followersCount: Int,
) {
    val profileNavId: String get() = "profile:$id"
}

data class ChatMessage(
    val urn: String,
    val text: String,
    val conversationId: String?,
    val senderId: Long?,
    val sentAtMs: Long,
    /** Still on its way: drawn faded until the server has it. */
    val pending: Boolean = false,
    /** The server refused it; the bubble offers to try again. */
    val failed: Boolean = false,
)

data class Conversation(
    val id: String,
    val other: MessageUser?,
    val lastMessage: ChatMessage?,
    val read: Boolean,
)

data class Page<T>(val items: List<T>, val next: String?)

/** What a soundcloud.com link in a message stands for, once looked up. */
sealed interface MessageAttachment {
    val url: String
    data class Song(override val url: String, val track: Track) : MessageAttachment
    data class Set(override val url: String, val playlist: Playlist) : MessageAttachment
    data class Person(override val url: String, val user: User) : MessageAttachment
}

/** A message cut into its words and its links, in order. */
sealed interface MessagePart {
    data class Words(val text: String) : MessagePart
    data class SoundCloudLink(val url: String) : MessagePart
}

sealed interface SendResult {
    data class Sent(val urn: String?) : SendResult
    /** They only take messages from people they follow. */
    data object NotAllowed : SendResult
    data object Failed : SendResult
}

/**
 * Whether direct messages can be used at all: a SoundCloud account is signed in, not the guest mode, which has no
 * inbox. [currentUserId] is the player's, which is 0 until an account is known; reading it keeps the caller in step.
 */
fun messagingAvailable(currentUserId: Long): Boolean =
    currentUserId != 0L && !com.alananasss.kittytune.data.TokenManager.isGuestMode() &&
        com.alananasss.kittytune.data.TokenManager.hasAccessToken()

object MessagesRepository {
    private val api by lazy { RetrofitClient.create() }
    private val gson = Gson()

    /** The app's own pattern for a link to something on SoundCloud (MediaAttachmentHelperKt). */
    val LINK = Regex("(?:https?://)?(?:www\\.|m\\.|on\\.)?soundcloud\\.com\\b/[a-zA-Z0-9:_/?=#&%;.-]+", RegexOption.IGNORE_CASE)

    private val _unread = MutableStateFlow(0)
    /** How many conversations have something not read yet. */
    val unreadCount: StateFlow<Int> = _unread.asStateFlow()

    private val attachments = ConcurrentHashMap<String, MessageAttachment>()

    // ── Mapping ──

    private fun idOf(urn: String?): Long? = urn?.substringAfterLast(':')?.toLongOrNull()

    private fun ApiMessageUser.toUser(): MessageUser? {
        val id = idOf(urn) ?: return null
        return MessageUser(
            id = id,
            username = username?.takeIf { it.isNotBlank() } ?: permalink.orEmpty(),
            avatarUrl = avatarUrl,
            permalink = permalink,
            verified = verified,
            followersCount = followersCount,
        )
    }

    private fun parseTime(raw: String?): Long = raw?.let {
        runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull()
            ?: runCatching { java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss Z", java.util.Locale.US).parse(it)?.time }.getOrNull()
    } ?: 0L

    private fun ApiMessage.toMessage(): ChatMessage = ChatMessage(
        urn = urn ?: "local:${System.nanoTime()}",
        text = content.orEmpty(),
        conversationId = conversationId,
        senderId = idOf(senderUrn ?: sender?.urn),
        sentAtMs = parseTime(sentAt),
    )

    private fun ApiConversation.toConversation(myId: Long): Conversation? {
        val id = id?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val people = between.orEmpty().mapNotNull { it.toUser() }
        val other = people.firstOrNull { it.id != myId }
            ?: lastMessage?.sender?.toUser()?.takeIf { it.id != myId }
        return Conversation(id, other, lastMessage?.toMessage(), read)
    }

    /**
     * Collapses duplicate conversations sharing the same [Conversation.id] (SoundCloud's
     * `/conversations` endpoint can return duplicate entries in a collection for some accounts),
     * keeping the freshest message and preserving unread state.
     */
    internal fun deduplicateConversations(items: List<Conversation>): List<Conversation> {
        if (items.size <= 1) return items
        val byId = LinkedHashMap<String, Conversation>(items.size)
        for (item in items) {
            val existing = byId[item.id]
            if (existing == null) {
                byId[item.id] = item
            } else {
                val existingTs = existing.lastMessage?.sentAtMs ?: 0L
                val incomingTs = item.lastMessage?.sentAtMs ?: 0L
                val keep = when {
                    incomingTs > existingTs -> item
                    incomingTs < existingTs -> existing
                    !item.read && existing.read -> item
                    else -> existing
                }
                byId[item.id] = if (keep.read && (!existing.read || !item.read)) keep.copy(read = false) else keep
            }
        }
        return byId.values.toList()
    }

    /** Collapses duplicate messages sharing the same [ChatMessage.urn], preserving list order. */
    internal fun deduplicateMessages(items: List<ChatMessage>): List<ChatMessage> {
        if (items.size <= 1) return items
        return items.distinctBy { it.urn }
    }

    // ── Inbox ──

    internal fun mapConversationsPage(page: ApiConversationPage, myId: Long): Page<Conversation> {
        val items = deduplicateConversations(page.collection.orEmpty().mapNotNull { it.toConversation(myId) })
        return Page(items, page.links?.next?.href)
    }

    internal fun mapMessagesPage(page: ApiMessagePage): Page<ChatMessage> =
        Page(deduplicateMessages(page.collection.orEmpty().map { it.toMessage() }), page.links?.next?.href)

    suspend fun conversations(myId: Long, next: String? = null): Page<Conversation> = withContext(Dispatchers.IO) {
        val page = if (next != null) api.getConversationsPage(next) else api.getConversations(limit = 30)
        mapConversationsPage(page, myId)
    }

    internal fun setUnread(count: Int) { _unread.value = count }

    /** Asks how many conversations are unread, for the badge on the profile's Messages button. */
    suspend fun refreshUnread(): Int {
        val count = withContext(Dispatchers.IO) {
            runCatching {
                api.getUnreadConversations().collection.orEmpty()
                    .distinctBy { it.id?.trim()?.takeIf(String::isNotEmpty) ?: System.identityHashCode(it).toString() }
                    .size
            }.getOrNull()
        } ?: return _unread.value
        _unread.value = count
        return count
    }

    // ── A conversation ──

    /** [conversation] is a conversation id or the other person's user id. Newest first. */
    suspend fun messages(conversation: String, next: String? = null): Page<ChatMessage> = withContext(Dispatchers.IO) {
        val page = if (next != null) api.getMessagesPage(next) else api.getConversationMessages(conversation, limit = 30)
        mapMessagesPage(page)
    }

    suspend fun send(conversation: String, text: String): SendResult = withContext(Dispatchers.IO) {
        runCatching {
            val response = api.sendConversationMessage(conversation, ApiSendMessage(text))
            when {
                response.isSuccessful -> SendResult.Sent(response.body()?.urn)
                response.errorBody()?.string()?.contains("privacy", ignoreCase = true) == true -> SendResult.NotAllowed
                else -> SendResult.Failed
            }
        }.getOrElse { if (it is CancellationException) throw it else SendResult.Failed }
    }

    suspend fun markRead(conversationId: String): Boolean {
        val marked = withContext(Dispatchers.IO) {
            try {
                api.markConversationRead(conversationId, ApiReadStatus(true)).isSuccessful
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
        }
        if (marked) refreshUnread()
        return marked
    }

    /** Whether they take messages from this account; null when it could not be asked. */
    suspend fun canSend(userId: Long): Boolean? = withContext(Dispatchers.IO) {
        runCatching { api.canSendMessage(userId).sendAllowed }.getOrNull()
    }

    suspend fun user(userId: Long): MessageUser? = withContext(Dispatchers.IO) {
        runCatching { api.getUser(userId) }.getOrNull()?.let {
            MessageUser(it.id, it.username.orEmpty(), it.avatarUrl, it.permalink, it.verified, it.followersCount)
        }
    }

    // ── Settings ──

    /** Whether anyone may write to this account, or only people it follows. */
    suspend fun allowsMessagesFromAnyone(): Boolean? = withContext(Dispatchers.IO) {
        runCatching { api.getConversationSettings().privacy?.allowsMessagesFromAnyone }.getOrNull()
    }

    suspend fun setAllowsMessagesFromAnyone(allow: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching { api.updateConversationSettings(ApiConversationSettings(ApiPrivacy(allow))).isSuccessful }.getOrDefault(false)
    }

    // ── Links ──

    /** The message's words and links, in order; blank runs of words are left out. */
    fun parts(text: String): List<MessagePart> {
        val out = ArrayList<MessagePart>()
        var at = 0
        for (m in LINK.findAll(text)) {
            val before = text.substring(at, m.range.first).trim()
            if (before.isNotEmpty()) out += MessagePart.Words(before)
            out += MessagePart.SoundCloudLink(m.value.trimEnd('.', ',', ';'))
            at = m.range.last + 1
        }
        val rest = text.substring(at).trim()
        if (rest.isNotEmpty()) out += MessagePart.Words(rest)
        return out
    }

    fun cachedAttachment(url: String): MessageAttachment? = attachments[url]

    /** The song, playlist or profile a link points to; short on.soundcloud.com links are followed first. */
    suspend fun attachment(url: String): MessageAttachment? {
        attachments[url]?.let { return it }
        val found = withContext(Dispatchers.IO) {
            runCatching {
                var full = if (url.startsWith("http", ignoreCase = true)) url else "https://$url"
                if (full.contains("on.soundcloud.com", ignoreCase = true)) full = unshorten(full)
                val urlToken = com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.extractFromUrl(full)
                val clean = com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.sanitizeResolveUrl(full)
                val obj = api.resolveUrl(clean)
                when (obj.get("kind")?.asString) {
                    "track" -> MessageAttachment.Song(url, gson.fromJson(obj, Track::class.java))
                    "playlist", "album" -> {
                        val pl = gson.fromJson(obj, Playlist::class.java)
                        com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.remember(pl.id, pl.secretToken ?: urlToken)
                        com.alananasss.kittytune.data.network.PlaylistSecretTokenStore.rememberFromPlaylist(pl)
                        MessageAttachment.Set(url, pl)
                    }
                    "user" -> MessageAttachment.Person(url, gson.fromJson(obj, User::class.java))
                    else -> null
                }
            }.getOrElse { if (it is CancellationException) throw it else null }
        }
        if (found != null) attachments[url] = found
        return found
    }

    private val redirectClient by lazy {
        okhttp3.OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .callTimeout(java.time.Duration.ofSeconds(10)).build()
    }

    private fun unshorten(url: String): String {
        val request = okhttp3.Request.Builder().url(url).head().build()
        return redirectClient.newCall(request).execute().use { it.header("Location") } ?: url
    }
}
