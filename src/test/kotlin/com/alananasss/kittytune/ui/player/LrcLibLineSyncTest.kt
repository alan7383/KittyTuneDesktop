package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.data.LyricsCache
import com.alananasss.kittytune.data.LyricsMatcher
import com.alananasss.kittytune.ui.player.lyrics.LyricLine
import com.alananasss.kittytune.ui.player.lyrics.LyricWord
import com.alananasss.kittytune.ui.player.lyrics.LyricsUtils
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LrcLibLineSyncTest {

    private val lineSyncedLrc = """
        [00:19.93] О-о-о, о-о-очень рваные джинсы
        [00:24.00] Second line
    """.trimIndent()

    private val wordSyncedYaml = """
        version: '1.0'
        lines:
          - text: О-о-о, о-о-очень рваные джинсы
            start_ms: 19930
            end_ms: 23888
            words:
              - text: О-
                start_ms: 19930
              - text: о-
                start_ms: 20400
              - text: 'о, '
                start_ms: 20950
              - text: о-о-очень рваные джинсы
                start_ms: 21400
          - text: Second line
            start_ms: 24000
            end_ms: 27000
        plain: |-
          О-о-о, о-о-очень рваные джинсы
          Second line
    """.trimIndent()

    @Test
    fun `LrcLib prefers real Lyricsfile word timings over legacy line timings`() {
        val parsed = LyricsUtils.parseLrcLibPayload(
            syncedLyrics = lineSyncedLrc,
            lyricsfile = wordSyncedYaml,
            plainLyrics = null,
            totalDurationMs = 180_000L,
        )

        val sung = parsed.lines.filterNot { it.isInstrumental }
        assertEquals(2, sung.size)
        assertEquals(4, sung.first().words.size)
        assertTrue(sung.last().words.isEmpty())
        assertEquals(wordSyncedYaml, parsed.rawContent)
        assertEquals(LyricsMatcher.SYNC_TIER_WORD, LyricsMatcher.syncTier(parsed.lines, parsed.plain))
    }

    @Test
    fun `LrcLib falls back to line timings for invalid word intervals`() {
        val invalidIntervals = wordSyncedYaml.replace("start_ms: 20400", "start_ms: 19930")
        val parsed = LyricsUtils.parseLrcLibPayload(
            syncedLyrics = null,
            lyricsfile = invalidIntervals,
            plainLyrics = null,
            totalDurationMs = 180_000L,
        )

        val sung = parsed.lines.filterNot { it.isInstrumental }
        assertEquals(2, sung.size)
        assertEquals("О-о-о, о-о-очень рваные джинсы", sung[0].text)
        assertEquals(19_930L, sung[0].startTime)
        assertEquals(23_888L, sung[0].endTime)
        assertTrue(parsed.lines.all { it.words.isEmpty() })
        assertEquals(LyricsMatcher.SYNC_TIER_LINE, LyricsMatcher.syncTier(parsed.lines, parsed.plain))
    }

    @Test
    fun `word timestamps for incomplete text cannot take precedence over line-synced LRC`() {
        val incompleteWords = wordSyncedYaml.replace("text: о-о-очень рваные джинсы", "text: different")
        val parsed = LyricsUtils.parseLrcLibPayload(
            syncedLyrics = lineSyncedLrc,
            lyricsfile = incompleteWords,
            plainLyrics = null,
            totalDurationMs = 180_000L,
            hasWordSync = true,
        )

        assertEquals(lineSyncedLrc, parsed.rawContent)
        assertEquals(LyricsMatcher.SYNC_TIER_LINE, LyricsMatcher.syncTier(parsed.lines, parsed.plain))
    }

    @Test
    fun `LrcLib retains valid enhanced LRC word timestamps`() {
        val enhancedLrc = "[00:10.00]Hello <00:10.50>world\n[00:12.00]Next line"

        val parsed = LyricsUtils.parseLrcLibPayload(
            syncedLyrics = enhancedLrc,
            lyricsfile = null,
            plainLyrics = null,
            totalDurationMs = 60_000L,
        )

        val sung = parsed.lines.filterNot { it.isInstrumental }
        assertEquals(2, sung.size)
        assertEquals(listOf(LyricWord("Hello ", 10_000L, 10_500L), LyricWord("world", 10_500L, 12_000L)), sung.first().words)
        assertEquals(LyricsMatcher.SYNC_TIER_WORD, LyricsMatcher.syncTier(parsed.lines, parsed.plain))
    }

    @Test
    fun `custom uploaded YAML preserves word timings and infers missing end_ms from next word`() {
        val parsed = LyricsUtils.parseLyricsContent(wordSyncedYaml, 180_000L)
        val sung = parsed.filterNot { it.isInstrumental }

        assertEquals(2, sung.size)
        val words = sung[0].words
        assertEquals(4, words.size)
        assertEquals(19_930L to 20_400L, words[0].startTime to words[0].endTime)
        assertEquals(20_400L to 20_950L, words[1].startTime to words[1].endTime)
        assertEquals(20_950L to 21_400L, words[2].startTime to words[2].endTime)
        assertEquals(21_400L to 23_888L, words[3].startTime to words[3].endTime)
    }

    @Test
    fun `caching LRCLIB lyrics retains both word timestamps`() {
        val words = listOf(LyricWord("One ", 1_000L, 1_500L), LyricWord("two", 1_500L, 3_000L))
        val line = LyricLine("One two", 1_000L, 3_000L, words)
        val id = -7_668_123L

        try {
            LyricsCache.put(id, LyricsCache.Entry(found = true, lines = listOf(line), provider = "LRCLIB"))
            val cached = assertNotNull(LyricsCache.get(id, providerPreference = null, translationLang = null, romanized = false))
            assertEquals(words, cached.lines.single().words)
        } finally {
            LyricsCache.invalidate(id)
        }
    }
}
