package com.alananasss.kittytune

import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.player.lyrics.LyricLine
import com.alananasss.kittytune.ui.player.lyrics.LyricWord
import com.alananasss.kittytune.ui.player.lyrics.LyricsSyncKind
import com.alananasss.kittytune.ui.player.lyrics.LyricsUtils
import com.alananasss.kittytune.ui.player.lyrics.formatLyricWordContents
import com.alananasss.kittytune.ui.player.lyrics.formatNowShowingWithSyncMode
import com.alananasss.kittytune.ui.player.lyrics.resolveLyricsSyncKind
import com.alananasss.kittytune.ui.player.lyrics.shouldShowFloatingLyricChipContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTextFormattingTest {

    @Test
    fun testHtmlEntityDecoding() {
        assertEquals("It's a test", LyricsUtils.decodeHtmlEntities("It&apos;s a test"))
        assertEquals("It's a test", LyricsUtils.decodeHtmlEntities("It&#39;s a test"))
        assertEquals("\"Quotes\"", LyricsUtils.decodeHtmlEntities("&quot;Quotes&quot;"))
        assertEquals("<tag>", LyricsUtils.decodeHtmlEntities("&lt;tag&gt;"))
        assertEquals("Rock & Roll", LyricsUtils.decodeHtmlEntities("Rock &amp; Roll"))
        assertEquals("Plain text", LyricsUtils.decodeHtmlEntities("Plain text"))
    }

    @Test
    fun testFormatLyricWordContents() {
        val words = listOf(
            LyricWord("Hello", 0L, 500L),
            LyricWord("world", 500L, 1000L)
        )
        val formatted = formatLyricWordContents("Hello world", words)
        assertEquals(2, formatted.size)
        assertEquals("Hello ", formatted[0])
        assertEquals("world", formatted[1])
    }

    @Test
    fun testPlainSectionTagStrippingAndPreferenceDefault() {
        val raw = "[Текст песни]\n[Интро]\nПервая строка\n\n[Куплет 1]\nВторая строка\n[x2]\n[Outro]"
        val stripped = LyricsUtils.formatPlainLyricsForDisplay(raw, hideSectionTags = true)
        assertEquals("Первая строка\n\nВторая строка\n[x2]", stripped)

        val unstripped = LyricsUtils.formatPlainLyricsForDisplay(raw, hideSectionTags = false)
        assertEquals(raw, unstripped)
    }

    @Test
    fun testLyricsSyncKindAndHeaderFormatting() {
        val wordSynced = listOf(LyricLine("Hi", 100L, 500L, words = listOf(LyricWord("Hi", 100L, 500L))))
        val lineSynced = listOf(LyricLine("Hi", 1000L, 2000L))
        assertEquals(LyricsSyncKind.WORD, resolveLyricsSyncKind(wordSynced, null))
        assertEquals(LyricsSyncKind.LINE, resolveLyricsSyncKind(lineSynced, null))
        assertEquals(LyricsSyncKind.PLAIN, resolveLyricsSyncKind(emptyList(), "Some words"))
        assertEquals(LyricsSyncKind.NONE, resolveLyricsSyncKind(emptyList(), null))

        assertEquals(
            "Now showing: Musixmatch • Word-by-word timings",
            formatNowShowingWithSyncMode("Now showing: Musixmatch", "Word-by-word timings"),
        )
        assertEquals("Now showing: Genius", formatNowShowingWithSyncMode("Now showing: Genius", null))
    }

    @Test
    fun testFloatingChipIdleNoteAndCoverZoomClamp() {
        assertTrue(shouldShowFloatingLyricChipContent(showsWords = true, showIdleNote = false))
        assertTrue(shouldShowFloatingLyricChipContent(showsWords = false, showIdleNote = true))
        assertFalse(shouldShowFloatingLyricChipContent(showsWords = false, showIdleNote = false))

        val prefs = PlayerPreferences()
        val origScale = prefs.getFullPlayerCoverScale()
        val origTags = prefs.getHidePlainSectionTags()
        val origIdle = prefs.getOneLineIdleNote()
        try {
            prefs.setFullPlayerCoverScale(0.5f)
            assertEquals(0.9f, prefs.getFullPlayerCoverScale(), 0.001f)
            prefs.setFullPlayerCoverScale(2.5f)
            assertEquals(2.0f, prefs.getFullPlayerCoverScale(), 0.001f)
            assertTrue(origTags)
            assertTrue(origIdle)
        } finally {
            prefs.setFullPlayerCoverScale(origScale)
        }
    }
}
