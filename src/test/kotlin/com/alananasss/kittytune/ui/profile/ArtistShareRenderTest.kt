package com.alananasss.kittytune.ui.profile

import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.alananasss.kittytune.core.image.SkiaImages
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals

/** The artist card, laid out by Compose offscreen: writes build/previews/artist-card-*.png to look at. */
class ArtistShareRenderTest {
    private val link = "https://soundcloud.com/the_s3ns3"
    private val card = ArtistShareCard(
        name = "Habits Stay High Super Long Artist Name That Overflows",
        verified = true,
        facts = listOf("1,2 M auditeurs mensuels", "834 012 abonnés", "126 titres"),
        avatarUrl = null,
        link = link,
    )

    /** A pale portrait, the case that made the old textured code unreadable. */
    private fun palePortrait() = org.jetbrains.skia.Surface.makeRasterN32Premul(200, 200).use { s ->
        s.canvas.clear(0xFFF4F0F6.toInt())
        org.jetbrains.skia.Paint().use { p -> p.color = 0xFFE8B4C8.toInt(); s.canvas.drawCircle(100f, 90f, 50f, p) }
        s.makeImageSnapshot()
    }

    private fun decode(png: ByteArray): String {
        val px = SkiaImages.toArgb(SkiaImages.decode(png)!!)
        val source = RGBLuminanceSource(px.width, px.height, px.pixels)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), mapOf(DecodeHintType.TRY_HARDER to true)).text
    }

    @Test fun `renders the card at export size, opaque, in each look, with a code that scans`() {
        val qr = artistQr(link)
        val avatar = palePortrait().toComposeImageBitmap()
        listOf(
            Triple("tonal", lightColorScheme(), false),
            Triple("dark", darkColorScheme(), false),
            Triple("vivid", darkColorScheme(), true),
        ).forEach { (name, scheme, vivid) ->
            val png = renderArtistCard(card, avatar, qr, scheme, vivid, Typography())
            val img = SkiaImages.decode(png)!!
            assertEquals(1080, img.width)
            assertEquals(1440, img.height)
            assertEquals(0xFF, SkiaImages.toArgb(img).getRGB(540, 720) ushr 24, "card body is opaque")
            assertEquals(link, decode(png), "the QR code on the $name card scans to the artist's page")
            File("build/previews").mkdirs()
            File("build/previews/artist-card-$name.png").writeBytes(png)
        }
    }
}
