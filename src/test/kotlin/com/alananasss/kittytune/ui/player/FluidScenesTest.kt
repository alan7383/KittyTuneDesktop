package com.alananasss.kittytune.ui.player

import androidx.compose.ui.graphics.Color
import com.alananasss.kittytune.data.local.FluidLook
import com.alananasss.kittytune.data.local.FluidMood
import com.alananasss.kittytune.data.local.FluidScene
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Apple Music background's scenes, drawn off screen; the pictures land in build/previews. */
class FluidScenesTest {
    private val w = 960
    private val h = 540

    /** A busy made-up sleeve: a sky, a sun, a dark ground and a few loud shapes. */
    private fun sleeve(white: Boolean = false): FluidTexture = Surface.makeRaster(ImageInfo.makeN32Premul(256, 256)).use { s ->
        Paint().use { p ->
            fun rect(color: Long, x: Float, y: Float, w: Float, h: Float) {
                p.color = color.toInt(); s.canvas.drawRect(Rect.makeXYWH(x, y, w, h), p)
            }
            if (white) rect(0xFFFFFFFF, 0f, 0f, 256f, 256f) else {
                rect(0xFF1D3C8F, 0f, 0f, 256f, 130f)
                rect(0xFFE8632B, 0f, 110f, 256f, 60f)
                rect(0xFF15101F, 0f, 170f, 256f, 86f)
                rect(0xFF19B5A5, 20f, 180f, 60f, 60f)
                p.color = 0xFFF5C84B.toInt(); s.canvas.drawCircle(180f, 90f, 46f, p)
                p.color = 0xFFC4286A.toInt(); s.canvas.drawCircle(60f, 60f, 34f, p)
            }
        }
        val image = s.makeImageSnapshot()
        FluidTexture(image, image.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR), 256f, 256f)
    }

    private val palette = listOf(Color(0xFF1D3C8F), Color(0xFFE8632B), Color(0xFFC4286A), Color(0xFF15101F))

    private fun render(look: FluidLook, seconds: Float, tex: FluidTexture = sleeve(), pulse: Float = 0f, name: String? = null): Bitmap =
        Surface.makeRaster(ImageInfo.makeN32Premul(w, h)).use { surface ->
            FluidPainter().use { painter ->
                Paint().use { layer ->
                    if (look.scene == FluidScene.ARTWORK) {
                        val sigma = fluidBlurSigma(w.toFloat(), h.toFloat(), look.blur)
                        layer.imageFilter = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
                    }
                    surface.canvas.saveLayer(Rect.makeWH(w.toFloat(), h.toFloat()), layer)
                    painter.draw(surface.canvas, FluidFrame(w.toFloat(), h.toFloat(), seconds, 12345, look, pulse, palette, tex, null, 1f))
                    surface.canvas.restore()
                    painter.drawVeil(surface.canvas, w.toFloat(), h.toFloat(), look.vignette, 0f)
                }
            }
            surface.makeImageSnapshot().use { image ->
                if (name != null) {
                    val out = File("build/previews/$name.png").apply { parentFile.mkdirs() }
                    image.encodeToData(EncodedImageFormat.PNG)!!.use { out.writeBytes(it.bytes) }
                }
                Bitmap.makeFromImage(image)
            }
        }

    @Test
    fun every_scene_compiles() {
        for (sksl in listOf(MESH_SKSL, SILK_SKSL, SAND_SKSL, VEIL_SKSL)) assertNotNull(RuntimeEffect.makeForShader(sksl))
    }

    @Test
    fun every_scene_covers_the_screen_and_moves() {
        val tex = sleeve()
        for (scene in FluidScene.entries) {
            val look = FluidLook.of(scene)
            val a = render(look, 5f, tex, name = "fluid-${scene.name.lowercase()}-a")
            val b = render(look, 14f, tex, name = "fluid-${scene.name.lowercase()}-b")
            var moved = 0
            for (y in 0 until h step 9) for (x in 0 until w step 9) {
                assertEquals(255, a.getColor(x, y) ushr 24, "$scene leaves a hole at $x,$y")
                if (a.getColor(x, y) != b.getColor(x, y)) moved++
            }
            assertTrue(moved > (w / 9) * (h / 9) / 2, "$scene barely moves")
        }
    }

    @Test
    fun a_white_sleeve_leaves_white_words_readable() {
        val image = render(FluidLook(scene = FluidScene.MESH), 5f, sleeve(white = true))
        for (y in 0 until h step 30) for (x in 0 until w step 30) {
            assertTrue(((image.getColor(x, y) shr 8) and 0xFF) < 155, "too bright behind the words")
        }
    }

    @Test
    fun the_sheet_never_leaves_the_edges_however_hard_it_is_bent() {
        for (seed in 0 until 40) {
            val mesh = FluidMesh(seed)
            mesh.bend(100f, 50f, seed * 3f, 2f)
            val n = FluidMesh.SIDE
            for (i in 0 until n) {
                assertEquals(0f, mesh.positions[i * 2 + 1], 0.01f)
                assertEquals(50f, mesh.positions[((n - 1) * n + i) * 2 + 1], 0.01f)
                assertEquals(0f, mesh.positions[i * n * 2], 0.01f)
                assertEquals(100f, mesh.positions[(i * n + n - 1) * 2], 0.01f)
            }
        }
    }

    @Test
    fun moods_keep_the_scene_and_are_recognised() {
        val sand = FluidLook(scene = FluidScene.SAND)
        for (mood in FluidMood.entries) {
            val look = mood.applyTo(sand)
            assertEquals(FluidScene.SAND, look.scene)
            assertEquals(look, look.coerced(), "$mood asks for more than the sliders allow")
            assertEquals(mood, FluidMood.of(look))
        }
        assertNull(FluidMood.of(sand.copy(speed = 1.37f)))
        assertNotEquals(FluidMood.CALM.applyTo(sand), FluidMood.CLUB.applyTo(sand))
    }

    @Test
    fun the_bass_pushes_fast_and_lets_go_slowly() {
        val follower = BassFollower()
        repeat(5) { follower.step(0.033f, 1f) }
        val top = follower.level
        assertTrue(top > 0.85f)
        repeat(5) { follower.step(0.033f, 0f) }
        assertTrue(follower.level > top * 0.5f)
    }

    @Test
    fun the_sketches_show_each_scene() {
        val scene = androidx.compose.ui.ImageComposeScene(width = 640, height = 90) {
            androidx.compose.material3.MaterialTheme(androidx.compose.material3.darkColorScheme()) {
                androidx.compose.foundation.layout.Row {
                    FluidScene.entries.forEach {
                        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) {
                            com.alananasss.kittytune.ui.player.lyrics.FluidSceneSketch(it)
                        }
                    }
                }
            }
        }
        try {
            scene.render(0L).use { image ->
                val out = File("build/previews/fluid-sketches.png").apply { parentFile.mkdirs() }
                image.encodeToData(EncodedImageFormat.PNG)!!.use { out.writeBytes(it.bytes) }
                Bitmap.makeFromImage(image).use { b ->
                    val tops = (0 until 4).map { b.getColor(it * 160 + 150, 8) }
                    assertEquals(4, tops.toSet().size, "each sketch is its own picture")
                }
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun look_survives_the_store_and_the_backup() {
        val before = FluidLook.load()
        val look = FluidLook(scene = FluidScene.SILK, speed = 2f, beat = 1f, vignette = 0f, isStill = true)
        try {
            FluidLook.save(look)
            assertEquals(look, FluidLook.load())
        } finally {
            FluidLook.save(before)
        }
        // A whole number has to come back from a backup as the float it was.
        val json = com.google.gson.JsonObject().apply { addProperty("full_player_fluid_speed", 2) }
        val decoded = com.alananasss.kittytune.data.BackupPreferenceValues.decodeToPrefs(json)
        assertEquals("2.0", decoded.getValue("full_player_fluid_speed").toString())
        assertEquals(1.6f, FluidLook(brightness = 9f).coerced().brightness)
    }

    @Test
    fun the_bass_level_follows_the_kick_being_heard() {
        val tracker = com.alananasss.kittytune.audio.beat.LiveBeatTracker()
        tracker.configure(44_100)
        tracker.onFlush(0.0)
        // Four seconds of a 60 Hz kick every half second, each 120 ms long.
        for (n in 0 until 44_100 * 4) {
            val inBeat = (n % 22_050) / 44_100f
            tracker.push(if (inBeat < 0.12f) 0.8f * kotlin.math.sin(n * 60f * 6.2831855f / 44_100f) else 0f)
        }
        tracker.onBufferDone()
        val onKick = tracker.bassLevel(3_570)
        val between = tracker.bassLevel(3_850)
        assertTrue(onKick > 0.6f && between < 0.2f, "on the kick $onKick, between $between")
    }

    @Test
    fun the_default_is_the_background_as_it_always_was() {
        val sleeve = sleeve()
        fun shot(draw: (org.jetbrains.skia.Canvas) -> Unit): Bitmap = Surface.makeRaster(ImageInfo.makeN32Premul(w, h)).use { surface ->
            draw(surface.canvas)
            surface.makeImageSnapshot().use { Bitmap.makeFromImage(it) }
        }
        val drawn = shot { canvas ->
            FluidPainter().use { it.draw(canvas, FluidFrame(w.toFloat(), h.toFloat(), 12f, 12345, FluidLook.DEFAULT, 0f, palette, sleeve, null, 1f)) }
        }
        // The same shader with the numbers it had before there was anything to set, straight onto a canvas.
        val before = shot { canvas ->
            org.jetbrains.skia.RuntimeShaderBuilder(RuntimeEffect.makeForShader(FLUID_SKSL)).use { b ->
                b.setFluidUniforms(w.toFloat(), h.toFloat(), 12f, 12345, sleeve, sleeve, 1f)
                b.uniform("saturation", SATURATION)
                b.uniform("brightness", BRIGHTNESS)
                Paint().use { paint ->
                    paint.shader = b.makeShader(null)
                    canvas.drawRect(Rect.makeWH(w.toFloat(), h.toFloat()), paint)
                }
            }
        }
        for (y in 0 until h step 7) for (x in 0 until w step 7) assertEquals(before.getColor(x, y), drawn.getColor(x, y))
        val plain = FluidLook.DEFAULT
        assertEquals(listOf(0f, 0f, 0f), listOf(plain.vignette, plain.beat, plain.lyricsDim), "nothing laid over it")
    }

    @Test
    fun a_scene_comes_as_it_was_drawn_unless_it_was_changed() {
        assertEquals(FluidLook.of(FluidScene.MESH), FluidLook.DEFAULT.withScene(FluidScene.MESH))
        assertEquals(FluidLook.DEFAULT, FluidLook.DEFAULT.withScene(FluidScene.SAND).withScene(FluidScene.ARTWORK))
        val mine = FluidLook.DEFAULT.copy(speed = 1.37f)
        assertEquals(mine.copy(scene = FluidScene.SILK), mine.withScene(FluidScene.SILK))
    }
}
