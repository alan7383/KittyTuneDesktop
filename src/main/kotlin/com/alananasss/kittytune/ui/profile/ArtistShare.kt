package com.alananasss.kittytune.ui.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

/** What the share card shows about an artist. */
internal class ArtistShareCard(
    val name: String,
    val followers: String?,
    val avatarUrl: String?,
    val topTracks: List<String>,
    val accentArgb: Int,
    val link: String,
)

private const val CARD_W = 900
private const val CARD_H = 560

/**
 * The share window of an artist's page: a card with the portrait, the name, the followers and the three most played
 * songs, which can be copied as a picture, and the plain link underneath.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ArtistShareDialog(card: ArtistShareCard, onDismiss: () -> Unit) {
    var image by remember { mutableStateOf<org.jetbrains.skia.Image?>(null) }
    LaunchedEffect(card) { image = withContext(Dispatchers.IO) { renderArtistCard(card) } }
    val bitmap = remember(image) { image?.toComposeImageBitmap() }

    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("artist_share_title"), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val shape = RoundedCornerShape(20.dp)
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth().clip(shape),
                    )
                } else {
                    Row(Modifier.fillMaxWidth().height(180.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator()
                    }
                }
                Button(
                    onClick = {
                        image?.let {
                            com.alananasss.kittytune.core.AppClipboard.setPng(com.alananasss.kittytune.core.image.SkiaImages.encode(it, com.alananasss.kittytune.core.image.SkiaImages.Format.PNG))
                            Toaster.show(str("artist_share_image_copied"))
                        }
                    },
                    enabled = image != null,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text(str("artist_share_copy_image")) }
                FilledTonalButton(
                    onClick = {
                        com.alananasss.kittytune.core.AppClipboard.setText(card.link)
                        Toaster.confirm(str("artist_link_copied"))
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text(card.link, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Spacer(Modifier.width(1.dp))
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_close")) } },
    )
}

/** Paints the card with Skia: it needs no window, and what is copied is exactly what the dialog shows. */
internal fun renderArtistCard(card: ArtistShareCard): org.jetbrains.skia.Image {
    val accent = card.accentArgb or (0xFF shl 24)
    val dark = rgb(16, 16, 20)
    val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(CARD_W, CARD_H)
    surface.use {
        val canvas = it.canvas
        canvas.clear(0)
        canvas.save()
        canvas.clipRRect(org.jetbrains.skia.RRect.makeXYWH(0f, 0f, CARD_W.toFloat(), CARD_H.toFloat(), 24f), true)
        org.jetbrains.skia.Paint().use { bg ->
            bg.shader = com.alananasss.kittytune.core.image.SkiaDraw.linearGradient(
                0f, 0f, CARD_W.toFloat(), CARD_H.toFloat(), intArrayOf(mix(dark, accent, 0.55f), mix(dark, accent, 0.12f)),
            )
            canvas.drawRect(org.jetbrains.skia.Rect.makeWH(CARD_W.toFloat(), CARD_H.toFloat()), bg)
        }

        val avatar = card.avatarUrl?.let(::loadImage)
        val size = 220
        val ax = 56
        val ay = 56
        canvas.save()
        canvas.clipRRect(org.jetbrains.skia.RRect.makeOvalLTRB(ax.toFloat(), ay.toFloat(), (ax + size).toFloat(), (ay + size).toFloat()), true)
        val avatarBox = org.jetbrains.skia.Rect.makeXYWH(ax.toFloat(), ay.toFloat(), size.toFloat(), size.toFloat())
        if (avatar != null) {
            canvas.drawImageRect(
                avatar, org.jetbrains.skia.Rect.makeWH(avatar.width.toFloat(), avatar.height.toFloat()), avatarBox,
                org.jetbrains.skia.SamplingMode.CATMULL_ROM, null, true,
            )
        } else {
            org.jetbrains.skia.Paint().use { p -> p.color = mix(dark, accent, 0.5f); canvas.drawRect(avatarBox, p) }
        }
        canvas.restore()

        val textX = ax + size + 40
        text(canvas, fit(card.name, CardFonts.bold(54f), CARD_W - textX - 48), textX, ay + 104, CardFonts.bold(54f), WHITE)
        card.followers?.let { text(canvas, it, textX, ay + 160, CardFonts.plain(28f), argb(190, 255, 255, 255)) }

        var y = 350
        text(canvas, card.topTracks.takeIf { it.isNotEmpty() }?.let { "TOP" } ?: "", ax, y - 24, CardFonts.bold(22f), brighter(accent))
        card.topTracks.take(3).forEachIndexed { i, title ->
            text(canvas, "${i + 1}", ax, y + 28, CardFonts.bold(34f), accent)
            text(canvas, fit(title, CardFonts.plain(34f), CARD_W - ax - 48 - 56), ax + 56, y + 28, CardFonts.plain(34f), WHITE)
            y += 60
        }
        text(canvas, "KittyTune", CARD_W - 150, CARD_H - 28, CardFonts.bold(20f), argb(120, 255, 255, 255))
        canvas.restore()
        return it.makeImageSnapshot()
    }
}

