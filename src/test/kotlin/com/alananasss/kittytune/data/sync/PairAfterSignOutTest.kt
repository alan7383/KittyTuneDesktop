package com.alananasss.kittytune.data.sync

import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import java.net.ServerSocket

/** Signing out pauses sync. The next pairing resumes it, while the phone that scanned the code is waiting for its answer. */
class PairAfterSignOutTest {
    private val port = SyncService.port

    @Before fun signOut() {
        SyncService.port = ServerSocket(0).use { it.localPort }
        SyncLog.endAccountSession()
    }

    @After fun close() {
        SyncService.endPairingWindow()
        SyncLog.endAccountSession()
        SyncService.isListenerEnabled = false
        SyncService.port = port
    }

    /** Signed out in an earlier run: this one does not know that the logout was finished. */
    private fun restartApp() = SyncLog::class.java.getDeclaredField("sessionEnded").run { isAccessible = true; setBoolean(null, false) }

    private fun call(code: PairingPayload): Pair<Int, SyncExchange?> {
        val body = Gson().toJson(SyncExchange("phone", "Phone", emptyMap(), emptyList())).toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url("http://127.0.0.1:${code.port}/sync")
            .header(SyncService.PAIRING_HEADER, "Bearer ${code.secret}").post(body).build()
        return OkHttpClient().newCall(request).execute().use {
            it.code to runCatching { Gson().fromJson(it.body.string(), SyncExchange::class.java) }.getOrNull()
        }
    }

    @Test fun thePhoneThatScannedTheCodeIsAnsweredAndCanCallAgain() {
        restartApp()
        // As the pairing dialog does.
        SyncLog.prepareForPairing()
        val code = SyncService.parsePairingCode(SyncService.pairingCode())!!
        SyncService.beginPairingWindow()
        SyncService.isListenerEnabled = true

        val (status, reply) = call(code)
        assertEquals(200, status)
        assertEquals("the device is the one the code named", code.deviceId, reply!!.deviceId)
        assertNotNull(SyncPeers.find("phone"))
        assertFalse(SyncLog.sessionPaused)
        assertEquals("the code still works for the next sync", 200, call(code).first)
    }
}
