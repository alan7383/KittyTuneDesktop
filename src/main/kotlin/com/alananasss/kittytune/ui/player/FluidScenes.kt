package com.alananasss.kittytune.ui.player

import androidx.compose.ui.graphics.Color
import com.alananasss.kittytune.data.local.FluidLook
import com.alananasss.kittytune.data.local.FluidScene
import org.intellij.lang.annotations.Language
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface
import org.jetbrains.skia.VertexMode
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/*
 * The scenes of the Apple Music background other than the turning sleeves (FluidArtworkBackground.kt).
 *
 * The ideas come from Apple Music-like Lyrics (https://github.com/Steve-xmh/applemusic-like-lyrics), which draws
 * the same three families in WebGL: a bent sheet carrying the melted sleeve, folds of colour, and metallic sand.
 * The shaders, the geometry and the numbers here are this project's own.
 */

/** Saturation, brightness, and a ceiling: a white sleeve must still leave white words readable. */
private const val GRADE_SKSL = """
    uniform float saturation;
    uniform float brightness;
    float3 grade(float3 c) {
        const float3 LUMA = float3(0.2126, 0.7152, 0.0722);
        c = max(mix(float3(dot(c, LUMA)), c, saturation), float3(0.0)) * brightness;
        float y = dot(c, LUMA);
        if (y > 0.36) c *= (0.36 + 0.24 * (1.0 - exp(-(y - 0.36) / 0.24))) / y;
        return clamp(c, 0.0, 1.0);
    }
"""

/** Runs over the sheet's own 0..1 coordinates, which the mesh then bends across the screen. */
@Language("GLSL")
internal val MESH_SKSL = """
    uniform shader art;
    uniform float artSize;
    uniform float angle;
    uniform float zoom;
    uniform float gain;
$GRADE_SKSL
    half4 main(float2 uv) {
        // Turning about a point off the middle: about the middle itself, the centre of the screen never changes.
        float2 d = uv - float2(0.28, 0.36);
        float s = sin(angle);
        float c = cos(angle);
        d = float2(d.x * c - d.y * s, d.x * s + d.y * c) * zoom + 0.5;
        return half4(half3(grade(float3(art.eval(d * artSize).rgb) * gain)), 1.0);
    }
"""

/** The four colours travel as OkLab, where halfway between two of them is a colour rather than a grey. */
private const val LAB_SKSL = """
    uniform float4 lab0;
    uniform float4 lab1;
    uniform float4 lab2;
    uniform float4 lab3;
    float3 fromLab(float3 c) {
        float l = c.x + 0.3963377774 * c.y + 0.2158037573 * c.z;
        float m = c.x - 0.1055613458 * c.y - 0.0638541728 * c.z;
        float s = c.x - 0.0894841775 * c.y - 1.2914855480 * c.z;
        l = l * l * l; m = m * m * m; s = s * s * s;
        float3 rgb = float3(
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s);
        return pow(clamp(rgb, 0.0, 1.0), float3(1.0 / 2.2));
    }
"""

