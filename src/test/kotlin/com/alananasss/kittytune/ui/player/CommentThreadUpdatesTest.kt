package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.domain.Comment
import org.junit.Assert.*
import org.junit.Test

class CommentThreadUpdatesTest {

    private fun comment(id: Long, timestamp: Long? = null, replies: List<Comment>? = null) = Comment(
        id = id,
        body = "comment $id",
        createdAt = "2026-12-23T19:00:00Z",
        trackTimestamp = timestamp,
        user = null,
        replies = replies,
    )

    @Test
    fun `commentPostRequest only inherits playing position when commenting on playing track`() {
        val otherTrack = commentPostRequest(20L, "s-tok", "hello", null, 10L, 90_000L, null, null)
        assertEquals(0L, otherTrack.timestamp)
        assertEquals("s-tok", otherTrack.secretToken)

        val playingTrack = commentPostRequest(20L, null, "hello", null, 20L, 90_000L, null, null)
        assertEquals(90_000L, playingTrack.timestamp)

        val untimedReply = commentPostRequest(20L, null, "reply", null, 20L, 90_000L, 42L, null)
        assertEquals(0L, untimedReply.timestamp)
    }

    @Test
    fun `acceptPost places top-level comments and replies in descending order`() {
        val list = mutableListOf(comment(10L, 1_000L), comment(20L, 5_000L))
        assertTrue(list.acceptPost(comment(30L, 2_000L), null, CommentSort.NEWEST, hasMorePages = true))
        assertEquals(30L, list.first().id)

        assertTrue(list.acceptPost(comment(31L, 1_000L), 10L, CommentSort.NEWEST, hasMorePages = true))
        assertEquals(listOf(31L), list.first { it.id == 10L }.replies!!.map { it.id })

        val byTime = mutableListOf(comment(10L, 1_000L), comment(20L, 5_000L))
        assertTrue(byTime.acceptPost(comment(30L, 2_500L), null, CommentSort.TIMESTAMP, hasMorePages = true))
        assertEquals(listOf(10L, 30L, 20L), byTime.map { it.id })
    }

    @Test
    fun `CommentPageRequests invalidates earlier in-flight requests`() {
        val requests = CommentPageRequests()
        val first = requests.start()
        val second = requests.start()
        assertFalse(requests.isCurrent(first))
        assertFalse(requests.finish(first))
        assertTrue(requests.isCurrent(second))
        assertTrue(requests.finish(second))
    }

    @Test
    fun `commentRoots drops nested replies and duplicate roots`() {
        val reply = comment(31L, 1_000L)
        val root = comment(10L, 1_000L, replies = listOf(reply))
        val orphan = comment(20L, 2_000L)
        val roots = commentRoots(listOf(root, reply, root, orphan))
        assertEquals(listOf(10L, 20L), roots.map { it.id })
    }

    @Test
    fun `commentLikeAccepted validates GraphQL interaction payloads and rejects errors`() {
        val okUpsert = com.google.gson.JsonParser.parseString(
            """{"data":{"upsertInteraction":{"interactionTypeUrn":"sc:interactiontype:like"}}}"""
        ).asJsonObject
        assertTrue(okUpsert.commentLikeAccepted(true))

        val okRemove = com.google.gson.JsonParser.parseString(
            """{"data":{"removeInteraction":true}}"""
        ).asJsonObject
        assertTrue(okRemove.commentLikeAccepted(false))

        val withError = com.google.gson.JsonParser.parseString(
            """{"errors":[{"message":"LOGIN_REQUIRED"}],"data":{"upsertInteraction":null}}"""
        ).asJsonObject
        assertFalse(withError.commentLikeAccepted(true))
    }
}
