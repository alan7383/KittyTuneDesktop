package com.alananasss.kittytune.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.theme.ThemeColors
import com.alananasss.kittytune.data.theme.Wallpaper
import com.alananasss.kittytune.data.theme.Wallpapers
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The wallpaper behind the main window and how strongly it is covered, from 0 to 1. */
class WallpaperState(val wallpaper: Wallpaper, val dim: Float, val panels: Float)

/** Null when there is no wallpaper, and in every window but the main one. */
val LocalWallpaper = staticCompositionLocalOf<WallpaperState?> { null }

/**
 * The main window's panels: how round, and how far apart. State rather than composition locals, since the shape is
 * read from many places that only ask for `PanelShape`.
 */
object PanelLook {
    private val prefs = PlayerPreferences()
    var corners by mutableStateOf(prefs.getPanelCorners())
        private set
    var gap by mutableStateOf(prefs.getPanelGap())
        private set

    @Composable
    internal fun Follow() {
        LaunchedEffect(Unit) {
            Prefs.flow.map { prefs.getPanelCorners() to prefs.getPanelGap() }.distinctUntilChanged().collect { (round, space) ->
                corners = round
                gap = space
            }
        }
    }
}

private data class WallpaperPrefs(val file: String?, val blur: Int, val dim: Int, val panels: Int)

private fun PlayerPreferences.readWallpaper() =
    WallpaperPrefs(getWallpaperFile(), getWallpaperBlur(), getWallpaperDim(), getWallpaperPanels())

@Composable
fun ProvideWallpaper(content: @Composable () -> Unit) {
    PanelLook.Follow()
    val prefs = remember { PlayerPreferences() }
    val settings by remember { Prefs.flow.map { prefs.readWallpaper() }.distinctUntilChanged() }
        .collectAsState(initial = remember { prefs.readWallpaper() })
    var loaded by remember { mutableStateOf<Wallpaper?>(null) }
    LaunchedEffect(settings.file, settings.blur) {
        val file = Wallpapers.file(settings.file)
        // The previous image stays up while the next one is prepared, so moving the blur does not flash.
        loaded = if (file == null) null else withContext(Dispatchers.IO) { Wallpapers.load(file, settings.blur) }
    }
    val state = remember(loaded, settings.dim, settings.panels) {
        loaded?.let { WallpaperState(it, settings.dim / 100f, settings.panels / 100f) }
    }
    CompositionLocalProvider(
        LocalWallpaper provides state,
        // Material derives a surface's text colour from its container, and a see-through one matches no role.
        LocalContentColor provides if (state != null) MaterialTheme.colorScheme.onSurface else LocalContentColor.current,
        content = content,
    )
}

/** The colour of the app's panels: see-through over a wallpaper, plain otherwise. */
@Composable
fun panelColor(): Color {
    val scheme = MaterialTheme.colorScheme
    val state = LocalWallpaper.current ?: return scheme.surfaceContainerLow
    return remember(scheme, state) {
        scheme.surfaceContainerLow.copy(alpha = legiblePanelAlpha(scheme, state.wallpaper, state.dim, state.panels))
    }
}

/** What a page paints behind itself: nothing over a wallpaper, since the panel it sits on already does. */
@Composable
fun pageColor(color: Color): Color = if (LocalWallpaper.current != null) color.copy(alpha = 0f) else color

/** [content] with the page colours let through, for the panel the app's pages open in. */
@Composable
fun SeeThroughPages(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val hasWallpaper = LocalWallpaper.current != null
    MaterialTheme(
        colorScheme = remember(scheme, hasWallpaper) {
            if (hasWallpaper) scheme.copy(background = scheme.background.copy(alpha = 0f)) else scheme
        },
        content = content,
    )
}

/**
 * [wanted], raised as far as the text needs to stay readable over the brightest and the darkest parts of the image.
 * A white photo behind a dark theme would otherwise swallow the titles at the low end of the slider.
 */
internal fun legiblePanelAlpha(scheme: ColorScheme, wallpaper: Wallpaper, dim: Float, wanted: Float): Float {
    val grounds = listOf(wallpaper.darkest, wallpaper.brightest).map { scheme.surfaceContainerLowest.copy(alpha = dim).compositeOver(it) }
    var alpha = wanted
    while (alpha < 1f) {
        val panel = scheme.surfaceContainerLow.copy(alpha = alpha)
        val readable = grounds.all {
            val seen = panel.compositeOver(it)
            ThemeColors.contrast(scheme.onSurface, seen) >= 4.5f && ThemeColors.contrast(scheme.onSurfaceVariant, seen) >= 3f
        }
        if (readable) return alpha
        alpha += 0.02f
    }
    return 1f
}

/**
 * Paints [color], or the wallpaper dimmed with it. The image is laid out over the whole window, whatever part of it
 * this element covers, so the title bar and the content below show one continuous picture.
 */
fun Modifier.wallpaperBackdrop(color: Color): Modifier = composed {
    val state = LocalWallpaper.current ?: return@composed drawBehind { drawRect(color) }
    val window = LocalWindowInfo.current.containerSize
    var origin by remember { mutableStateOf(Offset.Zero) }
    val dimming = remember(color, state.dim) { ColorFilter.tint(color.copy(alpha = state.dim), BlendMode.SrcAtop) }
    // onPlaced rather than onGloballyPositioned: the full player's transition scales the app, and following that
    // would slide the picture under it.
    onPlaced { origin = it.positionInWindow() }
        .clipToBounds()
        .drawBehind {
            val whole = if (window.width > 0 && window.height > 0) Size(window.width.toFloat(), window.height.toFloat()) else size
            // Dimmed while it is painted, in one opaque pass: this covers the whole window on every frame.
            drawWallpaper(state.wallpaper.image, Offset(-origin.x, -origin.y), whole, dimming, FilterQuality.Low)
        }
}

/** [image] filling [size] at [topLeft], cropped at the centre. */
internal fun DrawScope.drawWallpaper(
    image: ImageBitmap,
    topLeft: Offset,
    size: Size,
    colorFilter: ColorFilter? = null,
    filterQuality: FilterQuality = FilterQuality.Medium,
) {
    if (size.width < 1f || size.height < 1f) return
    val scale = maxOf(size.width / image.width, size.height / image.height)
    val shown = IntSize(
        (size.width / scale).roundToInt().coerceIn(1, image.width),
        (size.height / scale).roundToInt().coerceIn(1, image.height),
    )
    drawImage(
        image,
        srcOffset = IntOffset((image.width - shown.width) / 2, (image.height - shown.height) / 2),
        srcSize = shown,
        dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        colorFilter = colorFilter,
        filterQuality = filterQuality,
    )
}
