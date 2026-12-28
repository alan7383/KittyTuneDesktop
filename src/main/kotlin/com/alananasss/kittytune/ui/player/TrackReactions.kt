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

/** Someone's emoji on one second of a track. [emoji] is only given when a list mixes several. */
data class TrackReaction(val userId: Long, val username: String, val avatarUrl: String?, val second: Long, val target: String = reactionTarget(second), val emoji: String? = null)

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
    /** Where the rest of the people who left an emoji starts, for those with more than one page of them. */
    private val nextPeople = mutableMapOf<String, String>()
    private val loadingMore = mutableSetOf<String>()

    /**
     * The emoji to show: the three always there, then whatever else people left on this track. SoundCloud picks other
     * emoji for some tracks and only its own app is told which, but the count names every one that was used.
     */
    val shown: List<String> get() = EMOJIS + (counts.keys - EMOJIS.toSet()).sortedBy { it == SUPPORT }

    /** One emoji left on each second of the track, for the seconds asked about so far: see [atSecond]. */
    private val moments = mutableMapOf<Long, String>()
    private val askedWindows = mutableSetOf<Long>()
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
            nextPeople.clear()
            loadingMore.clear()
            moments.clear()
            askedWindows.clear()
        }
        loadCounts(id)
    }

    private fun loadCounts(id: Long) {
        val asked = changes
        ask(id, REACTION_COUNTS, mapOf("parentUrn" to "soundcloud:tracks:$id", "interactionTypeUrn" to TRACK_REACTION)) {
            if (changes == asked && sending == 0) counts = it.reactionCounts()
        }
    }

    /** What to show while [second] of the track plays, if someone left an emoji there. A minute is asked for at a time. */
    fun atSecond(second: Long): String? {
        if (second < 0) return null
        // The next minute is asked for a little early, so that its first seconds are not missed.
        for (window in setOf(second / WINDOW, (second + AHEAD) / WINDOW)) if (askedWindows.add(window)) loadMoments(window)
        return moments[second]
    }

    private fun loadMoments(window: Long) {
        val seconds = window * WINDOW until (window + 1) * WINDOW
        ask(
            trackId, REACTION_MOMENTS,
            mapOf(
                "interactionTypeUrn" to TRACK_REACTION, "parentUrn" to "soundcloud:tracks:$trackId",
                "limitPerTarget" to 1, "targetUrns" to seconds.map(::reactionTarget),
            ),
        ) { moments += it.reactionMoments() }
    }

    fun loadPeople(emoji: String) = askPeople(emoji, "", onError = { if (emoji !in people) people = people + (emoji to emptyList()) }) {
        people = people + (emoji to it)
    }

    /** The next page of the people who left [emoji], when there is one. */
    fun loadMorePeople(emoji: String) {
        val cursor = nextPeople[emoji] ?: return
        if (!loadingMore.add(emoji)) return
        askPeople(emoji, cursor, onError = { loadingMore.remove(emoji) }) {
            loadingMore.remove(emoji)
            people = people + (emoji to (people[emoji].orEmpty() + it).distinct())
        }
    }

    private fun askPeople(emoji: String, cursor: String, onError: () -> Unit, onPeople: (List<TrackReaction>) -> Unit) = ask(
        trackId, REACTION_PEOPLE,
        mapOf(
            "interactionTypeValueUrn" to emoji.reactionUrn(), "parentUrn" to "soundcloud:tracks:$trackId",
            "interactionTypeUrn" to TRACK_REACTION, "cursor" to cursor, "limit" to 50,
        ),
        onError,
    ) {
        val next = it.nextReactionCursor("parentInteractions")
        if (next == null || next == cursor) nextPeople.remove(emoji) else nextPeople[emoji] = next
        onPeople(it.reactionPeople())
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
        sending++
        scope.launch {
            try {
                api.writeReaction(add, TRACK_REACTION, "soundcloud:tracks:$id", target, emoji)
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
        /** The ones SoundCloud's own app offers. There is no heart among them: SoundCloud refuses it. */
        val EMOJIS = listOf("🔥", "👏", "🥹")

        /** Left by SoundCloud's own app after a payment to the artist. Sent without one only when that is switched on. */
        const val SUPPORT = "💸"
        private const val WINDOW = 60L
        private const val AHEAD = 5L

        /** How long SoundCloud's own app waits before it sends the same emoji for the same track again. */
        internal const val COOLDOWN_MS = 5_000L
        private const val TRACK_REACTION = "sc:interactiontype:trackreaction"
        private val REACTION_COUNTS = "InteractionCountsByParent" to
            "query InteractionCountsByParent(\$parentUrn: String!, \$interactionTypeUrn: String!) { interactionCountsByParent(parentUrn: \$parentUrn, interactionTypeUrn: \$interactionTypeUrn) { interactionCounts { count, interactionTypeValueUrn } } }"
        private val REACTION_MOMENTS = "ReactionsPerTarget" to
            "query ReactionsPerTarget(\$interactionTypeUrn: String!, \$limitPerTarget: Int!, \$parentUrn: String!, \$targetUrns: [String!]!) { targetInteractions(interactionTypeUrn: \$interactionTypeUrn, parentUrn: \$parentUrn, limitPerTarget: \$limitPerTarget, targetUrns: \$targetUrns) { targetUrn, userInteraction } }"
        private val REACTION_PEOPLE = "PaginatedReactionUsers" to
            "query PaginatedReactionUsers(\$interactionTypeValueUrn: String!, \$parentUrn: String!, \$interactionTypeUrn: String!, \$cursor: String!, \$limit: Int!) { parentInteractions(interactionTypeValueUrn: \$interactionTypeValueUrn, parentUrn: \$parentUrn, interactionTypeUrn: \$interactionTypeUrn, limit: \$limit, cursor: \$cursor) { pageInfo { endCursor, hasNextPage } interactions { targetUrn, user { urn, username, userAvatarUrlTemplate } } } }"
    }
}

internal const val GRAPHQL = "https://graph.soundcloud.com/graphql"
private val ADD_REACTION = "UpsertInteraction" to
    "mutation UpsertInteraction(\$input: InteractionInput!) { upsertInteraction(input: \$input) { interactionTypeUrn } }"
private val REMOVE_REACTION = "RemoveInteraction" to
    "mutation RemoveInteraction(\$input: InteractionInput!) { removeInteraction(input: \$input) }"

/** Leaves or takes back an emoji; throws when SoundCloud does not take it. */
internal suspend fun SoundCloudApi.writeReaction(add: Boolean, type: String, parent: String, target: String, emoji: String) {
    val input = mapOf(
        "parentUrn" to parent, "targetUrn" to target,
        "interactionTypeUrn" to type, "interactionTypeValueUrn" to emoji.reactionUrn(),
    )
    val (name, query) = if (add) ADD_REACTION else REMOVE_REACTION
    check(postGraphQl(GRAPHQL, GraphQlRequest(name, query, mapOf("input" to input))).commentLikeAccepted(add)) { "SoundCloud refused the reaction" }
}

private const val REACTION_VALUE = "sc:interactiontypevalue:"

/** The second of the track a reaction is left on, as SoundCloud's own app writes it. */
internal fun reactionTarget(second: Long): String = "ts:$second"

/** SoundCloud names an emoji by its code points. */
internal fun String.reactionUrn(): String =
    REACTION_VALUE + codePoints().toArray().joinToString("-") { Integer.toHexString(it) }

private val CODE_POINTS = Regex("[0-9a-f]{4,6}(-[0-9a-f]{4,6})*")

/** The emoji SoundCloud names so, or null for a value that is not one, such as the "like" of a comment. */
internal fun emojiOfReaction(urn: String?): String? {
    val name = urn?.removePrefix(REACTION_VALUE)?.lowercase()?.takeIf(CODE_POINTS::matches) ?: return null
    val points = name.split('-').map { it.toInt(16) }
    // Nothing below the arrows is an emoji on its own.
    if (points.first() < 0x2190 || points.any { !Character.isValidCodePoint(it) }) return null
    return String(points.toIntArray(), 0, points.size)
}

internal fun JsonObject.child(name: String): JsonObject? = get(name)?.takeIf { it.isJsonObject }?.asJsonObject
internal fun JsonObject.text(name: String): String? = get(name)?.takeIf { it.isJsonPrimitive }?.asString
internal fun JsonObject.rows(name: String): List<JsonObject> =
    get(name)?.takeIf { it.isJsonArray }?.asJsonArray?.filter { it.isJsonObject }?.map { it.asJsonObject }.orEmpty()

internal fun JsonObject.reactionCounts(): Map<String, Int> {
    return child("data")?.child("interactionCountsByParent")?.rows("interactionCounts").orEmpty().emojiCounts("interactionTypeValueUrn")
}

/** How many people left each emoji, from rows that name it under [name]. */
internal fun List<JsonObject>.emojiCounts(name: String): Map<String, Int> = mapNotNull { row ->
    val emoji = emojiOfReaction(row.text(name)) ?: return@mapNotNull null
    val count = row.get("count")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
    if (count > 0) emoji to count else null
}.toMap()

internal fun JsonObject.reactionMoments(): Map<Long, String> =
    child("data")?.rows("targetInteractions").orEmpty().mapNotNull { row ->
        val second = row.text("targetUrn")?.substringAfterLast(':')?.toLongOrNull() ?: return@mapNotNull null
        emojiOfReaction(row.text("userInteraction"))?.let { second to it }
    }.toMap()

/** Where the next page of [list] starts, or null at its end. */
internal fun JsonObject.nextReactionCursor(list: String): String? {
    val page = child("data")?.child(list)?.child("pageInfo") ?: return null
    if (page.get("hasNextPage")?.takeIf { it.isJsonPrimitive }?.asBoolean != true) return null
    return page.text("endCursor")?.takeIf { it.isNotBlank() }
}

internal fun JsonObject.reactionPeople(list: String = "parentInteractions", rows: String = "interactions"): List<TrackReaction> =
    child("data")?.child(list)?.rows(rows).orEmpty().mapNotNull { row ->
        val user = row.child("user") ?: return@mapNotNull null
        val target = row.text("targetUrn").orEmpty()
        TrackReaction(
            userId = parseSoundCloudUrnId(user.text("urn")),
            username = user.text("username").orEmpty(),
            avatarUrl = user.text("userAvatarUrlTemplate")?.takeIf { it.isNotBlank() }?.replace("{size}", "t50x50"),
            // KittyTune for Android used to write "soundcloud:tracks:1#secondsTimestamp=73".
            second = target.substringAfterLast(':').substringAfterLast('=').toLongOrNull() ?: 0L,
            target = target,
            emoji = emojiOfReaction(row.text("interactionTypeValueUrn")),
        )
    }.distinct()
