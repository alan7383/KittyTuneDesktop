package com.alananasss.kittytune.ui.player.cover

import androidx.compose.ui.graphics.asSkiaBitmap
import org.bytedeco.javacv.Frame
import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CanvasFrameConversionTest {
    @Test
    fun `converts 3-channel BGR24 frame with padded stride to Skia ImageBitmap`() {
        val width = 3
        val height = 2
        val stride = 16 // intentionally wider than 3 * 3 = 9 bytes
        val buf = ByteBuffer.allocate(stride * height)
        // Row 0: (B=10, G=20, R=30), (B=40, G=50, R=60), (B=70, G=80, R=90)
        buf.position(0)
        buf.put(byteArrayOf(10, 20, 30, 40, 50, 60, 70, 80, 90))
        // Row 1: (B=1, G=2, R=3), (B=11, G=22, R=33), (B=200u, G=150u, R=100u)
        buf.position(stride)
        buf.put(byteArrayOf(1, 2, 3, 11, 22, 33, 200.toByte(), 150.toByte(), 100))

        val frame = Frame().apply {
            imageWidth = width
            imageHeight = height
            imageDepth = Frame.DEPTH_UBYTE
            imageChannels = 3
            imageStride = stride
            image = arrayOf(buf)
        }

        val bitmap = assertNotNull(frameToComposeImageBitmap(frame))
        assertEquals(width, bitmap.width)
        assertEquals(height, bitmap.height)
        val skia = bitmap.asSkiaBitmap()
        assertEquals(0xFF1E140A.toInt(), skia.getColor(0, 0))
        assertEquals(0xFF5A5046.toInt(), skia.getColor(2, 0))
        assertEquals(0xFF030201.toInt(), skia.getColor(0, 1))
        assertEquals(0xFF6496C8.toInt(), skia.getColor(2, 1))
    }

    @Test
    fun `converts 1-channel GRAY8 frame and rejects invalid frames`() {
        val buf = ByteBuffer.wrap(byteArrayOf(0x12, 0x34, 0x56, 0x78))
        val gray = Frame().apply {
            imageWidth = 2
            imageHeight = 2
            imageDepth = Frame.DEPTH_UBYTE
            imageChannels = 1
            imageStride = 2
            image = arrayOf(buf)
        }
        val bitmap = assertNotNull(frameToComposeImageBitmap(gray))
        val skia = bitmap.asSkiaBitmap()
        assertEquals(0xFF121212.toInt(), skia.getColor(0, 0))
        assertEquals(0xFF787878.toInt(), skia.getColor(1, 1))

        assertNull(frameToComposeImageBitmap(null))
        assertNull(frameToComposeImageBitmap(Frame()))
    }
}
