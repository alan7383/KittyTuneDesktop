package com.alananasss.kittytune.data.notifications

import com.alananasss.kittytune.core.DesktopNotifications
import com.alananasss.kittytune.core.PendingNavigation
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.PlayerPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** Which setting an activity falls under: the feed's filters, which are also the notification switches. */
fun ActivityKind.filter(): ActivityFilter = when (this) {
    ActivityKind.TRACK_LIKE, ActivityKind.PLAYLIST_LIKE -> ActivityFilter.LIKE
    ActivityKind.TRACK_REPOST, ActivityKind.PLAYLIST_REPOST -> ActivityFilter.REPOST
    ActivityKind.FOLLOW -> ActivityFilter.FOLLOW
    ActivityKind.COMMENT, ActivityKind.MENTION -> ActivityFilter.COMMENT
    ActivityKind.REACTION -> ActivityFilter.REACTION
}

/** "liked your track Habits", the words after the person's name. */
fun Activity.sentence(): String {
    val title = target?.title.orEmpty()
    return when (kind) {
        ActivityKind.TRACK_LIKE -> str("activity_liked_track", title)
        ActivityKind.TRACK_REPOST -> str("activity_reposted_track", title)
        ActivityKind.PLAYLIST_LIKE -> str("activity_liked_playlist", title)
        ActivityKind.PLAYLIST_REPOST -> str("activity_reposted_playlist", title)
        ActivityKind.FOLLOW -> str("activity_followed")
        ActivityKind.COMMENT -> str("activity_commented", title)
        ActivityKind.MENTION -> str("activity_mentioned", title)
        ActivityKind.REACTION -> str("activity_reacted", reactionEmoji(reaction), title)
    }
}

/** The emoji of a reaction, which SoundCloud gives by its code points; the names are for older ones. */
fun reactionEmoji(reaction: String?): String {
    com.alananasss.kittytune.ui.player.emojiOfReaction(reaction)?.let { return it }
    val r = reaction.orEmpty().lowercase()
    return when {
        "fire" in r -> "🔥"
        "love" in r || "heart" in r -> "❤️"
        "clap" in r -> "👏"
        "laugh" in r || "lol" in r -> "😂"
        "wow" in r || "surprise" in r -> "😮"
        "sad" in r || "cry" in r -> "😢"
        "100" in r -> "💯"
        "like" in r -> "👍"
        else -> "✨"
    }
}

/**
 * New likes, reposts, follows, comments and reactions as system notifications while the app runs, the same way
 * as messages (see MessagesNotifier): the feed's newest few are asked for every minute, the first look only
 * learns what is there, and only the kinds switched on in the notifications settings come up. A click opens the
 * notifications page.
 */
object ActivityNotifier {
    private const val POLL_MS = 60_000L
    private const val IDLE_MS = 90_000L

    /** True while the notifications page is on screen: what is new there is being read, not notified. */
    val feedOpen = MutableStateFlow(false)

    private val prefs by lazy { PlayerPreferences() }
    private var newestNotified = 0L
    private var seeded = false

    suspend fun run() {
        while (true) {
            val loggedIn = !TokenManager.isGuestMode() && !TokenManager.getAccessToken().isNullOrBlank()
            if (!loggedIn) {
                seeded = false
                newestNotified = 0L
                delay(IDLE_MS)
                continue
            }
            runCatching { check() }
            delay(POLL_MS)
        }
    }

    private suspend fun check() {
        NotificationsRepository.refreshUnread()
        if (!prefs.getActivityNotificationsEnabled()) {
            seeded = false
            return
        }
        val newest = NotificationsRepository.page(first = 10).items
        val top = newest.maxOfOrNull { it.createdAtMs } ?: return
        if (!seeded) {
            seeded = true
            newestNotified = maxOf(top, prefs.getActivitiesSeenAt())
            return
        }
        val fresh = newest.filter { it.createdAtMs > newestNotified }.sortedBy { it.createdAtMs }
        newestNotified = maxOf(newestNotified, top)
        if (fresh.isEmpty() || !prefs.getActivityNotificationsEnabled()) return
        val kinds = prefs.getActivityNotificationKinds()
        fresh.filter { a ->
            // The screen can be open but still showing an old snapshot or a filter.
            a.kind.filter().name in kinds && !com.alananasss.kittytune.data.AccountBlocks.isBlocked(a.actor.id) && !alreadyDisplayed(a)
        }.takeLast(5).forEach { a ->
            val body = buildString {
                append(a.sentence())
                a.comment?.body?.takeIf { it.isNotBlank() }?.let { append(" : « ").append(it.take(120)).append(" »") }
            }
            DesktopNotifications.show(
                title = a.actor.username,
                message = body,
                icon = avatarFile(a.actor.avatarUrl),
                onActivated = { PendingNavigation.go("notifications") },
            )
        }
    }

    private fun alreadyDisplayed(a: Activity): Boolean =
        feedOpen.value && a.createdAtMs <= prefs.getActivitiesSeenAt()

    internal suspend fun avatarFile(url: String?): java.io.File? = withContext(Dispatchers.IO) {
        val source = url?.takeIf { it.startsWith("http") } ?: return@withContext null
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
