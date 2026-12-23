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
class TrackReactions(private val scope: CoroutineScope, private val api: SoundCloudApi) {
    var trackId by mutableStateOf(0L)
        private set
    var counts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    /** Who reacted, by emoji; an emoji is missing until it was asked for. */
    var people by mutableStateOf<Map<String, List<TrackReaction>>>(emptyMap())
        private set
    /** What was sent from here, so a second click on the same second takes it back. */
    private var sent by mutableStateOf<Set<Pair<String, Long>>>(emptySet())
    private val writing = mutableSetOf<Pair<String, Long>>()

    fun load(id: Long) {
        if (id != trackId) {
            trackId = id
            counts = emptyMap()
            people = emptyMap()
            sent = emptySet()
        }
        ask(id, REACTION_COUNTS, mapOf("parentUrn" to "soundcloud:tracks:$id", "interactionTypeUrn" to TRACK_REACTION)) {
            counts = it.reactionCounts()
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

    /** Adds the emoji at this second, or takes it back if it was just left there. */
    fun toggle(emoji: String, second: Long, onError: (Exception) -> Unit) = write(emoji, second, (emoji to second) !in sent, onError)

    fun remove(emoji: String, reaction: TrackReaction, onError: (Exception) -> Unit) =
        write(emoji, reaction.second, false, onError, reaction.target)

    private fun write(emoji: String, second: Long, add: Boolean, onError: (Exception) -> Unit, target: String = reactionTarget(second)) {
        val id = trackId
        val key = emoji to second
        if (id <= 0L || !writing.add(key)) return
        val before = sent
        sent = if (add) sent + key else sent - key
        val input = mapOf(
            "parentUrn" to "soundcloud:tracks:$id", "targetUrn" to target,
            "interactionTypeUrn" to TRACK_REACTION, "interactionTypeValueUrn" to emoji.reactionUrn(),
        )
        val (name, query) = if (add) ADD_REACTION else REMOVE_REACTION
        scope.launch {
            try {
                val answer = api.postGraphQl(GRAPHQL, GraphQlRequest(name, query, mapOf("input" to input)))
                check(answer.commentLikeAccepted(add)) { "SoundCloud refused the reaction" }
                if (trackId != id) return@launch
                counts = (counts + (emoji to ((counts[emoji] ?: 0) + if (add) 1 else -1))).filterValues { it > 0 }
                people[emoji]?.let { loadPeople(emoji) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (trackId == id) sent = before
                onError(e)
            } finally {
                writing.remove(key)
            }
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