@Language("GLSL")
internal val SILK_SKSL = """
    uniform float2 size;
    uniform float time;
    uniform float seed;
    uniform float shape;
    uniform float sheen;
    uniform float pulse;
$LAB_SKSL
$GRADE_SKSL
    half4 main(float2 frag) {
        float2 p = (frag - 0.5 * size) / min(size.x, size.y);
        float lean = seed + 0.35 * sin(time * 0.09);
        p = float2(p.x * cos(lean) - p.y * sin(lean), p.x * sin(lean) + p.y * cos(lean));

        // Each fold bends the cloth the next one is folded in.
        float2 q = p * 1.7;
        float k = 1.0;
        for (int i = 0; i < 4; i++) {
            q.x += shape * (0.46 + 0.08 * pulse) / k * sin(k * 1.9 * q.y + time * (0.30 + 0.05 * k) + seed * 1.7);
            q.y += shape * 0.38 / k * cos(k * 1.6 * q.x - time * (0.24 + 0.04 * k) + seed * 2.3);
            k += 0.75;
        }
        float f = smoothstep(0.08, 0.92, 0.5 + 0.5 * sin(q.x * 2.1 + seed));
        float g = smoothstep(0.08, 0.92, 0.5 + 0.5 * sin(q.y * 1.9 - q.x * 0.6 + 1.3 * seed));
        float3 lab = mix(mix(lab0.xyz, lab1.xyz, f), mix(lab2.xyz, lab3.xyz, f), g);

        // The light: bright along the top of a fold, a little shade in the hollow beside it.
        float fold = sin(q.x * 4.6 + q.y * 3.4 - time * 0.25);
        float ridge = pow(0.5 + 0.5 * fold, 5.0);
        float hollow = pow(0.5 - 0.5 * fold, 2.0);
        lab *= 1.0 - sheen * 0.55 * hollow;
        lab.x += sheen * ridge * (0.17 + 0.14 * pulse);
        return half4(half3(grade(fromLab(lab))), 1.0);
    }
"""

@Language("GLSL")
internal val SAND_SKSL = """
    uniform float2 size;
    uniform float time;
    uniform float seed;
    uniform float shape;
    uniform float sheen;
    uniform float grain;
    uniform float sparkle;
    uniform float pulse;
    uniform float dotPx;
$LAB_SKSL
$GRADE_SKSL
    float hash(float2 p) {
        float3 a = fract(float3(p.xyx) * 0.1031);
        a += dot(a, a.yzx + 33.33);
        return fract((a.x + a.y) * a.z);
    }
    float noise(float2 p) {
        float2 i = floor(p);
        float2 f = p - i;
        f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
        return mix(
            mix(hash(i), hash(i + float2(1.0, 0.0)), f.x),
            mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), f.x), f.y);
    }
    // x: how high the dune is here. y: the slow swell under it, which is what the colour follows.
    float2 dune(float2 p) {
        float swell = noise(p * 1.1 + float2(time * 0.05, -time * 0.03)) * 0.68
            + noise(p * 2.4 - float2(time * 0.04, time * 0.02) + 7.3) * 0.32;
        float run = p.x * 0.6 + p.y * 1.5 + swell * 2.6 * shape + time * 0.07;
        // Long on the windward side and short on the lee, as a dune is.
        float w = fract(run);
        float crest = w < 0.62 ? smoothstep(0.0, 0.62, w) : 1.0 - smoothstep(0.62, 1.0, w);
        return float2(swell * 0.7 + crest * 0.15 * shape + sin(p.y * 34.0 + p.x * 9.0 + swell * 30.0) * 0.0022 * shape, swell);
    }
    half4 main(float2 frag) {
        float2 p = (frag - 0.5 * size) / min(size.x, size.y) * 1.5 + seed * 11.0;
        float2 here = dune(p);
        float e = 0.012;
        float3 n = normalize(float3(here.x - dune(p + float2(e, 0.0)).x, here.x - dune(p + float2(0.0, e)).x, e * 1.5));

        float tone = clamp((here.y - 0.22) / 0.56, 0.0, 1.0) * 3.0;
        float3 lab = tone < 1.0 ? mix(lab0.xyz, lab1.xyz, smoothstep(0.0, 1.0, tone))
            : tone < 2.0 ? mix(lab1.xyz, lab2.xyz, smoothstep(0.0, 1.0, tone - 1.0))
            : mix(lab2.xyz, lab3.xyz, smoothstep(0.0, 1.0, tone - 2.0));

        float sun = time * 0.06 + seed;
        float3 light = normalize(float3(cos(sun) * 0.8, -0.75, 0.75));
        float lit = max(dot(n, light), 0.0);
        float gloss = pow(max(dot(n, normalize(light + float3(0.0, 0.0, 1.0))), 0.0), 18.0);
        lab *= 0.58 + 0.52 * lit;
        lab.x += sheen * gloss * (0.16 + 0.10 * pulse);

        // Two sizes of grain on whole pixels, so it stays as fine as the screen allows.
        float2 cell = floor(frag / dotPx);
        lab.x += grain * ((hash(cell) - 0.5) * 0.075 + (hash(floor(frag / (dotPx * 2.0)) + 91.7) - 0.5) * 0.045);

        // A few grains face the light at any moment, each in its own time, most of them near a crest.
        float pick = hash(cell + 311.0);
        if (pick > 0.984) {
            float blink = 0.5 + 0.5 * sin(time * (0.9 + 2.0 * hash(cell + 17.0)) + 6.2832 * hash(cell + 53.0));
            lab.x += sparkle * pow(blink, 9.0) * (0.12 + 0.75 * lit * lit) * (0.8 + 0.8 * pulse);
        }
        return half4(half3(grade(fromLab(lab))), 1.0);
    }
"""

