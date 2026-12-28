package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.data.network.SoundCloudApi
import com.alananasss.kittytune.domain.GraphQlRequest
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** SoundCloud answers when the test says so: what is shown while it has not is the point. */
class TrackReactionsTest {
    private class Asked(val name: String, private val answer: Continuation<JsonObject>) {
        fun answer(json: String) = answer.resume(JsonParser.parseString(json).asJsonObject)
    }

    private val asked = mutableListOf<Asked>()
    private val errors = mutableListOf<Exception>()
    private var now = 1_000L

    @Suppress("UNCHECKED_CAST")
    private val api = Proxy.newProxyInstance(SoundCloudApi::class.java.classLoader, arrayOf(SoundCloudApi::class.java)) { _, method, args ->
        check(method.name == "postGraphQl")
        asked += Asked((args[1] as GraphQlRequest).operationName, args[2] as Continuation<JsonObject>)
        kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
    } as SoundCloudApi
    private val reactions = TrackReactions(CoroutineScope(Dispatchers.Unconfined), api) { now }

    private fun next(name: String): Asked = asked.removeAt(0).also { assertEquals(name, it.name) }
    private fun add(emoji: String, second: Long = 12) = reactions.add(emoji, second) { errors += it }
    private fun fire() = reactions.counts[FIRE]

    private fun open(fire: Int) {
        reactions.load(1)
        next(COUNTS).answer(counts(fire))
        assertEquals(fire, fire())
    }

    @Test
    fun `clicking again on the same second never takes the reaction back`() {
        open(3)
        add(FIRE)
        assertEquals(4, fire(), "shown at once")
        add(FIRE)
        next(ADD).answer(ADDED)
        next(COUNTS).answer(counts(4))
        repeat(5) { now += 900; add(FIRE); assertEquals(4, fire()) }
        assertEquals(0, asked.size)
    }

    @Test
    fun `the same emoji is sent again after five seconds, another one at once`() {
        open(3)
        add(FIRE)
        add(CLAP)
        assertEquals(listOf(ADD, ADD), asked.map { it.name })
        now += 4_999
        add(FIRE)
        assertEquals(2, asked.size)
        now += 1
        add(FIRE, 17)
        assertEquals(3, asked.size)
        assertEquals(5, fire())
    }

    @Test
    fun `a count that does not know of the click yet is not shown`() {
        reactions.load(1)
        val early = next(COUNTS)
        add(FIRE)
        add(CLAP)
        early.answer(counts(3))
        assertEquals(1, fire())
        next(ADD).answer(ADDED)
        // The clap is still on its way: this answer may lack it.
        asked.removeAt(1).answer(counts(4))
        assertEquals(1, reactions.counts[CLAP])
        next(ADD).answer(ADDED)
        next(COUNTS).answer(counts(4, 1))
        assertEquals(mapOf(FIRE to 4, CLAP to 1), reactions.counts)
    }

    @Test
    fun `SoundCloud has the last word on the count`() {
        open(3)
        add(FIRE)
        next(ADD).answer(ADDED)
        next(COUNTS).answer(counts(9))
        assertEquals(9, fire())
    }

    @Test
    fun `a refused reaction is taken off and can be tried again`() {
        open(3)
        add(FIRE)
        next(ADD).answer("""{"errors":[{"message":"no"}]}""")
        assertEquals(3, fire())
        assertEquals(1, errors.size)
        next(COUNTS).answer(counts(3))
        add(FIRE)
        assertEquals(4, fire())
        next(ADD)
    }

    @Test
    fun `a reaction is removed from the list, once`() {
        open(3)
        val mine = TrackReaction(5, "kit", null, 12)
        repeat(2) { reactions.remove(FIRE, mine) { errors += it } }
        assertEquals(2, fire())
        next(REMOVE).answer("""{"data":{"removeInteraction":true}}""")
        next(COUNTS).answer(counts(2))
        assertEquals(2, fire())
        assertEquals(0, asked.size)
    }

    @Test
    fun `an answer for the track before changes nothing on the next one`() {
        open(3)
        add(FIRE)
        val late = next(ADD)
        reactions.load(2)
        next(COUNTS).answer(counts(7))
        late.answer("""{"errors":[{"message":"no"}]}""")
        next(COUNTS).answer(counts(7))
        assertEquals(7, fire())
        add(FIRE)
        assertEquals(8, fire(), "each track has its own pause")
    }

