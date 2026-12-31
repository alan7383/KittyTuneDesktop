package com.alananasss.kittytune.data

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Renewing the SoundCloud session against a local server that, like the real one, still answers a token just spent with the same new ones. */
class SessionRenewalTest {
    private val pool = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val authUrl = SessionManager.authApiBaseUrl
    private val profileUrl = SessionManager.profileBaseUrl

    @Volatile private var validAccess = "a0"
    // The session manager remembers refused tokens, so each test has its own.
    private val firstRefresh = "r0-${System.nanoTime()}"
    @Volatile private var validRefresh = firstRefresh
    @Volatile private var spentRefresh: String? = null
    @Volatile private var loseAnswer = false
    @Volatile private var stallAnswer = false
    @Volatile private var renewals = 0
    @Volatile private var refusal: Pair<Int, String>? = null
    @Volatile private var onRenewal: () -> Unit = {}

    @Before fun start() {
        server.executor = pool
        server.createContext("/oauth/token") { call ->
            val form = call.requestBody.readBytes().decodeToString().split("&").associate {
                it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8")
            }
            val (code, body) = refusal ?: if (form["refresh_token"] == spentRefresh) issued() else if (form["refresh_token"] != validRefresh) 400 to """{"error":"invalid_grant"}""" else {
                renewals++
                spentRefresh = validRefresh
                validAccess = "a$renewals"
                validRefresh = "r$renewals"
                onRenewal()
                issued()
            }
            if (stallAnswer) {
                stallAnswer = false
                Thread.sleep(30_000)
            }
            if (loseAnswer) {
                loseAnswer = false
                call.close()
                return@createContext
            }
            call.sendResponseHeaders(code, body.length.toLong())
            call.responseBody.use { it.write(body.toByteArray()) }
        }
        server.createContext("/me") { call ->
            val known = call.requestHeaders.getFirst("Authorization") == "OAuth $validAccess"
            call.sendResponseHeaders(if (known) 200 else 401, -1)
            call.close()
        }
        server.start()
        SessionManager.authApiBaseUrl = "http://127.0.0.1:${server.address.port}/"
        SessionManager.profileBaseUrl = SessionManager.authApiBaseUrl
        signIn(expiresIn = WEEK)
    }

    @After fun stop() {
        TokenManager.logout()
        SessionManager.authApiBaseUrl = authUrl
        SessionManager.profileBaseUrl = profileUrl
        server.stop(0)
        pool.shutdownNow()
    }

    private fun issued() = 200 to """{"access_token":"$validAccess","refresh_token":"$validRefresh","expires_in":604800}"""

    private fun signIn(expiresIn: Long) = TokenManager.replaceSession("a0", firstRefresh, expiresIn, "*")

    private fun refused(token: String) = SessionManager.refreshSessionBlocking(staleToken = token)

    @Test fun aRefusalOfOneRequestDoesNotSpendAGoodSession() {
        repeat(5) { refused("a0") }
        assertEquals("the token was still good", 0, renewals)
        assertEquals("a0", TokenManager.getAccessToken())
    }

    @Test fun aTokenTheServerNoLongerAcceptsIsRenewed() {
        validAccess = "revoked"
        assertEquals("a1", refused("a0"))
        assertEquals("r1", TokenManager.getRefreshToken())
    }

    @Test fun aTokenAboutToExpireIsRenewed() {
        signIn(expiresIn = 60)
        assertEquals("a1", refused("a0"))
    }

    @Test fun aLostAnswerIsAskedForAgainWithoutWaitingForTheNextRequest() {
        signIn(expiresIn = 60)
        loseAnswer = true
        refused("a0")
        val deadline = System.nanoTime() + 8_000_000_000L
        while (TokenManager.getRefreshToken() != "r1" && System.nanoTime() < deadline) Thread.sleep(50)
        assertEquals("r1", TokenManager.getRefreshToken())
        assertEquals(1, renewals)
    }

    /** The real server repeats itself for 5 seconds at least and 12 at most. */
    @Test fun anAnswerThatNeverComesIsAskedForAgainInTime() {
        signIn(expiresIn = 60)
        stallAnswer = true
        val start = System.nanoTime()
        assertEquals("a1", refused("a0"))
        assertTrue("within the server's patience", System.nanoTime() - start < 5_000_000_000L)
        assertEquals(1, renewals)
    }

    @Test fun anErrorPageDoesNotSignAnyoneOut() {
        signIn(expiresIn = 60)
        refusal = 400 to "<html>Bad Request</html>"
        refused("a0")
        assertEquals(firstRefresh, TokenManager.getRefreshToken())
        refusal = null
        assertEquals("a1", refused("a0"))
    }

    @Test fun aRefusedRenewalKeepsASessionThatStillWorks() {
        signIn(expiresIn = 60)
        validRefresh = "lost"
        refused("a0")
        assertTrue("the access token is still accepted", TokenManager.hasAccessToken())
    }

    @Test fun aSessionTheServerHasEndedIsStillEnded() {
        validAccess = "revoked"
        validRefresh = "revoked"
        refused("a0")
        assertEquals(null, TokenManager.getAccessToken())
    }

    @Test fun switchingAccountsDuringARenewalKeepsTheNewTokens() = runBlocking {
        signIn(expiresIn = 60)
        TokenManager.rememberActiveAccount(1L, "one", null)
        val reached = CountDownLatch(1)
        val switched = CountDownLatch(1)
        onRenewal = { reached.countDown(); switched.await(5, TimeUnit.SECONDS) }
        val renewal = async(kotlinx.coroutines.Dispatchers.IO) { refused("a0") }
        assertTrue(reached.await(5, TimeUnit.SECONDS))
        TokenManager.continueAsGuest()
        switched.countDown()
        renewal.await()

        assertEquals("the guest is not signed back in", null, TokenManager.getAccessToken())
        assertTrue(TokenManager.activateSavedSession(1L))
        assertEquals("the saved account can still be renewed", validRefresh, TokenManager.getRefreshToken())
    }

    private companion object {
        const val WEEK = 604_800L
    }
}