/** Darker corners and the dimming under the lyrics, over any scene, with a grain that keeps the ramps from banding. */
@Language("GLSL")
internal val VEIL_SKSL = """
    uniform float2 size;
    uniform float vignette;
    uniform float dim;
    half4 main(float2 frag) {
        float2 d = frag / size - 0.5;
        float a = 1.0 - (1.0 - dim) * (1.0 - vignette * 0.62 * smoothstep(0.28, 0.82, length(d)));
        a += (fract(52.9829189 * fract(dot(frag, float2(0.06711056, 0.00583715)))) - 0.5) / 128.0 * step(0.001, a);
        return half4(0.0, 0.0, 0.0, half(clamp(a, 0.0, 1.0)));
    }
"""

/**
 * A sheet pinned at the edges of the screen and pulled about everywhere else.
 *
 * Between the control points it is a bicubic Hermite patch: each point says where the sheet is and which way it
 * runs there. Because the border stays on the border, the sheet covers the screen however hard it is pulled.
 */
internal class FluidMesh(seed: Int) {
    private class Pin(val x: Float, val y: Float, val dx: Float, val dy: Float, val turnU: Float, val turnV: Float, val pullU: Float, val pullV: Float, val phase: Float)

    private val pins: Array<Pin>
    private val px = FloatArray(PINS * PINS)
    private val py = FloatArray(PINS * PINS)
    private val ux = FloatArray(PINS * PINS)
    private val uy = FloatArray(PINS * PINS)
    private val vx = FloatArray(PINS * PINS)
    private val vy = FloatArray(PINS * PINS)

    /** x, y of every vertex, refilled by [bend]. */
    val positions = FloatArray(SIDE * SIDE * 2)

    init {
        val random = Random(seed)
        fun around(reach: Float) = (random.nextFloat() * 2f - 1f) * reach
        pins = Array(PINS * PINS) { index ->
            val col = index % PINS
            val row = index / PINS
            val onSide = col == 0 || col == PINS - 1
            val onTop = row == 0 || row == PINS - 1
            Pin(
                x = col / (PINS - 1f),
                y = row / (PINS - 1f),
                dx = if (onSide) 0f else around(0.34f) * CELL,
                dy = if (onTop) 0f else around(0.34f) * CELL,
                // Along an edge the sheet runs straight, or it would pull away from it.
                turnU = if (onTop) 0f else around(1.05f),
                turnV = if (onSide) 0f else around(1.05f),
                pullU = if (onTop) 1f else 1.1f + random.nextFloat() * 1.1f,
                pullV = if (onSide) 1f else 1.1f + random.nextFloat() * 1.1f,
                phase = random.nextFloat() * 6.2831855f,
            )
        }
    }

