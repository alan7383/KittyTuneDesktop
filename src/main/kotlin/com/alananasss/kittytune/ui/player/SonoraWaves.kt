package com.alananasss.kittytune.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import org.intellij.lang.annotations.Language
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/**
 * Sonora's ambient background, ported from its `waves.wgsl` (crates/ui/shaders) with the same constants: five soft
 * pools of colour, taken from the sleeve, swelling, splitting and dissolving over a dark stage, with nothing sharper
 * than a heavy blur. The plane is turned by an angle read off slow noise about a wandering pivot, pushed by more noise
 * and rolled by crossed sines; each colour pools where its own noise runs high. A vignette frames it and a soft
 * ceiling presses back light, so the words stay readable over any sleeve.
 *
 * Like Sonora it is drawn at a quarter of the size and stretched back (nothing in it is sharper than the stretch), and
 * it only drifts while the music plays.
 */
@Language("GLSL")
private val WAVES_SKSL = """
    uniform float2 size;
    uniform float time;
    uniform half4 c0;
    uniform half4 c1;
    uniform half4 c2;
    uniform half4 c3;
    uniform half4 c4;
    uniform half4 stage;

    const float PEAK = 0.72;
    const float DENSITY = 3.0;
    const float SOFT = 2.2;
    const float VIGNETTE = 0.6;
    const float CEILING = 0.18;

    float2 hash2(float2 p) {
        p = float2(dot(p, float2(127.1, 311.7)), dot(p, float2(269.5, 183.3)));
        return -1.0 + 2.0 * fract(sin(p) * 43758.5453123);
    }

    // Gradient noise, about -0.7..0.7.
    float gnoise(float2 p) {
        float2 i = floor(p);
        float2 f = fract(p);
        float2 u = f * f * (3.0 - 2.0 * f);
        float a = dot(hash2(i), f);
        float b = dot(hash2(i + float2(1.0, 0.0)), f - float2(1.0, 0.0));
        float c = dot(hash2(i + float2(0.0, 1.0)), f - float2(0.0, 1.0));
        float d = dot(hash2(i + float2(1.0, 1.0)), f - float2(1.0, 1.0));
        return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
    }

    float2 rotate(float2 v, float a) {
        float s = sin(a);
        float c = cos(a);
        return float2(c * v.x - s * v.y, s * v.x + c * v.y);
    }

    float pool(float2 q, float scale, float2 seed, float2 drift) {
        float reach = 0.4 * SOFT;
        return smoothstep(0.2 - reach, 0.2 + reach, gnoise(q * scale + seed + drift));
    }

    half4 main(float2 pos) {
        float t = time;
        float2 p = (pos - size * 0.5) / max(sqrt(size.x * size.y), 1.0) * DENSITY;

        float2 pivot = float2(0.23 + 0.3 * sin(t * 0.031), -0.17 + 0.25 * cos(t * 0.023));
        float turn = 1.2 * gnoise(p * 0.55 + float2(t * 0.045, 3.1));
        float2 q = rotate(p - pivot, turn) + pivot;
        q += 0.26 * float2(
            gnoise(q * 1.05 + float2(0.0, t * 0.06)),
            gnoise(q * 1.05 + float2(5.2, -t * 0.05))
        );
        q.x += 0.07 * sin(q.y * 2.2 + t * 0.21);
        q.y += 0.06 * sin(q.x * 2.9 - t * 0.17);

        float3 color = stage.rgb;
        color = mix(color, c0.rgb, PEAK * pool(q, 1.1, float2(1.3, 0.0), float2(t * 0.05, 0.0)));
        color = mix(color, c1.rgb, PEAK * pool(q, 1.3, float2(-4.7, 2.2), float2(0.0, -t * 0.055)));
        color = mix(color, c2.rgb, PEAK * pool(q, 1.0, float2(7.1, -3.4), float2(-t * 0.045, 0.0)));
        color = mix(color, c3.rgb, PEAK * pool(q, 1.2, float2(-2.6, -6.3), float2(0.0, t * 0.04)));
        color = mix(color, c4.rgb, PEAK * pool(q, 1.15, float2(9.4, 5.8), float2(t * 0.035, -t * 0.03)));

        float2 uv = pos / size;
        float edge = length((uv - float2(0.5)) * 2.0) * 0.7071;
        color *= 1.0 - VIGNETTE * smoothstep(0.15, 1.0, edge);

        float level = dot(color, float3(0.2126, 0.7152, 0.0722));
        if (level > CEILING) {
            color *= (CEILING + (level - CEILING) * 0.35) / level;
        }
        // One 8 bit step of noise, so the dark gradients do not band.
        color += (fract(sin(dot(pos, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
        return half4(half3(color), 1.0);
    }
"""

