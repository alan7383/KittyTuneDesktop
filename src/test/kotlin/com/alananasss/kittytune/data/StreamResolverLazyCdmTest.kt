package com.alananasss.kittytune.data

import com.alananasss.kittytune.domain.Format
import com.alananasss.kittytune.domain.Transcoding
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The Widevine CDM (~54 MB private) is only loaded when the resolver reaches an encrypted candidate. That is
 * only sound while every encrypted candidate is ordered after every clear one: a clear stream that works must
 * be tried, and returned, before anything asks whether a licence can be obtained.
 */
class StreamResolverLazyCdmTest {

    private fun t(preset: String, protocol: String, mime: String = "audio/mp4") =
        Transcoding(url = "https://example.invalid/$preset/$protocol", preset = preset, duration = 1L, snipped = false,
            format = Format(protocol = protocol, mimeType = mime))

    private val mixed = listOf(
        t("aac_256k", "ctr-encrypted-hls"),
        t("aac_160k", "cbc-encrypted-hls"),
        t("aac_160k", "hls"),
        t("mp3_128k", "progressive", "audio/mpeg"),
        t("opus_64k", "hls", "audio/ogg"),
    )

    @Test
    fun `encrypted candidates always come after every clear one`() {
        for (quality in listOf("HIGH", "LOW")) {
            val candidates = StreamResolver.buildTranscodingCandidates(mixed, quality, forDownload = false, allowDrm = true)
            val firstEncrypted = candidates.indexOfFirst { StreamResolver.isEncrypted(it.format?.protocol) }
            val lastClear = candidates.indexOfLast { !StreamResolver.isEncrypted(it.format?.protocol) }
            assertTrue(firstEncrypted > lastClear, "$quality: $candidates")
            assertEquals(mixed.size, candidates.size)
        }
    }

    @Test
    fun `without drm no encrypted candidate is offered`() {
        val candidates = StreamResolver.buildTranscodingCandidates(mixed, "HIGH", forDownload = false, allowDrm = false)
        assertTrue(candidates.none { StreamResolver.isEncrypted(it.format?.protocol) })
    }

    @Test
    fun `encrypted protocols are recognised`() {
        assertTrue(StreamResolver.isEncrypted("ctr-encrypted-hls"))
        assertTrue(StreamResolver.isEncrypted("cbc-encrypted-hls"))
        assertFalse(StreamResolver.isEncrypted("hls"))
        assertFalse(StreamResolver.isEncrypted("progressive"))
        assertFalse(StreamResolver.isEncrypted(null))
    }
}
