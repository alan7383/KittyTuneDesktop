package com.alananasss.kittytune.data.sharing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareLinksTest {
    private val track = ShareLinks.Shareable(ShareLinks.Kind.TRACK, 2448376146, "https://soundcloud.com/djhustemanemothafucka/scelle-mix", ownerId = 42)

    @Test
    fun buildsTheLinkTheOfficialAppCopies() {
        val built = ShareLinks.build(track, myUserId = 7, withSharingId = true)
        val si = assertNotNull(built.sharingId).let { built.sharingId!! }
        assertEquals(32, si.length)
        assertEquals("https://soundcloud.com/djhustemanemothafucka/scelle-mix?ref=clipboard&p=a&c=0&si=$si", built.longUrl)
    }

    @Test
    fun marksTheOwnerAndLeavesTheSharingIdOutWhenAsked() {
        val built = ShareLinks.build(track, myUserId = 42, withSharingId = false)
        assertNull(built.sharingId)
        assertEquals("https://soundcloud.com/djhustemanemothafucka/scelle-mix?ref=clipboard&p=a&c=1", built.longUrl)
    }

    @Test
    fun privateItemsKeepTheirSecretTokenAsAPathSegment() {
        val private = track.copy(secretToken = "s-AbCdEf123")
        assertEquals("https://soundcloud.com/djhustemanemothafucka/scelle-mix/s-AbCdEf123", ShareLinks.plain(private))
        assertTrue(ShareLinks.build(private, 7, false).longUrl.startsWith("https://soundcloud.com/djhustemanemothafucka/scelle-mix/s-AbCdEf123?ref="))
        // Already in the url: not added twice.
        val already = private.copy(webUrl = "https://soundcloud.com/a/b/s-AbCdEf123")
        assertEquals("https://soundcloud.com/a/b/s-AbCdEf123", ShareLinks.plain(already))
    }

    @Test
    fun readsTheSharingIdAndOwnerFlagOfAnOpenedLink() {
        val opened = "https://soundcloud.com/djhustemanemothafucka/scelle-mix?ref=clipboard&p=i&c=1&si=AA49897D65364E4CBDB90C05D2450BDF&utm_source=clipboard"
        assertEquals("AA49897D65364E4CBDB90C05D2450BDF", ShareLinks.sharingIdOf(opened))
        assertTrue(ShareLinks.sharedByOwner(opened))
        assertNull(ShareLinks.sharingIdOf("https://soundcloud.com/a/b"))
        assertNull(ShareLinks.sharingIdOf("https://soundcloud.com/a/b?si=<script>"))
    }

    @Test
    fun knowsShortAndSoundCloudLinks() {
        assertTrue(ShareLinks.isShortLink("https://on.soundcloud.com/7mENIiOsOsywBqI9Vi"))
        assertTrue(ShareLinks.isShortLink("on.soundcloud.com/7mENIiOsOsywBqI9Vi"))
        assertTrue(ShareLinks.isShortLink("https://soundcloud.app.goo.gl/abc"))
        assertFalse(ShareLinks.isShortLink("https://soundcloud.com/a/b"))
        assertTrue(ShareLinks.isSoundCloudLink("https://m.soundcloud.com/a/b"))
        assertTrue(ShareLinks.isSoundCloudLink("soundcloud://sounds:123"))
        assertFalse(ShareLinks.isSoundCloudLink("C:\\Music\\song.mp3"))
        assertFalse(ShareLinks.isSoundCloudLink("https://evilsoundcloud.com/a"))
    }

    @Test
    fun turnsTheAppsOwnUrisIntoUrns() {
        assertEquals("soundcloud:tracks:123", ShareLinks.appUriToUrn("soundcloud://sounds:123"))
        assertEquals("soundcloud:tracks:123", ShareLinks.appUriToUrn("soundcloud://tracks/123"))
        assertEquals("soundcloud:playlists:5", ShareLinks.appUriToUrn("soundcloud:playlists:5"))
        assertEquals("soundcloud:users:9", ShareLinks.appUriToUrn("soundcloud://users:9?x=1"))
        assertNull(ShareLinks.appUriToUrn("soundcloud://musicapi/auth"))
        assertNull(ShareLinks.appUriToUrn("https://soundcloud.com/a"))
    }
}
