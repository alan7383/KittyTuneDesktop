package com.alananasss.kittytune.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.data.network.SoundCloudApi
import com.alananasss.kittytune.data.network.parseSoundCloudUrnId
import com.alananasss.kittytune.domain.GraphQlRequest
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Someone's emoji on one second of a track. */
data class TrackReaction(val userId: Long, val username: String, val avatarUrl: String?, val second: Long, val target: String = reactionTarget(second))

/** The emoji people leave on a moment of a track, shown with its comments as in SoundCloud's own app. */
class TrackReactions(
    private val scope: CoroutineScope,
    private val api: SoundCloudApi,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    var trackId by mutableStateOf(0L)
        private set
    var counts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    /** Who reacted, by emoji; an emoji is missing until it was asked for. */
    var people by mutableStateOf<Map<String, List<TrackReaction>>>(emptyMap())
        private set
    /** When an emoji was last left on a track, by track and emoji: see [COOLDOWN_MS]. */
    private val leftAt = mutableMapOf<Pair<Long, String>, Long>()
    private val removing = mutableSetOf<TrackReaction>()

    /**
     * Goes up with every change made here. A count asked for before one, or answered while one is being sent, may or
     * may not include it: it is dropped, and asked for again once the change is through.
     */
    private var changes = 0
    private var sending = 0

    fun load(id: Long) {
        if (id != trackId) {
            trackId = id
            counts = emptyMap()
            people = emptyMap()
        }
        loadCounts(id)
    }

    private fun loadCounts(id: Long) {
        val asked = changes
        ask(id, REACTION_COUNTS, mapOf("parentUrn" to "soundcloud:tracks:$id", "interactionTypeUrn" to TRACK_REACTION)) {
            if (changes == asked && sending == 0) counts = it.reactionCounts()
        }
    }

    fun loadPeople(emoji: String) {
        val id = trackId
        ask(
            id, REACTION_PEOPLE,
            mapOf(
                "interactionTypeValueUrn" to emoji.reactionUrn(), "parentUrn" to "soundcloud:tracks:$id",
                "interactionTypeUrn" to TRACK_REACTION, "cursor" to "", "limit" to 50,
            ),
            onError = { if (emoji !in people) people = people + (emoji to emptyList()) },
        ) { people = people + (emoji to it.reactionPeople()) }
    }

    /**
     * Leaves the emoji on this second. As in SoundCloud's own app, a click never takes one back (that is done from the
     * list of who reacted), and the same emoji is only sent again after [COOLDOWN_MS].
     */
    fun add(emoji: String, second: Long, onError: (Exception) -> Unit) {
        val key = trackId to emoji
        val now = nowMs()
        if (trackId <= 0L || leftAt[key]?.let { now - it < COOLDOWN_MS } == true) return
        leftAt[key] = now
        count(emoji, 1)
        write(emoji, reactionTarget(second), add = true) { error ->
            leftAt.remove(key)
            if (trackId == key.first) count(emoji, -1)
            onError(error)
        }
    }

    fun remove(emoji: String, reaction: TrackReaction, onError: (Exception) -> Unit) {
        val id = trackId
        if (id <= 0L || !removing.add(reaction)) return
        count(emoji, -1)
        write(emoji, reaction.target, add = false, onEnd = { removing.remove(reaction) }) { error ->
            if (trackId == id) count(emoji, 1)
            onError(error)
        }
    }

    private fun count(emoji: String, by: Int) {
        changes++
        counts = (counts + (emoji to (counts[emoji] ?: 0) + by)).filterValues { it > 0 }
    }

    private fun write(emoji: String, target: String, add: Boolean, onEnd: () -> Unit = {}, onError: (Exception) -> Unit) {
        val id = trackId
        val input = mapOf(
            "parentUrn" to "soundcloud:tracks:$id", "targetUrn" to target,
            "interactionTypeUrn" to TRACK_REACTION, "interactionTypeValueUrn" to emoji.reactionUrn(),
        )
        val (name, query) = if (add) ADD_REACTION else REMOVE_REACTION
        sending++
        scope.launch {
            try {
                val answer = api.postGraphQl(GRAPHQL, GraphQlRequest(name, query, mapOf("input" to input)))
                check(answer.commentLikeAccepted(add)) { "SoundCloud refused the reaction" }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e)
            } finally {
                sending--
                changes++
                onEnd()
            }
            if (trackId == id && emoji in people) loadPeople(emoji)
            // Only SoundCloud knows the count: this emoji may have been on this second already, and others react too.
            loadCounts(trackId)
        }
    }

    private fun ask(id: Long, query: Pair<String, String>, variables: Map<String, Any>, onError: () -> Unit = {}, onAnswer: (JsonObject) -> Unit) {
        if (id <= 0L) return
        scope.launch {
            try {
                val answer = api.postGraphQl(GRAPHQL, GraphQlRequest(query.first, query.second, variables))
                if (trackId == id) onAnswer(answer)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (trackId == id) onError()
            }
        }
    }

    companion object {
        /** The ones SoundCloud offers. */
        val EMOJIS = listOf("🔥", "👏", "🥹", "❤️")

        /** How long SoundCloud's own app waits before it sends the same emoji for the same track again. */
        internal const val COOLDOWN_MS = 5_000L
        private const val GRAPHQL = "https://graph.soundcloud.com/graphql"
        private const val TRACK_REACTION = "sc:interactiontype:trackreaction"
        private val REACTION_COUNTS = "InteractionCountsByParent" to
            "query InteractionCountsByParent(\$parentUrn: String!, \$interactionTypeUrn: String!) { interactionCountsByParent(parentUrn: \$parentUrn, interactionTypeUrn: \$interactionTypeUrn) { interactionCounts { count, interactionTypeValueUrn } } }"
        private val REACTION_PEOPLE = "PaginatedReactionUsers" to
            "query PaginatedReactionUsers(\$interactionTypeValueUrn: String!, \$parentUrn: String!, \$interactionTypeUrn: String!, \$cursor: String!, \$limit: Int!) { parentInteractions(interactionTypeValueUrn: \$interactionTypeValueUrn, parentUrn: \$parentUrn, interactionTypeUrn: \$interactionTypeUrn, limit: \$limit, cursor: \$cursor) { pageInfo { endCursor, hasNextPage } interactions { targetUrn, user { urn, username, userAvatarUrlTemplate } } } }"
        private val ADD_REACTION = "UpsertInteraction" to
            "mutation UpsertInteraction(\$input: InteractionInput!) { upsertInteraction(input: \$input) { interactionTypeUrn } }"
        private val REMOVE_REACTION = "RemoveInteraction" to
            "mutation RemoveInteraction(\$input: InteractionInput!) { removeInteraction(input: \$input) }"
    }
}

