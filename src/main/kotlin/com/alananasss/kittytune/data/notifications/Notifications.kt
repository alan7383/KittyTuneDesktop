package com.alananasss.kittytune.data.notifications

import com.alananasss.kittytune.data.network.RetrofitClient
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/*
 * SoundCloud's notifications (its "activity"), as SoundCloud's own Android app reads them (com.soundcloud.android
 * 2026.12.04, activity/feed/api/NotificationsRepository): GraphQL on graph.soundcloud.com with the user's session.
 *
 *   myActivities(input: {first, after, typeFilter})   the feed, newest first; typeFilter REPOST, LIKE, FOLLOW,
 *                                                     COMMENT or REACTION, null for all; pageInfo.endCursor for more
 *   activitiesCount(input: {first: 20, after})        how many are new since `after`, the startCursor of the feed the
 *                                                     last time it was looked at (the app's badge)
 *   GET/PUT api-mobile /notification_preferences      {"likes": {"mail": bool, "mobile": bool}, …}: what SoundCloud
 *                                                     sends by e-mail and to the phone
 *
 * This replaces api-v2's old /activities, which nothing on screen used any more.
 */

enum class ActivityFilter(val apiValue: String?) { ALL(null), LIKE("LIKE"), REPOST("REPOST"), FOLLOW("FOLLOW"), COMMENT("COMMENT"), REACTION("REACTION") }

enum class ActivityKind { TRACK_LIKE, TRACK_REPOST, PLAYLIST_LIKE, PLAYLIST_REPOST, FOLLOW, COMMENT, MENTION, REACTION }

data class ActivityActor(
    val id: Long,
    val username: String,
    val permalink: String?,
    val avatarUrl: String?,
    val verified: Boolean,
    /** Whether the account follows them back. */
    val followed: Boolean,
)

/** What an activity is about: a song, a playlist, or nothing (a follow). */
data class ActivityTarget(
    val urn: String,
    val title: String,
    val artworkUrl: String?,
) {
    val id: Long? get() = urn.substringAfterLast(':').toLongOrNull()
    val isPlaylist: Boolean get() = urn.contains(":playlists:")
}

data class ActivityComment(val body: String, val trackTimeMs: Long?)

data class Activity(
    val kind: ActivityKind,
    val createdAtMs: Long,
    val actor: ActivityActor,
    val target: ActivityTarget?,
    val comment: ActivityComment? = null,
    val reaction: String? = null,
    val reactionCount: Int = 0,
) {
    /** Stable enough to key a list row and to tell a new activity from one already notified. */
    val key: String get() = "$kind:${actor.id}:${target?.urn}:$createdAtMs"
}

data class ActivityPage(val items: List<Activity>, val startCursor: String?, val endCursor: String?, val hasNext: Boolean)

/** One category of SoundCloud's notification preferences, e.g. "likes", with its e-mail and phone switches. */
data class NotificationPreference(val key: String, val mail: Boolean?, val mobile: Boolean?)

object NotificationsRepository {
    private val api by lazy { RetrofitClient.create() }
    private val prefs by lazy { com.alananasss.kittytune.data.local.PlayerPreferences() }

    private val _unread = MutableStateFlow(0)
    /** How many activities are new since the feed was last opened (up to 20, as the app counts). */
    val unreadCount: StateFlow<Int> = _unread.asStateFlow()

