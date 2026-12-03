package com.alananasss.kittytune.data.yearlyplayback

import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.yearlyplayback.NativeRiveBridge
import com.alananasss.kittytune.ui.yearlyplayback.WrappedDisplayMode
import com.alananasss.kittytune.ui.yearlyplayback.YearlyPlaybackViewModel
import com.alananasss.kittytune.ui.yearlyplayback.buildWrappedPosterSummary
import com.google.gson.JsonParser
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YearlyPlaybackTest {

    @Test
    fun parse2026FanPayloadExtractsTimelineAssetsAndActions() {
        val json = JsonParser.parseString(
            """
            {
              "data": {
                "yearlyFanPlayback2026": {
                  "assets": [
                    { "assetId": "ysc2026.riv", "url": "https://cdn.example/ysc2026.riv?token=1" },
                    { "assetId": "imgTrack1", "url": "https://i1.sndcdn.com/artworks-1-{size}.jpg" },
                    { "assetId": "imgArtist1", "url": "https://i1.sndcdn.com/avatars-1-{size}.jpg" }
                  ],
                  "backgroundTracks": [
                    {
                      "backgroundTrackId": "bg_1",
                      "track": {
                        "__typename": "Track",
                        "urn": "soundcloud:tracks:987654321",
                        "title": "Midnight Synth",
                        "fullDuration": 215000,
                        "snipDuration": 30000,
                        "waveformUrl": "https://wave.sndcdn.com/test.json",
                        "artworkUrlTemplate": "https://i1.sndcdn.com/artworks-bg-{size}.jpg",
                        "permalinkUrl": "https://soundcloud.com/artist/midnight-synth",
                        "user": {
                          "urn": "soundcloud:users:112233",
                          "name": "Nova Pulse",
                          "username": "novapulse",
                          "avatarUrl": "https://i1.sndcdn.com/avatars-u-{size}.jpg"
                        }
                      }
                    }
                  ],
                  "timeline": [
                    {
                      "__typename": "ArtboardItem",
                      "artboardId": "intro",
                      "backgroundTrackId": "bg_1",
                      "durationMs": 6000,
                      "textRuns": [],
                      "actions": []
                    },
                    {
                      "__typename": "ArtboardItem",
                      "artboardId": "topTracks",
                      "backgroundTrackId": "bg_1",
                      "durationMs": 9000,
                      "shareUrn": "soundcloud:system-playlists:your-playback:112233:2026",
                      "textRuns": [
                        { "key": "track1", "value": "Midnight Synth" },
                        { "key": "artist1", "value": "Nova Pulse" }
                      ],
                      "actions": [
                        {
                          "__typename": "DeeplinkAction",
                          "trigger": "openTrack",
                          "deeplink": "soundcloud://tracks/987654321"
                        }
                      ]
                    },
                    {
                      "__typename": "ArtboardItem",
                      "artboardId": "personalPlaylist",
                      "durationMs": 10000,
                      "textRuns": [
                        { "key": "title", "value": "Your 2026 Playback" }
                      ],
                      "actions": [
                        {
                          "__typename": "TogglePlaylistLikeAction",
                          "trigger": "savePlaylist",
                          "playlistUrn": "soundcloud:playlists:555666",
                          "stateBinding": "isPlaylistSaved"
                        }
                      ]
                    },
                    {
                      "__typename": "SavePlaylistItem",
                      "backgroundTrackId": "bg_1",
                      "durationMs": 8000,
                      "artworkUrl": null,
                      "text": "Save your playlist",
                      "activeTitle": "Save to Library",
                      "inactiveTitle": "Saved in Library",
                      "urn": "soundcloud:playlists:555666"
                    },
                    {
                      "__typename": "OpenInsightsItem",
                      "durationMs": 8000,
                      "title": "That's a wrap",
                      "text": "Explore your full SoundCloud stats"
                    }
                  ]
                }
              }
            }
            """.trimIndent(),
        ).asJsonObject

        val data = YearlyPlaybackRepository.parseSoundCloudResponse(
            json = json,
            target = YearlyPlaybackTarget.FAN,
            requestedYear = 2026,
            isLikedCheck = { id -> id == 555666L },
        )
        assertNotNull(data)
        data!!

        assertEquals("https://cdn.example/ysc2026.riv?token=1", data.riveAssetUrl)
        assertEquals(2, data.imageAssets.size)
        assertEquals("https://i1.sndcdn.com/artworks-1-t500x500.jpg", data.imageAssets[0].sizedUrl())

        assertEquals(5, data.blocks.size)
        val intro = data.blocks[0] as Block.ArtBoard
        assertEquals("intro", intro.artboardId)
        assertEquals(987654321L, intro.backgroundTrack?.numericId)

        val topTracks = data.blocks[1] as Block.ArtBoard
        assertEquals("Midnight Synth", topTracks.text("track1"))
        assertEquals(1, topTracks.actions.size)
        assertTrue(topTracks.actions[0] is ArtboardAction.Deeplink)

        val personal = data.blocks[2] as Block.ArtBoard
        val toggle = personal.actions.single() as ArtboardAction.TogglePlaylistLike
        assertEquals("soundcloud:playlists:555666", toggle.playlistUrn)

        val saveBlock = data.blocks[3] as Block.SavePlaylist
        assertTrue(saveBlock.isLiked)
        assertEquals("https://i1.sndcdn.com/artworks-bg-{size}.jpg", saveBlock.playlistArtwork)

        val insights = data.blocks[4] as Block.OpenInsights
        assertEquals("FinalSlide", insights.artboardId)
        assertEquals("That's a wrap", insights.title)

        val domainTrack = topTracks.backgroundTrack!!.toDomainTrack()
        assertEquals(987654321L, domainTrack.id)
        assertEquals("Midnight Synth", domainTrack.title)
        assertEquals("Nova Pulse", domainTrack.user?.username)
        assertEquals(112233L, domainTrack.user?.id)
        assertEquals("https://i1.sndcdn.com/artworks-bg-t500x500.jpg", domainTrack.artworkUrl)
    }

    @Test
    fun parse2026CreatorAnd2025TargetsSelectCorrectFieldsAndHandleNulls() {
        val creatorJson = JsonParser.parseString(
            """
            {
              "data": {
                "yearlyCreatorPlayback2026": {
                  "assets": [],
                  "backgroundTracks": [],
                  "timeline": [
                    {
                      "__typename": "ArtboardItem",
                      "artboardId": "creatorIntro",
                      "durationMs": 7000,
                      "textRuns": [ { "key": "plays", "value": "420K" } ]
                    }
                  ]
                }
              }
            }
            """.trimIndent(),
        ).asJsonObject

        val creatorData = YearlyPlaybackRepository.parseSoundCloudResponse(
            json = creatorJson,
            target = YearlyPlaybackTarget.CREATOR,
            requestedYear = 2026,
        )
        assertNotNull(creatorData)
        assertEquals(1, creatorData!!.blocks.size)
        assertEquals("creatorIntro", creatorData.blocks[0].artboardId)

        val legacy2025Json = JsonParser.parseString(
            """
            {
              "data": {
                "yearlyFanPlayback2025": {
                  "assets": [],
                  "backgroundTracks": [],
                  "timeline": [
                    {
                      "__typename": "ArtboardItem",
                      "artboardId": "FansIntro",
                      "durationMs": 6000,
                      "textRuns": []
                    }
                  ]
                }
              }
            }
            """.trimIndent(),
        ).asJsonObject

        val data2025 = YearlyPlaybackRepository.parseSoundCloudResponse(
            json = legacy2025Json,
            target = YearlyPlaybackTarget.FAN,
            requestedYear = 2025,
        )
        assertNotNull(data2025)
        assertEquals("FansIntro", data2025!!.blocks.single().artboardId)

        val nullPayload = JsonParser.parseString("""{"data":{"yearlyFanPlayback2026":null}}""").asJsonObject
        val emptyResult = YearlyPlaybackRepository.parseSoundCloudResponse(
            json = nullPayload,
            target = YearlyPlaybackTarget.FAN,
            requestedYear = 2026,
        )
        assertNotNull(emptyResult)
        assertTrue(emptyResult!!.blocks.isEmpty())

        val missingData = JsonParser.parseString("""{}""").asJsonObject
        assertNull(
            YearlyPlaybackRepository.parseSoundCloudResponse(
                json = missingData,
                target = YearlyPlaybackTarget.FAN,
                requestedYear = 2026,
            ),
        )
    }

    @Test
    fun extractPlaylistIdParsesNumericAndSystemUrns() {
        assertEquals(19302941L, YearlyPlaybackRepository.extractPlaylistId("soundcloud:playlists:19302941"))
        val sysId = YearlyPlaybackRepository.extractPlaylistId("soundcloud:system-playlists:your-playback:42:2026")
        assertTrue(sysId > 0L)
        assertEquals(
            sysId,
            YearlyPlaybackRepository.extractPlaylistId("soundcloud:system-playlists:your-playback:42:2026"),
        )
    }

    @Test
    fun buildPosterSummaryCombinesSummaryAndSlideHighlights() {
        val blocks = listOf(
            Block.ArtBoard(
                artboardId = "totalPlays",
                durationMs = 7000,
                index = 0,
                textRuns = listOf(
                    ArtBoardTextRun("plays", "3,412"),
                    ArtBoardTextRun("hours", "198"),
                ),
            ),
            Block.ArtBoard(
                artboardId = "summary",
                durationMs = 10000,
                index = 1,
                shareUrn = "https://soundcloud.com/discover/sets/your-playback:100:2026",
                textRuns = listOf(
                    ArtBoardTextRun("topTrackTrack1", "Aurora Drift"),
                    ArtBoardTextRun("topTrackArtist1", "Kitsune"),
                    ArtBoardTextRun("topArtistTrack1", "Kitsune"),
                    ArtBoardTextRun("topArtistArtist1", "1,420 min"),
                    ArtBoardTextRun("genre1", "Electronic"),
                    ArtBoardTextRun("mood1", "Euphoric"),
                ),
            ),
        )

        val poster = buildWrappedPosterSummary(
            year = 2026,
            target = YearlyPlaybackTarget.FAN,
            blocks = blocks,
            imageAssets = mapOf(
                "imgTrack1" to "https://i1.sndcdn.com/artworks-top1-t500x500.jpg",
                "imgArtist1" to "https://i1.sndcdn.com/avatars-top1-t500x500.jpg",
            ),
            currentUser = User(100L, "Alan", null),
            activeBlock = blocks[1],
        )

        assertEquals("Alan", poster.username)
        assertEquals("3,412", poster.headlinePlays)
        assertEquals("198", poster.headlineHours)
        assertEquals(listOf("Aurora Drift" to "Kitsune"), poster.topTracks)
        assertEquals(listOf("Kitsune" to "1,420 min"), poster.topArtists)
        assertEquals(listOf("Electronic"), poster.genres)
        assertEquals(listOf("Euphoric"), poster.moods)
        assertFalse(poster.shareCaption.isBlank())
    }

    @Test
    fun wrappedLocalizationKeysExistAndAreNonEmptyAcrossAllLocales() {
        val locales = listOf("en", "fr", "de", "hu", "pt-BR", "ru", "tr", "vi")
        val i18nDir = File("src/main/resources/i18n")
        assertTrue("Expected i18n directory at ${i18nDir.absolutePath}", i18nDir.isDirectory)

        val dbf = DocumentBuilderFactory.newInstance()
        val parsedByLocale = locales.associateWith { locale ->
            val file = File(i18nDir, "strings-$locale.xml")
            assertTrue("Missing locale file ${file.path}", file.exists())
            val doc = dbf.newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            buildMap<String, String> {
                for (i in 0 until nodes.length) {
                    val item = nodes.item(i)
                    val name = item.attributes?.getNamedItem("name")?.nodeValue ?: continue
                    put(name, item.textContent ?: "")
                }
            }
        }

        val referenceWrappedKeys = parsedByLocale.getValue("en").keys.filter {
            it.startsWith("yearly_playback_") || it.startsWith("discord_rpc_browsing_wrapped")
        }
        assertTrue("Expected Wrapped localization keys in strings-en.xml", referenceWrappedKeys.size >= 70)

        locales.forEach { locale ->
            val entries = parsedByLocale.getValue(locale)
            referenceWrappedKeys.forEach { key ->
                val text = entries[key]
                assertNotNull("Missing '$key' in strings-$locale.xml", text)
                assertTrue("Blank '$key' in strings-$locale.xml", !text.isNullOrBlank())
            }
        }
    }

    @Test
    fun nativeRiveBridgeLoadsBundledSharedLibraryOnDesktop() {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if (os.contains("win") || os.contains("linux") || os.contains("mac")) {
            assertTrue("Expected bundled native Rive library to load cleanly on $os", NativeRiveBridge.ensureLoaded())
        }
    }

    @Test
    fun storyToBentoAndBackPreservesExactSecondSlideAndRemainingProgress() {
        var fakeNowMs = 1_000L
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val vm = YearlyPlaybackViewModel(
            audioEnabled = false,
            observeLikedPlaylists = false,
            scopeOverride = testScope,
            monoMillisClock = { fakeNowMs },
        )
        try {
            val data = YearlyPlaybackData(
                blocks = listOf(
                    Block.ArtBoard(artboardId = "intro", durationMs = 6000, index = 0),
                    Block.ArtBoard(artboardId = "topTracks", durationMs = 8000, index = 1),
                    Block.ArtBoard(artboardId = "topArtists", durationMs = 7000, index = 2),
                ),
            )
            vm.applyLoadedDataForTest(data)
            assertEquals(0, vm.currentIndex.value)
            assertTrue(vm.slideTiming.value.isRunning)

            // Move to 2nd slide and let 40% (3200 ms of 8000 ms) elapse.
            vm.nextBlock()
            assertEquals(1, vm.currentIndex.value)
            val genAtSlide2 = vm.slideGeneration.value
            assertEquals(0f, vm.slideTiming.value.initialProgress, 0.0001f)
            assertEquals(8000L, vm.slideTiming.value.remainingMs)

            fakeNowMs += 3200L
            vm.setDisplayMode(WrappedDisplayMode.BENTO)
            assertEquals(WrappedDisplayMode.BENTO, vm.displayMode.value)
            assertFalse(vm.slideTiming.value.isRunning)
            assertEquals(0.4f, vm.slideTiming.value.initialProgress, 0.001f)
            assertEquals(4800L, vm.slideTiming.value.remainingMs)

            // Lingering 25 seconds in Bento must NOT advance slides or reset elapsed fraction.
            fakeNowMs += 25_000L
            assertEquals(1, vm.currentIndex.value)

            vm.setDisplayMode(WrappedDisplayMode.STORY)
            assertEquals(WrappedDisplayMode.STORY, vm.displayMode.value)
            assertEquals(1, vm.currentIndex.value)
            assertEquals(genAtSlide2, vm.slideTiming.value.generation)
            assertFalse(vm.slideTiming.value.resetRiveTimeline)
            assertTrue(vm.slideTiming.value.isRunning)
            assertEquals(0.4f, vm.slideTiming.value.initialProgress, 0.001f)
            assertEquals(4800L, vm.slideTiming.value.remainingMs)
        } finally {
            vm.stop(restoreMainIfPaused = false)
            testScope.cancel()
        }
    }

    @Test
    fun jumpToSlideFromBentoRestartsSameSlideAndUnpauses() {
        var fakeNowMs = 5_000L
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val vm = YearlyPlaybackViewModel(
            audioEnabled = false,
            observeLikedPlaylists = false,
            scopeOverride = testScope,
            monoMillisClock = { fakeNowMs },
        )
        try {
            vm.applyLoadedDataForTest(
                YearlyPlaybackData(
                    blocks = listOf(
                        Block.ArtBoard(artboardId = "intro", durationMs = 6000, index = 0),
                        Block.ArtBoard(artboardId = "topTracks", durationMs = 8000, index = 1),
                    ),
                ),
            )
            vm.selectBlock(1)
            val genBefore = vm.slideGeneration.value

            fakeNowMs += 3000L
            vm.pausePlayback()
            assertTrue(vm.isPaused.value)
            assertEquals(5000L, vm.slideTiming.value.remainingMs)

            // Switching Bento -> Story without choosing a card keeps pause & exact position.
            vm.setDisplayMode(WrappedDisplayMode.BENTO)
            vm.setDisplayMode(WrappedDisplayMode.STORY)
            assertTrue(vm.isPaused.value)
            assertEquals(genBefore, vm.slideGeneration.value)
            assertEquals(0.375f, vm.slideTiming.value.initialProgress, 0.001f)

            // Tapping the same 2nd slide card from Bento must unpause & restart at 0% + new generation.
            vm.setDisplayMode(WrappedDisplayMode.BENTO)
            vm.jumpToSlideFromBento(1)
            assertEquals(WrappedDisplayMode.STORY, vm.displayMode.value)
            assertFalse(vm.isPaused.value)
            assertEquals(1, vm.currentIndex.value)
            assertEquals(genBefore + 1, vm.slideGeneration.value)
            assertTrue(vm.slideTiming.value.resetRiveTimeline)
            assertTrue(vm.slideTiming.value.isRunning)
            assertEquals(0f, vm.slideTiming.value.initialProgress, 0.0001f)
            assertEquals(8000L, vm.slideTiming.value.remainingMs)
        } finally {
            vm.stop(restoreMainIfPaused = false)
            testScope.cancel()
        }
    }

    @Test
    fun stageReadinessGatesTimerAcrossFastStoryBentoRoundTrip() {
        var fakeNowMs = 10_000L
        val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val vm = YearlyPlaybackViewModel(
            audioEnabled = false,
            observeLikedPlaylists = false,
            scopeOverride = testScope,
            monoMillisClock = { fakeNowMs },
        )
        try {
            vm.applyLoadedDataForTest(
                data = YearlyPlaybackData(
                    blocks = listOf(
                        Block.ArtBoard(artboardId = "intro", durationMs = 6000, index = 0),
                        Block.ArtBoard(artboardId = "topTracks", durationMs = 8000, index = 1),
                    ),
                ),
                preloadedRivBytes = byteArrayOf(1, 2, 3, 4),
            )
            // Initial Rive frame hasn't arrived yet: timer must hold at 0%.
            vm.setStageReady(false)
            assertFalse(vm.slideTiming.value.isRunning)
            assertEquals(0f, vm.slideTiming.value.initialProgress, 0.0001f)

            // Fast Story -> Bento -> Story before GL initializes must still wait for stage ready.
            fakeNowMs += 500L
            vm.setDisplayMode(WrappedDisplayMode.BENTO)
            vm.setDisplayMode(WrappedDisplayMode.STORY)
            assertFalse(vm.slideTiming.value.isRunning)

            vm.setStageReady(true)
            assertTrue(vm.slideTiming.value.isRunning)
            assertEquals(0f, vm.slideTiming.value.initialProgress, 0.0001f)
            assertEquals(6000L, vm.slideTiming.value.remainingMs)
        } finally {
            vm.stop(restoreMainIfPaused = false)
            testScope.cancel()
        }
    }
}
