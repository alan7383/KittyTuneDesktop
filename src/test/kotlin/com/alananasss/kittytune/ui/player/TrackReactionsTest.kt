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

    private companion object {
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
