package com.alananasss.kittytune.ui.player

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** What happens when the queue runs out with autoplay on, against a SoundCloud that answers from here. */
class AutoplayQueueTest {
    private val asked = CopyOnWriteArrayList<String>()

    /** Title, artist and cover of a song of a station, for a test that looks at them. */
    internal var dress: (Long) -> Triple<String, String, String?> = { Triple("Song $it", "Artist $it", null) }

    internal fun song(id: Long) = Track(id, "Song $id", null, 180_000L, User(id, "Artist $id", null),
        permalinkUrl = "https://soundcloud.com/artist-$id/song-$id")

    /** Station of song n: twelve of its own songs, and song 777 in every one of them, in last place. */
    private fun soundCloud() = OkHttpClient.Builder().addInterceptor { chain ->
        val url = chain.request().url.toString()
        asked += url
        val seed = Regex("track-stations(?::|%3A)(\\d+)").find(url)?.groupValues?.get(1)?.toLong()
        val body = if (seed == null) "{}" else {
            val songs = (1..12).map { seed * 100 + it } + 777L
            """{"playlist":{"urn":"soundcloud:system-playlists:track-stations:$seed","title":"Station"},"tracks":{"collection":[""" +
                songs.joinToString(",") { val (title, artist, cover) = dress(it); """{"urn":"soundcloud:tracks:$it","title":"$title","artwork_url":${cover?.let { c -> "\"$c\"" }},"duration":180000,"full_duration":180000,"_embedded":{"user":{"urn":"soundcloud:users:$it","username":"$artist"}}}""" } + "]}}"
        }
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (seed == null) 404 else 200).message("")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }.build()

    internal fun withQueue(songs: List<Track>, ahead: Boolean = false, check: (PlayerViewModel) -> Unit) {
        val field = RetrofitClient::class.java.getDeclaredField("okHttpClient").apply { isAccessible = true }
        val previous = field.get(RetrofitClient)
        if (System.getenv("KITTYTUNE_TEST_LIVE_SERVICES").isNullOrBlank()) field.set(RetrofitClient, soundCloud())
        val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
        if (ahead) prefs.setAutoplayAheadEnabled(true)
        val store = ViewModelStore()
        try {
            val player = ViewModelProvider.create(store, viewModelFactory { initializer { PlayerViewModel(Application()) } })[PlayerViewModel::class]
            for (name in listOf("_queue", "_originalQueue")) {
                @Suppress("UNCHECKED_CAST")
                (PlayerViewModel::class.java.getDeclaredField(name).apply { isAccessible = true }.get(player) as MutableList<Track>).run { clear(); addAll(songs) }
            }
            check(player)
        } finally {
            store.clear(); field.set(RetrofitClient, previous)
            if (ahead) prefs.setAutoplayAheadEnabled(false)
        }
    }

    internal fun await(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 12_000
        while (!done()) { check(System.currentTimeMillis() < end) { "never: $what" }; Thread.sleep(50) }
    }
    private fun PlayerViewModel.ids() = queue.map { it.id }

    @Test(timeout = 40_000) fun theQueueGoesOnWithSoundCloudStationsWhenItRunsOut() = withQueue(listOf(song(1), song(2), song(3))) { player ->
        player.skipToQueueItem(0)
        Thread.sleep(2_500)
        assertEquals("until then the queue is what was picked", listOf(1L, 2L, 3L), player.ids())
        player.currentQueueIndex = 2
        player.currentTrack = player.queue[2]
        player.playNext(manual = false, isCrossfade = false)
        await("the next song") { player.currentQueueIndex == 3 }
        println("AUTOPLAY end ${player.ids()}")
        assertEquals("the song every station has comes first", 777L, player.queue[3].id)
        for (seed in 1..3) assertTrue("nothing from song $seed", player.queue.any { it.id == seed * 100L + 1 })
    }

    @Test(timeout = 40_000) fun similarSongsWaitAfterTheQueueAndStayOutOfTheListenersWay() = withQueue(ahead = true, songs = listOf(song(1), song(2), song(3))) { player ->
        player.skipToQueueItem(0)
        await("songs ahead") { player.queue.size > 3 }
        println("AUTOPLAY ahead ${player.ids()}")
        assertEquals(listOf(1L, 2L, 3L, 777L), player.ids().take(4))
        assertEquals(AutoplayStation.AHEAD_REFILL, player.queue.size - 1)

        player.addToQueue(listOf(song(50)))
        assertEquals("added after what was picked", listOf(1L, 2L, 3L, 50L, 777L), player.ids().take(5))

        player.toggleRepeatMode()
        assertEquals("the whole queue repeats: only what was picked", listOf(1L, 2L, 3L, 50L), player.ids())
        Thread.sleep(1_800)
        assertEquals(4, player.queue.size)
        player.toggleRepeatMode(); player.toggleRepeatMode()
        await("songs ahead again") { player.queue.size > 4 }

        player.toggleShuffle()
        assertEquals("only what was picked is shuffled", setOf(1L, 2L, 3L, 50L), player.ids().toSet())
        player.toggleShuffle()
        await("songs ahead after a shuffle") { player.queue.size > 4 }

        player.setAutoplayAhead(false)
        assertEquals(setOf(1L, 2L, 3L, 50L), player.ids().toSet())
        player.setAutoplayAhead(true)
        await("songs ahead once back on") { player.queue.size > 4 }
        player.playPlaylist(listOf(song(8), song(9)), 0, null)
        await("a new queue with its own songs") { player.queue.size > 2 && player.queue[0].id == 8L }
        assertTrue("nothing of the queue before", player.ids().none { it / 100 in 1..3 })
    }

    @Test(timeout = 40_000) fun theSongsAddedPlayFromAStationThatCanBeOpened() = withQueue(ahead = true, songs = listOf(song(1), song(2))) { player ->
        for (picked in listOf(null, PlaybackContext("My playlist", "42"))) {
            player.playPlaylist(listOf(song(1), song(2)), 1, picked)
            await("songs ahead") { player.queue.size > 2 }
            assertEquals(picked, player.uiCurrentContext)
            player.skipToQueueItem(2)
            println("AUTOPLAY context ${player.uiCurrentContext}")
            assertEquals("station:2", player.uiCurrentContext?.navigationId)
            assertTrue(player.canNavigateToContext())
            player.navigateToContext()
            assertEquals("station:2", player.navigateToPlaylistId)
            player.onNavigationHandled()
            player.skipToQueueItem(3)
            assertEquals("station:2", player.uiCurrentContext?.navigationId)
            player.skipToQueueItem(0)
            assertEquals("back among the picked songs", picked, player.uiCurrentContext)
        }
    }
}