    /** Where the sheet is at [seconds], on a [width] x [height] canvas, bent by [shape] (0 is flat, 1 as drawn). */
    fun bend(width: Float, height: Float, seconds: Float, shape: Float) {
        pins.forEachIndexed { i, pin ->
            val sway = sin(seconds * 0.17f + pin.phase)
            px[i] = pin.x + pin.dx * shape * (1f + 0.35f * sway)
            py[i] = pin.y + pin.dy * shape * (1f + 0.35f * cos(seconds * 0.13f + pin.phase))
            val a = (if (pin.turnU == 0f) 0f else pin.turnU + 0.3f * sway) * shape
            val b = (if (pin.turnV == 0f) 0f else pin.turnV - 0.3f * sway) * shape
            val pullU = (1f + (pin.pullU - 1f) * shape) * CELL
            val pullV = (1f + (pin.pullV - 1f) * shape) * CELL
            ux[i] = cos(a) * pullU
            uy[i] = sin(a) * pullU
            vx[i] = -sin(b) * pullV
            vy[i] = cos(b) * pullV
        }
        var out = 0
        for (row in 0 until SIDE) {
            val pr = minOf(row / STEPS, PINS - 2)
            val v = BASIS[row - pr * STEPS]
            for (col in 0 until SIDE) {
                val pc = minOf(col / STEPS, PINS - 2)
                val u = BASIS[col - pc * STEPS]
                val a = pr * PINS + pc
                positions[out++] = patch(px, ux, vx, a, u, v) * width
                positions[out++] = patch(py, uy, vy, a, u, v) * height
            }
        }
    }

    private fun patch(p: FloatArray, du: FloatArray, dv: FloatArray, a: Int, u: FloatArray, v: FloatArray): Float {
        val b = a + 1
        val c = a + PINS
        val d = c + 1
        return v[0] * (u[0] * p[a] + u[1] * p[b] + u[2] * du[a] + u[3] * du[b]) +
            v[1] * (u[0] * p[c] + u[1] * p[d] + u[2] * du[c] + u[3] * du[d]) +
            v[2] * (u[0] * dv[a] + u[1] * dv[b]) +
            v[3] * (u[0] * dv[c] + u[1] * dv[d])
    }

    companion object {
        /** Control points a side, and how many steps each patch between them is drawn in. */
        private const val PINS = 5
        private const val STEPS = 12
        private const val CELL = 1f / (PINS - 1)
        const val SIDE = (PINS - 1) * STEPS + 1

        /** The four Hermite weights at each step: the two ends, then the two directions. */
        private val BASIS = Array(STEPS + 1) {
            val t = it / STEPS.toFloat()
            val t2 = t * t
            val t3 = t2 * t
            floatArrayOf(2 * t3 - 3 * t2 + 1, -2 * t3 + 3 * t2, t3 - 2 * t2 + t, t3 - t2)
        }

        val TEXTURE = FloatArray(SIDE * SIDE * 2) { i ->
            val vertex = i / 2
            (if (i % 2 == 0) vertex % SIDE else vertex / SIDE) / (SIDE - 1f)
        }

        val INDICES = ShortArray((SIDE - 1) * (SIDE - 1) * 6).also { out ->
            var i = 0
            for (row in 0 until SIDE - 1) for (col in 0 until SIDE - 1) {
                val a = row * SIDE + col
                val b = a + 1
                val c = a + SIDE
                val d = c + 1
                for (corner in intArrayOf(a, b, c, b, d, c)) out[i++] = corner.toShort()
            }
        }
    }
}

/** The sleeve boiled down to a handful of soft colours, still where the sleeve had them. */
internal const val MELTED_PX = 48

internal fun meltSleeve(image: Image): Pair<Image, Shader> {
    val target = Rect.makeWH(MELTED_PX.toFloat(), MELTED_PX.toFloat())
    val melted = Surface.makeRaster(ImageInfo.makeN32Premul(MELTED_PX, MELTED_PX)).use { surface ->
        Paint().use { paint ->
            paint.imageFilter = ImageFilter.makeBlur(3.2f, 3.2f, FilterTileMode.MIRROR)
            surface.canvas.saveLayer(target, paint)
            surface.canvas.drawImageRect(
                image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), target, SamplingMode.LINEAR, null, true,
            )
            surface.canvas.restore()
        }
        surface.makeImageSnapshot()
    }
    return melted to melted.makeShader(FilterTileMode.MIRROR, FilterTileMode.MIRROR, SamplingMode.MITCHELL)
}