    private val QUERY = """fragment Actor on User {
  urn
  username
  permalink
  userAvatarUrlTemplate
  verified
  followed
}

## Track Related
fragment TrackTarget on Track {
  urn
  title
  artworkUrlTemplate
}

## Playlist related
fragment PlaylistTarget on Playlist {
  urn
  playlistTitle:title
  artworkUrlTemplate
}

fragment TrackActivity on Activity {
  __typename
  createdAtTimestamp
  target {
    ...TrackTarget
  }
  actor {
    ...Actor
  }
}

fragment PlRepostActivity on PlaylistRepostActivity {
  __typename
  createdAtTimestamp
  target {
    ...PlaylistTarget
  }
  actor {
    ...Actor
  }
}

fragment PlLikeActivity on PlaylistLikeActivity {
   __typename
  createdAtTimestamp
  target {
    ...PlaylistTarget
  }
  actor {
    ...Actor
  }
}

fragment CommentActivity on TrackCommentActivity {
  __typename
  createdAtTimestamp
  target {
    urn
    body
    trackTime
    track {
      ...TrackTarget
    }
    reactions {
      userReaction
    }
  }
  actor {
    ...Actor
  }
  commentType
}

fragment FollowActivity on UserFollowActivity {
  __typename
  createdAtTimestamp
  actor {
  ...Actor
  }
}

fragment ReactionActivity on TrackReactionActivity {
  __typename
  ...TrackActivity
  reaction
  totalDistinctUserReactions
}

query myActivities(${'$'}input: MyActivitiesInput) {
    myActivities(input: ${'$'}input) {
        activities {
            ...TrackActivity
            ...PlRepostActivity
            ...PlLikeActivity
            ...FollowActivity
            ...CommentActivity
            ...ReactionActivity
        }
        pageInfo {
            startCursor
            endCursor
            hasNextPage
        }
    }
}"""

    private val COUNT_QUERY = "query getActivitiesCount(${'$'}input: ActivitiesCountInput) {\n  activitiesCount(input: ${'$'}input)\n}"

    private suspend fun graphQl(query: String, input: JsonObject): JsonObject {
        val body = JsonObject().apply {
            addProperty("query", query)
            add("variables", JsonObject().apply { add("input", input) })
        }
        return api.notificationsGraphQl(body)
    }

    private fun JsonObject.str(name: String): String? = get(name)?.takeIf { !it.isJsonNull }?.asString
    private fun JsonObject.obj(name: String): JsonObject? = get(name)?.takeIf { it.isJsonObject }?.asJsonObject

    private fun avatar(template: String?): String? = template?.replace("{size}", "t200x200")
    private fun artwork(template: String?): String? = template?.replace("{size}", "t300x300")

    private fun parse(a: JsonObject): Activity? {
        val actorJson = a.obj("actor") ?: return null
        val actor = ActivityActor(
            id = actorJson.str("urn")?.substringAfterLast(':')?.toLongOrNull() ?: return null,
            username = actorJson.str("username").orEmpty(),
            permalink = actorJson.str("permalink"),
            avatarUrl = avatar(actorJson.str("userAvatarUrlTemplate")),
            verified = actorJson.get("verified")?.takeIf { !it.isJsonNull }?.asBoolean == true,
            followed = actorJson.get("followed")?.takeIf { !it.isJsonNull }?.asBoolean == true,
        )
        val at = a.get("createdAtTimestamp")?.takeIf { !it.isJsonNull }?.asLong ?: 0L
        val t = a.obj("target")
        fun trackOrPlaylist(o: JsonObject?): ActivityTarget? = o?.str("urn")?.let { urn ->
            ActivityTarget(urn, o.str("title") ?: o.str("playlistTitle").orEmpty(), artwork(o.str("artworkUrlTemplate")))
        }
        return when (a.str("__typename")) {
            "TrackLikeActivity" -> Activity(ActivityKind.TRACK_LIKE, at, actor, trackOrPlaylist(t))
            "TrackRepostActivity" -> Activity(ActivityKind.TRACK_REPOST, at, actor, trackOrPlaylist(t))
            "PlaylistLikeActivity" -> Activity(ActivityKind.PLAYLIST_LIKE, at, actor, trackOrPlaylist(t))
            "PlaylistRepostActivity" -> Activity(ActivityKind.PLAYLIST_REPOST, at, actor, trackOrPlaylist(t))
            "UserFollowActivity" -> Activity(ActivityKind.FOLLOW, at, actor, null)
            "TrackCommentActivity" -> Activity(
                if (a.str("commentType") == "MENTION") ActivityKind.MENTION else ActivityKind.COMMENT,
                at, actor, trackOrPlaylist(t?.obj("track")),
                comment = ActivityComment(t?.str("body").orEmpty(), t?.get("trackTime")?.takeIf { !it.isJsonNull }?.asLong),
            )
            "TrackReactionActivity" -> Activity(
                ActivityKind.REACTION, at, actor, trackOrPlaylist(t),
                reaction = a.str("reaction"),
                reactionCount = a.get("totalDistinctUserReactions")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
            )
            else -> null
        }
    }

