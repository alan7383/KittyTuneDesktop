@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.profile.passport

import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.graphics.shapes.RoundedPolygon
import com.alananasss.kittytune.R
import com.alananasss.kittytune.core.image.SkiaDraw
import com.alananasss.kittytune.core.image.SkiaImages
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.stats.MusicPassport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.Data
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontEdging
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathEffect
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Typeface
import java.io.File
import java.net.URI
import java.text.Normalizer
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Draws a [MusicPassport] as one story-sized image (1080 × 1920) matching the Android passport 1-to-1:
 * security-printed paper, a header with expressive shapes and large bold typography, a photo with its
 * ghost copy, the holder's signature, citizenships as national genre flags, inked visa and achievement
 * stamps with authentic wear, and an ICAO 9303 machine-readable zone with real check digits.
 *
 * Painted with Skia (it was Java2D): the geometry, the fonts' tracking and the stamps' wear are the same.
 */
object MusicPassportRender {

    const val WIDTH = 1080
    const val HEIGHT = 1920
    private const val W = WIDTH.toFloat()
    private const val H = HEIGHT.toFloat()
    private const val LEFT = 84f
    private const val RIGHT = 996f
    private const val MRZ_TOP = 1784f

    private val PAPER = rgbInt(246, 241, 230)
    private val PAPER_DEEP = rgbInt(236, 227, 209)
    private val INK = rgbInt(30, 27, 36)
    private val INK_SOFT = rgbInt(104, 98, 112)
    private val WHITE = rgbInt(255, 255, 255)

    private class Palette(val ink: Int, val tint: Int, val stampInks: IntArray)

    /** A face, a size, synthetic bold and tracking (extra space after each character, in ems), like an AWT Font. */
    private class TextStyle(val typeface: Typeface?, val size: Float, val bold: Boolean, val tracking: Float, val italic: Boolean = false) {
        val font: Font = Font(typeface, size).apply {
            edging = FontEdging.ANTI_ALIAS
            isSubpixel = true
            isEmboldened = bold && typeface?.isBold != true
            skewX = if (italic && typeface?.isItalic != true) -0.2f else 0f
        }

        fun resized(newSize: Float) = TextStyle(typeface, newSize, bold, tracking, italic)
    }

    private val mgr: FontMgr get() = FontMgr.default

    private val baseSansFace: Typeface? by lazy {
        runCatching {
            com.alananasss.kittytune.ui.theme.BundledFontFile.kittyTuneFlex?.let { mgr.makeFromFile(it.absolutePath) }
                ?: com.alananasss.kittytune.core.BundledResources.readBytes(R.font.kittytune_flex)?.let { mgr.makeFromData(Data.makeFromBytes(it)) }
        }.getOrNull()
            ?: runCatching {
                com.alananasss.kittytune.core.BundledResources.resolveFile("fonts/sfprodisplaybold.ttf")?.let { mgr.makeFromFile(it.absolutePath) }
                    ?: com.alananasss.kittytune.core.BundledResources.readBytes("fonts/sfprodisplaybold.ttf")?.let { mgr.makeFromData(Data.makeFromBytes(it)) }
            }.getOrNull()
            ?: firstFamily(listOf("Segoe UI", "sans-serif", "Helvetica Neue", "Arial"), FontStyle.NORMAL)
    }

    private val baseMonoFace: Typeface? by lazy {
        firstFamily(listOf("JetBrains Mono", "Consolas", "Courier New", "Menlo"), FontStyle.BOLD)
            ?: firstFamily(listOf("monospace", "DejaVu Sans Mono", "Liberation Mono"), FontStyle.BOLD)
    }

    /** A handwriting face, or null to fall back to an italic serif. */
    private val baseScriptFace: Typeface? by lazy {
        firstFamily(listOf("Segoe Script", "Lucida Handwriting", "Snell Roundhand", "Brush Script MT"), FontStyle.NORMAL)
    }

    private val serifItalicFace: Typeface? by lazy {
        firstFamily(listOf("serif", "Times New Roman", "DejaVu Serif", "Liberation Serif"), FontStyle.ITALIC)
    }

    /** The first of [families] the system actually has: an unknown name must not silently become the default face. */
    private fun firstFamily(families: List<String>, style: FontStyle): Typeface? {
        for (family in families) {
            val face = mgr.matchFamilyStyle(family, style) ?: continue
            if (family.contains('-') || face.familyName.equals(family, ignoreCase = true)) return face
        }
        return null
    }

    suspend fun render(passport: MusicPassport): Image = withContext(Dispatchers.IO) {
        val portrait = passport.avatarUrl?.let { loadPortrait(it) }
        draw(passport, portrait)
    }

    suspend fun renderBitmap(passport: MusicPassport): Pair<Image, ImageBitmap> = withContext(Dispatchers.IO) {
        val portrait = passport.avatarUrl?.let { loadPortrait(it) }
        val image = draw(passport, portrait)
        image to image.toComposeImageBitmap()
    }

