@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.ui.common.pressScale
import com.alananasss.kittytune.ui.home.HomeLink
import com.alananasss.kittytune.ui.home.HomeSection
import com.alananasss.kittytune.ui.player.PlayerViewModel
import java.util.Calendar

/**
 * The top of the home page, kept plain: the profile picture cut to a Material cookie in a coloured ring (the end-4
 * "ii" dashboard avatar), the day, the greeting and the name very large, and SoundCloud's "get back in" grid beside
 * it. Nothing behind it and no buttons: the picture opens the profile, and My Wave has its own card right under.
 *
 * Nothing moves on its own; hover turns the picture and lights a tile, that is all.
 */
@Composable
internal fun HomeHeroBanner(
    user: User?,
    shortcuts: HomeSection?,
    playerViewModel: PlayerViewModel,
) {
    val avatar = user?.avatarUrl?.takeUnless { it.isDefaultAvatar() }.getHighResAvatarUrl()
    val ring = MaterialTheme.colorScheme.primaryContainer
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 1000.dp && shortcuts != null
        if (wide) {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 20.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroIdentity(user, avatar, ring, playerViewModel, Modifier.weight(1f))
                Spacer(Modifier.width(24.dp))
                HeroShortcuts(shortcuts!!, playerViewModel, Modifier.weight(1f))
            }
        } else {
            Column(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                HeroIdentity(user, avatar, ring, playerViewModel, Modifier.fillMaxWidth())
                if (shortcuts != null) HeroShortcuts(shortcuts, playerViewModel, Modifier.fillMaxWidth())
            }
        }
    }
}

/** The picture, the day, "Good evening," and the name, large, then the pills. */
@Composable
private fun HeroIdentity(user: User?, avatar: String?, ring: Color, playerViewModel: PlayerViewModel, modifier: Modifier) {
    val today = remember {
        java.time.LocalDate.now().format(
            java.time.format.DateTimeFormatter.ofPattern(
                "EEEE d MMMM",
                java.util.Locale.forLanguageTag(com.alananasss.kittytune.core.Strings.resolvedLanguage),
            )
        )
    }
    val openProfile: () -> Unit = { user?.let { playerViewModel.navigateToPlaylistId = it.profileNavId } }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroAvatar(avatar, ring, openProfile)
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    today.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = androidx.compose.ui.unit.TextUnit(1.8f, androidx.compose.ui.unit.TextUnitType.Sp),
                    maxLines = 1,
                )
                Text(
                    homeGreetingText() + ",",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        user?.username?.takeIf { it.isNotBlank() } ?: str("guest_user"),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (user?.verified == true) {
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
    }
}

/** The profile picture cut to a cookie, in a ring of the page's colour; it turns a little under the pointer. */
@Composable
private fun HeroAvatar(avatar: String?, ring: Color, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val turn by animateFloatAsState(if (hovered) 24f else 0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow), label = "heroAvatarTurn")
    val grow by animateFloatAsState(if (hovered) 1.05f else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow), label = "heroAvatarGrow")
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    Box(
        Modifier
            .size(AVATAR_SIZE)
            .graphicsLayer { rotationZ = turn; scaleX = grow; scaleY = grow }
            .clip(cookie)
            .background(ring)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = avatar,
            contentDescription = str("nav_profile"),
            error = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
            fallback = com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter(),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(AVATAR_SIZE - RING * 2)
                .clip(cookie)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
    }
}

/**
 * SoundCloud's "get back in" grid: each tile its cover inset with its own rounded corners, the group's outer corners
 * wide and the joins tight (the "ii" grouped look), and the liked songs as the one coloured tile.
 */
@Composable
private fun HeroShortcuts(section: HomeSection, playerViewModel: PlayerViewModel, modifier: Modifier) {
    val columns = (section.columns ?: 2).coerceIn(1, 4)
    val tiles: List<Any> = section.content.take(columns * (section.rows ?: 2)) + listOfNotNull(section.action)
    val rows = tiles.chunked(columns)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(GAP)) {
        rows.forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                row.forEachIndexed { c, tile ->
                    val shape = tileShape(r, rows.lastIndex, c, row.lastIndex)
                    ShortcutTile(tile, shape, section, playerViewModel, Modifier.weight(1f))
                }
            }
        }
    }
}

private fun tileShape(r: Int, lastRow: Int, c: Int, lastCol: Int): Shape {
    val outer = 24.dp
    val inner = 8.dp
    return RoundedCornerShape(
        topStart = if (r == 0 && c == 0) outer else inner,
        topEnd = if (r == 0 && c == lastCol) outer else inner,
        bottomStart = if (r == lastRow && c == 0) outer else inner,
        bottomEnd = if (r == lastRow && c == lastCol) outer else inner,
    )
}

@Composable
private fun ShortcutTile(tile: Any, shape: Shape, section: HomeSection, playerViewModel: PlayerViewModel, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val isAction = tile is HomeLink
    val scheme = MaterialTheme.colorScheme
    val bg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = hovered,
        selectedColor = if (isAction) scheme.primary else scheme.surfaceContainerHighest,
        unselectedColor = if (isAction) scheme.primaryContainer else scheme.surfaceContainer,
        animationSpec = tween(120),
        label = "glassTile",
    )
    val fg = when {
        !isAction -> scheme.onSurface
        hovered -> scheme.onPrimary
        else -> scheme.onPrimaryContainer
    }
    Row(
        modifier
            .height(68.dp)
            .clip(shape)
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple()) {
                when (tile) {
                    is HomeLink -> if (tile.url?.contains("likes") == true) playerViewModel.navigateToPlaylistId = "likes"
                    else -> openHomeItem(tile, section, playerViewModel)
                }
            }
            .let { m ->
                if (isAction) m else m.onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) {
                    when (tile) {
                        is Track -> playerViewModel.showTrackOptions(tile)
                        is Playlist -> playerViewModel.showPlaylistOptions(tile)
                    }
                }
            }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tile is HomeLink) {
            Box(
                Modifier.size(52.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(fg),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Favorite, null, tint = bg, modifier = Modifier.size(24.dp)) }
            Text(
                tile.caption?.takeIf { it.isNotBlank() && !it.equals("Your likes", true) } ?: str("lib_liked_tracks"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        } else {
            val art = when (tile) {
                is Track -> tile.fullResArtwork
                is Playlist -> tile.usableArtwork ?: tile.artworkUrl?.replace("large", "t500x500")
                is User -> tile.avatarUrl.getHighResAvatarUrl()
                else -> null
            }
            val title = when (tile) {
                is Track -> tile.title
                is Playlist -> tile.title
                is User -> tile.username
                else -> null
            }.orEmpty()
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(if (tile is User) CircleShape else RoundedCornerShape(14.dp))
                    .background(scheme.surfaceContainerHighest),
            )
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun homeGreetingText(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> str("home_greeting_morning")
    in 12..17 -> str("home_greeting_afternoon")
    else -> str("home_greeting_evening")
}

private val AVATAR_SIZE: Dp = 148.dp
private val RING: Dp = 7.dp
private val GAP: Dp = 4.dp
