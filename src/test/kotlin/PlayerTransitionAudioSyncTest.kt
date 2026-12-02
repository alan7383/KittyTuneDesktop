package com.alananasss.kittytune

import com.alananasss.kittytune.audio.AudioEngine
import com.alananasss.kittytune.data.playbackKey
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.media.MediaItem
import com.alananasss.kittytune.media.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Tests verifying that track transitions, stop, and queue actions never leak previous audio
 * or leave the previous track's engine playing while new track metadata is displayed (issue #66).
 */
class PlayerTransitionAudioSyncTest {

    @Test
    fun testAudioEngineStopResetsCurrentUrlAndPosition() {
        val engine = AudioEngine()
        engine.setMediaItem("https://example.com/audio1.mp3", emptyMap(), 15000L)
        assertEquals("https://example.com/audio1.mp3", engine.currentUrl)
        assertEquals(15000L, engine.positionMs)

        engine.stop()

        assertNull("AudioEngine.stop() must reset currentUrl to null", engine.currentUrl)
        assertEquals(0L, engine.positionMs)
        assertEquals(0L, engine.durationMs)
        assertEquals(AudioEngine.State.IDLE, engine.state)
        assertFalse(engine.isPlaying)

        // Calling prepare() after stop() must NOT resurrect or start playback on the old URL
        engine.prepare()
        assertNull(engine.currentUrl)
        assertEquals(AudioEngine.State.IDLE, engine.state)

        engine.release()
    }

    @Test
    fun testPlayerCompatSetMediaItemDirectUrlSetsActiveEngineImmediately() {
        val player = Player()
        val item1 = MediaItem.Builder()
            .setMediaId("1")
            .setUri("https://example.com/track1.mp3")
            .build()

        player.setMediaItem(item1, 5000L)

        // activeEngine must synchronously have the new URL set
        assertEquals("https://example.com/track1.mp3", player.activeEngine.currentUrl)
        assertEquals(5000L, player.activeEngine.positionMs)

        // Stopping the player must reset activeEngine's URL
        player.stop()
        assertNull(player.activeEngine.currentUrl)
        assertFalse(player.isCrossfadingOut)

        player.release()
    }

    @Test
    fun testPlayerCompatSetMediaItemNonDirectUrlStopsActiveEngineSynchronously() {
        val player = Player()
        val directItem = MediaItem.Builder()
            .setMediaId("1")
            .setUri("https://example.com/track1.mp3")
            .build()
        player.setMediaItem(directItem, 0L)
        assertEquals("https://example.com/track1.mp3", player.activeEngine.currentUrl)

        // Now set a placeholder / unresolved item (soundtune://)
        val unresolvedItem = MediaItem.Builder()
            .setMediaId("2")
            .setUri("soundtune://track/2")
            .build()

        player.setMediaItem(unresolvedItem, 0L)

        // activeEngine must be stopped immediately so track 1 does not keep playing while resolving
        assertNull("activeEngine.currentUrl must be cleared while resolving non-direct item", player.activeEngine.currentUrl)
        assertEquals(AudioEngine.State.IDLE, player.activeEngine.state)

        player.release()
    }

    @Test
    fun testCrossfadeToMediaItemReleasesPreviousFadingEngine() {
        val player = Player()
        val item1 = MediaItem.Builder().setMediaId("1").setUri("https://example.com/1.mp3").build()
        val item2 = MediaItem.Builder().setMediaId("2").setUri("https://example.com/2.mp3").build()
        val item3 = MediaItem.Builder().setMediaId("3").setUri("https://example.com/3.mp3").build()

        player.setMediaItem(item1)
        player.crossfadeToMediaItem(item2, 0L, 3000L)
        assertTrue(player.isCrossfadingOut)

        // Initiating another crossfade or track change must stop previous fading engine and not leak
        player.crossfadeToMediaItem(item3, 0L, 3000L)
        assertTrue(player.isCrossfadingOut)

        player.stop()
        assertFalse(player.isCrossfadingOut)
        assertNull(player.activeEngine.currentUrl)

        player.release()
    }

