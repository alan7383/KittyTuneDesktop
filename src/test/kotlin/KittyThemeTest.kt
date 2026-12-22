import androidx.compose.ui.graphics.Color
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.image.ArgbImage
import com.alananasss.kittytune.core.image.SkiaImages
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.theme.ColorSlot
import com.alananasss.kittytune.data.theme.KittyTheme
import com.alananasss.kittytune.data.theme.ThemeColors
import com.alananasss.kittytune.data.theme.ThemePackage
import com.alananasss.kittytune.data.theme.ThemePalettes
import com.alananasss.kittytune.data.theme.ThemeStore
import com.alananasss.kittytune.data.theme.Wallpapers
import com.alananasss.kittytune.ui.theme.legiblePanelAlpha
import com.alananasss.kittytune.ui.theme.previewScheme
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class KittyThemeTest {
    private fun picture(argb: Int, side: Int = 64): ByteArray =
        SkiaImages.encode(SkiaImages.fromArgb(ArgbImage(side, side, IntArray(side * side) { argb })), SkiaImages.Format.PNG)

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> entries.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    }.toByteArray()

    @Test fun `a theme survives being written and read back`() {
        val theme = KittyTheme(
            name = "Neko", mode = AppThemeMode.DARK, pureBlack = true, seed = 0xFF88C0D0.toInt(), palette = "nord", spec = "SPEC_2021",
            darkSlots = mapOf(ColorSlot.ACCENT to Color(0xFFFF00AA)), lightSlots = mapOf(ColorSlot.TEXT to Color(0xFF101010)),
            wallpaper = KittyTheme.WallpaperLook(10, 20, 60), font = "flex", layout = mapOf("player_bar_style" to "FLOATING"),
            corners = 20, gap = 12,
        )
        val back = assertNotNull(ThemePackage.decode(ThemePackage(theme, picture(-1)).encode()))
        assertEquals(theme, back.theme)
        assertNotNull(back.wallpaper)
    }

    @Test fun `a hostile theme file can only set what a theme may set`() {
        val json = """{"format":"kittytheme","name":"x\u0000y","seed":"javascript","corners":1,
            "shape":{"corners":9999,"gap":-4},"wallpaper":{"blur":-5,"dim":500,"panels":0},"colors":{"dark":{"accent":"red","text":"#12345"}},
            "layout":{"discord_token":"A","player_bar_style":"../../x","full_player_theme":"SONORA"}}"""
        val pack = assertNotNull(ThemePackage.decode(zip("../../evil.txt" to "x".toByteArray(), "theme.json" to json.toByteArray())))
        assertEquals("xy", pack.theme.name)
        assertEquals(mapOf("full_player_theme" to "SONORA"), pack.theme.layout)
        assertTrue(pack.theme.darkSlots.isEmpty())
        assertEquals(KittyTheme.MAX_CORNERS, pack.theme.corners)
        assertEquals(KittyTheme.MIN_GAP, pack.theme.gap)
        assertNull(pack.theme.wallpaper, "no image in the file, so no wallpaper")
        assertNull(ThemePackage.decode("not a zip".toByteArray()))
        assertNull(ThemePackage.decode(zip("theme.json" to ByteArray(70_000) { ' '.code.toByte() })))
    }

    @Test fun `a dotfile palette can be imported`() {
        val json = """{"primary":"#88c0d0","surface_container_low":"#2e3440","surface_container":"#3b4252","on_surface":"#eceff4"}"""
        val theme = assertNotNull(ThemePackage.decodeAny(json.toByteArray(), "my_nord.json")).theme
        assertEquals("My nord", theme.name)
        assertEquals(AppThemeMode.DARK, theme.mode)
        assertEquals(Color(0xFF88C0D0), theme.darkSlots[ColorSlot.ACCENT])
        assertEquals(0xFF88C0D0.toInt(), theme.seed)
    }

    @Test fun `text is readable in every palette and with any colour chosen`() {
        for (palette in ThemePalettes.all) for (dark in listOf(true, false)) {
            val s = previewScheme(dark, false, 0, "TonalSpot", palette.id, emptyMap())
            for (ground in listOf(s.surfaceContainerLowest, s.surfaceContainerLow, s.surfaceContainer, s.surfaceContainerHighest)) {
                assertTrue(ThemeColors.contrast(s.onSurface, ground) >= 4.4f, "${palette.id} dark=$dark")
            }
            assertTrue(ThemeColors.contrast(s.onPrimary, s.primary) >= 4.4f, "${palette.id} primary dark=$dark")
        }
        val clash = previewScheme(
            true, false, 0, "TonalSpot", null,
            mapOf(ColorSlot.PANEL to Color.White, ColorSlot.BACKGROUND to Color.White, ColorSlot.CARD to Color.White, ColorSlot.TEXT to Color.White),
        )
        assertTrue(ThemeColors.contrast(clash.onSurface, clash.surfaceContainerLow) >= 4.4f)
    }

    @Test fun `a thumbnail has the colours the app would have`() {
        for (spec in listOf("SPEC_2021", "SPEC_2025")) for (dark in listOf(true, false)) for (palette in listOf(null, "nord")) {
            var real: androidx.compose.material3.ColorScheme? = null
            val scene = androidx.compose.ui.ImageComposeScene(10, 10) {
                real = com.alananasss.kittytune.ui.theme.rememberSoundTuneColorScheme(dark, false, false, false, 0xFF2E7D6B.toInt(), "Vibrant", spec, palette)
            }
            try { scene.render().close() } finally { scene.close() }
            val thumbnail = previewScheme(dark, false, 0xFF2E7D6B.toInt(), "Vibrant", palette, emptyMap(), spec)
            for (slot in ColorSlot.entries) assertEquals(slot.of(real!!), slot.of(thumbnail), "$spec dark=$dark $palette $slot")
        }
    }

    @Test fun `panels get more opaque when the image would swallow the text`() {
        val scheme = previewScheme(true, false, 0xFF1565C0.toInt(), "TonalSpot", null, emptyMap())
        val white = assertNotNull(Wallpapers.load(picture(-1), blur = 0))
        val black = assertNotNull(Wallpapers.load(picture(0xFF000000.toInt()), blur = 40))
        assertTrue(legiblePanelAlpha(scheme, white, 0f, 0.2f) > 0.4f)
        assertEquals(0.2f, legiblePanelAlpha(scheme, black, 0f, 0.2f))
    }

    @Test fun `applying a saved theme and undoing it restores the look`() {
        val saved = Prefs.flow.value
        val prefs = PlayerPreferences()
        try {
            val file = File.createTempFile("wall", ".png").apply { writeBytes(picture(0xFF336699.toInt())); deleteOnExit() }
            prefs.setThemePalette("nord", 0xFF88C0D0.toInt())
            prefs.setWallpaperFile(assertNotNull(Wallpapers.import(file)))
            prefs.setPanelCorners(24)
            assertTrue(ThemeStore.save("Mine"))
            val mine = ThemeStore.themes.value.first { it.theme.name == "Mine" }
            val look = ThemeStore.current()

            prefs.setKeyColor(0xFFFF0000.toInt())
            assertNull(prefs.getThemePalette(), "a key colour replaces the palette")
            prefs.setWallpaperFile(null)
            prefs.setPanelCorners(0)
            val other = ThemeStore.current()
            Wallpapers.prune(null)

            ThemeStore.apply(mine.pack)
            assertEquals(look, ThemeStore.current())
            assertNotNull(Wallpapers.file(prefs.getWallpaperFile()))
            ThemeStore.undo()
            assertEquals(other, ThemeStore.current())

            // What is exported can be imported again, image included.
            val exported = File.createTempFile("mine", ".kittytheme").apply { writeBytes(mine.pack.encode()); deleteOnExit() }
            assertTrue(ThemeStore.import(exported))
            val copies = ThemeStore.themes.value.filter { it.theme == mine.theme }
            assertEquals(2, copies.size)
            assertTrue(copies.all { it.pack.wallpaper != null })
        } finally {
            ThemeStore.themes.value.forEach(ThemeStore::delete)
            Prefs.restore(saved)
        }
    }
}
