@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.core.EscapableAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import java.net.URI

/** What the share card says about an artist. */
internal class ArtistShareCard(
    val name: String,
    val verified: Boolean,
    /** Listeners, followers, songs, where they are from: one pill each. */
    val facts: List<String>,
    val avatarUrl: String?,
    val link: String,
    /** Set for SoundCloud profiles: "Copy link" then offers the short link and "show it's me". */
    val shareable: com.alananasss.kittytune.data.sharing.ShareLinks.Shareable? = null,
)

/** The card's three looks, all from the portrait's colour: its light tonal scheme, its dark one, and full colour. */
private enum class CardLook(val labelKey: String) { TONAL("artist_share_look_tonal"), DARK("artist_share_look_dark"), VIVID("artist_share_look_vivid") }

private val CARD_WIDTH = 360.dp
private val CARD_HEIGHT = 480.dp
private const val EXPORT_DENSITY = 3f

/**
 * Sharing an artist: a card in the app's Material 3 Expressive language rather than a gradient with a list of
 * songs. The portrait is cut to a cookie in a ring, two large Material shapes sit behind it in the portrait's own
 * colours, the name is set large over the artist's facts as pills, and a QR code textured with the portrait leads
 * to their page. It comes in three looks from the portrait's colour, and can be copied or saved as a picture, or
 * the link copied. The card is laid out by Compose offscreen, so what is copied is exactly the preview, sharper.
 */