    suspend fun page(filter: ActivityFilter = ActivityFilter.ALL, after: String? = null, first: Int = 30): ActivityPage = withContext(Dispatchers.IO) {
        val input = JsonObject().apply {
            addProperty("first", first)
            if (after != null) addProperty("after", after) else add("after", com.google.gson.JsonNull.INSTANCE)
            if (filter.apiValue != null) addProperty("typeFilter", filter.apiValue) else add("typeFilter", com.google.gson.JsonNull.INSTANCE)
        }
        val root = graphQl(QUERY, input).obj("data")?.obj("myActivities") ?: error("No activities")
        val items = root.getAsJsonArray("activities")?.mapNotNull { e -> e.takeIf { it.isJsonObject }?.asJsonObject?.let(::parse) }.orEmpty()
        val info = root.obj("pageInfo")
        ActivityPage(items, info?.str("startCursor"), info?.str("endCursor"), info?.get("hasNextPage")?.asBoolean == true)
    }

    /** Asks how many activities are new since the feed was last opened; nothing is known before a first opening. */
    suspend fun refreshUnread(): Int = withContext(Dispatchers.IO) {
        val seen = prefs.getActivitiesSeenCursor()
        if (seen.isNullOrBlank()) return@withContext _unread.value
        val input = JsonObject().apply { addProperty("first", 20); addProperty("after", seen) }
        val count = runCatching { graphQl(COUNT_QUERY, input).obj("data")?.get("activitiesCount")?.asInt }.getOrNull()
        if (count != null) _unread.value = count
        _unread.value
    }

    /** The feed was looked at: what is new is counted from [startCursor] on. */
    fun markSeen(startCursor: String?, newestAtMs: Long) {
        if (!startCursor.isNullOrBlank()) prefs.setActivitiesSeenCursor(startCursor)
        if (newestAtMs > prefs.getActivitiesSeenAt()) prefs.setActivitiesSeenAt(newestAtMs)
        _unread.value = 0
    }

    // ── SoundCloud's notification preferences ──

    /** The categories in the order SoundCloud's app lists them; ones the server does not return are left out. */
    val PREFERENCE_ORDER = listOf("likes", "reposts", "follows", "comments", "messages", "newContent", "recommendations", "productUpdates", "surveys", "tips", "newsletters")

    suspend fun preferences(): List<NotificationPreference>? = withContext(Dispatchers.IO) {
        val json = runCatching { api.getNotificationPreferences() }.getOrNull() ?: return@withContext null
        PREFERENCE_ORDER.mapNotNull { key ->
            json.obj(key)?.let { o ->
                NotificationPreference(key, o.get("mail")?.takeIf { !it.isJsonNull }?.asBoolean, o.get("mobile")?.takeIf { !it.isJsonNull }?.asBoolean)
            }
        }
    }

    /** Sends the whole set back, as the app does: SoundCloud takes the preferences as one object. */
    suspend fun savePreferences(all: List<NotificationPreference>): Boolean = withContext(Dispatchers.IO) {
        val body = JsonObject()
        all.forEach { p ->
            body.add(p.key, JsonObject().apply {
                p.mail?.let { addProperty("mail", it) }
                p.mobile?.let { addProperty("mobile", it) }
            })
        }
        runCatching { api.updateNotificationPreferences(body).isSuccessful }
            .getOrElse { if (it is CancellationException) throw it else false }
    }
}
