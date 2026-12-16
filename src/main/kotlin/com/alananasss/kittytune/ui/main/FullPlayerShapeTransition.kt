package com.alananasss.kittytune.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.lerp
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.SamplingMode
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * The full player's way in and out, after illogical-impulse's "material shape" overview (the SUPER-key one).
 *
 * There, the wallpaper is cut down to a Material 3 shape that shrinks in from past the screen's corners, turning back
 * to 0° as it goes, while the wallpaper inside it settles from 1.0 to 0.94 and a solid backdrop fades in around it. The
 * overview stops once the shape has reached its resting size in the middle of the screen.
 *
 * Here the app is the wallpaper and the full player is the backdrop, and the motion is carried through to the end:
 * - **in**: the app is cut down to the shape, which shrinks all the way to nothing, leaving only the full player;
 * - **out**: the app comes back as the shape, growing from nothing in the middle until it is past every corner.
 *
 * [progress] is 0 with the app showing everywhere and 1 with only the full player. The shape and the angle it starts
 * from are picked at random again each time the full player has finished leaving, never half-way through.
 */
@Stable
internal class FullPlayerShapeTransition(private val random: Random = Random.Default) {

    val progress = Animatable(0f)

    private var shapeIndex by mutableIntStateOf(random.nextInt(SHAPE_COUNT))
    private var initialAngle by mutableFloatStateOf(randomAngle())

    private val matrix = Matrix()

    /**
     * True while the full player gets ready behind a shape that still covers the window, before the clock starts.
     * The player is then drawn (half-opaque, hidden) and the app goes through its shrinking filter at full size, so
     * that each has been drawn, and its GPU programs made, before the clock starts rather than on the transition's
     * first frames, which were the slow ones of the first way in (up to 42 ms in the native build).
     */
    var warming by mutableStateOf(false)

    // Written by the warmup draw pass and read by the frame clock on the UI thread.
    var warmedSize = Size.Zero

    /** The next shape and starting angle, for the next time round. Only once the full player is gone. */
    fun pickRandomShape() {
        var next = random.nextInt(SHAPE_COUNT)
        if (SHAPE_COUNT > 1 && next == shapeIndex) next = (next + 1 + random.nextInt(SHAPE_COUNT - 1)) % SHAPE_COUNT
        shapeIndex = next
        initialAngle = randomAngle()
    }

    /** How large the app is drawn inside the cutout: `1 − 0.06 × progress`, so 1.0 → 0.94. */
    fun contentScale(progress: Float): Float = 1f - CONTENT_SHRINK * progress

    /**
     * Applies [contentScale] to the app's layer at [progress].
     *
     * Mid-way, the app is drawn at full size and the finished picture is shrunk on the GPU, around the middle of
     * the window. Shrunk as a layer's own scale instead, the app was drawn at a new size on every frame, and Skia
     * rasterised every glyph on screen again at that size, on the CPU: frames of 12 to 20 ms where the window
     * otherwise keeps to 4 ms (240 Hz, measured with PresentMon).
     *
     * Once the full player covers the whole window the app is not drawn at all (an alpha of 0, which Skia skips).
     * Drawn, it went on costing its whole picture on every frame of the full player, under it, unseen; and settling
     * at a plain 0.94 had every glyph on screen rasterised again at that size, for nothing.
     */
    fun applyContentScale(scope: GraphicsLayerScope, progress: Float) {
        val scale = contentScale(progress)
        val size = scope.size
        scope.alpha = if (progress >= 1f) 0f else 1f
        val moving = (progress > 0f && progress < 1f) || (warming && progress <= 0f)
        if (!moving || size.width <= 0f || size.height <= 0f) {
            scope.scaleX = if (progress >= 1f) 1f else scale
            scope.scaleY = if (progress >= 1f) 1f else scale
            scope.renderEffect = null
            return
        }
        scope.scaleX = 1f
        scope.scaleY = 1f
        scope.renderEffect = ImageFilter.makeMatrixTransform(
            Matrix33(
                scale, 0f, size.width / 2f * (1f - scale),
                0f, scale, size.height / 2f * (1f - scale),
                0f, 0f, 1f,
            ),
            SamplingMode.LINEAR,
            null,
        ).asComposeRenderEffect()
    }

    /**
     * The full player's opacity over the backdrop colour. The overview fades its backdrop in with the progress, but
     * there nothing shows outside the shape; here the app would, and the shape would be lost in a cross-fade. So the
     * colour is opaque around the shape throughout, and the player only comes in over it once the shape has mostly
     * closed (and leaves first on the way out, so the shape grows back over plain colour).
     */
    fun playerAlpha(progress: Float): Float = ((progress - PLAYER_FADE_START) / (1f - PLAYER_FADE_START)).coerceIn(0f, 1f)

