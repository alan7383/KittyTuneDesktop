import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.local.MiniPlayerContentMode
import com.alananasss.kittytune.data.local.MiniPlayerControlsSide
import com.alananasss.kittytune.data.local.MiniPlayerStyle
import com.alananasss.kittytune.data.local.MiniPlayerTextAlign
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.player.lyrics.LyricLine
import com.alananasss.kittytune.ui.player.lyrics.LyricWord
import com.alananasss.kittytune.ui.player.mini.computeMiniPlayerTextX
import com.alananasss.kittytune.ui.player.mini.miniLyricChunks
import com.alananasss.kittytune.ui.player.mini.resolveActiveChunk
import com.alananasss.kittytune.ui.player.mini.resolveMiniPlayerLayoutPlan
import com.alananasss.kittytune.ui.player.mini.resolveMiniPlayerTextPlan
import com.alananasss.kittytune.ui.player.mini.splitIntoChunks
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MiniLyricsPlayerTest {

    @Test
    fun decodes_entities_before_chunking_with_or_without_word_timings() {
        val words = listOf(LyricWord("I&#x27;m ", 100L, 400L), LyricWord("here &amp; ready", 400L, 800L))
        val line = LyricLine("I&#x27;m here &amp; ready", 100L, 800L, words = words)

        assertEquals("I'm here & ready", miniLyricChunks(line, wordSync = false, maxChunkChars = 16).single().text)
        val chunk = miniLyricChunks(line, wordSync = true, maxChunkChars = 16).single()
        assertEquals("I'm here & ready", chunk.text)
        assertEquals(words.map { it.startTime to it.endTime }, chunk.words.map { it.startTime to it.endTime })
    }

    @Test
    fun short_line_stays_as_one_chunk() {
        val words = listOf(
            LyricWord("Hold ", 0L, 500L),
            LyricWord("on", 500L, 1000L),
        )
        val text = "Hold on"
        val chunks = splitIntoChunks(text, words, maxChunkChars = 36)
        assertEquals(1, chunks.size)
        assertEquals("Hold on", chunks[0].text)
        assertEquals(0L, chunks[0].startTime)
        assertEquals(1000L, chunks[0].endTime)
    }

    @Test
    fun long_line_splits_on_word_boundaries() {
        val words = listOf(
            LyricWord("Brought ", 0L, 800L),
            LyricWord("to ", 800L, 1200L),
            LyricWord("you ", 1200L, 1600L),
            LyricWord("with ", 1600L, 2000L),
            LyricWord("Apple ", 2000L, 2600L),
            LyricWord("Music ", 2600L, 3200L),
            LyricWord("and ", 3200L, 3500L),
            LyricWord("KittyTune ", 3500L, 4200L),
            LyricWord("Desktop ", 4200L, 4800L),
            LyricWord("Player", 4800L, 5500L),
        )
        val text = words.joinToString("") { it.text }
        val chunks = splitIntoChunks(text, words, maxChunkChars = 32)
        assertTrue(chunks.size >= 2, "Long line should be split into at least 2 chunks")
        for (chunk in chunks) {
            assertTrue(chunk.text.isNotBlank())
            assertTrue(chunk.words.isNotEmpty())
        }
        assertEquals(0L, chunks.first().startTime)
        assertEquals(5500L, chunks.last().endTime)
    }

    @Test
    fun active_chunk_resolves_correctly_by_playback_time() {
        val words1 = listOf(LyricWord("Part ", 0L, 1000L), LyricWord("one ", 1000L, 2000L))
        val words2 = listOf(LyricWord("Part ", 2000L, 3000L), LyricWord("two", 3000L, 4000L))
        val text = "Part one Part two"
        val chunks = splitIntoChunks(text, words1 + words2, maxChunkChars = 10)
        assertEquals(2, chunks.size)

        assertEquals(0, resolveActiveChunk(chunks, 500f))
        assertEquals(0, resolveActiveChunk(chunks, 1999f))
        assertEquals(1, resolveActiveChunk(chunks, 2500f))
        assertEquals(1, resolveActiveChunk(chunks, 3900f))
        assertEquals(1, resolveActiveChunk(chunks, 9999f))
    }

    @Test
    fun mini_player_scaling_bounds_persists_width_and_height() {
        val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
        val origX = prefs.getMiniPlayerX() ?: 100
        val origY = prefs.getMiniPlayerY() ?: 100
        val origW = prefs.getMiniPlayerWidth()
        val origH = prefs.getMiniPlayerHeight()

        try {
            // Save custom scaled bounds
            prefs.setMiniPlayerBounds(x = 250, y = 350, width = 780, height = 110)

            assertEquals(250, prefs.getMiniPlayerX())
            assertEquals(350, prefs.getMiniPlayerY())
            assertEquals(780, prefs.getMiniPlayerWidth())
            assertEquals(110, prefs.getMiniPlayerHeight())
        } finally {
            // Restore original values
            prefs.setMiniPlayerBounds(origX, origY, origW, origH)
        }
    }

    @Test
    fun mini_player_bounds_coerces_extreme_scale_dimensions() {
        val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
        val origX = prefs.getMiniPlayerX() ?: 100
        val origY = prefs.getMiniPlayerY() ?: 100
        val origW = prefs.getMiniPlayerWidth()
        val origH = prefs.getMiniPlayerHeight()

        try {
            // Test below min limits
            prefs.setMiniPlayerBounds(x = 10, y = 20, width = 100, height = 20)
            assertEquals(PlayerPreferences.MINI_PLAYER_MIN_WIDTH, prefs.getMiniPlayerWidth(), "Width should clamp to min 340")
            assertEquals(PlayerPreferences.MINI_PLAYER_MIN_HEIGHT, prefs.getMiniPlayerHeight(), "Height should clamp to min 68")

            // Test above max limits
            prefs.setMiniPlayerBounds(x = 10, y = 20, width = 5000, height = 3000)
            assertEquals(PlayerPreferences.MINI_PLAYER_MAX_WIDTH, prefs.getMiniPlayerWidth(), "Width should clamp to max 1000")
            assertEquals(PlayerPreferences.MINI_PLAYER_MAX_HEIGHT, prefs.getMiniPlayerHeight(), "Height should clamp to max 120")
        } finally {
            prefs.setMiniPlayerBounds(origX, origY, origW, origH)
        }
    }

    @Test
    fun chunking_adapts_to_wide_and_narrow_scale() {
        val words = listOf(
            LyricWord("Never ", 0L, 500L),
            LyricWord("gonna ", 500L, 1000L),
            LyricWord("give ", 1000L, 1500L),
            LyricWord("you ", 1500L, 2000L),
            LyricWord("up, ", 2000L, 2500L),
            LyricWord("never ", 2500L, 3000L),
            LyricWord("gonna ", 3000L, 3500L),
            LyricWord("let ", 3500L, 4000L),
            LyricWord("you ", 4000L, 4500L),
            LyricWord("down", 4500L, 5000L),
        )
        val text = words.joinToString("") { it.text }

        // Scaled wide (e.g. 70 chars max)
        val wideChunks = splitIntoChunks(text, words, maxChunkChars = 70)
        assertEquals(1, wideChunks.size, "Wide scaled mini player should fit full line without split")

        // Scaled narrow (e.g. 22 chars max)
        val narrowChunks = splitIntoChunks(text, words, maxChunkChars = 22)
        assertTrue(narrowChunks.size >= 2, "Narrow scaled mini player should split into multiple chunks")
    }

    @Test
    fun mini_player_display_settings_persistence() {
        val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
        val origCover = prefs.getMiniPlayerShowCover()
        val origPlayback = prefs.getMiniPlayerShowPlaybackControls()
        val origAdditional = prefs.getMiniPlayerShowAdditionalControls()
        val origOnHover = prefs.getMiniPlayerControlsOnHover()
        val origHoverEffect = prefs.getMiniPlayerHoverEffect()
        val origHoverIllumination = prefs.getMiniPlayerHoverIllumination()
        val origProgress = prefs.getMiniPlayerShowProgress()

        try {
            // Test toggling false
            prefs.setMiniPlayerShowCover(false)
            prefs.setMiniPlayerShowPlaybackControls(false)
            prefs.setMiniPlayerShowAdditionalControls(false)
            prefs.setMiniPlayerControlsOnHover(false)
            prefs.setMiniPlayerHoverEffect(false)
            prefs.setMiniPlayerHoverIllumination(false)
            prefs.setMiniPlayerShowProgress(false)

            assertFalse(prefs.getMiniPlayerShowCover())
            assertFalse(prefs.getMiniPlayerShowPlaybackControls())
            assertFalse(prefs.getMiniPlayerShowAdditionalControls())
            assertFalse(prefs.getMiniPlayerControlsOnHover())
            assertFalse(prefs.getMiniPlayerHoverEffect())
            assertFalse(prefs.getMiniPlayerHoverIllumination())
            assertFalse(prefs.getMiniPlayerShowProgress())

            // Test toggling back to true
            prefs.setMiniPlayerShowCover(true)
            prefs.setMiniPlayerShowPlaybackControls(true)
            prefs.setMiniPlayerShowAdditionalControls(true)
            prefs.setMiniPlayerControlsOnHover(true)
            prefs.setMiniPlayerHoverEffect(true)
            prefs.setMiniPlayerHoverIllumination(true)
            prefs.setMiniPlayerShowProgress(true)

            assertTrue(prefs.getMiniPlayerShowCover())
            assertTrue(prefs.getMiniPlayerShowPlaybackControls())
            assertTrue(prefs.getMiniPlayerShowAdditionalControls())
            assertTrue(prefs.getMiniPlayerControlsOnHover())
            assertTrue(prefs.getMiniPlayerHoverEffect())
            assertTrue(prefs.getMiniPlayerHoverIllumination())
            assertTrue(prefs.getMiniPlayerShowProgress())
        } finally {
            prefs.setMiniPlayerShowCover(origCover)
            prefs.setMiniPlayerShowPlaybackControls(origPlayback)
            prefs.setMiniPlayerShowAdditionalControls(origAdditional)
            prefs.setMiniPlayerControlsOnHover(origOnHover)
            prefs.setMiniPlayerHoverEffect(origHoverEffect)
            prefs.setMiniPlayerHoverIllumination(origHoverIllumination)
            prefs.setMiniPlayerShowProgress(origProgress)
        }
    }

    @Test
    fun mini_player_style_and_transparent_bg_preferences_persistence() {
        val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
        val origStyle = prefs.getMiniPlayerStyle()
        val origTransparentBg = prefs.getMiniPlayerTransparentBg()

        try {
            // Default check
            assertEquals(MiniPlayerStyle.STANDARD, MiniPlayerStyle.valueOf(PlayerPreferences.DEFAULT_MINI_PLAYER_STYLE))

            // Toggle to elongated
            prefs.setMiniPlayerStyle(MiniPlayerStyle.ELONGATED)
            assertEquals(MiniPlayerStyle.ELONGATED, prefs.getMiniPlayerStyle())

            // Toggle to standard
            prefs.setMiniPlayerStyle(MiniPlayerStyle.STANDARD)
            assertEquals(MiniPlayerStyle.STANDARD, prefs.getMiniPlayerStyle())

            // Transparent background
            prefs.setMiniPlayerTransparentBg(true)
            assertTrue(prefs.getMiniPlayerTransparentBg())
            prefs.setMiniPlayerTransparentBg(false)
            assertFalse(prefs.getMiniPlayerTransparentBg())
        } finally {
            prefs.setMiniPlayerStyle(origStyle)
            prefs.setMiniPlayerTransparentBg(origTransparentBg)
        }
    }

    @Test
    fun mini_player_content_mode_decides_lyrics_and_track_info() {
        // Automatic keeps the old behaviour: lyrics when there are any, otherwise the track info.
        val autoWithLyrics = resolveMiniPlayerTextPlan(MiniPlayerContentMode.AUTO, hasLyrics = true)
        assertTrue(autoWithLyrics.showLyrics)
        assertFalse(autoWithLyrics.showTrackInfo)

        val autoWithoutLyrics = resolveMiniPlayerTextPlan(MiniPlayerContentMode.AUTO, hasLyrics = false)
        assertFalse(autoWithoutLyrics.showLyrics)
        assertTrue(autoWithoutLyrics.showTrackInfo)

        // Title and artist always wins over the lyrics.
        val titleOnly = resolveMiniPlayerTextPlan(MiniPlayerContentMode.TITLE_AND_ARTIST, hasLyrics = true)
        assertFalse(titleOnly.showLyrics)
        assertTrue(titleOnly.showTrackInfo)

        // Lyrics only, with the track info as the fallback when no line is available.
        val lyricsOnly = resolveMiniPlayerTextPlan(MiniPlayerContentMode.LYRICS, hasLyrics = true)
        assertTrue(lyricsOnly.showLyrics)
        assertFalse(lyricsOnly.showTrackInfo)

        val lyricsFallback = resolveMiniPlayerTextPlan(MiniPlayerContentMode.LYRICS, hasLyrics = false)
        assertFalse(lyricsFallback.showLyrics)
        assertTrue(lyricsFallback.showTrackInfo)

        // Both pieces at once; without lyrics the track info still has to be shown.
        val both = resolveMiniPlayerTextPlan(MiniPlayerContentMode.BOTH, hasLyrics = true)
        assertTrue(both.showLyrics)
        assertTrue(both.showTrackInfo)

        val bothWithoutLyrics = resolveMiniPlayerTextPlan(MiniPlayerContentMode.BOTH, hasLyrics = false)
        assertFalse(bothWithoutLyrics.showLyrics)
        assertTrue(bothWithoutLyrics.showTrackInfo)
    }

    @Test
    fun mini_player_content_mode_preferences_persistence() {
        val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
        val original = prefs.getMiniPlayerContentMode()

        try {
            assertEquals(
                MiniPlayerContentMode.AUTO,
                MiniPlayerContentMode.valueOf(PlayerPreferences.DEFAULT_MINI_PLAYER_CONTENT_MODE),
            )

            for (mode in MiniPlayerContentMode.entries) {
                prefs.setMiniPlayerContentMode(mode)
                assertEquals(mode, prefs.getMiniPlayerContentMode())
            }
        } finally {
            prefs.setMiniPlayerContentMode(original)
        }
    }

    @Test
    fun mini_player_elongated_bounds_persistence_and_clamping() {
        val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
        val origX = prefs.getMiniPlayerElongatedX() ?: 100
        val origY = prefs.getMiniPlayerElongatedY() ?: 100
        val origW = prefs.getMiniPlayerElongatedWidth()
        val origH = prefs.getMiniPlayerElongatedHeight()

        try {
            // Valid elongated bounds
            prefs.setMiniPlayerElongatedBounds(x = 150, y = 200, width = 650, height = 40)
            assertEquals(150, prefs.getMiniPlayerElongatedX())
            assertEquals(200, prefs.getMiniPlayerElongatedY())
            assertEquals(650, prefs.getMiniPlayerElongatedWidth())
            assertEquals(40, prefs.getMiniPlayerElongatedHeight())

            // Clamp below minimums (240 min width, 30 min height)
            prefs.setMiniPlayerElongatedBounds(x = 50, y = 60, width = 100, height = 15)
            assertEquals(PlayerPreferences.MINI_PLAYER_ELONGATED_MIN_WIDTH, prefs.getMiniPlayerElongatedWidth())
            assertEquals(PlayerPreferences.MINI_PLAYER_ELONGATED_MIN_HEIGHT, prefs.getMiniPlayerElongatedHeight())

            // Clamp above maximums (1400 max width, 56 max height)
            prefs.setMiniPlayerElongatedBounds(x = 50, y = 60, width = 2500, height = 120)
            assertEquals(PlayerPreferences.MINI_PLAYER_ELONGATED_MAX_WIDTH, prefs.getMiniPlayerElongatedWidth())
            assertEquals(PlayerPreferences.MINI_PLAYER_ELONGATED_MAX_HEIGHT, prefs.getMiniPlayerElongatedHeight())
        } finally {
            prefs.setMiniPlayerElongatedBounds(origX, origY, origW, origH)
        }
    }

    @Test
    fun blank_when_idle_hides_title_and_artist_when_paused_or_missing_lyrics() {
        val prefs = PlayerPreferences()
        val originalBlank = prefs.getMiniPlayerBlankWhenIdle()
        try {
            // Disabled by default
            assertFalse(PlayerPreferences().getMiniPlayerBlankWhenIdle())

            // Paused -> completely blank regardless of content mode or lyrics availability
            for (mode in MiniPlayerContentMode.entries) {
                val plan = resolveMiniPlayerTextPlan(
                    mode = mode,
                    hasLyrics = true,
                    isPlaying = false,
                    blankWhenIdle = true,
                    hasTrackLyrics = true,
                )
                assertFalse(plan.showLyrics)
                assertFalse(plan.showTrackInfo)
            }

            // Playing while lyrics not found yet -> blank
            for (mode in MiniPlayerContentMode.entries) {
                val plan = resolveMiniPlayerTextPlan(
                    mode = mode,
                    hasLyrics = false,
                    isPlaying = true,
                    blankWhenIdle = true,
                    hasTrackLyrics = false,
                )
                assertFalse(plan.showLyrics)
                assertFalse(plan.showTrackInfo)
            }

            // Playing with found lyrics & active line -> displays normally
            assertEquals(
                com.alananasss.kittytune.ui.player.mini.MiniPlayerTextPlan(true, false),
                resolveMiniPlayerTextPlan(
                    mode = MiniPlayerContentMode.AUTO,
                    hasLyrics = true,
                    isPlaying = true,
                    blankWhenIdle = true,
                    hasTrackLyrics = true,
                ),
            )
            assertEquals(
                com.alananasss.kittytune.ui.player.mini.MiniPlayerTextPlan(false, true),
                resolveMiniPlayerTextPlan(
                    mode = MiniPlayerContentMode.TITLE_AND_ARTIST,
                    hasLyrics = false,
                    isPlaying = true,
                    blankWhenIdle = true,
                    hasTrackLyrics = true,
                ),
            )

            // Enabled vs default toggle persistence
            prefs.setMiniPlayerBlankWhenIdle(true)
            assertTrue(prefs.getMiniPlayerBlankWhenIdle())
        } finally {
            prefs.setMiniPlayerBlankWhenIdle(originalBlank)
        }
    }

    @Test
    fun aLongLineTimedOnlyAsAWholeStillMovesOnToItsNextPart() {
        val text = "This line is timed only as a whole and is far too long to fit in the mini player at once"
        val line = LyricLine(text, startTime = 10_000L, endTime = 18_000L)
        for (wordSync in listOf(true, false)) {
            val chunks = miniLyricChunks(line, wordSync = wordSync, maxChunkChars = 30)
            assertTrue(chunks.size > 1, "wordSync=$wordSync: a long line must break into parts, got ${chunks.size}")
            assertEquals(text, chunks.joinToString("") { it.text }.trim().replace(Regex("\\s+"), " "))
            assertEquals(0, resolveActiveChunk(chunks, 10_500f))
            assertEquals(chunks.lastIndex, resolveActiveChunk(chunks, 17_900f))
            if (!wordSync) assertTrue(chunks.all { it.words.isEmpty() }, "without word highlighting the parts draw as plain text")
        }
    }

    @Test
    fun short_line_timed_only_as_a_whole_spreads_words_for_fill_and_respects_fallback_end() {
        val line = LyricLine("I&#x27;m singing &amp; dancing", startTime = 10_000L, endTime = 0L)

        val filledChunks = miniLyricChunks(line, wordSync = true, maxChunkChars = 40, fallbackEndMs = 15_000L)
        assertEquals(1, filledChunks.size)
        val chunk = filledChunks.single()
        assertEquals("I'm singing & dancing", chunk.text)
        assertTrue(chunk.words.size >= 4, "Line-timed lyric should spread words evenly when fill is on")
        assertEquals(10_000L, chunk.words.first().startTime)
        assertEquals(15_000L, chunk.words.last().endTime)

        val staticChunks = miniLyricChunks(line, wordSync = false, maxChunkChars = 40, fallbackEndMs = 15_000L)
        assertEquals(1, staticChunks.size)
        assertEquals("I'm singing & dancing", staticChunks.single().text)
        assertTrue(staticChunks.single().words.isEmpty(), "Static rendering keeps no word timings")
    }

    @Test
    fun layout_plan_places_controls_and_cover_for_every_alignment() {
        for (side in MiniPlayerControlsSide.entries) {
            val leftPlan = resolveMiniPlayerLayoutPlan(MiniPlayerTextAlign.START, side)
            assertEquals(TextAlign.Start, leftPlan.textAlign)
            assertEquals(Alignment.Start, leftPlan.horizontalAlignment)
            assertEquals(Alignment.CenterStart, leftPlan.contentAlignment)
            assertFalse(leftPlan.controlsAtStart)
            assertTrue(leftPlan.coverAtStart)

            val rightPlan = resolveMiniPlayerLayoutPlan(MiniPlayerTextAlign.END, side)
            assertEquals(TextAlign.End, rightPlan.textAlign)
            assertEquals(Alignment.End, rightPlan.horizontalAlignment)
            assertEquals(Alignment.CenterEnd, rightPlan.contentAlignment)
            assertTrue(rightPlan.controlsAtStart)
            assertFalse(rightPlan.coverAtStart)
        }

        val centerRightControls = resolveMiniPlayerLayoutPlan(MiniPlayerTextAlign.CENTER, MiniPlayerControlsSide.END)
        assertEquals(TextAlign.Center, centerRightControls.textAlign)
        assertEquals(Alignment.CenterHorizontally, centerRightControls.horizontalAlignment)
        assertEquals(Alignment.Center, centerRightControls.contentAlignment)
        assertFalse(centerRightControls.controlsAtStart)
        assertTrue(centerRightControls.coverAtStart)

        val centerLeftControls = resolveMiniPlayerLayoutPlan(MiniPlayerTextAlign.CENTER, MiniPlayerControlsSide.START)
        assertEquals(TextAlign.Center, centerLeftControls.textAlign)
        assertEquals(Alignment.CenterHorizontally, centerLeftControls.horizontalAlignment)
        assertEquals(Alignment.Center, centerLeftControls.contentAlignment)
        assertTrue(centerLeftControls.controlsAtStart)
        assertFalse(centerLeftControls.coverAtStart)
    }

    @Test
    fun text_x_centers_in_bar_and_clamps_clear_of_sides() {
        // Short line fits at the bar's true horizontal center (532 - 100) / 2 = 216 even with asymmetric sides.
        assertEquals(216, computeMiniPlayerTextX(532, leftEdge = 56, rightEdge = 144, textWidth = 100, textAlign = MiniPlayerTextAlign.CENTER))
        // Without controls visible (hover off), short line stays at exact same center x = 216 (no jump on hover).
        assertEquals(216, computeMiniPlayerTextX(532, leftEdge = 56, rightEdge = 0, textWidth = 100, textAlign = MiniPlayerTextAlign.CENTER))
        // Medium line that would collide with right controls shifts just enough to stay clear: 532 - 144 - 260 = 128.
        assertEquals(128, computeMiniPlayerTextX(532, leftEdge = 56, rightEdge = 144, textWidth = 260, textAlign = MiniPlayerTextAlign.CENTER))
        // Full available width clamps cleanly to leftEdge without overlapping either side.
        assertEquals(56, computeMiniPlayerTextX(532, leftEdge = 56, rightEdge = 144, textWidth = 332, textAlign = MiniPlayerTextAlign.CENTER))
        // Start aligns flush to leftEdge; End aligns flush to right boundary.
        assertEquals(56, computeMiniPlayerTextX(532, leftEdge = 56, rightEdge = 144, textWidth = 100, textAlign = MiniPlayerTextAlign.START))
        assertEquals(288, computeMiniPlayerTextX(532, leftEdge = 56, rightEdge = 144, textWidth = 100, textAlign = MiniPlayerTextAlign.END))
    }

    @Test
    fun mini_player_alignment_controls_side_and_lyrics_fill_persistence() {
        val saved = Prefs.flow.value
        try {
            val prefs = PlayerPreferences()
            assertEquals(MiniPlayerTextAlign.START, MiniPlayerTextAlign.valueOf(PlayerPreferences.DEFAULT_MINI_PLAYER_TEXT_ALIGN))
            assertEquals(MiniPlayerControlsSide.END, MiniPlayerControlsSide.valueOf(PlayerPreferences.DEFAULT_MINI_PLAYER_CONTROLS_SIDE))

            for (align in MiniPlayerTextAlign.entries) {
                prefs.setMiniPlayerTextAlign(align)
                assertEquals(align, prefs.getMiniPlayerTextAlign())
            }
            for (side in MiniPlayerControlsSide.entries) {
                prefs.setMiniPlayerControlsSide(side)
                assertEquals(side, prefs.getMiniPlayerControlsSide())
            }

            prefs.setMiniPlayerLyricsFill(false)
            assertFalse(prefs.getMiniPlayerLyricsFill())
            prefs.setMiniPlayerLyricsFill(true)
            assertTrue(prefs.getMiniPlayerLyricsFill())
        } finally {
            Prefs.restore(saved)
        }
    }
}
