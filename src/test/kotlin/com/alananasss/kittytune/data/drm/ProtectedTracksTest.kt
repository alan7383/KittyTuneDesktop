package com.alananasss.kittytune.data.drm

import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.domain.Format
import com.alananasss.kittytune.domain.Transcoding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class ProtectedTracksTest {

    private fun transcoding(protocol: String) = Transcoding(url = "https://x/$protocol", preset = "p", format = Format(protocol, "audio/mp4"))

    @Test
    fun `only a track with nothing but encrypted streams counts as protected-only`() {
        assertTrue(onlyProtected(listOf(transcoding("ctr-encrypted-hls"), transcoding("cbc-encrypted-hls"))))
        assertFalse(onlyProtected(listOf(transcoding("ctr-encrypted-hls"), transcoding("hls"))))
        assertFalse(onlyProtected(emptyList()))
    }

    @Test
    fun `off by default on Windows only`() {
        assumeTrue("requires an isolated test profile", System.getenv("APPDATA")?.contains("test-profile") == true)
        Prefs.remove("protected_tracks_enabled")
        assertEquals(!NativeCdmSetup.windows, PlayerPreferences().getProtectedTracksEnabled())
    }
}
