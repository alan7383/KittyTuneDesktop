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
    fun readsTheCookieAndItsLifetimeFromTheSdkReply() {
        val issued = DataDomeCookie.parseSdkResponse(
            """{"status":200,"cookie":"datadome=abc~def_123; Max-Age=31536000; Domain=.soundcloud.com; Path=/; Secure; SameSite=Lax"}"""
        )
        assertEquals("abc~def_123", issued?.value)
        assertEquals(31_536_000L, issued?.maxAgeSeconds)
        // a bare value is accepted too, as the SDK's own setCookie() prefixes datadome= when missing
        assertEquals("rawvalue", DataDomeCookie.parseIssuedCookie("rawvalue")?.value)
        assertEquals(null, DataDomeCookie.parseIssuedCookie("datadome=; Max-Age=10"))
        assertEquals(null, DataDomeCookie.parseSdkResponse("not json"))
    }

    @Test
    fun buildsTheSameCookieBootstrapFormAsTheOfficialSdk() {
        val signals = DataDomeCookie.legacySignals("0123456789abcdef")
        val fields = DataDomeCookie.formFields("api-mobile.soundcloud.com", null, signals, "SoundCloud/test")
        assertEquals("", fields["cid"])
        assertEquals(DataDomeCookie.CLIENT_KEY, fields["ddk"])
        assertEquals("api-mobile.soundcloud.com", fields["request"])
        assertEquals("SoundCloud/test", fields["ua"])
        assertEquals("[]", fields["events"])
        assertEquals("android-java-okhttp", fields["inte"])
        assertEquals(DataDomeCookie.SDK_VERSION, fields["ddv"])
        assertEquals(RetrofitClient.SOUNDCLOUD_APP_VERSION, fields["ddvc"])
        assertEquals("Android", fields["os"])
        assertEquals("14", fields["osr"])
        assertEquals("UPSIDE_DOWN_CAKE", fields["osn"])
        assertEquals("34", fields["osv"])
        assertEquals("0123456789abcdef", fields["d_ifv"])
        assertTrue(fields.keys.containsAll(setOf("mdl", "prd", "mnf", "dev", "hrd", "fgp", "tgs", "screen_x", "screen_y", "screen_d", "camera")))
    }

    @Test
    fun tellsADataDomeRefusalApartFromSoundCloudsOwnForbiddenAnswers() {
        assertTrue(DataDomeCookie.isChallenge(403, "3", null, ""))
        assertTrue(DataDomeCookie.isChallenge(403, null, "cid", ""))
        assertTrue(DataDomeCookie.isChallenge(403, null, null, """{"url":"https://geo.captcha-delivery.com/interstitial/?x=1"}"""))
        assertTrue(DataDomeCookie.isChallenge(200, "3", null, ""))
        assertFalse(DataDomeCookie.isChallenge(403, null, null, """{"reason":"confirm_email"}"""))
        assertFalse(DataDomeCookie.isChallenge(404, null, null, "captcha-delivery.com"))
        assertFalse(DataDomeCookie.isChallenge(429, null, null, "rate"))
    }

    @Test
    fun aCookieIssuedForAHostIsReturnedOnlyToThatHostAndKeepsItsOwnValue() {
        CookieStore.clear()
        val expiresAt = System.currentTimeMillis() + 3_600_000
        CookieStore.putDataDome("api-mobile.soundcloud.com", "issued-mobile", expiresAt)
        CookieStore.saveFromResponse(v2, listOf(datadome("from-v2")))
        assertEquals("issued-mobile", CookieStore.dataDomeCookie("api-mobile.soundcloud.com")?.value)
        assertEquals(listOf("issued-mobile"), CookieStore.loadForRequest(mobile).filter { it.name == "datadome" }.map { it.value })
        assertEquals(listOf("from-v2"), CookieStore.loadForRequest(v2).filter { it.name == "datadome" }.map { it.value })
        val fromResponse = CookieStore.dataDomeCookie("API-MOBILE.SOUNDCLOUD.COM")
        assertEquals("issued-mobile", fromResponse?.value)
    }

    @Test
    fun readsTheIdOfTheCreatedPlaylist() {
        val body = JsonParser.parseString("""{"playlist":{"urn":"soundcloud:playlists:2347694196","title":"t"},"tracks":{"collection":[]}}""")
        assertEquals(2347694196L, DownloadManager.createdPlaylistId(body))
        assertNull(DownloadManager.createdPlaylistId(JsonParser.parseString("""{"tracks":{}}""")))
    }
}
