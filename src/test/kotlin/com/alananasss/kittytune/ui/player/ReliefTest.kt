package com.alananasss.kittytune.ui.player

import androidx.compose.ui.graphics.Color
import com.alananasss.kittytune.audio.beat.LiveBeatTracker
import com.alananasss.kittytune.audio.beat.LiveSpectrum
import com.alananasss.kittytune.data.local.ReliefLook
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The Relief full player: what it hears, and the map, drawn off screen into build/previews. */
class ReliefTest {
    private val rate = 44_100

    /** Plays [seconds] of [sound] to a map the way the full player does, and hands over every step. */
    private fun play(seconds: Float, motion: ReliefMotion = ReliefMotion(), sound: (Float) -> Float, each: (Float, ReliefMotion) -> Unit = { _, _ -> }): ReliefMotion {
        val tracker = LiveBeatTracker().apply { configure(rate); onFlush(0.0) }
        val spectrum = LiveSpectrum(rate)
        tracker.readHeard(0.0, FloatArray(16))
        // The decoder is half a second ahead of what is heard.
        var decoded = 0
        var heard = 0f
        var n = 0
        while (heard < seconds) {
            val until = ((heard + 0.5f) * rate).toInt()
            while (decoded < until) { tracker.push(sound(decoded / rate.toFloat())); decoded++ }
            tracker.onBufferDone()
            spectrum.step { tracker.readHeard(heard * 1000.0, it) }
            motion.hear(spectrum.levels, spectrum.bands)
            if (++n % 2 == 0) {
                motion.step(true, spectrum.bands.takeIf { spectrum.heard }, 1f / 30f)
                each(heard, motion)
            }
            heard += 1f / 60f
        }
        return motion
    }

    private fun tone(hz: Float, t: Float) = sin(2.0 * PI * hz * t).toFloat()

    /** A kick every half second over soft chords. */
    private fun beatAt(t: Float): Float {
        val k = t % 0.5f
        return 0.7f * tone(58f, t) * exp(-k * 14f) + 0.05f * (tone(330f, t) + tone(415f, t) + tone(880f, t))
    }

