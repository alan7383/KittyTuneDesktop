package com.alananasss.kittytune.ui.messages

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.messages.ChatMessage
import com.alananasss.kittytune.data.messages.Conversation
import com.alananasss.kittytune.data.messages.MessageUser
import com.alananasss.kittytune.ui.profile.ARTIST_GUTTER
import com.alananasss.kittytune.ui.profile.GROUP_GAP
import com.alananasss.kittytune.ui.profile.artistGroupShape
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class InboxScreenRenderTest {

    @Test
    fun duplicateConversationIdDoesNotCrashInboxLazyColumn() {
        val dupUser = MessageUser(
            id = 193L,
            username = "EarlyAccount",
            avatarUrl = null,
            permalink = "early",
            verified = false,
            followersCount = 12,
        )
        val rawConversations = listOf(
            Conversation(
                id = "416152074:193",
                other = dupUser,
                lastMessage = ChatMessage("urn:msg:1", "Hello", "416152074:193", 193L, Instant.parse("2026-12-20T12:00:00Z").toEpochMilli()),
                read = false,
            ),
            Conversation(
                id = "416152074:193",
                other = dupUser,
                lastMessage = ChatMessage("urn:msg:1", "Hello", "416152074:193", 193L, Instant.parse("2026-12-20T12:00:00Z").toEpochMilli()),
                read = true,
            ),
            Conversation(
                id = "header",
                other = MessageUser(2L, "ReservedNameHolder", null, "r", false, 0),
                lastMessage = ChatMessage("urn:msg:2", "Hey", "header", 2L, Instant.parse("2026-12-19T12:00:00Z").toEpochMilli()),
                read = true,
            ),
        )
        val shown = visibleInboxConversations(rawConversations, unreadOnly = false, query = "")
        assertEquals(2, shown.size)

        val scene = ImageComposeScene(width = 720, height = 420) {
            SoundTuneTheme(
                themeMode = AppThemeMode.DARK,
                dynamicColor = false,
                keyColor = 0xFF6382FF.toInt(),
                colorStyle = "Expressive",
            ) {
                Surface(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.fillMaxSize()) {
                        item(key = "header") {
                            androidx.compose.material3.Text("Messages", style = MaterialTheme.typography.titleLarge)
                        }
                        itemsIndexed(shown, key = { _, c -> "conv:${c.id}" }) { index, conversation ->
                            ConversationRow(
                                conversation = conversation,
                                myId = 416152074L,
                                shape = artistGroupShape(index, shown.size),
                                onClick = {},
                                modifier = Modifier.padding(horizontal = ARTIST_GUTTER).padding(bottom = GROUP_GAP),
                            )
                        }
                    }
                }
            }
        }
        try {
            repeat(5) { scene.render(it * 16_000_000L).close() }
            val names = collectTexts(scene.semanticsOwners.first().rootSemanticsNode)
            assertEquals(1, names.count { it == "EarlyAccount" })
            assertEquals(1, names.count { it == "ReservedNameHolder" })
        } finally {
            scene.close()
        }
    }

    @Test
    fun buildEntriesDeduplicatesRepeatedMessageUrnsAndOutOfOrderDays() {
        val day1Later = Instant.parse("2026-12-20T18:00:00Z").toEpochMilli()
        val day0 = Instant.parse("2026-12-19T12:00:00Z").toEpochMilli()
        val day1Earlier = Instant.parse("2026-12-20T09:00:00Z").toEpochMilli()

        val messages = listOf(
            ChatMessage("urn:msg:1", "Latest", "416152074:193", 193L, day1Later),
            ChatMessage("urn:msg:1", "Duplicate URN", "416152074:193", 193L, day1Later),
            ChatMessage("urn:msg:2", "Yesterday", "416152074:193", 416152074L, day0),
            ChatMessage("urn:msg:3", "Same day earlier", "416152074:193", 193L, day1Earlier),
        )
        val entries = buildEntries(messages, myId = 416152074L)
        val keys = entries.map { it.key }
        assertEquals(keys.size, keys.distinct().size)
        assertEquals(3, entries.filterIsInstance<ChatEntry.Bubble>().size)
    }

    private fun collectTexts(node: SemanticsNode): List<String> {
        val out = ArrayList<String>()
        node.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
        node.children.forEach { out += collectTexts(it) }
        return out
    }
}
