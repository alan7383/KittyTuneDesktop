package com.alananasss.kittytune.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.material3.toPath
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.alananasss.kittytune.core.str
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

// The pieces the full players other than Apple Music's share: the controls that sleep while the pointer rests, the
// cover that turns over to show what plays next (tester's list, 8), the list on its back, and the Material shape
// each song's sleeve is cut to.

/**
 * Whether the full player's controls are awake. They sleep once the pointer has rested a few seconds while music
 * plays, as in Sonora's full screen, and wake as soon as it travels more than a few pixels: a hand resting on a
 * sensitive mouse leaves them asleep.
 */
@Stable
internal class ChromeAwake {
    var awake by mutableStateOf(true)
        internal set
    internal var lastWake by mutableLongStateOf(0L)
    internal var lastPointer = Offset.Unspecified
}

@Composable
internal fun rememberChromeAwake(keepAwake: Boolean): ChromeAwake {
    val chrome = remember { ChromeAwake() }
    LaunchedEffect(chrome.lastWake, keepAwake) {
        chrome.awake = true
        if (keepAwake) return@LaunchedEffect
        delay(CHROME_REST_MS)
        chrome.awake = false
    }
    return chrome
}

/** Wakes [chrome] on a press, or on a move of more than [WAKE_TRAVEL_PX]. Watches without taking anything. */
internal fun Modifier.wakesChrome(chrome: ChromeAwake): Modifier = pointerInput(chrome) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val position = event.changes.firstOrNull()?.position ?: continue
            val travelled = chrome.lastPointer == Offset.Unspecified || (position - chrome.lastPointer).getDistance() > WAKE_TRAVEL_PX
            if (event.type == PointerEventType.Press || (event.type == PointerEventType.Move && travelled)) {
                chrome.lastPointer = position
                chrome.lastWake = System.nanoTime()
            }
        }
    }
}

/** The chrome's opacity: quick to come back, slow to leave. */
@Composable
internal fun chromeAlpha(chrome: ChromeAwake): Float {
    val alpha by animateFloatAsState(
        if (chrome.awake) 1f else 0f,
        tween(if (chrome.awake) 180 else 700),
        label = "chromeAlpha",
    )
    return alpha
}

/** Sonora's own rest: a second without the pointer travelling. */
private const val CHROME_REST_MS = 1_000L
private const val WAKE_TRAVEL_PX = 3f

/**
 * A sleeve that turns over: [front] while [flipped] is false, [back] once it has turned past the edge. Springs
 * through the turn, so it can be sent back mid-way.
 */
@Composable
internal fun FlipCover(
    flipped: Boolean,
    modifier: Modifier = Modifier,
    front: @Composable () -> Unit,
    back: @Composable () -> Unit,
) {
    val turn by animateFloatAsState(
        if (flipped) 180f else 0f,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "coverTurn",
    )
    Box(
        modifier.graphicsLayer {
            rotationY = turn
            cameraDistance = 14f * density
        },
    ) {
        if (turn <= 90f) {
            front()
        } else {
            // Turned back round, or the back would read mirrored.
            Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) { back() }
        }
    }
}

/**
 * What plays after this song, for the back of the sleeve: the next [UP_NEXT_ROWS] tracks of the queue, each played
 * at a click.
 */
