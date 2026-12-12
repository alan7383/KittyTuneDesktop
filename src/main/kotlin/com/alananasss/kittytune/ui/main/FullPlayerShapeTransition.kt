package com.alananasss.kittytune.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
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

    private val unitPaths = arrayOfNulls<Path>(SHAPE_COUNT)
    private val matrix = Matrix()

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
     * The full player's opacity over the backdrop colour. The overview fades its backdrop in with the progress, but
     * there nothing shows outside the shape; here the app would, and the shape would be lost in a cross-fade. So the
     * colour is solid around the shape throughout, and the player only comes in over it once the shape has mostly
     * closed (and leaves first on the way out, so the shape grows back over plain colour).
     */
    fun playerAlpha(progress: Float): Float = ((progress - PLAYER_FADE_START) / (1f - PLAYER_FADE_START)).coerceIn(0f, 1f)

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
        val inner = innerRadii[index] ?: innerRadius(unitPolygon(index)).also { innerRadii[index] = it }
        val halfDiagonal = hypot(size.width, size.height) / 2f
        return halfDiagonal / (max(1f, maskTargetDiameter(size)) * inner) * COVER_MARGIN
    }

    private val innerRadii = arrayOfNulls<Float>(SHAPE_COUNT)

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    private fun unitPolygon(index: Int) = shapes()[index]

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

    private fun randomAngle(): Float =
        (if (random.nextBoolean()) 1f else -1f) * (14f + random.nextFloat() * 8f)

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    private fun unitPath(index: Int): Path = unitPaths[index] ?: polygonPath(shapes()[index]).also { unitPaths[index] = it }

    /** The polygon's outline, from its cubics: material3's own `toPath` is composable and this is drawn from a layer. */
    private fun polygonPath(polygon: androidx.graphics.shapes.RoundedPolygon): Path = Path().apply {
        val cubics = polygon.cubics
        if (cubics.isEmpty()) return@apply
        moveTo(cubics[0].anchor0X, cubics[0].anchor0Y)
        for (c in cubics) cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
        close()
    }

    internal companion object {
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

        @OptIn(ExperimentalMaterial3ExpressiveApi::class)
        private fun shapes() = listOf(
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
        )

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