    internal fun draw(passport: MusicPassport, portrait: Image? = null): Image {
        val surface = Surface.makeRasterN32Premul(WIDTH, HEIGHT)
        surface.use {
            val g = it.canvas
            g.clear(0)
            val palette = paletteFor(passport.accentArgb)
            val title = runCatching { str("passport_title") }.getOrDefault("Music Passport")
                .takeIf { t -> t.isNotBlank() && t != "passport_title" } ?: "Music Passport"

            drawPaper(g, palette)
            drawTitle(g, title, palette)
            drawHeaderRow(g, passport, palette)
            drawPhoto(g, passport, portrait, palette)
            drawFields(g, passport, portrait, palette)
            drawSignature(g, passport, palette)
            drawFigures(g, passport, palette)
            drawCitizenships(g, passport, palette)
            drawStamps(g, passport, palette)
            drawMrz(g, passport)
            return it.makeImageSnapshot()
        }
    }

    // ── Drawing primitives (what Graphics2D did) ───────────────────────────────────────────────

    private fun fill(color: Int) = Paint().apply { this.color = color; isAntiAlias = true }

    /** java.awt.BasicStroke(width): square caps and mitred joins unless told otherwise. */
    private fun stroke(color: Int, width: Float, cap: PaintStrokeCap = PaintStrokeCap.SQUARE) = Paint().apply {
        this.color = color
        isAntiAlias = true
        mode = PaintMode.STROKE
        strokeWidth = width
        strokeCap = cap
        strokeJoin = PaintStrokeJoin.MITER
        strokeMiter = 10f
    }

    /** java.awt.geom.RoundRectangle2D: its arcs are diameters, Skia's radii are half of them. */
    private fun roundRect(x: Float, y: Float, w: Float, h: Float, arc: Float) = RRect.makeXYWH(x, y, w, h, arc / 2f)

    private fun line(g: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, paint: Paint) = g.drawLine(x0, y0, x1, y1, paint)

    private fun sansFont(size: Float, bold: Boolean = false, tracking: Float = 0f) = TextStyle(baseSansFace, size, bold, tracking)

    private fun monoFont(size: Float, tracking: Float = 0f) = TextStyle(baseMonoFace, size, bold = true, tracking = tracking)

    private fun scriptFont(size: Float) =
        baseScriptFace?.let { TextStyle(it, size, bold = false, tracking = 0f) } ?: TextStyle(serifItalicFace, size, bold = false, tracking = 0f, italic = true)

    /** The font that draws [codePoint]: [style]'s own, or the system's fallback for a character it lacks. */
    private fun fontFor(style: TextStyle, codePoint: Int): Font {
        if ((style.font.typeface ?: Typeface.makeEmpty()).getUTF32Glyph(codePoint) != 0.toShort()) return style.font
        val fallback = mgr.matchFamilyStyleCharacter(null, if (style.bold) FontStyle.BOLD else FontStyle.NORMAL, null, codePoint)
            ?: return style.font
        return Font(fallback, style.size).apply { edging = FontEdging.ANTI_ALIAS; isSubpixel = true }
    }