    private fun sleeve(): FluidTexture = Surface.makeRaster(ImageInfo.makeN32Premul(256, 256)).use { s ->
        Paint().use { p ->
            fun rect(color: Long, y: Float, h: Float) { p.color = color.toInt(); s.canvas.drawRect(Rect.makeXYWH(0f, y, 256f, h), p) }
            rect(0xFF8A4B12, 0f, 90f)
            rect(0xFFF0A030, 90f, 50f)
            rect(0xFF5C7A1E, 140f, 116f)
            p.color = 0xFFFFE9B0.toInt()
            s.canvas.drawCircle(170f, 100f, 26f, p)
        }
        val image = s.makeImageSnapshot()
        FluidTexture(image, image.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR), 256f, 256f)
    }

    private fun frame(cover: FluidTexture, turn: Float? = null): ReliefFrame {
        fun summit(base: Long, x: Float, rise: Float) = ReliefSummit(cover, Color(base), Color.White, x, 330f, 244f, 340f, rise)
        return ReliefFrame(
            1280f, 800f,
            from = summit(0xFF5A14FF, 884f, 1f - (turn ?: 0f)),
            to = turn?.let { summit(0xFF0A7A5A, 980f, it) },
            spread = turn ?: 0f, originX = 1280f, grain = 1f, footStart = 540f,
            calm = floatArrayOf(240f, 373f, 380f, 260f),
        )
    }

    private fun draw(name: String, frame: ReliefFrame, motion: ReliefMotion, scale: Float = 0.5f): Bitmap =
        Surface.makeRaster(ImageInfo.makeN32Premul((1280 * scale).toInt(), (800 * scale).toInt())).use { surface ->
            ReliefPainter().use { it.draw(surface.canvas, frame, motion, scale) }
            surface.makeImageSnapshot().use { image ->
                val out = File("build/previews/$name.png").apply { parentFile.mkdirs() }
                image.encodeToData(EncodedImageFormat.PNG)!!.use { out.writeBytes(it.bytes) }
                Bitmap.makeFromImage(image)
            }
        }

    @Test
    fun the_shader_compiles() {
        assertNotNull(RuntimeEffect.makeForShader(RELIEF_SKSL))
    }

    @Test
    fun the_map_covers_the_page_and_shows_the_cover() {
        val motion = play(4.1f, sound = ::beatAt)
        val map = draw("relief", frame(sleeve()), motion, 1f)
        for (y in 0 until map.height step 16) for (x in 0 until map.width step 16) assertEquals(255, map.getColor(x, y) ushr 24)
        // The middle of the cover is the sleeve's own orange, and the far corner the song's purple.
        val middle = map.getColor(884, 330)
        assertTrue((middle shr 16 and 0xFF) > 200 && (middle and 0xFF) < 120, "no cover: ${middle.toUInt().toString(16)}")
        val corner = map.getColor(20, 20)
        assertTrue((corner and 0xFF) > 150, "no map: ${corner.toUInt().toString(16)}")
    }

    @Test
    fun one_song_rises_as_the_other_sinks() {
        val motion = play(2f, sound = ::beatAt)
        for (turn in listOf(0.3f, 0.6f)) draw("relief-turn-${(turn * 10).toInt()}", frame(sleeve(), turn), motion, 1f)
    }

    @Test
    fun each_kick_is_felt_and_sends_a_ring() {
        val onKick = mutableListOf<Float>()
        val between = mutableListOf<Float>()
        var rings = 0
        var before = 0f
        play(8f, sound = ::beatAt) { t, m ->
            if (t < 3f) return@play
            val k = t % 0.5f
            if (k in 0.03f..0.1f) onKick += m.beat
            if (k in 0.35f..0.45f) between += m.beat
            val newest = m.swellRadius.min()
            if (newest < before) rings++
            before = newest
        }
        assertTrue(onKick.average() > 0.3 && between.average() < onKick.average() / 2, "on ${onKick.average()}, between ${between.average()}")
        assertTrue(rings in 8..12, "$rings rings for 10 kicks")
    }

    @Test
    fun a_song_without_bass_has_no_kicks() {
        var top = 0f
        play(6f, sound = { t -> 0.2f * (tone(660f, t) + tone(880f, t)) * (0.6f + 0.4f * tone(2f, t)) }) { t, m -> if (t > 2f) top = maxOf(top, m.beat) }
        assertTrue(top < 0.1f, "beat reached $top")
    }

    @Test
    fun the_listeners_amounts_change_how_it_moves() {
        fun top(look: ReliefLook): List<Float> {
            var beat = 0f
            var ring = 0f
            val motion = play(5f, ReliefMotion().apply { this.look = look }, ::beatAt) { _, m -> beat = maxOf(beat, m.beat); ring = maxOf(ring, m.swellHeight.max()) }
            return listOf(beat, ring, motion.time)
        }
        val asDrawn = top(ReliefLook.DEFAULT)
        val deaf = top(ReliefLook(reaction = 0f))
        assertEquals(0f, deaf[0])
        assertEquals(0f, deaf[1])
        assertTrue(deaf[2] > 4.2f, "it should still drift")
        assertTrue(top(ReliefLook(speed = 2f))[2] - 4.2f > (asDrawn[2] - 4.2f) * 1.8f)
    }

    @Test
    fun between_two_steps_it_glides() {
        var last = FloatArray(0)
        var largest = FloatArray(0)
        play(6f, sound = ::beatAt) { _, m ->
            for (at in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                m.show(at)
                val p = m.pose
                // Rings that go out, and what goes round: seen as the map sees it.
                val now = floatArrayOf(p.time, p.radialFlow, p.beat, sin(p.phase(0)), sin(p.subPhase), sin(p.bassFlow * 2 * PI.toFloat() / 5))
                if (last.isNotEmpty()) {
                    if (largest.isEmpty()) largest = FloatArray(now.size)
                    for (i in now.indices) largest[i] = maxOf(largest[i], kotlin.math.abs(now[i] - last[i]))
                }
                last = now
            }
        }
        // A whole step of the strongest kick moves the beat by 0.75: a quarter of it at a time here.
        assertTrue(largest.all { it < 0.25f }, largest.joinToString())
    }

    @Test
    fun it_settles_when_the_music_stops() {
        val motion = play(4f, sound = ::beatAt)
        assertTrue(motion.settling)
        repeat(90) { motion.step(false, null, 1f / 30f) }
        assertFalse(motion.settling, "still moving three seconds after the music stopped")
        val time = motion.time
        motion.step(false, null, 1f / 30f)
        assertEquals(time, motion.time)
    }

    @Test
    fun a_sound_lands_in_its_own_band() {
        fun loudest(hz: Float): Int {
            val spectrum = LiveSpectrum(rate)
            repeat(30) { spectrum.step { into -> for (i in into.indices) into[i] = 0.5f * tone(hz, i / rate.toFloat()); true } }
            return spectrum.levels.indices.maxBy { spectrum.levels[it] }
        }
        val found = listOf(60f, 110f, 250f, 1_000f, 4_000f, 10_000f).map(::loudest)
        assertEquals(found.sorted().distinct(), found)
        assertTrue(found.first() < 4 && found.last() > 27, "$found")
    }

    @Test
    fun silence_is_not_heard() {
        val spectrum = LiveSpectrum(rate)
        repeat(100) { spectrum.step { false } }
        assertFalse(spectrum.heard)
        assertTrue(spectrum.levels.all { it == 0f })
    }
}