private val wavesEffect: RuntimeEffect? by lazy { runCatching { RuntimeEffect.makeForShader(WAVES_SKSL) }.getOrNull() }

/** How many times smaller each side of the field is drawn before it is stretched over the screen, as in Sonora. */
private const val FIELD_SHRINK = 4f

/**
 * The field behind the Sonora full player. [colors] are its five pools, already shaded (see [sonoraWaveColors]);
 * [seconds] is the drift, which the caller advances only while music plays.
 */
@Composable
internal fun SonoraWavesBackground(colors: List<Color>, stage: Color, seconds: () -> Float, modifier: Modifier = Modifier) {
    val effect = wavesEffect
    if (effect == null) {
        Box(modifier.drawBehind { drawRect(colors.firstOrNull() ?: stage) })
        return
    }
    val builder = remember(effect) { RuntimeShaderBuilder(effect) }
    val paint = remember { Paint() }
    DisposableEffect(builder, paint) { onDispose { builder.close(); paint.close() } }
    BoxWithConstraints(modifier) {
        Box(
            Modifier
                .size(maxWidth / FIELD_SHRINK, maxHeight / FIELD_SHRINK)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = FIELD_SHRINK
                    scaleY = FIELD_SHRINK
                }
                .drawBehind {
                    fun Color.put(name: String) = builder.uniform(name, red, green, blue, 1f)
                    builder.uniform("size", size.width, size.height)
                    builder.uniform("time", seconds())
                    colors.getOrElse(0) { stage }.put("c0")
                    colors.getOrElse(1) { stage }.put("c1")
                    colors.getOrElse(2) { stage }.put("c2")
                    colors.getOrElse(3) { stage }.put("c3")
                    colors.getOrElse(4) { stage }.put("c4")
                    stage.put("stage")
                    val shader = runCatching { builder.makeShader(null) }.getOrNull() ?: return@drawBehind
                    paint.shader = shader
                    drawIntoCanvas { it.nativeCanvas.drawRect(Rect.makeWH(size.width, size.height), paint) }
                },
        )
    }
}

/**
 * Sonora's five field colours (`ambient::colors`): the sleeve's accent pulled into a calm range, a lighter and a
 * darker version of it, a deep one turned a step round the wheel, and the sleeve's second colour, layered in the order
 * Sonora stacks them and each cut by the dark overlay (55%) that keeps lyrics readable.
 */
internal fun sonoraWaveColors(accent: Color, second: Color?): List<Color> {
    val a = hsl(accent)
    val base = Hsl(a.h, (a.s * 0.9f + 0.04f).coerceIn(0.45f, 0.75f), (0.40f + (a.l - 0.45f) * 0.5f).coerceIn(0.28f, 0.52f))
    val secondHsl = second?.let { hsl(it) }?.let { Hsl(it.h, (it.s * 0.9f).coerceIn(0.4f, 0.72f), (0.38f + (it.l - 0.45f) * 0.5f).coerceIn(0.28f, 0.5f)) }
        ?: Hsl(0.06f, 0.12f, 0.16f)
    val highlight = base.copy(l = (base.l + 0.14f).coerceIn(0.3f, 0.62f), s = (base.s - 0.08f).coerceIn(0.4f, 0.75f))
    val shadow = base.copy(l = (base.l - 0.13f).coerceIn(0.18f, 0.45f), s = (base.s + 0.04f).coerceIn(0.45f, 0.8f))
    val deep = base.copy(h = (base.h + 0.97f) % 1f, l = (base.l - 0.16f).coerceIn(0.16f, 0.4f), s = (base.s - 0.02f).coerceIn(0.4f, 0.78f))
    return listOf(base, highlight, shadow, deep, secondHsl).map { shaded(it.toColor()) }
}

/** The stage the pools lie on: Sonora's dark neutral, cut by the same overlay. */
internal val SONORA_STAGE: Color = shaded(Hsl(0.06f, 0.12f, 0.13f).toColor())

private fun shaded(c: Color): Color = Color(c.red * (1f - SHADE), c.green * (1f - SHADE), c.blue * (1f - SHADE), 1f)

/** How much of the field the dark overlay takes away. */
private const val SHADE = 0.55f

private data class Hsl(val h: Float, val s: Float, val l: Float) {
    fun toColor(): Color = Color.hsl((h.mod(1f)) * 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

private fun hsl(c: Color): Hsl {
    val r = c.red; val g = c.green; val b = c.blue
    val max = maxOf(r, g, b); val min = minOf(r, g, b)
    val l = (max + min) / 2f
    if (max == min) return Hsl(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        r -> ((g - b) / d + (if (g < b) 6f else 0f))
        g -> ((b - r) / d + 2f)
        else -> ((r - g) / d + 4f)
    } / 6f
    return Hsl(h, s, l)
}

