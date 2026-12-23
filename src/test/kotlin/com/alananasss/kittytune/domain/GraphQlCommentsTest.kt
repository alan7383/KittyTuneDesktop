package com.alananasss.kittytune.domain

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class GraphQlCommentsTest {

    private val gson = Gson()

    @Test
    fun `GraphQlCommentsResponse maps comments, reactions, creator likes, replies, and cursor`() {
        val json = """
            {
              "data": {
                "trackComments": {
                  "comments": [
                    {
                      "body": "fire beat",
                      "trackTime": 42000,
                      "createdAtTimestamp": 1700000000000,
                      "urn": "soundcloud:comments:1001",
                      "user": {
                        "urn": "soundcloud:users:2002",
                        "username": "listener1",
                        "permalink": "listener1",
                        "userAvatarUrlTemplate": "https://i1.sndcdn.com/avatars-001-{size}.jpg",
                        "verified": true
                      },
                      "reactions": {
                        "creatorReaction": "sc:interactiontypevalue:like",
                        "reactionCounts": [
                          {"reactionTypeValueUrn": "sc:interactiontypevalue:like", "count": 7}
                        ],
                        "userReaction": "sc:interactiontypevalue:like"
                      },
                      "replies": {
                        "comments": [
                          {
                            "body": "@listener1 thanks!",
                            "trackTime": 42000,
                            "createdAtTimestamp": 1700000100,
                            "urn": "soundcloud:comments:1002",
                            "user": {
                              "urn": "soundcloud:users:99",
                              "username": "creator",
                              "permalink": "creator",
                              "userAvatarUrlTemplate": "https://i1.sndcdn.com/avatars-002-{size}.jpg",
                              "verified": false
                            },
                            "reactions": {
                              "creatorReaction": null,
                              "reactionCounts": [],
                              "userReaction": null
                            }
                          }
                        ],
                        "total": 1,
                        "pageInfo": {"endCursor": null, "hasNextPage": false}
                      }
                    }
                  ],
                  "pageInfo": {
                    "endCursor": "cursor-next-1",
                    "hasNextPage": true
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = gson.fromJson(json, GraphQlCommentsResponse::class.java)
        val result = parsed.data?.trackComments
        assertNotNull(result)
        assertEquals("cursor-next-1", result!!.pageInfo?.endCursor)
        assertEquals(true, result.pageInfo?.hasNextPage)

        val root = result.comments!!.single().toComment("https://creator/art.jpg", "CreatorName")
        assertEquals(1001L, root.id)
        assertEquals("fire beat", root.body)
        assertEquals(42000L, root.trackTimestamp)
        assertTrue(root.isLiked)
        assertTrue(root.isLikedByCreator)
        assertEquals("https://creator/art.jpg", root.creatorArtworkUrl)
        assertEquals("CreatorName", root.creatorUsername)
        assertEquals(7, root.likesCount)
        assertEquals(2002L, root.user?.id)
        assertEquals("https://i1.sndcdn.com/avatars-001-t500x500.jpg", root.user?.avatarUrl)
        assertEquals("2023-11-14T22:13:20Z", root.createdAt)

        val reply = root.replies!!.single()
        assertEquals(1002L, reply.id)
        assertEquals("@listener1 thanks!", reply.body)
        assertFalse(reply.isLiked)
        assertFalse(reply.isLikedByCreator)
        assertEquals(99L, reply.user?.id)
        assertEquals("2023-11-14T22:15:00Z", reply.createdAt)
    }

    @Test
    fun `GraphQlCommentsOptionsInput serializes secret token when provided`() {
        val options = GraphQlCommentsOptionsInput(
            sort = "NEWEST",
            first = 20,
            repliesSort = "DESCENDING",
            repliesFirst = 5,
            after = "abc",
            token = "s-secret123"
        )
        val serialized = gson.toJson(options)
        assertTrue(serialized.contains("\"token\":\"s-secret123\""))
        assertTrue(serialized.contains("\"repliesFirst\":5"))
        assertTrue(serialized.contains("\"first\":20"))
    }
}
