import com.alananasss.kittytune.core.image.ArgbImage
import com.alananasss.kittytune.core.image.SkiaImages
import com.alananasss.kittytune.ui.profile.BitmapUtils
import com.alananasss.kittytune.ui.profile.CropRect
import com.alananasss.kittytune.ui.profile.ImageState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The avatar/banner crop, now drawn with Skia: same geometry as the AWT version, black where it is transparent. */
class BitmapUtilsCropTest {
    private val red = 0xFFFF0000.toInt()
    private val blue = 0xFF0000FF.toInt()

    /** 200×100: red on the left half, blue on the right. */
    private val source = SkiaImages.fromArgb(ArgbImage(200, 100).apply {
        for (y in 0 until 100) for (x in 0 until 200) setRGB(x, y, if (x < 100) red else blue)
    })

    @Test fun `a square crop over the left half gives a red square of the target size`() {
        // A 100×100 view showing the image at its base scale (its height fills the crop), panned to its left edge.
        val out = BitmapUtils.cropBitmap(
            source, CropRect(0f, 0f, 100f, 100f), ImageState(scale = 1f, offsetX = 50f, offsetY = 0f),
            viewWidth = 100f, viewHeight = 100f, targetWidth = 300, targetHeight = 300,
        )
        assertEquals(300, out.width); assertEquals(300, out.height)
        val px = SkiaImages.toArgb(out)
        assertEquals(red, px.getRGB(150, 150))
        assertEquals(red, px.getRGB(10, 290))
    }

    @Test fun `the whole image scaled into a wide target keeps both halves`() {
        val out = BitmapUtils.cropBitmap(
            source, CropRect(0f, 0f, 200f, 100f), ImageState(),
            viewWidth = 200f, viewHeight = 100f, targetWidth = 400, targetHeight = 200,
        )
        val px = SkiaImages.toArgb(out)
        assertEquals(red, px.getRGB(50, 100))
        assertEquals(blue, px.getRGB(350, 100))
        assertTrue(px.pixels.all { (it ushr 24) == 0xFF }, "the result is opaque")
    }
}
