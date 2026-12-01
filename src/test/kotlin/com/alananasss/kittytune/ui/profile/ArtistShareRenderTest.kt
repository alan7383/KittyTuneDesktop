package com.alananasss.kittytune.ui.profile

import com.alananasss.kittytune.core.image.SkiaImages
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The artist card, painted with Skia (it was Java2D): writes build/previews/artist-card.png to look at. */
class ArtistShareRenderTest {
    @Test fun `renders the card with rounded corners and an opaque body`() {
        val card = ArtistShareCard(
            name = "Habits Stay High Super Long Artist Name That Overflows",
            followers = "1,2 M d'abonnés",
            avatarUrl = null,
            topTracks = listOf("Habits (Stay High)", "Talking Body", "Cool Girl — Extended Mix With A Very Long Title"),
            accentArgb = 0xFFE0457B.toInt(),
            link = "https://soundcloud.com/tove-lo",
        )
        val img = renderArtistCard(card)
        assertEquals(900, img.width)
        assertEquals(560, img.height)
        val px = SkiaImages.toArgb(img)
        assertEquals(0, px.getRGB(0, 0) ushr 24, "rounded corner is transparent")
        assertEquals(0xFF, px.getRGB(450, 280) ushr 24, "card body is opaque")
        assertTrue(px.pixels.count { (it and 0xFFFFFF) == 0xFFFFFF } > 2_000, "white text is drawn")
        File("build/previews").mkdirs()
        File("build/previews/artist-card.png").writeBytes(SkiaImages.encode(img, SkiaImages.Format.PNG))
    }
}
