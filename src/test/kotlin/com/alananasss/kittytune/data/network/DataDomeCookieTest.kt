package com.alananasss.kittytune.data.network

import com.alananasss.kittytune.data.DownloadManager
import com.google.gson.JsonParser
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SoundCloud blocks mobile writes that carry a datadome cookie another host earned. */
class DataDomeCookieTest {
    private val mobile = "https://api-mobile.soundcloud.com/playlists".toHttpUrl()
    private val v2 = "https://api-v2.soundcloud.com/me".toHttpUrl()

    @After
    fun clear() = CookieStore.clear()

    private fun datadome(value: String) =
        Cookie.Builder().name("datadome").value(value).domain("soundcloud.com").path("/")
            .expiresAt(System.currentTimeMillis() + 3_600_000).secure().build()

    @Test
    fun eachHostGetsBackOnlyTheDatadomeCookieItWasGiven() {
        CookieStore.clear()
        CookieStore.saveFromResponse(v2, listOf(datadome("from-v2")))
        assertTrue(CookieStore.loadForRequest(mobile).none { it.name == "datadome" })
        CookieStore.saveFromResponse(mobile, listOf(datadome("from-mobile")))
        assertEquals(listOf("from-mobile"), CookieStore.loadForRequest(mobile).filter { it.name == "datadome" }.map { it.value })
        assertEquals(listOf("from-v2"), CookieStore.loadForRequest(v2).filter { it.name == "datadome" }.map { it.value })
    }

    @Test
    fun ordinaryCookiesAreStillSharedAcrossSubdomains() {
        CookieStore.clear()
        val session = Cookie.Builder().name("sc_anonymous_id").value("x").domain("soundcloud.com").path("/")
            .expiresAt(System.currentTimeMillis() + 3_600_000).build()
        CookieStore.saveFromResponse(v2, listOf(session))
        assertEquals(listOf("x"), CookieStore.loadForRequest(mobile).map { it.value })
    }

    @Test
    fun droppingAHostsDatadomeCookieLeavesTheOthers() {
        CookieStore.clear()
        CookieStore.saveFromResponse(v2, listOf(datadome("from-v2")))
        CookieStore.saveFromResponse(mobile, listOf(datadome("from-mobile")))
        CookieStore.dropDataDome("api-mobile.soundcloud.com")
        assertTrue(CookieStore.loadForRequest(mobile).none { it.name == "datadome" })
        assertEquals(1, CookieStore.loadForRequest(v2).count { it.name == "datadome" })
    }

    @Test
    fun recognisesTheCaptchaAnswer() {
        assertTrue(RetrofitClient.isDataDomeBody("""{"url":"https://geo.captcha-delivery.com/interstitial/?initialCid=x"}"""))
        assertFalse(RetrofitClient.isDataDomeBody("""{"errors":[{"error_message":"forbidden"}]}"""))
    }

    @Test
    fun readsTheIdOfTheCreatedPlaylist() {
        val body = JsonParser.parseString("""{"playlist":{"urn":"soundcloud:playlists:2347694196","title":"t"},"tracks":{"collection":[]}}""")
        assertEquals(2347694196L, DownloadManager.createdPlaylistId(body))
        assertNull(DownloadManager.createdPlaylistId(JsonParser.parseString("""{"tracks":{}}""")))
    }
}
