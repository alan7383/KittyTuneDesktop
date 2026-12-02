import com.alananasss.kittytune.core.AppIconRuntime
import com.alananasss.kittytune.core.AppIconVariants
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AppIconRuntimeTest {
    /** The fixture is drawn with AWT (fine in a JVM test); the code under test works on Skia images. */
    private fun BufferedImage.skia(): org.jetbrains.skia.Image =
        org.jetbrains.skia.Image.makeFromEncoded(java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(this, "png", it) }.toByteArray())

    private fun org.jetbrains.skia.Image.argb() = com.alananasss.kittytune.core.image.SkiaImages.toArgb(this)

    @Test
    fun fillTransparentCorners_makesCornersFullyOpaqueWithMatchingColor() {
        // Create a 64x64 test image with an orange squircle (rounded rectangle) and transparent corners
        val size = 64
        val source = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = source.createGraphics()
        g.color = Color(255, 85, 0, 255) // SoundCloud / OG orange
        g.fillRoundRect(8, 8, size - 16, size - 16, 16, 16)
        g.dispose()

        // Before fill: corners must be transparent
        val cornerAlphaBefore = (source.getRGB(0, 0) ushr 24) and 0xff
        assertEquals(0, cornerAlphaBefore, "Corner should be transparent initially")

        // Fill corners
        val filled = AppIconRuntime.fillTransparentCornersSkia(source.skia()).argb()

        // After fill: all 4 corners must be fully opaque
        val corners = listOf(
            filled.getRGB(0, 0),
            filled.getRGB(size - 1, 0),
            filled.getRGB(0, size - 1),
            filled.getRGB(size - 1, size - 1)
        )
        for (c in corners) {
            val alpha = (c ushr 24) and 0xff
            val red = (c ushr 16) and 0xff
            val green = (c ushr 8) and 0xff
            val blue = c and 0xff
            assertEquals(255, alpha, "Corner alpha must be 255 (fully opaque)")
            assertEquals(255, red, "Corner red should match orange edge")
            assertEquals(85, green, "Corner green should match orange edge")
            assertEquals(0, blue, "Corner blue should match orange edge")
        }
    }

    @Test
    fun fillTransparentCorners_leavesAlreadyOpaqueImageUntouched() {
        val size = 32
        val source = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = source.createGraphics()
        g.color = Color.BLACK
        g.fillRect(0, 0, size, size)
        g.dispose()

        val skia = source.skia()
        val result = AppIconRuntime.fillTransparentCornersSkia(skia)
        // Should return the exact same instance because all corners are already opaque
        assertTrue(result === skia, "Should not allocate a new image when already opaque")
    }

    @Test
    fun loadTrayPainter_successfullyLoadsDefaultAndVariants() {
        // Default icon
        val defaultPainter = AppIconRuntime.loadTrayPainter(AppIconVariants.DEFAULT_KEY)
        assertNotNull(defaultPainter, "Default tray icon should load successfully")

        // OG variant (orange squircle)
        val ogPainter = AppIconRuntime.loadTrayPainter("og")
        assertNotNull(ogPainter, "OG variant tray icon should load successfully")

        // Black variant
        val blackPainter = AppIconRuntime.loadTrayPainter("black")
        assertNotNull(blackPainter, "Black variant tray icon should load successfully")
    }

    @Test
    fun appIconVariants_orderingAndCommunityParity() {
        assertEquals(14, AppIconVariants.COLORED.size)
        assertEquals(48, AppIconVariants.COUNTRIES.size)
        assertEquals(62, AppIconVariants.OFFICIAL.size)
        assertEquals(8, AppIconVariants.COMMUNITY.size)
        assertEquals(70, AppIconVariants.ALL.size)

        // Colored must be first, followed by countries in OFFICIAL
        assertEquals(AppIconVariants.COLORED + AppIconVariants.COUNTRIES, AppIconVariants.OFFICIAL)

        // All community variants must have author "shiro" and isCommunity = true
        for (v in AppIconVariants.COMMUNITY) {
            assertTrue(v.isCommunity, "${v.key} should have isCommunity = true")
            assertEquals("shiro", v.author, "${v.key} should have author 'shiro'")
            assertTrue(AppIconVariants.hasResource(v.key), "${v.key} should have resource file")
            assertNotNull(AppIconRuntime.loadTrayPainter(v.key), "${v.key} tray icon painter should load")
        }

        // Check that available community list contains all 8
        assertEquals(8, AppIconVariants.AVAILABLE_COMMUNITY.size)
        assertEquals(62, AppIconVariants.AVAILABLE_OFFICIAL.size)
    }
}
