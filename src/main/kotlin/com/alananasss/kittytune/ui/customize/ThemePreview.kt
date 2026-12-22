package com.alananasss.kittytune.ui.customize

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import com.alananasss.kittytune.ui.theme.drawWallpaper
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.theme.KittyTheme
import com.alananasss.kittytune.data.theme.Wallpaper
import com.alananasss.kittytune.data.theme.Wallpapers
import com.alananasss.kittytune.ui.theme.legiblePanelAlpha
import com.alananasss.kittytune.ui.theme.previewScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Everything a preview is drawn from. */
class ThemeLook(
    val scheme: ColorScheme,
    val wallpaper: Wallpaper?,
    val dim: Float,
    val panels: Float,
    val corners: Int,
    val gap: Int,
    val floatingBar: Boolean,
)

private const val WIDTH = 960
private const val HEIGHT = 600
internal const val PREVIEW_RATIO = WIDTH.toFloat() / HEIGHT

/** A preview is a few hundred pixels wide; so is the wallpaper behind it. */
private const val PREVIEW_WALLPAPER = 720

/** [live] replaces the one worked out from the theme, for the look in use: what is on screen is what it gives. */
internal fun themeLook(theme: KittyTheme, isSystemDark: Boolean, wallpaper: Wallpaper?, live: ColorScheme? = null): ThemeLook {
    val isDark = when (theme.mode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemDark
    }
    val scheme = live ?: previewScheme(isDark, theme.pureBlack, theme.seed, theme.style, theme.palette, theme.slots(isDark), theme.spec)
    val dim = (theme.wallpaper?.dim ?: 0) / 100f
    return ThemeLook(
        scheme = scheme,
        wallpaper = wallpaper,
        dim = dim,
        panels = wallpaper?.let { legiblePanelAlpha(scheme, it, dim, (theme.wallpaper?.panels ?: 100) / 100f) } ?: 1f,
        corners = theme.corners,
        gap = theme.gap,
        floatingBar = theme.layout["player_bar_style"] == "FLOATING",
    )
}

/** The look of [theme], with its wallpaper read by [bytes] off the UI thread; [imageKey] says when to read it again. */
@Composable
fun rememberThemeLook(theme: KittyTheme, imageKey: Any?, live: ColorScheme? = null, bytes: () -> ByteArray?): ThemeLook {
    val systemDark = isSystemInDarkTheme()
    val blur = theme.wallpaper?.blur
    val wallpaper by produceState<Wallpaper?>(null, imageKey, blur) {
        value = if (blur == null) null else withContext(Dispatchers.IO) {
            runCatching { bytes()?.let { Wallpapers.load(it, blur, PREVIEW_WALLPAPER) } }.getOrNull()
        }
    }
    return remember(theme, systemDark, wallpaper, live) { themeLook(theme, systemDark, wallpaper, live) }
}

/** The app's layout wearing [look], drawn as plain blocks: it shows colours, wallpaper and spacing, and pretends nothing else. */
@Composable
fun ThemePreview(look: ThemeLook, modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(PREVIEW_RATIO).clipToBounds().clearAndSetSemantics {}) {
        scale(size.width / WIDTH, pivot = Offset.Zero) { drawApp(look) }
    }
}

/** On a [WIDTH] x [HEIGHT] sheet, one unit being one dp of the real window. */
private fun DrawScope.drawApp(look: ThemeLook) {
    val s = look.scheme
    val sheet = Size(WIDTH.toFloat(), HEIGHT.toFloat())
    val image = look.wallpaper?.image
    if (image != null) drawWallpaper(image, Offset.Zero, sheet)
    drawRect(s.surfaceContainerLowest, size = sheet, alpha = if (image != null) look.dim else 1f)

    fun block(x: Float, y: Float, w: Float, h: Float, color: Color, round: Float = 12f, alpha: Float = 1f) =
        drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(minOf(round, w / 2, h / 2)), alpha = alpha)
    fun panel(x: Float, y: Float, w: Float, h: Float) = block(x, y, w, h, s.surfaceContainerLow, look.corners.toFloat(), look.panels)
    fun line(x: Float, y: Float, w: Float, color: Color, h: Float = 12f) = block(x, y, w, h, color, h)

    val gap = look.gap.toFloat()
    val barHeight = 84f
    val body = sheet.height - barHeight - gap * 3
    val side = 200f

    panel(gap, gap, side, body)
    block(gap + 12, gap + 14, side - 24, 44f, s.secondaryContainer, 22f)
    line(gap + 60, gap + 30, 84f, s.onSecondaryContainer)
    drawCircle(s.onSecondaryContainer, 9f, Offset(gap + 38, gap + 36))
    for (i in 0..5) {
        val y = gap + 82 + i * 62
        block(gap + 14, y, 44f, 44f, listOf(s.primaryContainer, s.tertiaryContainer, s.surfaceContainerHighest)[i % 3], 10f)
        line(gap + 70, y + 7, 92f, s.onSurface, 10f)
        line(gap + 70, y + 27, 60f, s.onSurfaceVariant, 8f)
    }

    val x = gap * 2 + side
    val width = sheet.width - x - gap
    panel(x, gap, width, body)
    line(x + 28, gap + 32, 220f, s.onSurface, 22f)
    val card = (width - 56 - 48) / 4
    for (i in 0..3) {
        val left = x + 28 + i * (card + 16)
        block(left, gap + 80, card, card, listOf(s.primary, s.tertiaryContainer, s.secondary, s.primaryContainer)[i], 16f)
        line(left, gap + 94 + card, card * 0.75f, s.onSurface, 10f)
        line(left, gap + 114 + card, card * 0.5f, s.onSurfaceVariant, 8f)
    }
    val rows = gap + 80 + card + 66
    for (i in 0..1) {
        val y = rows + i * 74
        if (y + 62 > gap + body) break
        block(x + 28, y, width - 56, 62f, s.surfaceContainer, 14f, look.panels)
        block(x + 38, y + 9, 44f, 44f, if (i == 0) s.tertiary else s.secondaryContainer, 10f)
        line(x + 98, y + 17, 180f, if (i == 0) s.primary else s.onSurface, 10f)
        line(x + 98, y + 37, 110f, s.onSurfaceVariant, 8f)
    }

    val inset = if (look.floatingBar) 90f else 0f
    val top = sheet.height - barHeight - gap
    panel(gap + inset, top, sheet.width - gap * 2 - inset * 2, barHeight)
    block(gap + inset + 14, top + 16, 52f, 52f, s.primaryContainer, 10f)
    line(gap + inset + 80, top + 28, 110f, s.onSurface, 10f)
    line(gap + inset + 80, top + 48, 70f, s.onSurfaceVariant, 8f)
    val middle = sheet.width / 2
    drawCircle(s.primary, 20f, Offset(middle, top + 32))
    drawCircle(s.onSurfaceVariant, 7f, Offset(middle - 48, top + 32))
    drawCircle(s.onSurfaceVariant, 7f, Offset(middle + 48, top + 32))
    line(middle - 170, top + 64, 340f, s.surfaceContainerHighest, 6f)
    line(middle - 170, top + 64, 140f, s.primary, 6f)
}