    @Test
    fun testCancelCrossfadeSilencesAndReleasesFadingEngineImmediately() {
        val player = Player()
        val item1 = MediaItem.Builder().setMediaId("1").setUri("https://example.com/1.mp3").build()
        val item2 = MediaItem.Builder().setMediaId("2").setUri("https://example.com/2.mp3").build()

        player.setMediaItem(item1)
        player.crossfadeToMediaItem(item2, 0L, 5000L)
        assertTrue("isCrossfadingOut must be true during active crossfade", player.isCrossfadingOut)

        // Cancel crossfade must synchronously tear down fading deck and clear flag
        player.cancelCrossfade()
        assertFalse("isCrossfadingOut must be reset after cancelCrossfade()", player.isCrossfadingOut)
        assertEquals(player.volume, player.activeEngine.getVolume(), 0.01f)

        player.release()
    }

    @Test
    fun testRapidCrossfadeRequestsDoNotLeaveDanglingEngines() {
        val player = Player()
        for (i in 1..10) {
            val item = MediaItem.Builder().setMediaId(i.toString()).setUri("https://example.com/$i.mp3").build()
            player.crossfadeToMediaItem(item, 0L, 3000L)
        }
        player.cancelCrossfade()
        assertFalse(player.isCrossfadingOut)
        player.release()
    }

    @Test
    fun manualSelectionRetiresBothDecksWhileThePrebufferedStreamIsStillOpening() {
        val player = Player()
        val requestOpened = CountDownLatch(1)
        val nextRequestOpened = CountDownLatch(1)
        val sendResponse = CountDownLatch(1)
        try {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                thread(isDaemon = true) {
                    runCatching {
                        server.accept().use {
                            requestOpened.countDown()
                            server.accept().use {
                                nextRequestOpened.countDown()
                                sendResponse.await(10, TimeUnit.SECONDS)
                            }
                        }
                    }
                }
                val baseUrl = "http://127.0.0.1:${server.localPort}"
                val outgoing = MediaItem.Builder().setMediaId("1").setUri("$baseUrl/outgoing.wav").build()
                val incoming = Track(id = 2, title = "Prebuffered", artworkUrl = null, durationMs = null, user = null, source = "local")
                val item = MediaItem.Builder().setMediaId("2").setTrack(incoming)
                    .setUri("$baseUrl/incoming.wav").build()
                player.setMediaItem(outgoing)
                val oldDeck = player.activeEngine

                player.prebufferTransition(item, incoming)
                assertTrue("The prebuffer should open the stream", requestOpened.await(5, TimeUnit.SECONDS))
                val prebufferDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
                while (!player.isPrebuffered(incoming) && System.nanoTime() < prebufferDeadline) Thread.sleep(5)
                assertTrue(player.isPrebuffered(incoming))
                val selection = MediaItem.Builder().setMediaId("2").setTrack(incoming).build()
                player.crossfadeToMediaItem(selection, 0L, 6000L)
                val mixDeck = player.activeEngine
                assertEquals(item.uri, mixDeck.currentUrl)
                assertEquals(incoming.playbackKey(), player.crossfadePlayback.value?.incomingTrack)

                player.stop()
                assertFalse(player.isCrossfadingOut)
                assertNull(player.crossfadePlayback.value)
                assertNull(oldDeck.currentUrl)
                assertNull(mixDeck.currentUrl)
                assertNotSame("The next track must not wait on the stopped stream's decoder", mixDeck, player.activeEngine)

                val next = MediaItem.Builder().setMediaId("3").setUri("$baseUrl/next.wav").build()
                player.setMediaItem(next)
                player.prepare()
                player.play()
                assertTrue("The next track should open before the interrupted stream responds",
                    nextRequestOpened.await(2, TimeUnit.SECONDS))
                assertEquals(next.uri, player.activeEngine.currentUrl)
                assertEquals(player.volume, player.activeEngine.getVolume(), 0.01f)
                sendResponse.countDown()
            }
        } finally {
            sendResponse.countDown()
            player.release()
        }
    }
}
