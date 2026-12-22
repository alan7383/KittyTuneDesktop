package com.alananasss.kittytune.ui.player

import androidx.compose.runtime.*
import com.alananasss.kittytune.data.playbackKey
import com.alananasss.kittytune.domain.Comment
import com.alananasss.kittytune.domain.Track

internal class CommentFeed(val track: Track, initialSort: CommentSort, val sheet: Boolean = false) {
    val supported = track.id > 0 && track.playbackKey().source == "soundcloud"
    val rows = mutableStateListOf<Comment>()
    var sort by mutableStateOf(initialSort)
    var loading by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var next by mutableStateOf<String?>(null)
    var posting by mutableStateOf(false)
    var reply by mutableStateOf<Comment?>(null)
    val reactions = mutableSetOf<Long>()
    val changed = mutableSetOf<Long>()
    private var generation = 0L

    fun matches(playing: Track?) = supported && playing?.playbackKey() == track.playbackKey()

    fun begin(refresh: Boolean): Long? {
        if (!supported || (!refresh && (loading || next == null))) return null
        if (refresh) {
            rows.clear()
            next = null
            changed.clear()
        }
        loading = true
        failed = false
        return ++generation
    }

    fun current(request: Long) = generation == request

    fun accept(request: Long, comments: List<Comment>, cursor: String?): List<Comment> {
        if (!current(request)) return emptyList()
        val seen = rows.mapTo(HashSet()) { it.id }
        val added = comments.filter { seen.add(it.id) }
        rows.addAll(added)
        next = cursor?.takeIf { it.isNotBlank() && it != next }
        return added
    }

    fun finish(request: Long, error: Boolean) {
        if (!current(request)) return
        failed = error
        loading = false
    }

    fun updateReaction(commentId: Long, isLiked: Boolean, count: Int?) {
        val commentsList = rows
        val index = commentsList.indexOfFirst { it.id == commentId }
        if (index != -1) {
            val c = commentsList[index]
            commentsList[index] = c.copy(isLiked = isLiked, likesCount = count ?: c.likesCount)
            return
        }
        for (i in commentsList.indices) {
            val parent = commentsList[i]
            val replyIndex = parent.replies?.indexOfFirst { it.id == commentId } ?: -1
            if (replyIndex != -1) {
                val replies = parent.replies!!.toMutableList()
                val r = replies[replyIndex]
                replies[replyIndex] = r.copy(isLiked = isLiked, likesCount = count ?: r.likesCount)
                commentsList[i] = parent.copy(replies = replies)
                return
            }
        }
    }

    fun confirmReaction(comment: Comment, result: com.google.gson.JsonObject): Boolean {
        if ((result.getAsJsonArray("errors")?.size() ?: 0) > 0) return false
        val action = if (comment.isLiked) "removeInteraction" else "upsertInteraction"
        val ack = result.getAsJsonObject("data")?.get(action) ?: return false
        if (ack.isJsonNull || (ack.isJsonPrimitive && ack.asJsonPrimitive.isBoolean && !ack.asBoolean)) return false
        changed.add(comment.id)
        val count = if (comment.isLiked) (comment.likesCount - 1).coerceAtLeast(0) else comment.likesCount + 1
        updateReaction(comment.id, !comment.isLiked, count)
        return true
    }

    fun insertPosted(parentId: Long?, comment: Comment) {
        if (rows.any { it.id == comment.id || it.replies.orEmpty().any { reply -> reply.id == comment.id } }) return
        if (parentId == null) {
            rows.add(0, comment)
            return
        }
        val index = rows.indexOfFirst { row ->
            row.id == parentId || row.replies.orEmpty().any { it.id == parentId }
        }
        if (index >= 0) {
            val parent = rows[index]
            rows[index] = parent.copy(replies = parent.replies.orEmpty() + comment)
        }
    }

    fun beginPost(): Boolean {
        if (posting || !supported) return false
        posting = true
        return true
    }

    fun submission(body: String, parent: Comment?, playing: Track?, position: Long): CommentPost? {
        if (!supported || posting || body.isBlank()) return null
        val timestamp = parent?.trackTimestamp ?: if (matches(playing)) position else 0L
        return CommentPost(this, body, timestamp, parent?.id)
    }
}

internal data class CommentPost(val feed: CommentFeed, val body: String, val timestamp: Long, val parentId: Long?)
