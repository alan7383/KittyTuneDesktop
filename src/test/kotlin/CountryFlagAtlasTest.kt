package com.alananasss.kittytune

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.alananasss.kittytune.domain.CountryCatalog
import com.alananasss.kittytune.ui.profile.CountryFlagAtlas
import com.alananasss.kittytune.ui.profile.CountryFlagBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CountryFlagAtlasTest {

    @Test
    fun atlasLoadsAndCoversAll249SupportedCountriesWithinBounds() {
        val atlas = CountryFlagAtlas.bitmap
        assertNotNull("Bundled flags/flags_atlas.png must load", atlas)
        assertEquals(CountryFlagAtlas.COLUMNS * CountryFlagAtlas.CELL_WIDTH, atlas!!.width)
        assertEquals(16 * CountryFlagAtlas.CELL_HEIGHT, atlas.height)

        for (code in CountryCatalog.supportedCodes) {
            val offset = CountryFlagAtlas.cellOffsetFor(code)
            assertNotNull("Missing atlas offset for $code", offset)
            assertTrue(offset!!.x >= 0 && offset.x + CountryFlagAtlas.CELL_WIDTH <= atlas.width)
            assertTrue(offset.y >= 0 && offset.y + CountryFlagAtlas.CELL_HEIGHT <= atlas.height)
        }
    }

    @Test
    fun rendersNonBlankColoredFlagsWithoutContextClassLoader() {
        var failure: Throwable? = null
        val thread = Thread {
            try {
                ImageComposeScene(width = 160, height = 40).use { scene ->
                    scene.setContent {
                        Row {
                            CountryFlagBadge(code = "FR", width = 32.dp, height = 24.dp)
                            CountryFlagBadge(code = "AF", width = 32.dp, height = 24.dp)
                            CountryFlagBadge(code = "DZ", width = 32.dp, height = 24.dp)
                            CountryFlagBadge(code = "JP", width = 32.dp, height = 24.dp)
                        }
                    }
                    val rendered = scene.render()
                    val bitmap = org.jetbrains.skia.Bitmap().apply {
                        allocN32Pixels(rendered.width, rendered.height)
                    }
                    assertTrue(rendered.readPixels(bitmap, 0, 0))
                    var colorfulPixels = 0
                    for (y in 0 until bitmap.height) {
                        for (x in 0 until bitmap.width) {
                            val argb = bitmap.getColor(x, y)
                            val a = (argb ushr 24) and 0xFF
                            val r = (argb ushr 16) and 0xFF
                            val g = (argb ushr 8) and 0xFF
                            val b = argb and 0xFF
                            if (a > 200 && (kotlin.math.abs(r - g) > 30 || kotlin.math.abs(g - b) > 30)) {
                                colorfulPixels++
                            }
                        }
                    }
                    assertTrue("Expected colored flag pixels to render, got $colorfulPixels", colorfulPixels > 400)
                }
            } catch (t: Throwable) {
                failure = t
            }
        }
        thread.contextClassLoader = null
        thread.start()
        thread.join()
        failure?.let { throw it }
    }
}