    fun backdropColor(themeColor: Color, target: Color?, progress: Float): Color {
        if (target == null || progress <= 0f) return themeColor
        if (progress >= PLAYER_FADE_START) return target
        return lerp(themeColor, target, FastOutSlowInEasing.transform(progress / PLAYER_FADE_START))
    }

    /** Whether the full player has a hole in it at [progress]: everywhere short of fully open. */
    fun hasCutout(progress: Float): Boolean = progress < 1f

    /**
     * The shape the app shows through at [progress], centred on a [size] window, written into [into].
     *
     * The same formulas as the overview, except that the mask's target scale is 0 instead of 1.15, so the shape
     * closes completely:
     * - `D = min(w, h) × 0.72`
     * - `initialScale`: see [initialMaskScale]
     * - `scale = initialScale × (1 − progress)`
     * - `angle = initialAngle × (1 − progress)`
     */
    fun cutout(size: Size, progress: Float, into: Path) {
        into.rewind()
        val maskScale = initialMaskScale(size, shapeIndex) * (1f - progress)
        if (maskScale <= 0f) return
        val extent = maskTargetDiameter(size) * maskScale
        val unit = unitPath(shapeIndex)
        val bounds = unit.getBounds()
        val fit = extent / max(bounds.width, bounds.height).coerceAtLeast(1e-3f)
        matrix.reset()
        matrix.translate(size.width / 2f, size.height / 2f)
        matrix.rotateZ(initialAngle * (1f - progress))
        matrix.scale(fit, fit)
        matrix.translate(-bounds.center.x, -bounds.center.y)
        into.addPath(unit)
        into.transform(matrix)
    }

    /**
     * The scale at which [index]'s innermost dips are just past every corner, plus a sliver.
     *
     * The overview uses `max(3.6, hypot(w, h) / (D × 0.40))`, which is generous: its shape stops at 1.15, so a start
     * well off screen costs it little. This one runs to nothing, and that generous start left the first third of the
     * way in with nothing moving on screen. Measured from the shape itself, the edge comes in from the first frame.
     */
    fun initialMaskScale(size: Size, index: Int): Float {
        val inner = innerRadiusOf(index)
        val halfDiagonal = hypot(size.width, size.height) / 2f
        return halfDiagonal / (max(1f, maskTargetDiameter(size)) * inner) * COVER_MARGIN
    }

    private fun randomAngle(): Float =
        (if (random.nextBoolean()) 1f else -1f) * (14f + random.nextFloat() * 8f)

