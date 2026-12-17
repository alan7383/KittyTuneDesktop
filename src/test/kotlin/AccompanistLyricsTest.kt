import com.alananasss.kittytune.ui.player.lyrics.LyricLine
import com.alananasss.kittytune.ui.player.lyrics.LyricsUtils
import com.alananasss.kittytune.ui.player.lyrics.buildSyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AccompanistLyricsTest {
    @Test
    fun testBuildSyncedLyrics() {
        val syllables = listOf(
            KaraokeSyllable(content = "Hel", start = 1000, end = 1500),
            KaraokeSyllable(content = "lo ", start = 1500, end = 2000),
            KaraokeSyllable(content = "World", start = 2000, end = 3000)
        )
        val mainLine = KaraokeLine.MainKaraokeLine(
            syllables = syllables,
            translation = "Bonjour le monde",
            alignment = KaraokeAlignment.Start,
            start = 1000,
            end = 3000
        )
        val syncedLine = SyncedLine(
            content = "Second line",
            translation = null,
            start = 3200,
            end = 6000
        )
        val lyrics = SyncedLyrics(listOf(mainLine, syncedLine))
        assertEquals(2, lyrics.lines.size)
        assertNotNull(lyrics.getCurrentFirstHighlightLineIndexByTime(1200))
        assertEquals(0, lyrics.getCurrentFirstHighlightLineIndexByTime(1200))
        assertEquals(1, lyrics.getCurrentFirstHighlightLineIndexByTime(4000))
    }

    @Test
    fun testBuildSyncedLyricsConversion() {
        val lines = listOf(
            com.alananasss.kittytune.ui.player.lyrics.LyricLine(
                text = "Don&apos;t stop me now",
                startTime = 1000L,
                endTime = 4000L,
                words = listOf(
                    com.alananasss.kittytune.ui.player.lyrics.LyricWord("Don&apos;t", 1000L, 1800L),
                    com.alananasss.kittytune.ui.player.lyrics.LyricWord("stop", 1800L, 2500L),
                    com.alananasss.kittytune.ui.player.lyrics.LyricWord("me", 2500L, 3000L),
                    com.alananasss.kittytune.ui.player.lyrics.LyricWord("now", 3000L, 4000L)
                ),
                translation = "Ne m&apos;arrête pas maintenant"
            ),
            com.alananasss.kittytune.ui.player.lyrics.LyricLine(
                text = "Having a good time",
                startTime = 4200L,
                endTime = 7000L,
                words = emptyList(),
                translation = "Je passe un bon moment"
            )
        )

        val syncedLyrics = com.alananasss.kittytune.ui.player.lyrics.buildSyncedLyrics(lines, isWordSynced = true)
        assertEquals(2, syncedLyrics.lines.size)

        val firstLine = syncedLyrics.lines[0] as KaraokeLine.MainKaraokeLine
        assertEquals("Ne m'arrête pas maintenant", firstLine.translation)
        assertEquals(4, firstLine.syllables.size)
        assertEquals("Don't ", firstLine.syllables[0].content)
        assertEquals("stop ", firstLine.syllables[1].content)
        assertEquals("me ", firstLine.syllables[2].content)
        assertEquals("now", firstLine.syllables[3].content)

        val secondLine = syncedLyrics.lines[1] as SyncedLine
        assertEquals("Having a good time", secondLine.content)
        assertEquals("Je passe un bon moment", secondLine.translation)
    }

    @Test
    fun testBuildSyncedLyricsDuet() {
        val lines = listOf(
            com.alananasss.kittytune.ui.player.lyrics.LyricLine(
                text = "Singer 1 line",
                startTime = 1000L,
                endTime = 3000L,
                singer = com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_1
            ),
            com.alananasss.kittytune.ui.player.lyrics.LyricLine(
                text = "Singer 2 line",
                startTime = 3500L,
                endTime = 6000L,
                singer = com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_2
            )
        )

        // With Duet enabled:
        val duetLyrics = com.alananasss.kittytune.ui.player.lyrics.buildSyncedLyrics(lines, isWordSynced = false, isDuetEnabled = true)
        val s1Line = duetLyrics.lines[0] as SyncedLine
        assertEquals("Singer 1 line", s1Line.content)

        val s2Line = duetLyrics.lines[1] as KaraokeLine.MainKaraokeLine
        assertEquals(KaraokeAlignment.End, s2Line.alignment)

        // With Duet disabled:
        val normalLyrics = com.alananasss.kittytune.ui.player.lyrics.buildSyncedLyrics(lines, isWordSynced = false, isDuetEnabled = false)
        val normalS2Line = normalLyrics.lines[1] as SyncedLine
        assertEquals("Singer 2 line", normalS2Line.content)
    }

    @Test
    fun testBuildSyncedLyricsAlignment() {
        val lines = listOf(
            com.alananasss.kittytune.ui.player.lyrics.LyricLine(
                text = "Center text",
                startTime = 1000L,
                endTime = 3000L,
                words = listOf(
                    com.alananasss.kittytune.ui.player.lyrics.LyricWord("Center", 1000L, 2000L),
                    com.alananasss.kittytune.ui.player.lyrics.LyricWord(" text", 2000L, 3000L)
                )
            )
        )

        val centerLyrics = com.alananasss.kittytune.ui.player.lyrics.buildSyncedLyrics(
            lines,
            isWordSynced = true,
            userAlignment = com.alananasss.kittytune.data.local.LyricsAlignment.CENTER
        )
        val centerLine = centerLyrics.lines[0] as KaraokeLine.MainKaraokeLine
        assertEquals(KaraokeAlignment.Unspecified, centerLine.alignment)

        val rightLyrics = com.alananasss.kittytune.ui.player.lyrics.buildSyncedLyrics(
            lines,
            isWordSynced = true,
            userAlignment = com.alananasss.kittytune.data.local.LyricsAlignment.RIGHT
        )
        val rightLine = rightLyrics.lines[0] as KaraokeLine.MainKaraokeLine
        assertEquals(KaraokeAlignment.End, rightLine.alignment)

        val leftLyrics = com.alananasss.kittytune.ui.player.lyrics.buildSyncedLyrics(
            lines,
            isWordSynced = false,
            userAlignment = com.alananasss.kittytune.data.local.LyricsAlignment.LEFT
        )
        val leftLine = leftLyrics.lines[0] as SyncedLine
        assertEquals("Center text", leftLine.content)
    }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    @Test
    fun testAwesomeAndNonAwesomeBaselineAlignment() {
        androidx.compose.ui.platform.registerSkikoComposeImplementation()
        val stream = object {}.javaClass.getResourceAsStream("/fonts/kittytune_flex.ttf")
        val bytes = stream!!.readBytes()
        val customFont = androidx.compose.ui.text.platform.Font(identity = "googlesans", data = bytes, weight = androidx.compose.ui.text.font.FontWeight.Bold)
        val fontFamily = androidx.compose.ui.text.font.FontFamily(customFont)
        
        val density = androidx.compose.ui.unit.Density(1f)
        val resolver = androidx.compose.ui.text.font.createFontFamilyResolver()
        val measurer = androidx.compose.ui.text.TextMeasurer(resolver, density, androidx.compose.ui.unit.LayoutDirection.Ltr)
        val baseTypography = com.alananasss.kittytune.ui.theme.Typography
        val style = baseTypography.headlineMedium.copy(
            fontSize = androidx.compose.ui.unit.TextUnit(62f, androidx.compose.ui.unit.TextUnitType.Sp),
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            fontFamily = fontFamily
        )

        val syllables = listOf(
            KaraokeSyllable("Because", 64209, 64489),
            KaraokeSyllable(" ", 64489, 64709),
            KaraokeSyllable("love", 64709, 64939),
            KaraokeSyllable(" ", 64939, 66569),
            KaraokeSyllable("can", 66569, 67089)
        )

        val spaceWidth = measurer.measure(" ", style).size.width.toFloat()
        val layouts = com.alananasss.kittytune.ui.player.lyrics.accompanist.measureSyllablesAndDetermineAnimation(
            syllables = syllables,
            textMeasurer = measurer,
            style = style,
            phoneticStyle = style,
            isAccompanimentLine = false,
            spaceWidth = spaceWidth
        )

        val lineHeight = measurer.measure("M", style).size.height.toFloat()
        val availableWidthPx = 1000f
        val wrappedLines = com.alananasss.kittytune.ui.player.lyrics.accompanist.calculateBalancedLines(
            syllableLayouts = layouts,
            availableWidthPx = availableWidthPx,
            textMeasurer = measurer,
            style = style
        )

        val staticLines = com.alananasss.kittytune.ui.player.lyrics.accompanist.calculateStaticLineLayout(
            wrappedLines = wrappedLines,
            isLineRightAligned = false,
            isLineCenterAligned = false,
            canvasWidth = availableWidthPx,
            lineHeight = lineHeight,
            phoneticHeight = 0f,
            isRtl = false
        )

        assertEquals(1, staticLines.size)
        val row = staticLines[0]

        // Check non-awesome syllable: "Because"
        val becauseLayout = row.first { it.syllable.content == "Because" }
        assertEquals(false, becauseLayout.useAwesomeAnimation)
        val becauseBaseline = becauseLayout.position.y + becauseLayout.firstBaseline

        // Check awesome syllable: "love"
        val loveLayout = row.first { it.syllable.content == "love" }
        assertEquals(true, loveLayout.useAwesomeAnimation)
        assertNotNull(loveLayout.charLayouts)

        loveLayout.charLayouts?.forEachIndexed { i, charLayout ->
            val baselineCorrection = loveLayout.firstBaseline - charLayout.firstBaseline
            val charYPos = loveLayout.position.y + baselineCorrection
            val charBaseline = charYPos + charLayout.firstBaseline
            assertEquals(becauseBaseline, charBaseline, 0.001f, "Character ${loveLayout.syllable.content[i]} in 'love' must have the same baseline as 'Because'")
        }

        // Check non-awesome syllable: "can"
        val canLayout = row.first { it.syllable.content == "can" }
        assertEquals(false, canLayout.useAwesomeAnimation)
        val canBaseline = canLayout.position.y + canLayout.firstBaseline
        assertEquals(becauseBaseline, canBaseline, 0.001f, "'can' must have the exact same baseline as 'Because'")
    }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    @Test
    fun testActiveScalingLineWrapping() {
        androidx.compose.ui.platform.registerSkikoComposeImplementation()
        val density = androidx.compose.ui.unit.Density(1f)
        val resolver = androidx.compose.ui.text.font.createFontFamilyResolver()
        val measurer = androidx.compose.ui.text.TextMeasurer(resolver, density, androidx.compose.ui.unit.LayoutDirection.Ltr)
        val style = com.alananasss.kittytune.ui.theme.Typography.titleMedium.copy(
            fontSize = androidx.compose.ui.unit.TextUnit(28f, androidx.compose.ui.unit.TextUnitType.Sp)
        )

        val syllables = listOf(
            KaraokeSyllable("Твоё ", 0, 500),
            KaraokeSyllable("сердце ", 500, 1000),
            KaraokeSyllable("— ", 1000, 1200),
            KaraokeSyllable("лёд, ", 1200, 1800),
            KaraokeSyllable("значит ", 1800, 2400),
            KaraokeSyllable("моё ", 2400, 2800),
            KaraokeSyllable("сердце ", 2800, 3400),
            KaraokeSyllable("— ", 3400, 3600),
            KaraokeSyllable("льдина", 3600, 4200)
        )

        val layouts = com.alananasss.kittytune.ui.player.lyrics.accompanist.measureSyllablesAndDetermineAnimation(
            syllables = syllables,
            textMeasurer = measurer,
            style = style,
            phoneticStyle = style,
            isAccompanimentLine = false,
            spaceWidth = measurer.measure(" ", style).size.width.toFloat()
        )

        val availableWidthPx = 400f
        val activeScale = 1.25f
        val effectiveWrapWidth = availableWidthPx / activeScale

        val wrappedLines = com.alananasss.kittytune.ui.player.lyrics.accompanist.calculateBalancedLines(
            syllableLayouts = layouts,
            availableWidthPx = effectiveWrapWidth,
            textMeasurer = measurer,
            style = style
        )

        // Verify that every wrapped line, when scaled up by activeScale, fits within availableWidthPx
        for (line in wrappedLines) {
            val scaledWidth = line.totalWidth * activeScale
            kotlin.test.assertTrue(
                scaledWidth <= availableWidthPx + 1f,
                "Scaled line width ($scaledWidth) must not exceed available width ($availableWidthPx)"
            )
        }
    }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    @Test
    fun testDuetLineSyncedSyllablesDoNotTriggerAwesomeAnimation() {
        androidx.compose.ui.platform.registerSkikoComposeImplementation()
        val density = androidx.compose.ui.unit.Density(1f)
        val resolver = androidx.compose.ui.text.font.createFontFamilyResolver()
        val measurer = androidx.compose.ui.text.TextMeasurer(resolver, density, androidx.compose.ui.unit.LayoutDirection.Ltr)
        val style = com.alananasss.kittytune.ui.theme.Typography.titleMedium.copy(
            fontSize = androidx.compose.ui.unit.TextUnit(28f, androidx.compose.ui.unit.TextUnitType.Sp)
        )

        val line = com.alananasss.kittytune.ui.player.lyrics.LyricLine(
            text = "Чтобы закончить наше с тобой свидание утром",
            startTime = 1000L,
            endTime = 5000L,
            singer = com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_2
        )

        val duetLyrics = com.alananasss.kittytune.ui.player.lyrics.buildSyncedLyrics(
            listOf(line, line.copy(
                text = "The other lead singer",
                startTime = 6_000L,
                endTime = 7_000L,
                singer = com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_1,
            )),
            isWordSynced = false,
            isDuetEnabled = true
        )

        val mainLine = duetLyrics.lines[0] as KaraokeLine.MainKaraokeLine
        assertEquals(KaraokeAlignment.End, mainLine.alignment)

        val layouts = com.alananasss.kittytune.ui.player.lyrics.accompanist.measureSyllablesAndDetermineAnimation(
            syllables = mainLine.syllables,
            textMeasurer = measurer,
            style = style,
            phoneticStyle = style,
            isAccompanimentLine = false,
            spaceWidth = measurer.measure(" ", style).size.width.toFloat()
        )

        // None of the line-synced syllables should trigger character-level awesome animation!
        for (layout in layouts) {
            kotlin.test.assertFalse(
                layout.useAwesomeAnimation,
                "Syllable '${layout.syllable.content}' should not have useAwesomeAnimation enabled"
            )
            kotlin.test.assertNull(layout.charLayouts)
            kotlin.test.assertNull(layout.charOriginalBounds)
        }
    }

    @Test
    fun testSoloAgentV2AndUntaggedLyricsUseOneAlignment() {
        val lines = listOf(
            LyricLine("Untagged verse", 1_000L, 2_000L),
            LyricLine("Same singer in the chorus", 2_000L, 3_000L, agent = "v2"),
        )
        val lyrics = buildSyncedLyrics(lines, isWordSynced = false, isDuetEnabled = true)

        assertEquals(lines.map { it.text }, lyrics.lines.map { (it as SyncedLine).content })
    }

    @Test
    fun testTtmlBackingVocalKeepsTheSoloAlignment() {
        val lines = LyricsUtils.parseTtml(
            """
                <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
                    <body><div>
                        <p begin="1s" end="2s" ttm:agent="v1">The lead line</p>
                        <p begin="2s" end="3s" ttm:agent="v2"><span ttm:role="x-bg">An echo</span></p>
                    </div></body>
                </tt>
            """.trimIndent(),
            totalDurationMs = 3_000L,
        )
        assertTrue(lines[1].isBackground)
        val lyrics = buildSyncedLyrics(lines, isWordSynced = false, isDuetEnabled = true)

        assertEquals(listOf("The lead line", "An echo"), lyrics.lines.map { (it as SyncedLine).content })
    }

    @Test
    fun testSoloAgentV1HonorsUserAlignment() {
        val soloLines = listOf(
            com.alananasss.kittytune.ui.player.lyrics.LyricLine(
                text = "Solo TTML line",
                startTime = 1000L,
                endTime = 3000L,
                words = listOf(
                    com.alananasss.kittytune.ui.player.lyrics.LyricWord("Solo", 1000L, 1800L),
                    com.alananasss.kittytune.ui.player.lyrics.LyricWord(" TTML", 1800L, 2400L),
                    com.alananasss.kittytune.ui.player.lyrics.LyricWord(" line", 2400L, 3000L)
                ),
                singer = com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_1,
                agent = "v1"
            )
        )

        val centered = com.alananasss.kittytune.ui.player.lyrics.buildSyncedLyrics(
            soloLines,
            isWordSynced = true,
            isDuetEnabled = true,
            userAlignment = com.alananasss.kittytune.data.local.LyricsAlignment.CENTER
        )
        assertEquals(
            KaraokeAlignment.Unspecified,
            (centered.lines[0] as KaraokeLine.MainKaraokeLine).alignment
        )

        val rightAligned = com.alananasss.kittytune.ui.player.lyrics.buildSyncedLyrics(
            soloLines,
            isWordSynced = true,
            isDuetEnabled = true,
            userAlignment = com.alananasss.kittytune.data.local.LyricsAlignment.RIGHT
        )
        assertEquals(
            KaraokeAlignment.End,
            (rightAligned.lines[0] as KaraokeLine.MainKaraokeLine).alignment
        )
    }

    @Test
    fun testDuetLineTimedRespectsSingerSidesUnderCenterAndRightUserAlignment() {
        val duetLines = listOf(
            com.alananasss.kittytune.ui.player.lyrics.LyricLine(
                startTime = 1000L,
                endTime = 3000L,
                text = "Lead singer line",
                words = emptyList(),
                singer = com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_1
            ),
            com.alananasss.kittytune.ui.player.lyrics.LyricLine(
                startTime = 3200L,
                endTime = 5000L,
                text = "Second singer line",
                words = emptyList(),
                singer = com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_2
            ),
            com.alananasss.kittytune.ui.player.lyrics.LyricLine(
                startTime = 5200L,
                endTime = 7000L,
                text = "Both singers line",
                words = emptyList(),
                singer = com.alananasss.kittytune.ui.player.lyrics.LyricSinger.BOTH
            )
        )

        val centered = buildSyncedLyrics(
            duetLines,
            isWordSynced = false,
            isDuetEnabled = true,
            userAlignment = com.alananasss.kittytune.data.local.LyricsAlignment.CENTER
        )
        assertEquals(
            KaraokeAlignment.Start,
            (centered.lines[0] as KaraokeLine.MainKaraokeLine).alignment
        )
        assertEquals(
            KaraokeAlignment.End,
            (centered.lines[1] as KaraokeLine.MainKaraokeLine).alignment
        )
        assertTrue(centered.lines[2] is SyncedLine)

        val rightAligned = buildSyncedLyrics(
            duetLines,
            isWordSynced = false,
            isDuetEnabled = true,
            userAlignment = com.alananasss.kittytune.data.local.LyricsAlignment.RIGHT
        )
        assertEquals(
            KaraokeAlignment.Start,
            (rightAligned.lines[0] as KaraokeLine.MainKaraokeLine).alignment
        )
        assertEquals(
            KaraokeAlignment.End,
            (rightAligned.lines[1] as KaraokeLine.MainKaraokeLine).alignment
        )
        assertEquals(
            KaraokeAlignment.Unspecified,
            (rightAligned.lines[2] as KaraokeLine.MainKaraokeLine).alignment
        )

        val leftAligned = buildSyncedLyrics(
            duetLines,
            isWordSynced = false,
            isDuetEnabled = true,
            userAlignment = com.alananasss.kittytune.data.local.LyricsAlignment.LEFT
        )
        assertEquals(
            KaraokeAlignment.Unspecified,
            (leftAligned.lines[2] as KaraokeLine.MainKaraokeLine).alignment
        )
    }

    @Test
    fun testLineTimedRightAlignmentUsesWrappingKaraokeLine() {
        val soloLines = listOf(
            com.alananasss.kittytune.ui.player.lyrics.LyricLine(
                startTime = 1000L,
                endTime = 4000L,
                text = "Right aligned lyric line",
                words = emptyList(),
                singer = com.alananasss.kittytune.ui.player.lyrics.LyricSinger.DEFAULT
            )
        )

        val synced = buildSyncedLyrics(
            soloLines,
            isWordSynced = false,
            isDuetEnabled = false,
            userAlignment = com.alananasss.kittytune.data.local.LyricsAlignment.RIGHT
        )
        val line = synced.lines[0] as KaraokeLine.MainKaraokeLine
        assertEquals(KaraokeAlignment.End, line.alignment)
        assertTrue(line.syllables.size > 1, "Right-aligned line-timed lyrics should split into wrapping syllables")
    }

    @Test
    fun testMusixmatchFallbackPrefersMostFrequentPerformerOverIntroGuest() {
        val tagging = com.alananasss.kittytune.data.network.MxmPerformerTagging(
            completed = true,
            content = listOf(
                com.alananasss.kittytune.data.network.MxmPerformerPart(
                    snippet = "Intro guest",
                    position = 0,
                    performers = listOf(com.alananasss.kittytune.data.network.MxmPerformer("artist", "mxm:artist:2"))
                ),
                com.alananasss.kittytune.data.network.MxmPerformerPart(
                    snippet = "Main verse 1",
                    position = 1,
                    performers = listOf(com.alananasss.kittytune.data.network.MxmPerformer("artist", "mxm:artist:1"))
                ),
                com.alananasss.kittytune.data.network.MxmPerformerPart(
                    snippet = "Main verse 2",
                    position = 2,
                    performers = listOf(com.alananasss.kittytune.data.network.MxmPerformer("artist", "mxm:artist:1"))
                ),
                com.alananasss.kittytune.data.network.MxmPerformerPart(
                    snippet = "Main chorus",
                    position = 3,
                    performers = listOf(com.alananasss.kittytune.data.network.MxmPerformer("artist", "mxm:artist:1"))
                )
            ),
            resources = com.alananasss.kittytune.data.network.MxmPerformerResources(
                artists = listOf(
                    com.alananasss.kittytune.data.network.MxmPerformerArtist(1L, "Lead"),
                    com.alananasss.kittytune.data.network.MxmPerformerArtist(2L, "Guest")
                )
            )
        )

        val fallbackOrder = com.alananasss.kittytune.data.network.resolveMusixmatchPartSingers(
            performerTagging = tagging,
            leadArtistId = 999L,
            leadArtistName = "Other Name"
        )
        assertEquals(
            listOf(
                com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_2,
                com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_1,
                com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_1,
                com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_1
            ),
            fallbackOrder
        )

        val explicitLead = com.alananasss.kittytune.data.network.resolveMusixmatchPartSingers(
            performerTagging = tagging,
            leadArtistId = 2L,
            leadArtistName = "Guest"
        )
        assertEquals(com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_1, explicitLead[0])
        assertEquals(com.alananasss.kittytune.ui.player.lyrics.LyricSinger.SINGER_2, explicitLead[1])
    }

    @Test
    fun testCentralLyricsLocationRespectsLeftCenterAndRight() {
        assertEquals(
            androidx.compose.ui.Alignment.TopStart,
            com.alananasss.kittytune.ui.player.lyrics.centralLyricsBoxAlignment(
                com.alananasss.kittytune.data.local.LyricsAlignment.LEFT
            )
        )
        assertEquals(
            false,
            com.alananasss.kittytune.ui.player.lyrics.centralLyricsUsesReadableWidth(
                com.alananasss.kittytune.data.local.LyricsAlignment.LEFT
            )
        )

        assertEquals(
            androidx.compose.ui.Alignment.TopCenter,
            com.alananasss.kittytune.ui.player.lyrics.centralLyricsBoxAlignment(
                com.alananasss.kittytune.data.local.LyricsAlignment.CENTER
            )
        )
        assertEquals(
            true,
            com.alananasss.kittytune.ui.player.lyrics.centralLyricsUsesReadableWidth(
                com.alananasss.kittytune.data.local.LyricsAlignment.CENTER
            )
        )

        assertEquals(
            androidx.compose.ui.Alignment.TopEnd,
            com.alananasss.kittytune.ui.player.lyrics.centralLyricsBoxAlignment(
                com.alananasss.kittytune.data.local.LyricsAlignment.RIGHT
            )
        )
        assertEquals(
            true,
            com.alananasss.kittytune.ui.player.lyrics.centralLyricsUsesReadableWidth(
                com.alananasss.kittytune.data.local.LyricsAlignment.RIGHT
            )
        )
    }
}


