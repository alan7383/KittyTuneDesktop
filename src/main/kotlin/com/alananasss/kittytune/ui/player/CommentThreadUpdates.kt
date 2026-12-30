package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.domain.Comment
import com.google.gson.JsonObject

// Only explicit server relationships define threads; an `@mention` alone is not a reply.
internal fun commentRoots(rows: List<Comment>): List<Comment> {
    val nested = HashSet<Long>()
    val seen = HashSet<Long>()
    for (row in rows) row.replies?.forEach { nested.add(it.id) }
    return rows.filter { it.id !in nested && seen.add(it.id) }
}

internal fun JsonObject.commentLikeAccepted(like: Boolean): Boolean {
    val errors = get("errors")
    if (errors != null && !errors.isJsonNull && (!errors.isJsonArray || errors.asJsonArray.size() > 0)) return false
    val payload = get("data")?.takeIf { it.isJsonObject }?.asJsonObject ?: return false
    return if (like) {
        val result = payload.get("upsertInteraction")?.takeIf { it.isJsonObject }?.asJsonObject
        result?.get("interactionTypeUrn")?.takeIf { it.isJsonPrimitive }?.asString?.isNotBlank() == true
    } else payload.get("removeInteraction")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
}

/** Immutable composer submission carrying the optional secret token for private tracks. */
internal data class CommentPostRequest(
    val trackId: Long,
    val body: String,
    val timestamp: Long,
    val parentId: Long?,
    val secretToken: String? = null,
)

internal fun commentPostRequest(
    trackId: Long,
    secretToken: String?,
    body: String,
    explicitTimestamp: Long?,
    playingTrackId: Long?,
    playingPosition: Long,
    parentId: Long?,
    parentTimestamp: Long?,
): CommentPostRequest {
    val timestamp = if (parentId != null) parentTimestamp ?: 0L
        else explicitTimestamp ?: if (trackId == playingTrackId) playingPosition else 0L
    return CommentPostRequest(trackId, body, timestamp.coerceAtLeast(0L), parentId, secretToken)
}

internal fun MutableList<Comment>.acceptPost(
    posted: Comment,
    parentId: Long?,
    sort: CommentSort,
    hasMorePages: Boolean,
): Boolean {
    if (parentId != null) {
        val rootIdx = indexOfFirst { root ->
            root.id == parentId || root.replies.orEmpty().any { it.id == parentId }
        }
        if (rootIdx == -1) return false
        val root = this[rootIdx]
        val existingReplies = root.replies.orEmpty().filterNot { it.id == posted.id }
        // GraphQL `CommentsWithReactions` requests replies in DESCENDING order (newest first).
        this[rootIdx] = root.copy(replies = listOf(posted) + existingReplies)
        return true
    }

    removeAll { it.id == posted.id }
    return when (sort) {
        CommentSort.NEWEST, CommentSort.POPULAR -> {
            add(0, posted)
            true
        }
        CommentSort.OLDEST -> {
            if (hasMorePages) {
                false
            } else {
                add(posted)
                true
            }
        }
        CommentSort.TIMESTAMP -> {
            val postedTime = posted.trackTimestamp ?: Long.MAX_VALUE
            val lastLoadedTime = lastOrNull()?.trackTimestamp ?: Long.MIN_VALUE
            if (hasMorePages && isNotEmpty() && postedTime > lastLoadedTime) {
                false
            } else {
                val insertAt = indexOfFirst { (it.trackTimestamp ?: Long.MAX_VALUE) > postedTime }
                if (insertAt == -1) add(posted) else add(insertAt, posted)
                true
            }
        }
    }
}

internal fun composerRequest(
    trackId: Long,
    secretToken: String?,
    body: String,
    timestamp: Long?,
    playingId: Long?,
    position: Long,
    reply: Comment?,
    roots: List<Comment>,
): CommentPostRequest {
    val parentId = reply?.let { child ->
        roots.firstOrNull { root -> root.replies.orEmpty().any { it.id == child.id } }?.id ?: child.id
    }
    return commentPostRequest(trackId, secretToken, body, timestamp, playingId, position, parentId, reply?.trackTimestamp)
}
