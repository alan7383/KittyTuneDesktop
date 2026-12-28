package com.alananasss.kittytune.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.data.network.SoundCloudApi
import com.alananasss.kittytune.data.network.parseSoundCloudUrnId
import com.alananasss.kittytune.domain.GraphQlRequest
import com.alananasss.kittytune.domain.Track
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** A comment as it goes by while its moment of the track plays. */
data class PassingComment(val id: Long, val atMs: Long, val text: String, val userId: Long, val avatarUrl: String?)

/**
 * What people left on the track being played, shown over the cover of the full player as its moment comes: the newest
 * hundred comments and the emoji, as in SoundCloud's own app.
 */
class PlayingMoments(private val scope: CoroutineScope, private val api: SoundCloudApi) {
    val reactions = TrackReactions(scope, api)
    var comments by mutableStateOf<List<PassingComment>>(emptyList())
        private set
    private var trackId = 0L

    fun load(track: Track?) {
        val id = track?.takeIf { it.hasSoundCloudComments() }?.id ?: 0L
        if (id == trackId) return
        trackId = id
        comments = emptyList()
        reactions.load(id)
        if (id == 0L || track?.commentable == false || track?.revealComments == false) return
        val options = mapOf("sort" to "NEWEST", "first" to 100) + (track?.secretToken?.takeIf { it.isNotBlank() }?.let { mapOf("token" to it) } ?: emptyMap())
        scope.launch {
            try {
                val answer = api.postGraphQl(GRAPHQL, GraphQlRequest("CommentsForWaveform", QUERY, mapOf("trackUrn" to "soundcloud:tracks:$id", "options" to options)))
                if (trackId == id) comments = answer.passingComments()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nothing goes by for this track; asked again the next time it plays.
                if (trackId == id) trackId = 0L
            }
        }
    }

    private companion object {
        const val QUERY =
            "query CommentsForWaveform(\$trackUrn: ID!, \$options: TrackCommentsOptionsInput) { trackComments(trackUrn: \$trackUrn, options: \$options) { comments { urn, body, trackTime, user { urn, userAvatarUrlTemplate } } } }"
    }
}

internal fun JsonObject.passingComments(): List<PassingComment> =
    child("data")?.child("trackComments")?.rows("comments").orEmpty().mapNotNull { row ->
        val at = row.get("trackTime")?.takeIf { it.isJsonPrimitive }?.asLong ?: return@mapNotNull null
        val text = row.text("body")?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        // Everything written without choosing a moment sits at the very start.
        if (at <= 0L || text.isEmpty()) return@mapNotNull null
        val user = row.child("user")
        PassingComment(
            id = parseSoundCloudUrnId(row.text("urn")),
            atMs = at,
            text = text,
            userId = parseSoundCloudUrnId(user?.text("urn")),
            avatarUrl = user?.text("userAvatarUrlTemplate")?.takeIf { it.isNotBlank() }?.replace("{size}", "t50x50"),
        )
    }.sortedBy { it.atMs }

/** The comment to show at [ms]: [current] until it was there long enough to read, then one whose moment just came. */
internal fun List<PassingComment>.passingAt(ms: Long, current: PassingComment?): PassingComment? {
    if (current != null && ms - current.atMs in 0L..COMMENT_SHOWN_MS && current in this) return current
    return lastOrNull { it != current && ms - it.atMs in 0L..COMMENT_LATE_MS }
}

private const val COMMENT_SHOWN_MS = 4_000L
private const val COMMENT_LATE_MS = 1_200L