/** A stand-in sleeve in [colors], for showing the scenes where there is no record. */
internal fun sketchSleeve(colors: List<Color>): FluidTexture {
    val image = Surface.makeRaster(ImageInfo.makeN32Premul(64, 64)).use { surface ->
        Paint().use { paint ->
            colors.forEachIndexed { i, color ->
                paint.color = org.jetbrains.skia.Color.makeRGB((color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt())
                surface.canvas.drawRect(Rect.makeXYWH((i % 2) * 32f, (i / 2) * 32f, 32f, 32f), paint)
            }
        }
        surface.makeImageSnapshot()
    }
    return FluidTexture(image, image.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR), 64f, 64f)
}

/** One frame of a scene, everything already decided. */
internal class FluidFrame(
    val width: Float,
    val height: Float,
    val seconds: Float,
    val seed: Int,
    val look: FluidLook,
    /** 0..1, how hard the bass is pushing, with the setting already applied. */
    val pulse: Float,
    val colors: List<Color>,
    val current: FluidTexture?,
    val previous: FluidTexture?,
    val fade: Float,
    /** Device pixels a dp, so the sand's grain is no coarser on a dense screen. */
    val density: Float = 1f,
)

/** Draws the scenes. Holds the Skia objects a frame would otherwise build again; [close] frees them. */
internal class FluidPainter : AutoCloseable {
    private val builders = HashMap<FluidScene, RuntimeShaderBuilder?>()
    private var veil: RuntimeShaderBuilder? = null
    private val paint = Paint().apply { isDither = true }

    private fun builder(scene: FluidScene): RuntimeShaderBuilder? = builders.getOrPut(scene) {
        effects.getValue(scene).value?.let(::RuntimeShaderBuilder)
    }

    /** False when this scene cannot be drawn here (no sleeve yet, or a driver that refuses the shader). */
    fun canDraw(scene: FluidScene, hasSleeve: Boolean): Boolean =
        effects.getValue(scene).value != null && (hasSleeve || scene == FluidScene.SILK || scene == FluidScene.SAND)

    fun draw(canvas: Canvas, frame: FluidFrame) {
        if (frame.width < 1f || frame.height < 1f) return
        val b = builder(frame.look.scene) ?: return
        paint.alpha = 255
        // The turning sleeves are blurred afterwards, which leaves no bands to break up.
        paint.isDither = frame.look.scene != FluidScene.ARTWORK
        when (frame.look.scene) {
            FluidScene.ARTWORK -> {
                val current = frame.current ?: return
                b.setFluidUniforms(
                    frame.width, frame.height, frame.seconds, frame.seed, current, frame.previous ?: current, frame.fade,
                    frame.look, frame.pulse,
                )
                fill(canvas, b, frame)
            }
            FluidScene.MESH -> {
                val current = frame.current ?: return
                val previous = frame.previous
                if (previous != null && frame.fade < 1f) drawSheet(canvas, b, frame, previous, 1f)
                drawSheet(canvas, b, frame, current, if (previous == null) 1f else frame.fade)
            }
            FluidScene.SILK, FluidScene.SAND -> {
                b.uniform("size", frame.width, frame.height)
                b.uniform("time", frame.seconds)
                b.uniform("seed", (frame.seed and 0xFFFF) / 65536f * 6.2831855f)
                b.uniform("shape", frame.look.shape)
                b.uniform("sheen", frame.look.sheen)
                b.uniform("pulse", frame.pulse)
                b.uniform("saturation", 1.12f * frame.look.saturation)
                b.uniform("brightness", frame.look.brightness)
                for (i in 0 until 4) {
                    val lab = oklab(frame.colors.getOrElse(i) { frame.colors.lastOrNull() ?: Color.DarkGray })
                    b.uniform(LAB_NAMES[i], lab[0], lab[1], lab[2], 0f)
                }
                if (frame.look.scene == FluidScene.SAND) {
                    b.uniform("grain", frame.look.grain)
                    b.uniform("sparkle", frame.look.sparkle)
                    b.uniform("dotPx", frame.density.coerceAtLeast(1f))
                }
                fill(canvas, b, frame)
            }
        }
    }

