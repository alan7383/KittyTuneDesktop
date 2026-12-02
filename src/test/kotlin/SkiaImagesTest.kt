import com.alananasss.kittytune.core.image.ArgbImage
import com.alananasss.kittytune.core.image.SkiaImages
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SkiaImages replaces ImageIO / BufferedImage: it must read what they wrote and give the same pixels back. */
class SkiaImagesTest {
    private fun awtPng(w: Int, h: Int, argb: (Int, Int) -> Int): ByteArray {
        val img = java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until h) for (x in 0 until w) img.setRGB(x, y, argb(x, y))
        return ByteArrayOutputStream().also { javax.imageio.ImageIO.write(img, "png", it) }.toByteArray()
    }

    @Test fun `decodes a PNG written by ImageIO to the same pixels`() {
        val colour = { x: Int, y: Int -> (0xFF shl 24) or ((x * 37 and 0xFF) shl 16) or ((y * 11 and 0xFF) shl 8) or ((x + y) and 0xFF) }
        val decoded = assertNotNull(SkiaImages.decodeArgb(awtPng(40, 30, colour), maxSide = 1000))
        assertEquals(40, decoded.width)
        assertEquals(30, decoded.height)
        for (y in 0 until 30) for (x in 0 until 40) assertEquals(colour(x, y), decoded.getRGB(x, y), "pixel $x,$y")
    }

    @Test fun `argb round trip keeps every pixel, alpha included`() {
        val src = ArgbImage(7, 5).apply { for (i in pixels.indices) pixels[i] = (0xFF shl 24) or (i * 977) }
        src.setRGB(3, 2, 0x80FF0000.toInt())
        val back = SkiaImages.toArgb(SkiaImages.fromArgb(src))
        assertContentEquals(src.pixels, back.pixels)
    }

    @Test fun `shrinks keeping proportions and never enlarges`() {
        val img = assertNotNull(SkiaImages.decode(awtPng(400, 200) { _, _ -> 0xFF336699.toInt() }))
        val small = SkiaImages.fitWithin(img, 100)
        assertEquals(100, small.width); assertEquals(50, small.height)
        assertEquals(400, SkiaImages.fitWithin(img, 1000).width)
        assertEquals(0xFF336699.toInt(), SkiaImages.toArgb(small).getRGB(50, 25))
    }

    @Test fun `encodes PNG and JPEG that ImageIO can read back`() {
        val img = assertNotNull(SkiaImages.decode(awtPng(64, 64) { _, _ -> 0x00000000 }))
        val png = SkiaImages.encode(img, SkiaImages.Format.PNG)
        assertEquals(64, javax.imageio.ImageIO.read(png.inputStream()).width)
        val jpg = SkiaImages.encode(img, SkiaImages.Format.JPEG, quality = 90, jpegBackground = 0xFFFFFFFF.toInt())
        val back = javax.imageio.ImageIO.read(jpg.inputStream())
        assertTrue((back.getRGB(10, 10) and 0xFFFFFF) > 0xF0F0F0, "transparent pixels are laid over the JPEG background")
    }

    @Test fun `rejects bytes that are not an image`() {
        assertNull(SkiaImages.decode("not an image".toByteArray()))
        assertNull(SkiaImages.decode(ByteArray(0)))
    }
}