    @Test
    fun `an emoji SoundCloud picked for the track is offered, and the one for support comes last`() {
        reactions.load(1)
        assertEquals(TrackReactions.EMOJIS, reactions.shown)
        next(COUNTS).answer(
            """{"data":{"interactionCountsByParent":{"interactionCounts":[{"count":2,"interactionTypeValueUrn":"sc:interactiontypevalue:1f4b8"},
            {"count":1,"interactionTypeValueUrn":"sc:interactiontypevalue:1f438"},{"count":1,"interactionTypeValueUrn":"sc:interactiontypevalue:like"}]}}}""",
        )
        assertEquals(TrackReactions.EMOJIS + "🐸" + TrackReactions.SUPPORT, reactions.shown)
    }

    @Test
    fun `an emoji goes to SoundCloud under the very name it came with`() {
        for (name in listOf("1f525", "2764", "2764-fe0f", "1f468-200d-1f3a4")) {
            assertEquals("sc:interactiontypevalue:$name", emojiOfReaction("sc:interactiontypevalue:$name")?.reactionUrn())
        }
        for (other in listOf(null, "", "sc:interactiontypevalue:like", "sc:interactiontypevalue:0041", "sc:interactiontypevalue:ffffff")) {
            assertEquals(null, emojiOfReaction(other))
        }
    }

    @Test
    fun `what others left is asked a minute at a time, and once`() {
        open(3)
        assertEquals(null, reactions.atSecond(12))
        next(MOMENTS).answer(
            """{"data":{"targetInteractions":[{"targetUrn":"ts:13","userInteraction":"sc:interactiontypevalue:1f525"},{"targetUrn":"ts:14","userInteraction":null}]}}""",
        )
        assertEquals(listOf(null, FIRE, null), listOf(12L, 13L, 14L).map(reactions::atSecond))
        assertEquals(0, asked.size)
        reactions.atSecond(56)
        next(MOMENTS)
        reactions.atSecond(61)
        assertEquals(0, asked.size, "asked ahead of time")
        reactions.load(2)
        next(COUNTS)
        assertEquals(null, reactions.atSecond(13), "another track")
        next(MOMENTS)
    }

    @Test
    fun `the people who reacted come a page at a time`() {
        fun page(id: Int, next: String?) = """{"data":{"parentInteractions":{"pageInfo":{"hasNextPage":${next != null},"endCursor":"${next.orEmpty()}"},
            "interactions":[{"targetUrn":"ts:$id","user":{"urn":"soundcloud:users:$id","username":"u$id"}}]}}}"""
        open(3)
        reactions.loadPeople(FIRE)
        next(PEOPLE).answer(page(1, "b"))
        repeat(2) { reactions.loadMorePeople(FIRE) }
        next(PEOPLE).answer(page(2, null))
        reactions.loadMorePeople(FIRE)
        assertEquals(0, asked.size)
        assertEquals(listOf(1L, 2L), reactions.people[FIRE]?.map { it.userId })
    }

    @Test
    fun `an emoji on a repost goes on, and back off when SoundCloud refuses`() {
        val reposts = RepostReactions(CoroutineScope(Dispatchers.Unconfined), api)
        val repost = Repost("soundcloud:repost-tracks:7", "soundcloud:tracks:1")
        val loaded = RepostEmoji(mapOf(FIRE to 2), setOf(FIRE))
        fun click(emoji: String) = reposts.toggle(repost, loaded, emoji) { errors += it }
        fun now() = reposts.of(repost, loaded)
        assertEquals(loaded, now())
        repeat(2) { click(FIRE) }
        assertEquals(RepostEmoji(mapOf(FIRE to 1)), now())
        next(REMOVE).answer("""{"data":{"removeInteraction":true}}""")
        click(CLAP)
        assertEquals(RepostEmoji(mapOf(FIRE to 1, CLAP to 1), setOf(CLAP)), now())
        next(ADD).answer("""{"errors":[{"message":"no"}]}""")
        assertEquals(RepostEmoji(mapOf(FIRE to 1)), now())
        assertEquals(1, errors.size)
        assertEquals(0, asked.size)
    }

    private companion object {
        const val MOMENTS = "ReactionsPerTarget"
        const val PEOPLE = "PaginatedReactionUsers"
        const val FIRE = "🔥"
        const val CLAP = "👏"
        const val COUNTS = "InteractionCountsByParent"
        const val ADD = "UpsertInteraction"
        const val REMOVE = "RemoveInteraction"
        const val ADDED = """{"data":{"upsertInteraction":{"interactionTypeUrn":"sc:interactiontype:trackreaction"}}}"""
        fun counts(fire: Int, clap: Int = 0) =
            """{"data":{"interactionCountsByParent":{"interactionCounts":[{"count":$fire,"interactionTypeValueUrn":"${FIRE.reactionUrn()}"},{"count":$clap,"interactionTypeValueUrn":"${CLAP.reactionUrn()}"}]}}}"""
    }
}