    private fun fill(canvas: Canvas, builder: RuntimeShaderBuilder, frame: FluidFrame) {
        paint.shader = runCatching { builder.makeShader(null) }.getOrNull() ?: return
        canvas.drawRect(Rect.makeWH(frame.width, frame.height), paint)
    }

    private fun drawSheet(canvas: Canvas, b: RuntimeShaderBuilder, frame: FluidFrame, sleeve: FluidTexture, alpha: Float) {
        val (_, shader) = sleeve.melted
        b.child("art", shader)
        b.uniform("artSize", MELTED_PX.toFloat())
        b.uniform("angle", frame.seconds * 0.16f + (sleeve.meshSeed and 0xFF) / 256f * 6.2831855f + frame.pulse * 0.10f)
        b.uniform("zoom", 1.12f - frame.pulse * 0.16f)
        b.uniform("gain", 1f + frame.pulse * 0.12f)
        b.uniform("saturation", 1.55f * frame.look.saturation)
        b.uniform("brightness", 0.88f * frame.look.brightness)
        paint.shader = runCatching { b.makeShader(null) }.getOrNull() ?: return
        paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        sleeve.mesh.bend(frame.width, frame.height, frame.seconds, frame.look.shape)
        // The colours come from the shader alone; without vertex colours the blend mode has nothing to mix.
        canvas.drawVertices(VertexMode.TRIANGLES, sleeve.mesh.positions, null, FluidMesh.TEXTURE, FluidMesh.INDICES, BlendMode.MODULATE, paint)
        paint.alpha = 255
    }

    fun drawVeil(canvas: Canvas, width: Float, height: Float, vignette: Float, dim: Float) {
        if (vignette <= 0f && dim <= 0f) return
        val b = veil ?: veilEffect.value?.let(::RuntimeShaderBuilder)?.also { veil = it } ?: return
        b.uniform("size", width, height)
        b.uniform("vignette", vignette)
        b.uniform("dim", dim)
        paint.alpha = 255
        paint.isDither = true
        paint.shader = runCatching { b.makeShader(null) }.getOrNull() ?: return
        canvas.drawRect(Rect.makeWH(width, height), paint)
    }

    override fun close() {
        builders.values.forEach { it?.close() }
        builders.clear()
        veil?.close()
        veil = null
        paint.close()
    }

    private companion object {
        val LAB_NAMES = arrayOf("lab0", "lab1", "lab2", "lab3")
        fun compile(sksl: String) = lazy {
            runCatching { RuntimeEffect.makeForShader(sksl) }
                .onFailure { System.err.println("[background] a scene's shader does not compile: ${it.message}") }
                .getOrNull()
        }
        val effects = mapOf(
            FluidScene.MESH to compile(MESH_SKSL),
            FluidScene.ARTWORK to compile(FLUID_SKSL),
            FluidScene.SILK to compile(SILK_SKSL),
            FluidScene.SAND to compile(SAND_SKSL),
        )
        val veilEffect = compile(VEIL_SKSL)
    }
}

/** sRGB to OkLab, for colours that will be mixed. */
internal fun oklab(color: Color): FloatArray {
    fun linear(v: Float) = v.coerceIn(0f, 1f).pow(2.2f)
    val r = linear(color.red)
    val g = linear(color.green)
    val b = linear(color.blue)
    val l = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
    val m = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
    val s = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)
    return floatArrayOf(
        0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s,
        1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s,
        0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s,
    )
}

/**
 * The bass as the background feels it: up at once with the kick, down slowly after it, so a beat reads as a push
 * and not as a flicker.
 */
internal class BassFollower {
    var level = 0f
        private set

    fun step(dt: Float, target: Float): Float {
        val tau = if (target > level) 0.07f else 0.38f
        level += (target - level) * (1f - kotlin.math.exp(-dt / tau))
        return level
    }
}
