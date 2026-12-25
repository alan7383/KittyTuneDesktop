package com.alananasss.kittytune

import androidx.compose.ui.graphics.toArgb
import com.alananasss.kittytune.core.image.ArgbImage
import com.alananasss.kittytune.ui.player.ArtworkPalette
import com.alananasss.kittytune.ui.player.TrackArtworkColors
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtworkPaletteBundleTest {
    private fun checkRoles(image: ArgbImage) {
        val expected = TrackArtworkColors(
            dominantDark = ArtworkPalette.dominantColor(image, true),
            dominantLight = ArtworkPalette.dominantColor(image, false),
            seedColor = ArtworkPalette.dominantSeed(image).toArgb(),
            meshColors = ArtworkPalette.meshPalette(image).map { it.toArgb() },
        )
        assertEquals(expected, ArtworkPalette.trackColors(image))
    }

    @Test fun darkAndWhiteFallbacksAreUnchanged() {
        for (rgb in listOf(0xff000000.toInt(), 0xffffffff.toInt())) {
            checkRoles(ArgbImage(8, 8, IntArray(64) { rgb }))
        }
    }

    @Test fun multicolourNonSquareSampleKeepsAllRolesAndTheirOrdering() {
        checkRoles(ArgbImage(64, 32, IntArray(64 * 32) { i ->
            (0xff shl 24) or (((i * 13) and 255) shl 16) or (((i * 7) and 255) shl 8) or ((i * 3) and 255)
        }))
    }
}