@Composable
internal fun UpNextList(
    viewModel: PlayerViewModel,
    titleColor: Color,
    subtitleColor: Color,
    modifier: Modifier = Modifier,
    header: Boolean = true,
) {
    val queue = viewModel.uiQueueState
    val current = viewModel.uiCurrentQueueIndex
    val upcoming = remember(queue, current) {
        queue.withIndex().drop(current + 1).take(UP_NEXT_ROWS).toList()
    }
    LazyColumn(modifier, contentPadding = PaddingValues(vertical = 8.dp)) {
        if (header) item {
            Text(
                str("queue_up_next"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        items(upcoming, key = { (index, track) -> "$index-${track.id}" }) { (index, track) ->
            SongRow(track, titleColor, subtitleColor) { viewModel.skipToQueueItem(index) }
        }
    }
}

private const val UP_NEXT_ROWS = 40

/** A song in a list over the full player: its sleeve, title and artist. */
@Composable
internal fun SongRow(track: com.alananasss.kittytune.domain.Track, titleColor: Color, subtitleColor: Color, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        coil3.compose.AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(subtitleColor.copy(alpha = 0.15f)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(
                track.title.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                track.displayArtist,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The shape a song's sleeve is cut to in the Material 3 full player: one of Material's expressive shapes, the same
 * one every time for the same song (picked from its title and artist, as Essentials' ambient music does), morphing
 * into the next song's shape with a quarter turn when the track changes, and turning slowly while the music plays.
 */
@Stable
internal class TrackShapeState {
    // Observed, so the layer that clips to the shape redraws once the first one is set.
    internal var from by mutableStateOf<RoundedPolygon?>(null)
    internal var to by mutableStateOf<RoundedPolygon?>(null)
    internal val morph = Animatable(1f)
    internal var spin by mutableFloatStateOf(0f)
    private var cachedMorph: Morph? = null
    private var cachedFor: Pair<RoundedPolygon?, RoundedPolygon?>? = null

    internal fun morphOrNull(): Morph? {
        val start = from ?: return null
        val end = to ?: return null
        if (cachedFor != (start to end)) {
            cachedMorph = Morph(start, end)
            cachedFor = start to end
        }
        return cachedMorph
    }

    /** The shape for this frame; read inside a graphics layer, so the morph and the spin redraw without layout. */
    @OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
    fun shape(): Shape {
        val progress = morph.value
        val angle = spin + MORPH_TURN_DEGREES * progress
        return object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                val unit = morphOrNull()?.toPath(progress, Path(), 0)
                    ?: return Outline.Rectangle(androidx.compose.ui.geometry.Rect(Offset.Zero, size))
                val bounds = unit.getBounds()
                val matrix = Matrix()
                matrix.translate(size.width / 2f, size.height / 2f)
                matrix.rotateZ(angle)
                matrix.scale(size.width / bounds.width.coerceAtLeast(1e-3f), size.height / bounds.height.coerceAtLeast(1e-3f))
                matrix.translate(-bounds.center.x, -bounds.center.y)
                unit.transform(matrix)
                return Outline.Generic(unit)
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
private val TRACK_SHAPES: List<RoundedPolygon> by lazy {
    with(androidx.compose.material3.MaterialShapes) {
        listOf(Cookie9Sided, Cookie12Sided, Cookie7Sided, Sunny, Clover8Leaf, SoftBurst, Flower, Gem, PuffyDiamond, Pentagon, Cookie6Sided, Clover4Leaf)
    }
}

/** Material's emphasized easing, for the morph between two songs' shapes. */
private val MORPH_EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val MORPH_MS = 800
private const val MORPH_TURN_DEGREES = 90f

/** Degrees a second the sleeve turns while music plays. */
private const val SPIN_DEGREES_PER_SECOND = 6f

@Composable
internal fun rememberTrackShape(trackKey: Any?, playing: () -> Boolean): TrackShapeState {
    val state = remember { TrackShapeState() }
    val target = remember(trackKey) { TRACK_SHAPES[Math.floorMod(trackKey.hashCode(), TRACK_SHAPES.size)] }
    LaunchedEffect(target) {
        if (state.to == null) {
            state.from = target
            state.to = target
            return@LaunchedEffect
        }
        state.from = state.to
        state.to = target
        state.morph.snapTo(0f)
        state.morph.animateTo(1f, tween(MORPH_MS, easing = MORPH_EASING))
    }
    val angle = rememberPlaybackAngle(playing, SPIN_DEGREES_PER_SECOND)
    androidx.compose.runtime.LaunchedEffect(angle) {
        androidx.compose.runtime.snapshotFlow { angle.value }.collect { state.spin = it }
    }
    return state
}

/**
 * An angle in degrees that turns at [degreesPerSecond] while the music plays and glides to a halt on pause (see
 * PlaybackMotion), stepped on the shared ambient pulse so it asks for no frame of its own.
 */
@Composable
internal fun rememberPlaybackAngle(playing: () -> Boolean, degreesPerSecond: Float, wrap: Float = 360f): androidx.compose.runtime.State<Float> {
    val angle = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val seen = com.alananasss.kittytune.core.LocalWindowSeen.current
    val clock = com.alananasss.kittytune.ui.common.LocalAmbientClock.current
    val motion = remember { com.alananasss.kittytune.ui.common.PlaybackMotion(playing()) }
    LaunchedEffect(seen, clock) {
        if (!seen) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { playing() }.collectLatest { isPlaying ->
            if (!isPlaying && motion.stopped) return@collectLatest
            var last = com.alananasss.kittytune.ui.common.withAmbientFrameNanos(clock) { it }
            while (isPlaying || !motion.stopped) {
                com.alananasss.kittytune.ui.common.withAmbientFrameNanos(clock) { now ->
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    angle.floatValue = (angle.floatValue + dt * motion.step(dt, isPlaying) * degreesPerSecond) % wrap
                    last = now
                }
            }
        }
    }
    return angle
}

/** Clips to [state]'s shape for this frame. */
internal fun Modifier.trackShapeClip(state: TrackShapeState): Modifier = graphicsLayer {
    shape = state.shape()
    clip = true
}

/** A dark Material 3 scheme seeded from the playing sleeve's colour, whatever the app's own theme follows. */
@Composable
internal fun rememberCoverColorScheme(fallbackSeed: Color): ColorScheme {
    val seed = com.alananasss.kittytune.ui.theme.ThemeState.coverSeedColor?.let { Color(it) } ?: fallbackSeed
    return com.materialkolor.rememberDynamicColorScheme(
        seedColor = seed,
        isDark = true,
        isAmoled = false,
        style = com.materialkolor.PaletteStyle.Expressive,
        specVersion = com.materialkolor.dynamiccolor.ColorSpec.SpecVersion.SPEC_2025,
        platform = com.materialkolor.scheme.DynamicScheme.Platform.PHONE,
    )
}