@Composable
internal fun ArtistShareDialog(card: ArtistShareCard, onDismiss: () -> Unit, canMessage: Boolean = false) {
    var avatar by remember(card) { mutableStateOf<org.jetbrains.skia.Image?>(null) }
    var qr by remember(card) { mutableStateOf<ImageBitmap?>(null) }
    var seed by remember(card) { mutableStateOf<Color?>(null) }
    var look by remember { mutableStateOf(CardLook.TONAL) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(card) {
        withContext(Dispatchers.IO) {
            val image = card.avatarUrl?.let(::loadImage)
            avatar = image
            seed = card.avatarUrl?.let { com.alananasss.kittytune.ui.player.ArtworkPalette.dominantColorCached(it, preferLight = false) }
            // Plain black modules: textured with the portrait, a pale picture left grey squares on white that no camera
            // could read. The portrait goes in the middle instead, in the space the code leaves free for it.
            qr = artistQr(card.link)
        }
    }
    val avatarBitmap = remember(avatar) { avatar?.toComposeImageBitmap() }
    val app = MaterialTheme.colorScheme
    val light = cardScheme(seed ?: app.primary, dark = false, vivid = false)
    val dark = cardScheme(seed ?: app.primary, dark = true, vivid = false)
    val vivid = cardScheme(seed ?: app.primary, dark = true, vivid = true)
    val scheme = when (look) { CardLook.TONAL -> light; CardLook.DARK -> dark; CardLook.VIVID -> vivid }
    val typography = MaterialTheme.typography

    fun png(): ByteArray = renderArtistCard(card, avatarBitmap, qr, scheme, look == CardLook.VIVID, typography)

    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("artist_share_title"), fontWeight = FontWeight.Black) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.width(CARD_WIDTH * 0.8f).height(CARD_HEIGHT * 0.8f).clip(RoundedCornerShape(28.dp))) {
                    // The real card, laid out at its own size and scaled down for the preview.
                    Box(Modifier.requiredSize(CARD_WIDTH, CARD_HEIGHT).align(Alignment.Center).graphicsLayer { scaleX = 0.8f; scaleY = 0.8f }) {
                        ArtistCard(card, avatarBitmap, qr, scheme, look == CardLook.VIVID, typography)
                    }
                    if (avatar == null && card.avatarUrl != null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                    }
                }
                Column(Modifier.width(250.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(str("artist_share_look"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = app.onSurfaceVariant)
                    // Each look as its own swatch, in its own colours: the choice is seen, not read.
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(CardLook.TONAL to light, CardLook.DARK to dark, CardLook.VIVID to vivid).forEach { (l, s) ->
                            val selected = look == l
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                                    .background(if (selected) app.secondaryContainer else Color.Transparent)
                                    .clickable { look = l }
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    Modifier.size(44.dp).clip(MaterialShapes.Cookie9Sided.toShape())
                                        .background(if (l == CardLook.VIVID) s.primaryContainer else s.surfaceContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(Modifier.size(18.dp).clip(CircleShape).background(s.primary), contentAlignment = Alignment.Center) {
                                        if (selected) Icon(Icons.Rounded.Check, null, tint = s.onPrimary, modifier = Modifier.size(13.dp))
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    str(l.labelKey),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) app.onSecondaryContainer else app.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                val bytes = withContext(Dispatchers.Default) { runCatching { png() }.getOrNull() } ?: return@launch
                                com.alananasss.kittytune.core.AppClipboard.setPng(bytes)
                                Toaster.show(str("artist_share_image_copied"))
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(str("artist_share_copy_image"), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val bytes = withContext(Dispatchers.Default) { runCatching { png() }.getOrNull() } ?: return@launch
                                val safe = card.name.replace(Regex("""[\\/:*?"<>|]"""), "").trim().ifBlank { "KittyTune" }
                                val chosen = com.alananasss.kittytune.core.NativeFileDialog.saveFile(str("share_card_save_image"), "$safe.png", "png") ?: return@launch
                                val file = if (chosen.name.endsWith(".png", true)) chosen else java.io.File(chosen.parentFile, "${chosen.name}.png")
                                withContext(Dispatchers.IO) { file.writeBytes(bytes) }
                                Toaster.confirm(str("artist_share_saved"))
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(str("share_card_save_image"), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val shareable = card.shareable
                            if (shareable != null) {
                                onDismiss()
                                com.alananasss.kittytune.ui.share.CopyLink.request(shareable, card.link)
                            } else {
                                com.alananasss.kittytune.core.AppClipboard.setText(card.link)
                                Toaster.confirm(str("artist_link_copied"))
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Link, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(str("artist_share_copy_link"), maxLines = 1)
                    }
                    if (canMessage && card.link.contains("soundcloud.com")) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                com.alananasss.kittytune.ui.messages.MessageShare.open(
                                    com.alananasss.kittytune.ui.messages.ShareInMessage(
                                        card.name, str("generic_artist"), card.avatarUrl, card.link, roundArtwork = true,
                                        shareable = card.shareable,
                                    )
                                )
                            },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                            Text(str("messages_send_in_message"), maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_close")) } },
    )
}

@Composable
private fun cardScheme(seed: Color, dark: Boolean, vivid: Boolean): ColorScheme = com.materialkolor.rememberDynamicColorScheme(
    seedColor = seed,
    isDark = dark,
    isAmoled = false,
    style = if (vivid) com.materialkolor.PaletteStyle.Vibrant else com.materialkolor.PaletteStyle.TonalSpot,
    specVersion = com.materialkolor.dynamiccolor.ColorSpec.SpecVersion.SPEC_2025,
    platform = com.materialkolor.scheme.DynamicScheme.Platform.PHONE,
)

/** The card itself, at its own size, in its own scheme. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArtistCard(card: ArtistShareCard, avatar: ImageBitmap?, qr: ImageBitmap?, scheme: ColorScheme, vivid: Boolean, typography: Typography) {
    MaterialTheme(colorScheme = scheme, typography = typography) {
        val bg = if (vivid) scheme.primaryContainer else scheme.surfaceContainer
        val on = if (vivid) scheme.onPrimaryContainer else scheme.onSurface
        val onVariant = if (vivid) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant
        val shapeA = if (vivid) scheme.primary.copy(alpha = 0.35f) else scheme.primaryContainer
        val shapeB = if (vivid) scheme.tertiary.copy(alpha = 0.4f) else scheme.tertiaryContainer
        Box(Modifier.size(CARD_WIDTH, CARD_HEIGHT).background(bg)) {
            Box(Modifier.offset(x = 170.dp, y = (-70).dp).size(280.dp).rotate(14f).clip(MaterialShapes.Sunny.toShape()).background(shapeA))
            Box(Modifier.offset(x = (-90).dp, y = 330.dp).size(200.dp).rotate(-10f).clip(MaterialShapes.Cookie12Sided.toShape()).background(shapeB))
            Column(Modifier.fillMaxSize().padding(26.dp)) {
                val cookie = MaterialShapes.Cookie9Sided.toShape()
                Box(Modifier.size(132.dp).clip(cookie).background(bg), contentAlignment = Alignment.Center) {
                    if (avatar != null) {
                        Image(avatar, null, contentScale = ContentScale.Crop, modifier = Modifier.size(118.dp).clip(cookie))
                    } else {
                        Box(Modifier.size(118.dp).clip(cookie).background(scheme.secondaryContainer))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        str("generic_artist").uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        color = if (vivid) on else scheme.primary,
                    )
                    if (card.verified) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.Verified, null, tint = if (vivid) on else scheme.primary, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    card.name,
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp, lineHeight = 34.sp),
                    color = on,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    card.facts.take(2).forEach { fact ->
                        Text(
                            fact,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = on,
                            maxLines = 1,
                            modifier = Modifier.clip(CircleShape)
                                .background(if (vivid) scheme.onPrimaryContainer.copy(alpha = 0.12f) else scheme.surfaceContainerHighest)
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(84.dp).clip(RoundedCornerShape(22.dp)).background(Color.White).padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (qr != null) Image(qr, null, modifier = Modifier.fillMaxSize())
                        if (qr != null && avatar != null) {
                            Image(
                                avatar, null, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(12.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(Color.White),
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(str("artist_share_listen_on"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black, color = on)
                        Text(
                            card.link.removePrefix("https://").removePrefix("www."),
                            style = MaterialTheme.typography.bodySmall,
                            color = onVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("KittyTune", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = onVariant)
                    }
                }
            }
        }
    }
}

/** The QR code to [link] for the card: solid modules, H-level correction, the centre left clear for the portrait. */
internal fun artistQr(link: String): ImageBitmap? =
    com.alananasss.kittytune.ui.share.QrCoverRenderer.render(content = link, cover = null, sizePx = 720)

/** The card laid out offscreen at export density: what the preview shows, at three times the pixels. */
internal fun renderArtistCard(
    card: ArtistShareCard,
    avatar: ImageBitmap?,
    qr: ImageBitmap?,
    scheme: ColorScheme,
    vivid: Boolean,
    typography: Typography,
): ByteArray {
    val w = (CARD_WIDTH.value * EXPORT_DENSITY).toInt()
    val h = (CARD_HEIGHT.value * EXPORT_DENSITY).toInt()
    val scene = ImageComposeScene(width = w, height = h, density = Density(EXPORT_DENSITY)) {
        ArtistCard(card, avatar, qr, scheme, vivid, typography)
    }
    try {
        scene.render(0L).close()
        return scene.render(1_000_000_000L).use { image ->
            image.encodeToData(EncodedImageFormat.PNG)!!.use { it.bytes }
        }
    } finally {
        scene.close()
    }
}

private fun loadImage(url: String): org.jetbrains.skia.Image? = runCatching {
    val connection = URI(url).toURL().openConnection().apply {
        setRequestProperty("User-Agent", "Mozilla/5.0")
        connectTimeout = 10_000
        readTimeout = 15_000
    }
    com.alananasss.kittytune.core.image.SkiaImages.decode(connection.getInputStream().use { it.readBytes() })
}.getOrNull()

/** The card for [user]: who they are, without a list of songs, and the link to their page. */
@Composable
internal fun rememberArtistShareCard(user: com.alananasss.kittytune.domain.User, profileViewModel: ProfileViewModel): ArtistShareCard {
    val ownTitles = androidx.compose.runtime.remember(profileViewModel.popularTracks.size, profileViewModel.allTracks.size, user.id) { profileViewModel.ownTrackTitles }
    val profile = com.alananasss.kittytune.ui.common.rememberArtistProfileFor(user, ownTitles, profileViewModel.isExternalProfile)
    val locale = com.alananasss.kittytune.core.Strings.locale()
    val listeners = profileViewModel.spotifyArtist?.monthlyListeners?.takeIf { it > 0 } ?: profile?.monthlyListeners
    val facts = listOfNotNull(
        listeners?.let { com.alananasss.kittytune.ui.common.monthlyListenersLabel(it) },
        user.followersCount.takeIf { it > 0 && !profileViewModel.isSpotifyProfile }?.let {
            "${java.text.NumberFormat.getIntegerInstance(locale).format(it)} ${str("profile_followers")}"
        },
        user.trackCount.takeIf { it > 0 && !profileViewModel.isExternalProfile }?.let { com.alananasss.kittytune.core.pluralStr("playlist_num_tracks", it) },
        listOfNotNull(user.city, user.countryCode).filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotBlank() },
    )
    val portrait = user.avatarUrl?.takeIf { !it.isDefaultAvatar() }?.getHighResAvatarUrl() ?: profile?.avatarUrl
    val link = user.permalinkUrl ?: if (profileViewModel.isSpotifyProfile) {
        "https://open.spotify.com/artist/${user.permalink}"
    } else {
        "https://soundcloud.com/${user.permalink ?: user.username?.replace(" ", "")?.lowercase() ?: "user"}"
    }
    return ArtistShareCard(
        name = user.username ?: str("unknown_artist"),
        verified = user.verified || profile?.isVerified == true,
        facts = facts,
        avatarUrl = portrait,
        link = link,
        shareable = if (profileViewModel.isSpotifyProfile || profileViewModel.isExternalProfile) null
        else com.alananasss.kittytune.ui.share.CopyLink.shareableOf(user.copy(permalinkUrl = link)),
    )
}