private const val WHITE = 0xFFFFFFFF.toInt()

private fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b
private fun rgb(r: Int, g: Int, b: Int) = argb(255, r, g, b)

/** Straight interpolation of the channels, as the AWT colours were mixed. */
private fun mix(a: Int, b: Int, t: Float): Int {
    fun ch(c: Int, shift: Int) = (c shr shift) and 0xFF
    fun m(shift: Int) = (ch(a, shift) + (ch(b, shift) - ch(a, shift)) * t).toInt()
    return rgb(m(16), m(8), m(0))
}

/** java.awt.Color.brighter(): every channel divided by 0.7, with its floor for near-black channels. */
private fun brighter(c: Int): Int {
    var r = (c shr 16) and 0xFF
    var g = (c shr 8) and 0xFF
    var b = c and 0xFF
    val i = (1.0 / (1.0 - 0.7)).toInt()
    if (r == 0 && g == 0 && b == 0) return rgb(i, i, i)
    if (r in 1 until i) r = i
    if (g in 1 until i) g = i
    if (b in 1 until i) b = i
    return rgb(minOf((r / 0.7).toInt(), 255), minOf((g / 0.7).toInt(), 255), minOf((b / 0.7).toInt(), 255))
}

private fun text(canvas: org.jetbrains.skia.Canvas, value: String, x: Int, baseline: Int, font: org.jetbrains.skia.Font, color: Int) {
    if (value.isEmpty()) return
    org.jetbrains.skia.Paint().use { p ->
        p.color = color
        p.isAntiAlias = true
        canvas.drawString(value, x.toFloat(), baseline.toFloat(), font, p)
    }
}

/** [text] cut with an ellipsis so it fits in [maxWidth] pixels in [font]. */
private fun fit(text: String, font: org.jetbrains.skia.Font, maxWidth: Int): String {
    if (font.measureTextWidth(text) <= maxWidth) return text
    var end = text.length
    while (end > 1 && font.measureTextWidth(text.substring(0, end) + "…") > maxWidth) end--
    return text.substring(0, end).trimEnd() + "…"
}

/** The system's sans-serif face, as the AWT "SansSerif" logical font resolved to. */
internal object CardFonts {
    private val families = arrayOf("sans-serif", "Segoe UI", "Helvetica Neue", "Arial", "DejaVu Sans", "Noto Sans")

    private fun typeface(style: org.jetbrains.skia.FontStyle): org.jetbrains.skia.Typeface? {
        val mgr = org.jetbrains.skia.FontMgr.default
        for (family in families) mgr.matchFamilyStyle(family, style)?.let { return it }
        return mgr.legacyMakeTypeface("", style)
    }

    private val boldFace by lazy { typeface(org.jetbrains.skia.FontStyle.BOLD) }
    private val plainFace by lazy { typeface(org.jetbrains.skia.FontStyle.NORMAL) }

    fun bold(size: Float) = org.jetbrains.skia.Font(boldFace, size).apply { edging = org.jetbrains.skia.FontEdging.ANTI_ALIAS; isSubpixel = true }
    fun plain(size: Float) = org.jetbrains.skia.Font(plainFace, size).apply { edging = org.jetbrains.skia.FontEdging.ANTI_ALIAS; isSubpixel = true }
}

private fun loadImage(url: String): org.jetbrains.skia.Image? = runCatching {
    val connection = URI(url).toURL().openConnection().apply {
        setRequestProperty("User-Agent", "Mozilla/5.0")
        connectTimeout = 10_000
        readTimeout = 15_000
    }
    com.alananasss.kittytune.core.image.SkiaImages.decode(connection.getInputStream().use { it.readBytes() })
}.getOrNull()

/** The card for [user], with the songs the page already lists and the link the old share button copied. */
@Composable
internal fun rememberArtistShareCard(user: com.alananasss.kittytune.domain.User, profileViewModel: ProfileViewModel): ArtistShareCard {
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val top = profileViewModel.popularTracks.ifEmpty { profileViewModel.allTracks }.mapNotNull { it.title }.take(3)
    val followers = user.followersCount.takeIf { it > 0 && !profileViewModel.isSpotifyProfile }?.let {
        "${java.text.NumberFormat.getIntegerInstance(com.alananasss.kittytune.core.Strings.locale()).format(it)} ${str("profile_followers")}"
    }
    val portrait = user.avatarUrl?.takeIf { !it.isDefaultAvatar() }?.getHighResAvatarUrl()
    val link = user.permalinkUrl ?: if (profileViewModel.isSpotifyProfile) {
        "https://open.spotify.com/artist/${user.permalink}"
    } else {
        "https://soundcloud.com/${user.permalink ?: user.username?.replace(" ", "")?.lowercase() ?: "user"}"
    }
    return ArtistShareCard(user.username ?: str("unknown_artist"), followers, portrait, top, accent, link)
}