private const val REACTION_VALUE = "sc:interactiontypevalue:"

/** The second of the track a reaction is left on, as SoundCloud's own app writes it. */
internal fun reactionTarget(second: Long): String = "ts:$second"

/** SoundCloud names an emoji by its code points, without the "draw it in colour" mark. */
internal fun String.reactionUrn(): String =
    REACTION_VALUE + codePoints().toArray().filter { it != 0xFE0F }.joinToString("-") { Integer.toHexString(it) }

private fun JsonObject.child(name: String): JsonObject? = get(name)?.takeIf { it.isJsonObject }?.asJsonObject
private fun JsonObject.text(name: String): String? = get(name)?.takeIf { it.isJsonPrimitive }?.asString
private fun JsonObject.rows(name: String): List<JsonObject> =
    get(name)?.takeIf { it.isJsonArray }?.asJsonArray?.filter { it.isJsonObject }?.map { it.asJsonObject }.orEmpty()

internal fun JsonObject.reactionCounts(): Map<String, Int> {
    val byUrn = TrackReactions.EMOJIS.associateBy { it.reactionUrn() }
    return child("data")?.child("interactionCountsByParent")?.rows("interactionCounts").orEmpty().mapNotNull { row ->
        val emoji = byUrn[row.text("interactionTypeValueUrn")?.removeSuffix("-fe0f")] ?: return@mapNotNull null
        val count = row.get("count")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
        if (count > 0) emoji to count else null
    }.toMap()
}

internal fun JsonObject.reactionPeople(): List<TrackReaction> =
    child("data")?.child("parentInteractions")?.rows("interactions").orEmpty().mapNotNull { row ->
        val user = row.child("user") ?: return@mapNotNull null
        val target = row.text("targetUrn").orEmpty()
        TrackReaction(
            userId = parseSoundCloudUrnId(user.text("urn")),
            username = user.text("username").orEmpty(),
            avatarUrl = user.text("userAvatarUrlTemplate")?.takeIf { it.isNotBlank() }?.replace("{size}", "t50x50"),
            // KittyTune for Android used to write "soundcloud:tracks:1#secondsTimestamp=73".
            second = target.substringAfterLast(':').substringAfterLast('=').toLongOrNull() ?: 0L,
            target = target,
        )
    }.distinct()
