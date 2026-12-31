package com.alananasss.kittytune.data.sync

import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.SessionManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.data.local.LocalTrack
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What the reporter of issue 223 was left with once paired: playlists that stay behind, and a pairing lost with the session. */
class PairedDevicesEndToEndTest {
    private val id = -1_790_000_000_123L
    private val song = 8_800_000_000_001L

    @Before fun pair() {
        AppDatabase.init()
        SyncLog.endAccountSession()
        SyncLog.beginPairedSession()
        SyncPeers.remember(KnownDevice(deviceId = "phone", deviceName = "Phone", secret = "s", host = "127.0.0.1", port = 1))
    }

    @After fun clean() = runBlocking {
        SyncLog.endAccountSession()
        TokenManager.logout()
        AppDatabase.downloadDao.run { deletePlaylist(id); deletePlaylistRefs(id); deleteTrack(song) }
    }

    private fun endSession() = SessionManager::class.java.getDeclaredMethod("endSession", String::class.java)
        .run { isAccessible = true; invoke(SessionManager, "test") }

    @Test fun aPlaylistMadeHereReachesThePhone() = runBlocking {
        TokenManager.setGuestMode(true)
        val dao = AppDatabase.downloadDao
        dao.insertPlaylist(LocalPlaylist(id, "Road trip", "Me", "", 1, isUserCreated = true))
        dao.addMembers(id, listOf(LocalTrack(song, "Night", "A", "", 1000, "", "", source = "youtube")), 5_000)

        val sent = SyncService.respondTo(SyncExchange("phone", "Phone", emptyMap(), emptyList())).events
        val payloads = sent.joinToString { it.payload }
        assertTrue("the playlist is sent", "Road trip" in payloads)
        assertTrue("with its songs", "Night" in payloads)
    }

    private val ids get() = runBlocking { AppDatabase.downloadDao.getTracksForPlaylistSync(id).map { it.id } }

    private suspend fun fromPhone(seq: Long, payload: PlaylistPayload) = SyncService.respondTo(
        SyncExchange("phone", "Phone", emptyMap(), listOf(SyncEvent("phone", seq, seq, SyncKinds.PLAYLIST, com.google.gson.Gson().toJson(payload)))))

    private suspend fun until(what: String, check: suspend () -> Boolean) {
        repeat(100) { if (check()) return; kotlinx.coroutines.delay(50) }
        throw AssertionError(what)
    }

    @Test fun aPlaylistMadeOnThePhoneIsKeptHereAndEditedLikeAnyOther() = runBlocking {
        TokenManager.setGuestMode(true)
        val dao = AppDatabase.downloadDao
        fun song(n: Long, at: Long) = SyncedSong(id = song + n, addedAt = at, atMs = at, title = "S$n", artist = "A", source = "youtube")
        fromPhone(1, PlaylistPayload(playlistId = id, atMs = 10, title = "Phone mix", createdAt = 10, songs = listOf(song(1, 30), song(2, 20))))
        assertEquals("Phone mix", dao.getPlaylist(id)?.title)
        assertEquals(2, dao.getPlaylist(id)?.trackCount)
        assertEquals("in the phone's order", listOf(song + 2, song + 1), ids)

        fun sent() = SyncLog.ofKind(SyncKinds.PLAYLIST).filter { it.deviceId == SyncLog.deviceId }.joinToString { it.payload }
        val removal = DownloadManager.removeTrackFromPlaylist(id, song + 1)
        removal.job.join()
        assertTrue("the removal is told to the phone", "\"present\":false" in sent())
        DownloadManager.undoTrackRemoval(removal, com.alananasss.kittytune.domain.Track(id = song + 1, title = "S1", source = "youtube", artworkUrl = null, durationMs = 1, user = null))
        until("the undo is told too") { "\"present\":true" in sent() }
        SyncApply.replayPlaylists()
        assertTrue(song + 1 in ids)

        DownloadManager.deletePlaylist(id)
        until("the deletion is told") { "\"deleted\":true" in sent() }
        SyncApply.replayPlaylists()
        until("and it does not come back") { dao.getPlaylist(id) == null }
        dao.deleteTrack(song + 1); dao.deleteTrack(song + 2)
    }

    @Test fun theSettingKeepsPlaylistsOnThisDevice() = runBlocking {
        TokenManager.setGuestMode(true)
        val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
        AppDatabase.downloadDao.insertPlaylist(LocalPlaylist(id, "Private", "Me", "", 0, isUserCreated = true))
        prefs.setSyncPlaylistsEnabled(false)
        try {
            val reply = fromPhone(1, PlaylistPayload(playlistId = id - 1, atMs = 10, title = "Phone mix"))
            assertTrue(reply.events.none { it.kind == SyncKinds.PLAYLIST })
            assertEquals(null, AppDatabase.downloadDao.getPlaylist(id - 1))
        } finally { prefs.setSyncPlaylistsEnabled(true) }
        SyncApply.replayPlaylists()
        assertEquals("turned back on, what waited arrives", "Phone mix", AppDatabase.downloadDao.getPlaylist(id - 1)?.title)
        AppDatabase.downloadDao.deletePlaylist(id - 1)
    }

    @Test fun aSessionThatEndsByItselfKeepsThePairing() {
        TokenManager.replaceSession("token", null, 3600, null)
        TokenManager.rememberActiveAccount(42, "me", null)
        val device = SyncLog.deviceId
        endSession()
        assertTrue("nothing is exchanged while signed out", SyncLog.sessionPaused)
        assertNotNull("the phone is still known", SyncPeers.find("phone"))

        TokenManager.replaceSession("token2", null, 3600, null)
        TokenManager.rememberActiveAccount(42, "me", null)
        assertFalse(SyncLog.sessionPaused)
        assertEquals(device, SyncLog.deviceId)
        assertNotNull(SyncPeers.find("phone"))
    }

    @Test fun anotherAccountDoesNotInheritThePairing() {
        TokenManager.replaceSession("token", null, 3600, null)
        TokenManager.rememberActiveAccount(42, "me", null)
        endSession()
        TokenManager.replaceSession("token2", null, 3600, null)
        TokenManager.rememberActiveAccount(43, "someone else", null)
        assertTrue(SyncPeers.isEmpty())
        assertTrue(SyncLog.sessionPaused)
    }

    @Test fun signingOutOnPurposeStillForgetsThePhone() {
        TokenManager.replaceSession("token", null, 3600, null)
        TokenManager.rememberActiveAccount(42, "me", null)
        TokenManager.logout()
        assertTrue(SyncPeers.isEmpty())
    }
}
