import com.alananasss.kittytune.core.Hsb
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/** Hsb must give exactly what java.awt.Color gave, so the colours taken from covers do not shift. */
class HsbTest {
    @Test fun `matches java awt Color both ways`() {
        val random = Random(42)
        repeat(20_000) {
            val r = random.nextInt(256); val g = random.nextInt(256); val b = random.nextInt(256)
            val expected = java.awt.Color.RGBtoHSB(r, g, b, null)
            assertContentEquals(expected, Hsb.fromRgb(r, g, b))
            val h = random.nextFloat() * 2f - 0.5f; val s = random.nextFloat(); val v = random.nextFloat()
            assertEquals(java.awt.Color.HSBtoRGB(h, s, v), Hsb.toRgb(h, s, v))
        }
        for ((r, g, b) in listOf(Triple(0, 0, 0), Triple(255, 255, 255), Triple(255, 0, 0), Triple(0, 128, 255))) {
            assertContentEquals(java.awt.Color.RGBtoHSB(r, g, b, null), Hsb.fromRgb(r, g, b))
        }
    }
}