    /** Width of [text] as AWT measured it: every character's advance plus the tracking after it. */
    private fun stringWidth(text: String, style: TextStyle): Float {
        var width = 0f
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val ch = String(Character.toChars(cp))
            width += fontFor(style, cp).measureTextWidth(ch) + style.tracking * style.size
            i += Character.charCount(cp)
        }
        return width
    }

    private fun drawString(g: Canvas, text: String, x: Float, baseline: Float, style: TextStyle, color: Int) {
        if (text.isEmpty()) return
        val paint = fill(color)
        if (style.tracking == 0f && (0 until text.length).all { (style.font.typeface ?: Typeface.makeEmpty()).getUTF32Glyph(text.codePointAt(it)) != 0.toShort() || Character.isLowSurrogate(text[it]) }) {
            g.drawString(text, x, baseline, style.font, paint)
            return
        }
        var cursor = x
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val ch = String(Character.toChars(cp))
            val font = fontFor(style, cp)
            g.drawString(ch, cursor, baseline, font, paint)
            cursor += font.measureTextWidth(ch) + style.tracking * style.size
            i += Character.charCount(cp)
        }
    }

    /** [text] in a size between [style]'s and [minSize] that fits [maxWidth], ellipsized when even [minSize] does not. */
    private fun fit(text: String, style: TextStyle, maxWidth: Float, minSize: Float): Pair<String, TextStyle> {
        var cur = style
        while (stringWidth(text, cur) > maxWidth && cur.size > minSize) cur = cur.resized(cur.size - 0.5f)
        return ellipsize(text, cur, maxWidth) to cur
    }

    private fun ellipsize(text: String, style: TextStyle, maxWidth: Float): String {
        if (stringWidth(text, style) <= maxWidth) return text
        var cut = text.length
        while (cut > 1 && stringWidth(text.take(cut) + "…", style) > maxWidth) cut--
        return text.take(cut) + "…"
    }

    // ── Paper ───────────────────────────────────────────────────────────────────────────────────

    private fun drawPaper(g: Canvas, p: Palette) {
        Paint().use { bg ->
            bg.shader = SkiaDraw.linearGradient(0f, 0f, 0f, H, intArrayOf(PAPER, PAPER_DEEP), floatArrayOf(0f, 1f))
            g.drawRect(Rect.makeWH(W, H), bg)
        }

        // Large soft expressive shapes in the theme's tint, matching Android 1-to-1
        g.drawPath(polygonPath(MaterialShapes.Cookie12Sided, Rect.makeXYWH(690f, -170f, 500f, 500f), 14f), fill(withAlpha(p.tint, 120)))
        g.drawPath(polygonPath(MaterialShapes.Flower, Rect.makeXYWH(-150f, 1460f, 380f, 380f), -8f), fill(withAlpha(p.tint, 70)))

        // Guilloché: the interlaced wave line-work real passports are printed with against forgery
        for (family in 0..1) {
            val paint = stroke(withAlpha(p.ink, if (family == 0) 20 else 12), 1.1f)
            for (i in 0 until 80) {
                val y0 = -8f + i * 24f
                val path = org.jetbrains.skia.PathBuilder()
                var x = 0f
                while (x <= W + 8f) {
                    val y = if (family == 0) {
                        y0 + 8f * sin(x / 46f + i * 0.55f) + 3.5f * sin(x / 15f + i)
                    } else {
                        y0 + 12f + 9f * cos(x / 61f - i * 0.4f)
                    }
                    if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                    x += 8f
                }
                g.drawPath(path.detach(), paint)
            }
        }

        // Rosette watermark behind the details
        val rosette = stroke(withAlpha(p.ink, 20), 1.2f)
        for (i in 0 until 26) {
            val path = org.jetbrains.skia.PathBuilder()
            val r = 40f + i * 10f
            var a = 0.0
            while (a <= Math.PI * 2 + 0.01) {
                val rr = r + 7f * sin(a * 8 + i * 0.35).toFloat()
                val x = 720f + (rr * cos(a)).toFloat()
                val y = 690f + (rr * sin(a)).toFloat()
                if (a == 0.0) path.moveTo(x, y) else path.lineTo(x, y)
                a += Math.PI / 90
            }
            g.drawPath(path.detach(), rosette)
        }
    }

    /** The document's own heading: an expressive emblem, the issuer, and the title in the app's type. */
    private fun drawTitle(g: Canvas, title: String, p: Palette) {
        g.drawPath(polygonPath(MaterialShapes.Cookie9Sided, Rect.makeXYWH(LEFT, 72f, 112f, 112f), 0f), fill(p.ink))

        // A vinyl record in the emblem
        val cx = LEFT + 56f
        val cy = 72f + 56f
        g.drawCircle(cx, cy, 30f, stroke(PAPER, 3f))
        g.drawCircle(cx, cy, 21f, stroke(withAlpha(PAPER, 170), 1.5f))
        g.drawCircle(cx, cy, 8f, fill(PAPER))

        // App name & Document type
        drawString(g, "KITTYTUNE", LEFT + 140f, 118f, sansFont(24f, bold = true, tracking = 0.22f), p.ink)
        drawString(g, "OFFICIAL LISTENING DOCUMENT", LEFT + 140f, 154f, sansFont(19f, bold = true, tracking = 0.12f), INK_SOFT)

        // Main Title (PASSPORT / MUSIC PASSPORT) in big bold type, matching Android (96pt)
        val (titleText, titleFont) = fit(title, sansFont(96f, bold = true, tracking = -0.02f), RIGHT - LEFT, 52f)
        drawString(g, titleText, LEFT, 296f, titleFont, INK)
    }

    private fun drawHeaderRow(g: Canvas, passport: MusicPassport, p: Palette) {
        line(g, LEFT, 334f, RIGHT, 334f, stroke(withAlpha(p.ink, 80), 2f))

        val labelFont = sansFont(19f, bold = true, tracking = 0.14f)
        val valueFont = sansFont(30f, bold = true)
        val cols = listOf(LEFT to ("TYPE" to "P"), 196f to ("CODE" to "KTN"), 340f to ("AUTHORITY" to "KITTYTUNE"))
        cols.forEach { (x, pair) ->
            drawString(g, pair.first, x, 380f, labelFont, p.ink)
            drawString(g, pair.second, x, 418f, valueFont, INK)
        }

        val passNoLabel = "PASSPORT NO."
        drawString(g, passNoLabel, RIGHT - stringWidth(passNoLabel, labelFont).toInt(), 380f, labelFont, p.ink)

        val noFont = sansFont(30f, bold = true, tracking = 0.04f)
        drawString(g, passport.passportNo, RIGHT - stringWidth(passport.passportNo, noFont).toInt(), 418f, noFont, INK)

        line(g, LEFT, 446f, RIGHT, 446f, stroke(withAlpha(p.ink, 80), 2f))
    }

    private fun drawPhoto(g: Canvas, passport: MusicPassport, portrait: Image?, p: Palette) {
        val photoX = LEFT
        val photoY = 476f
        val photoW = 300f
        val photoH = 360f
        val shape = roundRect(photoX, photoY, photoW, photoH, 44f)

        // Drop shadow behind portrait
        g.drawRRect(roundRect(photoX, photoY + 6f, photoW, photoH, 44f), fill(argbInt(45, 0, 0, 0)))

        g.save()
        g.clipRRect(shape, true)
        drawPortrait(g, photoX, photoY, photoW, photoH, passport, portrait, p, grayscale = false)

        // Holographic sheen across laminate
        Paint().use { sheen ->
            sheen.shader = SkiaDraw.linearGradient(
                photoX, photoY, photoX + photoW, photoY + photoH,
                intArrayOf(argbInt(0, 255, 255, 255), argbInt(70, 255, 255, 255), argbInt(30, 170, 210, 255), argbInt(0, 255, 255, 255)),
                floatArrayOf(0.25f, 0.45f, 0.55f, 0.75f),
            )
            g.drawRect(Rect.makeXYWH(photoX, photoY, photoW, photoH), sheen)
        }
        g.restore()

        // Photo border
        g.drawRRect(shape, stroke(withAlpha(INK, 55), 2f))
    }

    private fun drawPortrait(
        g: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        passport: MusicPassport,
        avatar: Image?,
        p: Palette,
        grayscale: Boolean,
    ) {
        if (avatar != null && avatar.width > 0 && avatar.height > 0) {
            val scale = max(w / avatar.width.toFloat(), h / avatar.height.toFloat())
            val dw = avatar.width * scale
            val dh = avatar.height * scale
            val dx = x + (w - dw) / 2f
            val dy = y + (h - dh) / 2f
            Paint().use { paint ->
                if (grayscale) {
                    // Rec. 601 luma, as the AWT version computed per pixel.
                    paint.colorFilter = ColorFilter.makeMatrix(
                        ColorMatrix(
                            0.299f, 0.587f, 0.114f, 0f, 0f,
                            0.299f, 0.587f, 0.114f, 0f, 0f,
                            0.299f, 0.587f, 0.114f, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                }
                g.drawImageRect(
                    avatar, Rect.makeWH(avatar.width.toFloat(), avatar.height.toFloat()), Rect.makeXYWH(dx, dy, dw, dh),
                    SamplingMode.CATMULL_ROM, paint, true,
                )
            }
        } else {
            Paint().use { bg ->
                bg.shader = SkiaDraw.linearGradient(0f, y, 0f, y + h, intArrayOf(blendColor(p.ink, WHITE, 0.25f), p.ink), floatArrayOf(0f, 1f))
                g.drawRect(Rect.makeXYWH(x, y, w, h), bg)
            }

            val initial = passport.holderName.trim().take(1).uppercase(Locale.ROOT).ifEmpty { "♪" }
            val style = sansFont(h * 0.48f, bold = true)
            val metrics = style.font.metrics
            // AWT's ascent and descent: integers, ascent positive.
            val ascent = kotlin.math.ceil(-metrics.ascent)
            val descent = kotlin.math.ceil(metrics.descent)
            val iw = stringWidth(initial, style).toInt()
            drawString(g, initial, x + (w - iw) / 2f, y + h / 2f + (ascent - descent) / 2f - 4f, style, WHITE)
        }
    }

    private fun drawFields(g: Canvas, passport: MusicPassport, portrait: Image?, p: Palette) {
        val x = 424f
        val labelFont = sansFont(19f, bold = true, tracking = 0.14f)

        fun field(title: String, value: String, top: Float, size: Float, maxWidth: Float, fx: Float = x) {
            drawString(g, title, fx, top, labelFont, p.ink)
            val (text, font) = fit(value, sansFont(size, bold = true), maxWidth, size * 0.7f)
            drawString(g, text, fx, top + size + 6f, font, INK)
        }

        field("HOLDER", passport.holderName, 504f, 50f, RIGHT - x)
        field("NATIONALITY", passport.citizenships.firstOrNull()?.genre ?: "—", 616f, 36f, 440f)
        field("CLASS", passport.travellerClass, 714f, 36f, 440f)
        field("DATE OF ISSUE", stampDate(passport.issuedAtMs), 812f, 34f, 228f)
        field("EXPIRES", "NEVER", 812f, 34f, 200f, fx = 672f)

        // Ghost portrait at 884f, 604f (width 96f, height 124f), at 35 % opacity
        val ghostRect = roundRect(884f, 604f, 96f, 124f, 20f)
        g.saveLayer(Rect.makeXYWH(884f, 604f, 96f, 124f), Paint().apply { alpha = (0.35f * 255).toInt() })
        g.clipRRect(ghostRect, true)
        drawPortrait(g, 884f, 604f, 96f, 124f, passport, portrait, p, grayscale = true)
        g.restore()
    }

    private fun drawSignature(g: Canvas, passport: MusicPassport, p: Palette) {
        val (sigText, sigFont) = fit(passport.holderName, scriptFont(58f), 280f, 36f)
        drawString(g, sigText, LEFT + 14f, 904f, sigFont, withAlpha(INK, 225))

        line(g, LEFT, 918f, LEFT + 300f, 918f, stroke(withAlpha(INK, 90), 1.5f))

        drawString(g, "HOLDER'S SIGNATURE", LEFT, 946f, sansFont(16f, bold = true, tracking = 0.14f), p.ink)
    }

    private fun drawFigures(g: Canvas, passport: MusicPassport, p: Palette) {
        val dashed = stroke(withAlpha(p.ink, 90), 2f, PaintStrokeCap.BUTT).apply { pathEffect = PathEffect.makeDash(floatArrayOf(10f, 8f), 0f) }
        line(g, LEFT, 980f, RIGHT, 980f, dashed)

        val nf = NumberFormat.getIntegerInstance()
        val figures = listOf(
            nf.format(passport.totalMinutes) to "MINUTES",
            nf.format(passport.tracks) to "TRACKS",
            nf.format(passport.artists) to "ARTISTS",
            nf.format(passport.longestStreakDays) to "DAY STREAK",
        )
        val cell = (RIGHT - LEFT) / figures.size
        val labelFont = sansFont(19f, bold = true, tracking = 0.14f)

        figures.forEachIndexed { i, (value, name) ->
            val cx = LEFT + cell * i + cell / 2f
            val (fittedValue, numFont) = fit(value, sansFont(56f, bold = true), cell - 16f, 36f)
            val vw = stringWidth(fittedValue, numFont).toInt()
            drawString(g, fittedValue, cx - vw / 2f, 1056f, numFont, INK)

            val lw = stringWidth(name, labelFont).toInt()
            drawString(g, name, cx - lw / 2f, 1092f, labelFont, p.ink)

            if (i > 0) line(g, LEFT + cell * i, 1012f, LEFT + cell * i, 1098f, stroke(withAlpha(p.ink, 50), 1.5f))
        }
    }

    private fun drawCitizenships(g: Canvas, passport: MusicPassport, p: Palette) {
        drawSectionTitle(g, "CITIZENSHIPS", 1156f, p)
        if (passport.citizenships.isEmpty()) {
            drawString(g, "Citizenship pending — keep listening", LEFT, 1220f, sansFont(28f, bold = false), INK_SOFT)
            return
        }

        val colWidth = (RIGHT - LEFT) / 2f
        passport.citizenships.take(4).forEachIndexed { i, c ->
            val x = LEFT + (i % 2) * colWidth
            val top = 1182f + (i / 2) * 94f

            drawFlag(g, Rect.makeXYWH(x, top + 8f, 88f, 58f), c.genre)

            val (genreText, nameFont) = fit(c.genre, sansFont(32f, bold = true), colWidth - 124f, 24f)
            drawString(g, genreText, x + 108f, top + 36f, nameFont, INK)

            drawString(g, "${c.sharePercent}% OF LISTENING", x + 108f, top + 66f, sansFont(17f, bold = true, tracking = 0.14f), INK_SOFT)
        }
    }

    private fun drawFlag(g: Canvas, rect: Rect, genre: String) {
        val (c1, c2, c3) = genreStripeColors(genre)
        val colors = intArrayOf(c1, c2, c3)
        val hash = genre.lowercase(Locale.ROOT).hashCode() and 0x7fffffff
        val horizontal = (hash / 360) % 2 == 0
        val shape = roundRect(rect.left, rect.top, rect.width, rect.height, 14f)

        g.save()
        g.clipRRect(shape, true)
        colors.forEachIndexed { i, color ->
            if (horizontal) {
                val h = rect.height / 3f
                g.drawRect(Rect.makeXYWH(rect.left, rect.top + h * i, rect.width, h + 1f), fill(color))
            } else {
                val w = rect.width / 3f
                g.drawRect(Rect.makeXYWH(rect.left + w * i, rect.top, w + 1f, rect.height), fill(color))
            }
        }
        Paint().use { gloss ->
            gloss.shader = SkiaDraw.linearGradient(0f, rect.top, 0f, rect.bottom, intArrayOf(argbInt(55, 255, 255, 255), argbInt(25, 0, 0, 0)), floatArrayOf(0f, 1f))
            g.drawRect(rect, gloss)
        }
        g.restore()

        g.drawRRect(shape, stroke(withAlpha(INK, 60), 1.5f))
    }

    internal fun genreStripeColors(genre: String): Triple<Int, Int, Int> {
        val hash = genre.lowercase(Locale.ROOT).hashCode() and 0x7fffffff
        val hue = (hash % 360).toFloat()
        return Triple(
            hsl(hue, 0.58f, 0.44f),
            hsl(hue, 0.22f, 0.95f),
            hsl((hue + 38f) % 360f, 0.62f, 0.30f),
        )
    }

    internal fun visaColor(platform: String, fallback: Int): Int = when (platform.uppercase(Locale.ROOT)) {
        "SOUNDCLOUD" -> rgbInt(184, 72, 24)
        "SPOTIFY" -> rgbInt(24, 118, 68)
        "TIDAL" -> rgbInt(28, 84, 156)
        "DEEZER" -> rgbInt(112, 54, 158)
        "QOBUZ" -> rgbInt(36, 78, 148)
        "YOUTUBE" -> rgbInt(176, 42, 50)
        else -> fallback
    }

    // ── Stamps ──────────────────────────────────────────────────────────────────────────────────

    private fun drawStamps(g: Canvas, passport: MusicPassport, p: Palette) {
        drawSectionTitle(g, "VISAS & ENTRY STAMPS", 1404f, p)
        val visas = passport.visas.take(3)
        val stamps = passport.stamps.take(4)
        if (visas.isEmpty() && stamps.isEmpty()) {
            drawString(g, "No stamps yet — your first trip awaits", LEFT, 1468f, sansFont(28f, bold = false), INK_SOFT)
            return
        }

        val total = visas.size + stamps.size
        val width = RIGHT - LEFT
        val positions: List<Pair<Float, Float>> = if (total <= 4) {
            val step = width / total
            List(total) { i -> LEFT + step * (i + 0.5f) to if (i % 2 == 0) 1560f else 1640f }
        } else {
            val visaStep = width / visas.size
            val stampStep = width / stamps.size
            List(visas.size) { i -> LEFT + visaStep * (i + 0.5f) to 1514f + (i % 2) * 14f } +
                List(stamps.size) { i -> LEFT + stampStep * (i + 0.5f) to 1680f - (i % 2) * 10f }
        }
        val rotations = floatArrayOf(-6f, 9f, -4f, 7f, -11f, 5f, -8f)
        var inkIdx = 0

        visas.forEachIndexed { i, visa ->
            val (cx, cy) = positions[i]
            val color = p.stampInks[inkIdx++ % p.stampInks.size]
            drawWorn(g, cx, cy, rotations[i % rotations.size], 262, 124, seed = i * 31 + 5) { sg, x, y ->
                drawVisaStamp(sg, x, y, 262f, 124f, visa, color)
            }
        }
        stamps.forEachIndexed { i, stamp ->
            val index = visas.size + i
            val (cx, cy) = positions[index]
            val color = p.stampInks[inkIdx++ % p.stampInks.size]
            drawWorn(g, cx, cy, rotations[index % rotations.size], 172, 172, seed = i * 17 + 11) { sg, x, y ->
                drawRoundStamp(sg, x, y, 84f, stamp, color)
            }
        }
    }

    private fun drawVisaStamp(g: Canvas, cx: Float, cy: Float, w: Float, h: Float, visa: MusicPassport.Visa, color: Int) {
        val ox = cx - w / 2f + 3f
        val oy = cy - h / 2f + 3f
        val ow = w - 6f
        val oh = h - 6f
        g.drawRRect(roundRect(ox, oy, ow, oh, 28f), stroke(color, 5f))

        val iw = ow - 18f
        g.drawRRect(roundRect(ox + 9f, oy + 9f, iw, oh - 18f, 16f), stroke(color, 2f))

        val room = iw - 24f
        val (nameText, nameFont) = fit(visa.platform.uppercase(Locale.ROOT), sansFont(36f, bold = true, tracking = 0.05f), room, 22f)
        drawString(g, nameText, cx - stringWidth(nameText, nameFont).toInt() / 2f, cy - 8f, nameFont, color)

        val (entryText, entryFont) = fit("ENTRY ${visa.since}", sansFont(15f, bold = true, tracking = 0.12f), room, 11f)
        drawString(g, entryText, cx - stringWidth(entryText, entryFont).toInt() / 2f, cy + 18f, entryFont, color)

        val (countText, countFont) = fit("${compact(visa.discoveries)} TRACKS ADMITTED", sansFont(18f, bold = true, tracking = 0.08f), room, 12f)
        drawString(g, countText, cx - stringWidth(countText, countFont).toInt() / 2f, cy + 42f, countFont, color)
    }

    private fun drawRoundStamp(g: Canvas, cx: Float, cy: Float, r: Float, stamp: MusicPassport.Stamp, color: Int) {
        g.drawCircle(cx, cy, r - 3f, stroke(color, 5f))
        g.drawCircle(cx, cy, r - 14f, stroke(color, 2f))

        // Top arc text
        drawArcText(g, stamp.label.uppercase(Locale.ROOT), cx, cy, r - 31f, top = true, sansFont(17f, bold = true, tracking = 0.1f), color)

        // Bottom arc text
        drawArcText(g, "KITTYTUNE", cx, cy, r - 25f, top = false, sansFont(13f, bold = true, tracking = 0.32f), color)

        // Date between rules
        val half = r - 40f
        val rule = stroke(color, 2f)
        line(g, cx - half, cy - 19f, cx + half, cy - 19f, rule)
        line(g, cx - half, cy + 20f, cx + half, cy + 20f, rule)

        if (stamp.date.isNotBlank()) {
            val dateFont = sansFont(19f, bold = true, tracking = 0.02f)
            drawString(g, stamp.date, cx - stringWidth(stamp.date, dateFont).toInt() / 2f, cy + 7f, dateFont, color)
        } else {
            val starFont = sansFont(32f, bold = true)
            drawString(g, "★", cx - stringWidth("★", starFont).toInt() / 2f, cy + 12f, starFont, color)
        }
    }

    private fun drawArcText(
        g: Canvas,
        text: String,
        cx: Float,
        cy: Float,
        radius: Float,
        top: Boolean,
        font: TextStyle,
        color: Int,
    ) {
        if (text.isEmpty() || radius <= 0f) return
        // Each character placed alone, as the AWT version measured them (whole pixels, no tracking).
        val single = TextStyle(font.typeface, font.size, font.bold, 0f)
        val widths = FloatArray(text.length) { i -> stringWidth(text[i].toString(), single).toInt().toFloat() }
        val totalWidth = widths.sum() + (text.length - 1) * 3f

        var cursor = 0f
        for (i in text.indices) {
            val ch = text[i].toString()
            val w = widths[i]
            val mid = cursor + w / 2f
            val offset = mid - totalWidth / 2f
            val angle = offset / radius
            g.save()
            g.translate(cx, cy)
            g.rotate(Math.toDegrees((if (top) angle else -angle).toDouble()).toFloat())
            g.translate(0f, if (top) -radius else radius)
            drawString(g, ch, -w / 2f, 4f, font, color)
            g.restore()
            cursor += w + 3f
        }
    }

    private fun drawWorn(
        g: Canvas,
        cx: Float,
        cy: Float,
        rotation: Float,
        w: Int,
        h: Int,
        seed: Int,
        draw: (Canvas, Float, Float) -> Unit,
    ) {
        val pad = 14
        val lw = w + pad * 2
        val lh = h + pad * 2
        val layer = Surface.makeRasterN32Premul(lw, lh).use { surface ->
            val lc = surface.canvas
            lc.clear(0)
            draw(lc, lw / 2f, lh / 2f)

            // Random speck erosion
            val rnd = Random(seed)
            val clear = Paint().apply { blendMode = BlendMode.CLEAR; isAntiAlias = true }
            repeat(w * h / 70) {
                val rx = rnd.nextFloat() * lw
                val ry = rnd.nextFloat() * lh
                val rad = 0.6f + rnd.nextFloat() * 1.9f
                lc.drawCircle(rx, ry, rad, clear)
            }
            surface.makeImageSnapshot()
        }

        g.save()
        g.rotate(rotation, cx, cy)
        g.drawImage(layer, (cx - lw / 2f).toInt().toFloat(), (cy - lh / 2f).toInt().toFloat(), Paint().apply { alpha = (0.90f * 255).toInt() })
        g.restore()
    }

    // ── Machine-readable zone ───────────────────────────────────────────────────────────────────

    private fun drawMrz(g: Canvas, passport: MusicPassport) {
        g.drawRect(Rect.makeXYWH(0f, MRZ_TOP, W, H - MRZ_TOP), fill(blendColor(PAPER_DEEP, INK, 0.05f)))
        line(g, 0f, MRZ_TOP, W, MRZ_TOP, stroke(withAlpha(INK, 40), 1.5f))

        val (line1, line2) = mrzLines(passport)
        var size = 34f
        var mrzFont = monoFont(size, tracking = 0.06f)
        while (stringWidth(line1, mrzFont) > RIGHT - LEFT && size > 20f) {
            size -= 0.5f
            mrzFont = monoFont(size, tracking = 0.06f)
        }

        drawString(g, line1, LEFT, MRZ_TOP + 58f, mrzFont, INK)
        drawString(g, line2, LEFT, MRZ_TOP + 108f, mrzFont, INK)
    }

    /** Two 44-character lines laid out as a TD3 passport's, with ICAO 9303 check digits. */
    internal fun mrzLines(passport: MusicPassport): Pair<String, String> {
        val name = mrzText(passport.holderName)
        val line1 = ("P<KTN$name<<${mrzText(passport.travellerClass)}").padEnd(44, '<').take(44)
        val number = mrzText(passport.passportNo).replace("<", "").padEnd(9, '<').take(9)
        val issued = DateTimeFormatter.ofPattern("yyMMdd")
            .format(Instant.ofEpochMilli(passport.issuedAtMs).atZone(ZoneId.systemDefault()))
        val genre = mrzText(passport.citizenships.firstOrNull()?.genre.orEmpty())
        val body = "$number${checkDigit(number)}KTN$issued${checkDigit(issued)}X<<<<<<<$genre"
            .padEnd(43, '<').take(43)
        return line1 to body + checkDigit(body)
    }

    internal fun mrzCheckDigit(field: String): Char = ('0' + checkDigit(field))

    private fun mrzText(raw: String): String =
        Normalizer.normalize(raw.uppercase(Locale.ROOT), Normalizer.Form.NFD)
            .filter { it.isLetterOrDigit() || it == ' ' || it == '-' }
            .filter { it.code < 128 }
            .map { if (it.isLetterOrDigit()) it else '<' }
            .joinToString("")

    private fun checkDigit(text: String): Int {
        val weights = intArrayOf(7, 3, 1)
        return text.mapIndexed { i, c ->
            val value = when (c) {
                in '0'..'9' -> c - '0'
                in 'A'..'Z' -> c - 'A' + 10
                else -> 0
            }
            value * weights[i % 3]
        }.sum() % 10
    }

    // ── Helpers ─────────────────────────────────────────────────────────────────────────────────

    private fun stampDate(ms: Long): String =
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
            .format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
            .uppercase(Locale.ENGLISH)

    private fun polygonPath(polygon: RoundedPolygon, target: Rect, rotation: Float): Path {
        val cubics = polygon.cubics
        if (cubics.isEmpty()) return Path()
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        cubics.forEach { c ->
            minX = min(minX, min(c.anchor0X, min(c.control0X, min(c.control1X, c.anchor1X))))
            minY = min(minY, min(c.anchor0Y, min(c.control0Y, min(c.control1Y, c.anchor1Y))))
            maxX = max(maxX, max(c.anchor0X, max(c.control0X, max(c.control1X, c.anchor1X))))
            maxY = max(maxY, max(c.anchor0Y, max(c.control0Y, max(c.control1Y, c.anchor1Y))))
        }
        val bw = (maxX - minX).coerceAtLeast(1e-4f)
        val bh = (maxY - minY).coerceAtLeast(1e-4f)
        val scale = min(target.width / bw, target.height / bh)
        val srcCx = (minX + maxX) / 2f
        val srcCy = (minY + maxY) / 2f
        val dstCx = target.left + target.width / 2f
        val dstCy = target.top + target.height / 2f
        val rad = Math.toRadians(rotation.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()

        fun mapX(x: Float, y: Float): Float = dstCx + ((x - srcCx) * scale) * cosA - ((y - srcCy) * scale) * sinA
        fun mapY(x: Float, y: Float): Float = dstCy + ((x - srcCx) * scale) * sinA + ((y - srcCy) * scale) * cosA

        val path = org.jetbrains.skia.PathBuilder()
        cubics.forEachIndexed { i, c ->
            if (i == 0) path.moveTo(mapX(c.anchor0X, c.anchor0Y), mapY(c.anchor0X, c.anchor0Y))
            path.cubicTo(
                mapX(c.control0X, c.control0Y), mapY(c.control0X, c.control0Y),
                mapX(c.control1X, c.control1Y), mapY(c.control1X, c.control1Y),
                // mapY(anchor1Y, anchor1Y) as the original drew it: the shapes' look depends on it.
                mapX(c.anchor1X, c.anchor1Y), mapY(c.anchor1Y, c.anchor1Y),
            )
        }
        path.closePath()
        return path.detach()
    }

    private fun paletteFor(accent: Int): Palette {
        val hsl = FloatArray(3)
        colorToHSL(accent, hsl)
        val hue = hsl[0]
        val sat = hsl[1]
        return Palette(
            ink = hsl(hue, sat.coerceIn(0.45f, 0.7f), 0.30f),
            tint = hsl(hue, sat.coerceIn(0.35f, 0.6f), 0.84f),
            stampInks = intArrayOf(
                hsl(hue, sat.coerceIn(0.5f, 0.75f), 0.36f),
                rgbInt(176, 46, 54),
                rgbInt(36, 84, 160),
                rgbInt(30, 118, 84),
                rgbInt(112, 60, 150),
                rgbInt(184, 98, 34),
            ),
        )
    }

    private fun drawSectionTitle(g: Canvas, text: String, baseline: Float, p: Palette) {
        val titleFont = sansFont(20f, bold = true, tracking = 0.2f)
        drawString(g, text, LEFT, baseline, titleFont, p.ink)

        val end = LEFT + stringWidth(text, titleFont).toInt() + 18f
        line(g, end, baseline - 7f, RIGHT, baseline - 7f, stroke(withAlpha(p.ink, 70), 2f))
    }

    private fun compact(n: Int): String = when {
        n >= 1_000_000 -> "%.1fM".format(Locale.US, n / 1_000_000f)
        n >= 10_000 -> "%.1fK".format(Locale.US, n / 1_000f)
        else -> n.toString()
    }

    private fun loadPortrait(url: String): Image? = runCatching {
        val bytes = when {
            url.startsWith("file://") -> File(URI(url)).readBytes()
            File(url).exists() -> File(url).readBytes()
            else -> {
                val connection = URI(url).toURL().openConnection().apply {
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                    connectTimeout = 8_000
                    readTimeout = 8_000
                }
                connection.getInputStream().use { it.readBytes() }
            }
        }
        SkiaImages.decode(bytes)
    }.getOrNull()

    private fun withAlpha(c: Int, alpha: Int): Int = (alpha.coerceIn(0, 255) shl 24) or (c and 0xFFFFFF)

    private fun blendColor(c1: Int, c2: Int, ratio: Float): Int {
        val inv = (1f - ratio).coerceIn(0f, 1f)
        val rRatio = ratio.coerceIn(0f, 1f)
        fun ch(c: Int, shift: Int) = (c ushr shift) and 0xFF
        fun mix(shift: Int) = (ch(c1, shift) * inv + ch(c2, shift) * rRatio).toInt().coerceIn(0, 255)
        return (mix(24) shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    private fun argbInt(a: Int, r: Int, g: Int, b: Int): Int = (a shl 24) or (r shl 16) or (g shl 8) or b

    private fun rgbInt(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun colorToHSL(color: Int, outHsl: FloatArray) {
        val rf = ((color ushr 16) and 0xFF) / 255f
        val gf = ((color ushr 8) and 0xFF) / 255f
        val bf = (color and 0xFF) / 255f
        val max = maxOf(rf, gf, bf)
        val min = minOf(rf, gf, bf)
        val d = max - min
        val l = (max + min) / 2f
        val h: Float
        val s: Float
        if (max == min) {
            h = 0f
            s = 0f
        } else {
            s = d / (1f - abs(2f * l - 1f))
            h = when (max) {
                rf -> ((gf - bf) / d) % 6f
                gf -> (bf - rf) / d + 2f
                else -> (rf - gf) / d + 4f
            } * 60f
        }
        outHsl[0] = (h + 360f) % 360f
        outHsl[1] = s.coerceIn(0f, 1f)
        outHsl[2] = l.coerceIn(0f, 1f)
    }

    private fun hsl(h: Float, s: Float, l: Float): Int {
        val sat = s.coerceIn(0f, 1f)
        val light = l.coerceIn(0f, 1f)
        val c = (1f - abs(2f * light - 1f)) * sat
        val m = light - 0.5f * c
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val hueSegment = ((h % 360f + 360f) % 360f).toInt() / 60
        val (rf, gf, bf) = when (hueSegment) {
            0 -> Triple(c + m, x + m, m)
            1 -> Triple(x + m, c + m, m)
            2 -> Triple(m, c + m, x + m)
            3 -> Triple(m, x + m, c + m)
            4 -> Triple(x + m, m, c + m)
            else -> Triple(c + m, m, x + m)
        }
        return rgbInt(
            (rf * 255f).toInt().coerceIn(0, 255),
            (gf * 255f).toInt().coerceIn(0, 255),
            (bf * 255f).toInt().coerceIn(0, 255),
        )
    }
}
