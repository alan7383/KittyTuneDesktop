package com.alananasss.kittytune.data.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesDeduplicationTest {

    @Test
    fun mapConversationsPageDeduplicatesRepeatedConversationIdAndKeepsFreshestUnreadState() {
        val me = 416152074L
        val other = ApiMessageUser(urn = "soundcloud:users:193", username = "LegacyUser", permalink = "legacy")
        val olderMsg = ApiMessage(
            urn = "soundcloud:messages:1",
            content = "Old message",
            conversationId = "416152074:193",
            sender = other,
            sentAt = "2026-12-01T10:00:00Z",
        )
        val newerMsg = ApiMessage(
            urn = "soundcloud:messages:2",
            content = "Newest message",
            conversationId = "416152074:193",
            sender = other,
            sentAt = "2026-12-20T15:30:00Z",
        )
        val otherConv = ApiConversation(
            id = "416152074:999",
            lastMessage = ApiMessage(urn = "soundcloud:messages:3", content = "Hi", sentAt = "2026-12-19T12:00:00Z"),
            read = true,
            between = listOf(ApiMessageUser(urn = "soundcloud:users:999", username = "Friend")),
        )

        val apiPage = ApiConversationPage(
            collection = listOf(
                ApiConversation(id = "416152074:193", lastMessage = olderMsg, read = false, between = listOf(other)),
                otherConv,
                ApiConversation(id = "416152074:193", lastMessage = newerMsg, read = true, between = listOf(other)),
                ApiConversation(id = "   ", lastMessage = newerMsg, read = true, between = listOf(other)),
            ),
            links = ApiLinks(next = ApiHref("https://api-mobile.soundcloud.com/conversations?cursor=2")),
        )

        val mapped = MessagesRepository.mapConversationsPage(apiPage, myId = me)
        assertEquals(2, mapped.items.size)
        assertEquals(listOf("416152074:193", "416152074:999"), mapped.items.map { it.id })
        assertEquals("Newest message", mapped.items[0].lastMessage?.text)
        assertFalse("Unread state on duplicate row must be preserved", mapped.items[0].read)
    }

    @Test
    fun mapMessagesPageDeduplicatesRepeatedMessageUrns() {
        val page = ApiMessagePage(
            collection = listOf(
                ApiMessage(urn = "soundcloud:messages:10", content = "First", sentAt = "2026-12-20T10:00:00Z"),
                ApiMessage(urn = "soundcloud:messages:10", content = "First duplicate", sentAt = "2026-12-20T10:00:00Z"),
                ApiMessage(urn = "soundcloud:messages:9", content = "Second", sentAt = "2026-12-19T10:00:00Z"),
            ),
        )

        val mapped = MessagesRepository.mapMessagesPage(page)
        assertEquals(2, mapped.items.size)
        assertEquals(listOf("soundcloud:messages:10", "soundcloud:messages:9"), mapped.items.map { it.urn })
        assertTrue(mapped.next == null)
    }
}