    internal companion object {
        /** Each shape's outline and inner radius, built once for every instance: see [prewarm]. */
        private val cacheLock = Any()
        private val unitPaths = arrayOfNulls<Path>(SHAPE_COUNT)
        private val innerRadii = arrayOfNulls<Float>(SHAPE_COUNT)

        private fun unitPath(index: Int): Path = synchronized(cacheLock) {
            unitPaths[index] ?: polygonPath(shapes[index]).also { unitPaths[index] = it }
        }

        private fun innerRadiusOf(index: Int): Float = synchronized(cacheLock) {
            innerRadii[index] ?: innerRadius(shapes[index]).also { innerRadii[index] = it }
        }

        /** The outline's nearest approach to the centre, as a share of the shape's larger side. */
        private fun innerRadius(polygon: androidx.graphics.shapes.RoundedPolygon): Float {
            val bounds = polygonPath(polygon).getBounds()
            val cx = bounds.center.x
            val cy = bounds.center.y
            var nearest = Float.MAX_VALUE
            for (c in polygon.cubics) {
                for (i in 0..16) {
                    val t = i / 16f
                    val u = 1f - t
                    val x = u * u * u * c.anchor0X + 3 * u * u * t * c.control0X + 3 * u * t * t * c.control1X + t * t * t * c.anchor1X
                    val y = u * u * u * c.anchor0Y + 3 * u * u * t * c.control0Y + 3 * u * t * t * c.control1Y + t * t * t * c.anchor1Y
                    nearest = min(nearest, hypot(x - cx, y - cy))
                }
            }
            return (nearest / max(bounds.width, bounds.height).coerceAtLeast(1e-3f)).coerceIn(0.05f, 0.5f)
        }

        /** The polygon's outline, from its cubics: material3's own `toPath` is composable and this is drawn from a layer. */
        private fun polygonPath(polygon: androidx.graphics.shapes.RoundedPolygon): Path = Path().apply {
            val cubics = polygon.cubics
            if (cubics.isEmpty()) return@apply
            moveTo(cubics[0].anchor0X, cubics[0].anchor0Y)
            for (c in cubics) cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
            close()
        }

        /**
         * Builds every shape's outline and measures it ahead of time, and runs the drawing code a few times, so none
         * of it falls on the first frames of the first transition: building the 18 polygons, sampling their outlines
         * and the first passes through this code, still interpreted by the JVM, all landed there. Meant for a
         * background thread at startup: the outlines and measures are shared by every instance and kept under a
         * lock, and the drawing code runs on a throwaway instance with its own matrix.
         */
        fun prewarm() {
            val scratch = FullPlayerShapeTransition()
            val path = Path()
            val size = Size(1920f, 1080f)
            for (index in 0 until SHAPE_COUNT) scratch.initialMaskScale(size, index)
            for (i in 0..8) scratch.cutout(size, i / 8f, path)
        }

        /** The overview's `Math.round(500 × animationMultiplier)` with the reference's 0.8, and a touch quicker. */
        const val ENTER_MS = 380
        const val EXIT_MS = 360

        private const val PLAYER_FADE_START = 0.6f

        private const val CONTENT_SHRINK = 0.06f

        /**
         * Material 3 Expressive's default spatial curve, `[0.38, 1.21, 0.22, 1.00]`, the overview's. It overshoots
         * past 1 and comes back.
         */
        val ExpressiveDefaultSpatial: Easing = CubicBezierEasing(0.38f, 1.21f, 0.22f, 1f)

        /**
         * The same curve for the way in, cut where it first reaches 1. Beyond that point the shape would have to be
         * smaller than nothing, so the overshoot is the shape vanishing while still moving rather than slowing to a dot.
         */
        val EnterEasing: Easing = run {
            val cut = firstReach(ExpressiveDefaultSpatial)
            Easing { x -> if (x >= 1f) 1f else min(1f, ExpressiveDefaultSpatial.transform(x * cut)) }
        }

        /**
         * The way out: the same cut curve, so the shape grows from nothing over the whole duration. With the whole
         * curve, the shape had covered the window in the first 40% of it and the rest went on an invisible overshoot.
         */
        val ExitEasing: Easing = EnterEasing

        /** Built once: each lookup used to make the list again. */
        @OptIn(ExperimentalMaterial3ExpressiveApi::class)
        private val shapes by lazy { listOf(
            MaterialShapes.Flower,
            MaterialShapes.Cookie9Sided,
            MaterialShapes.Cookie12Sided,
            MaterialShapes.Cookie7Sided,
            MaterialShapes.Cookie6Sided,
            MaterialShapes.SoftBurst,
            MaterialShapes.Burst,
            MaterialShapes.Sunny,
            MaterialShapes.VerySunny,
            MaterialShapes.Puffy,
            MaterialShapes.Clover4Leaf,
            MaterialShapes.Clover8Leaf,
            MaterialShapes.Boom,
            MaterialShapes.SoftBoom,
            MaterialShapes.Bun,
            MaterialShapes.Gem,
            MaterialShapes.ClamShell,
            MaterialShapes.Heart,
        ) }

        const val SHAPE_COUNT = 18

        fun maskTargetDiameter(size: Size): Float = min(size.width, size.height) * 0.72f

        private const val COVER_MARGIN = 1.04f

        private fun firstReach(easing: Easing): Float {
            val steps = 2000
            for (i in 1..steps) {
                val x = i / steps.toFloat()
                if (easing.transform(x) >= 1f) return x
            }
            return 1f
        }
    }
}

/**
 * Raises Skia's GPU resource cache for as long as this is composed: put it in while the full player is coming in
 * or going out, and only then.
 *
 * The native build caps that cache at 64 MB to keep Direct3D memory down while playing (NativeRuntime). The
 * transition needs more at once: the app shrunk as a picture, the full player and its fade, the cut-out layer, a
 * full window each, plus the player's pictures and blurs. Under the cap Skia evicted and rebuilt them on every
 * frame, and the frames of the fade took 6-7 ms where the screen's 240 Hz leaves 4 (PresentMon, 1920x1080). The
 * cache is raised by [TRANSITION_LAYERS] full windows, which kept every frame to 4 ms there (96 MB did too; 64 MB
 * did not), and put back afterwards, when Skia lets go of what it held beyond it.
 */
@Composable
internal fun RaiseGpuCacheForTransition() {
    val renderContext = dev.nucleusframework.window.tao.rememberTaoGpuRenderContext() ?: return
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val layers = window.width.toLong() * window.height.toLong() * 4L * TRANSITION_LAYERS
    DisposableEffect(renderContext, layers) {
        val skia = renderContext.skiaContext
        val previous = runCatching { renderContext.runOnGpuThread { skia.resourceCacheLimit } }.getOrNull()
        val floor = 64L * 1024 * 1024
        val raised = previous != null && layers > 0L
        if (raised) {
            val target = maxOf(previous, floor) + layers
            runCatching { renderContext.runOnGpuThread { skia.resourceCacheLimit = target } }
        }
        onDispose {
            if (raised) runCatching { renderContext.runOnGpuThread { skia.resourceCacheLimit = previous } }
        }
    }
}

/** Full-window layers the transition's cache is raised by: about 50 MB at 1920x1080, 200 MB at 3840x2160. */
private const val TRANSITION_LAYERS = 6L
