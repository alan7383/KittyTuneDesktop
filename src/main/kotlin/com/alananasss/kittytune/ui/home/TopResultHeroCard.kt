@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.alananasss.kittytune.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.domain.TopResult
import com.alananasss.kittytune.domain.TopResultKind
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.ui.common.GoPlusBadge
import com.alananasss.kittytune.ui.common.pressScale
import com.alananasss.kittytune.ui.common.rememberDefaultAvatarPainter
import com.alananasss.kittytune.ui.theme.animatePaletteColor
import java.util.Locale

private data class TopResultVisualSpec(
    val containerColor: Color,
    val containerGradientEnd: Color,
    val onContainerColor: Color,
    val accentColor: Color,
    val onAccentColor: Color,
    val pillContainerColor: Color,
    val pillContentColor: Color,
    val trayContainerColor: Color,
    val trayContentColor: Color,
    val watermarkFillColor: Color,
    val watermarkShape: Shape,
    val kindIcon: ImageVector,
    val kindLabel: String,
)

@Composable
private fun rememberTopResultVisualSpec(result: TopResult): TopResultVisualSpec {
    val cs = MaterialTheme.colorScheme
    val pillBg = cs.surfaceContainerLow
    val pillFg = cs.onSurface
    val trayBg = cs.surfaceContainerLow.copy(alpha = 0.68f)
    val trayFg = cs.onSurface

    return when (result) {
        is TopResult.Artist -> TopResultVisualSpec(
            containerColor = cs.secondaryContainer,
            containerGradientEnd = lerp(cs.secondaryContainer, cs.surfaceContainerHigh, 0.36f),
            onContainerColor = cs.onSecondaryContainer,
            accentColor = cs.primary,
            onAccentColor = cs.onPrimary,
            pillContainerColor = pillBg,
            pillContentColor = pillFg,
            trayContainerColor = trayBg,
            trayContentColor = trayFg,
            watermarkFillColor = cs.onSecondaryContainer.copy(alpha = 0.08f),
            watermarkShape = MaterialShapes.SoftBurst.toShape(),
            kindIcon = Icons.Rounded.Person,
            kindLabel = str("search_kind_artist"),
        )
        is TopResult.TrackMatch -> TopResultVisualSpec(
            containerColor = lerp(cs.secondaryContainer, cs.surfaceContainerHigh, 0.32f),
            containerGradientEnd = cs.surfaceContainerHigh,
            onContainerColor = cs.onSecondaryContainer,
            accentColor = cs.primary,
            onAccentColor = cs.onPrimary,
            pillContainerColor = pillBg,
            pillContentColor = pillFg,
            trayContainerColor = trayBg,
            trayContentColor = trayFg,
            watermarkFillColor = cs.onSecondaryContainer.copy(alpha = 0.08f),
            watermarkShape = MaterialShapes.Sunny.toShape(),
            kindIcon = Icons.Rounded.MusicNote,
            kindLabel = str("release_kind_track"),
        )
        is TopResult.Album -> {
            val albumLabel = when {
                result.playlist.setType.equals("ep", ignoreCase = true) ||
                    result.playlist.playlistType.equals("ep", ignoreCase = true) -> str("release_kind_ep")
                result.playlist.setType.equals("single", ignoreCase = true) ||
                    result.playlist.playlistType.equals("single", ignoreCase = true) -> str("release_kind_single")
                result.playlist.setType.equals("compilation", ignoreCase = true) ||
                    result.playlist.playlistType.equals("compilation", ignoreCase = true) -> str("release_kind_compilation")
                else -> str("release_kind_album")
            }
            TopResultVisualSpec(
                containerColor = cs.secondaryContainer,
                containerGradientEnd = lerp(cs.secondaryContainer, cs.surfaceContainerHigh, 0.42f),
                onContainerColor = cs.onSecondaryContainer,
                accentColor = cs.tertiary,
                onAccentColor = cs.onTertiary,
                pillContainerColor = pillBg,
                pillContentColor = pillFg,
                trayContainerColor = trayBg,
                trayContentColor = trayFg,
                watermarkFillColor = cs.onSecondaryContainer.copy(alpha = 0.08f),
                watermarkShape = MaterialShapes.Cookie9Sided.toShape(),
                kindIcon = Icons.Rounded.Album,
                kindLabel = albumLabel,
            )
        }
        is TopResult.PlaylistMatch -> TopResultVisualSpec(
            containerColor = cs.surfaceContainerHigh,
            containerGradientEnd = lerp(cs.surfaceContainerHigh, cs.secondaryContainer, 0.55f),
            onContainerColor = cs.onSurface,
            accentColor = cs.primary,
            onAccentColor = cs.onPrimary,
            pillContainerColor = pillBg,
            pillContentColor = pillFg,
            trayContainerColor = trayBg,
            trayContentColor = trayFg,
            watermarkFillColor = cs.onSurface.copy(alpha = 0.07f),
            watermarkShape = MaterialShapes.Flower.toShape(),
            kindIcon = Icons.AutoMirrored.Rounded.QueueMusic,
            kindLabel = str("search_kind_playlist"),
        )
    }
}

/**
 * Material 3 Expressive Top Result Hero Card supporting Artists, Tracks, Albums, and Playlists.
 *
 * Uses the secondary tonal component (`secondaryContainer` / `onSecondaryContainer`) paired with
 * recessed `surfaceContainerLow` chips/trays and vivid `primary`/`tertiary` SplitButton actions,
 * guaranteeing high contrast in both SPEC_2025 Expressive and SPEC_2021 dark/light palettes.
 */
@Composable
internal fun SearchTopResultHeroCard(
    result: TopResult,
    onPrimaryClick: () -> Unit,
    onPlayClick: () -> Unit,
    onSecondaryAction: (() -> Unit)? = null,
    onRightClick: (() -> Unit)? = null,
    isCurrentlyPlaying: Boolean = false,
    isSpotify: Boolean = false,
    showTopResultBadge: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val spec = rememberTopResultVisualSpec(result)
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val outerCorner by animateDpAsState(
        targetValue = when {
            isPressed -> 20.dp
            isHovered -> 28.dp
            else -> 32.dp
        },
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 620f),
        label = "heroCornerMorph",
    )

    val containerAnimated = animatePaletteColor(
        selected = isHovered,
        selectedColor = lerp(spec.containerColor, spec.onContainerColor, 0.05f),
        unselectedColor = spec.containerColor,
        animationSpec = spring(),
        label = "heroContainerHover",
    )

    val entranceSpin = remember(result.pickKey) { Animatable(-16f) }
    LaunchedEffect(result.pickKey) {
        entranceSpin.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.58f, stiffness = 220f),
        )
    }
    val hoverSpin by animateFloatAsState(
        targetValue = if (isHovered) 22f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 200f),
        label = "heroHoverSpin",
    )
    val totalSpin = entranceSpin.value + hoverSpin
    val cardShape = RoundedCornerShape(outerCorner)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .graphicsLayer {
                shape = cardShape
                clip = true
            }
            .background(
                Brush.linearGradient(
                    colors = listOf(containerAnimated, spec.containerGradientEnd)
                )
            )
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onPrimaryClick,
            )
            .then(
                if (onRightClick != null) {
                    Modifier.onClick(
                        matcher = PointerMatcher.mouse(PointerButton.Secondary),
                        onClick = onRightClick,
                    )
                } else Modifier
            )
    ) {
        ExpressiveCardWatermark(
            shape = spec.watermarkShape,
            fillColor = spec.watermarkFillColor,
            rotationDegrees = totalSpin * 0.85f,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 46.dp, y = (-42).dp),
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            val isCompactCard = maxWidth < 330.dp
            val isVeryNarrow = maxWidth < 275.dp
            val mediaSize = when {
                maxWidth < 280.dp -> 84.dp
                maxWidth < 350.dp -> 100.dp
                else -> 116.dp
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(if (isCompactCard) 14.dp else 18.dp),
            ) {
                // ── Top Eyebrow Pills ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showTopResultBadge) {
                        Surface(
                            shape = CircleShape,
                            color = spec.accentColor,
                            contentColor = spec.onAccentColor,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = str("search_top_result"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = spec.pillContainerColor,
                        contentColor = spec.pillContentColor,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = spec.kindIcon,
                                contentDescription = null,
                                tint = spec.accentColor,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = spec.kindLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    val eyebrowStat = formatEyebrowBadge(result)
                    if (eyebrowStat != null && !isVeryNarrow) {
                        Surface(
                            shape = CircleShape,
                            color = spec.pillContainerColor.copy(alpha = 0.78f),
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            Text(
                                text = eyebrowStat,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }

                    if (result is TopResult.TrackMatch && result.track.isGoPlus) {
                        GoPlusBadge(compact = true)
                    }
                }

                // ── Main Identity Block ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactCard) 14.dp else 18.dp),
                ) {
                    TopResultExpressiveArtwork(
                        result = result,
                        size = mediaSize,
                        accentColor = spec.accentColor,
                        onAccentColor = spec.onAccentColor,
                        onContainerColor = spec.onContainerColor,
                        containerColor = containerAnimated,
                        recessedSurface = spec.pillContainerColor,
                        isHovered = isHovered,
                        isCurrentlyPlaying = isCurrentlyPlaying,
                        isSpotify = isSpotify,
                        spinDegrees = totalSpin,
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val title = resultTitle(result)
                        val verified = isResultVerified(result)

                        Text(
                            text = title,
                            style = (if (isCompactCard) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall).copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.45).sp,
                                lineHeight = if (isCompactCard) 26.sp else 30.sp,
                            ),
                            color = spec.onContainerColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        val subtitle = resultSubtitle(result)
                        if (subtitle != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = spec.onContainerColor.copy(alpha = 0.80f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (verified && result !is TopResult.Artist) {
                                    Icon(
                                        imageVector = Icons.Rounded.Verified,
                                        contentDescription = str("artist_verified_badge"),
                                        tint = if (isSpotify) Color(0xFF1DB954) else spec.accentColor,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // ── Nested M3 Expressive Action Tray ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(spec.trayContainerColor)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val footerMeta = formatFooterMeta(result, includeEyebrowFallback = isVeryNarrow)
                    if (footerMeta != null && !isVeryNarrow) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isCurrentlyPlaying) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = spec.accentColor,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = footerMeta,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = spec.trayContentColor.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }

                    val splitColors = ButtonDefaults.buttonColors(
                        containerColor = spec.accentColor,
                        contentColor = spec.onAccentColor,
                    )
                    val trailingIcon = when (result.kind) {
                        TopResultKind.ARTIST -> Icons.AutoMirrored.Rounded.ArrowForward
                        TopResultKind.TRACK -> Icons.Rounded.MoreHoriz
                        TopResultKind.ALBUM, TopResultKind.PLAYLIST ->
                            if (onSecondaryAction != null) Icons.Rounded.MoreHoriz else Icons.AutoMirrored.Rounded.ArrowForward
                    }
                    val trailingAction = onSecondaryAction ?: onPrimaryClick

                    SplitButtonLayout(
                        leadingButton = {
                            SplitButtonDefaults.LeadingButton(
                                onClick = onPlayClick,
                                colors = splitColors,
                                contentPadding = PaddingValues(
                                    horizontal = if (isVeryNarrow) 14.dp else 18.dp,
                                    vertical = 10.dp,
                                ),
                            ) {
                                Icon(
                                    imageVector = if (isCurrentlyPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = str("btn_play"),
                                    modifier = Modifier.size(20.dp),
                                )
                                if (!isVeryNarrow) {
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = str("btn_play"),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        },
                        trailingButton = {
                            SplitButtonDefaults.TrailingButton(
                                checked = false,
                                onCheckedChange = { trailingAction() },
                                colors = splitColors,
                            ) {
                                Icon(
                                    imageVector = trailingIcon,
                                    contentDescription = str("btn_options"),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressiveCardWatermark(
    shape: Shape,
    fillColor: Color,
    rotationDegrees: Float,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.size(188.dp), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotationDegrees }
        ) {
            drawOutline(
                outline = shape.createOutline(size, layoutDirection, this),
                color = fillColor,
            )
        }
    }
}

@Composable
private fun TopResultExpressiveArtwork(
    result: TopResult,
    size: Dp,
    accentColor: Color,
    onAccentColor: Color,
    onContainerColor: Color,
    containerColor: Color,
    recessedSurface: Color,
    isHovered: Boolean,
    isCurrentlyPlaying: Boolean,
    isSpotify: Boolean,
    spinDegrees: Float,
) {
    val cookieShape = MaterialShapes.Cookie12Sided.toShape()

    when (result) {
        is TopResult.Artist -> {
            val user = result.user
            val avatarUrl = if (user.avatarUrl.isDefaultAvatar()) null else (user.avatarUrl.getHighResAvatarUrl() ?: user.avatarUrl)
            Box(
                modifier = Modifier.size(size),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = spinDegrees }
                        .clip(cookieShape)
                        .background(accentColor.copy(alpha = 0.34f))
                        .padding(3.dp)
                        .clip(cookieShape)
                        .background(recessedSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = user.username,
                        error = rememberDefaultAvatarPainter(),
                        fallback = rememberDefaultAvatarPainter(),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = -spinDegrees },
                    )
                }

                if (user.verified) {
                    val badgeBg = if (isSpotify || user.urn?.startsWith("spotify") == true) Color(0xFF1DB954) else accentColor
                    val badgeFg = if (isSpotify || user.urn?.startsWith("spotify") == true) Color.White else onAccentColor
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 2.dp, y = 2.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(containerColor)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = str("artist_verified_badge"),
                            tint = badgeFg,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        is TopResult.TrackMatch -> {
            val track = result.track
            val coverCorner by animateDpAsState(
                targetValue = if (isHovered) 26.dp else 20.dp,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                label = "trackCoverCorner",
            )
            val coverShape = RoundedCornerShape(coverCorner)
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(coverShape)
                    .border(2.dp, accentColor.copy(alpha = 0.34f), coverShape)
                    .background(recessedSurface),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = track.fullResArtwork,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (isCurrentlyPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.36f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = accentColor,
                            contentColor = onAccentColor,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        is TopResult.Album -> {
            val album = result.playlist
            val vinylPeek by animateDpAsState(
                targetValue = if (isHovered) 22.dp else 14.dp,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 360f),
                label = "albumVinylPeek",
            )
            val sleeveShape = RoundedCornerShape(18.dp)
            val discColor = MaterialTheme.colorScheme.surfaceContainerLowest
            val discOutline = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            Box(
                modifier = Modifier
                    .width(size + 18.dp)
                    .height(size),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .size(size * 0.86f)
                        .offset(x = vinylPeek)
                        .graphicsLayer { rotationZ = spinDegrees * 1.4f }
                        .clip(CircleShape)
                        .background(discColor)
                        .border(1.5.dp, discOutline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(size * 0.34f)
                            .clip(CircleShape)
                            .background(accentColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(discColor)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(size)
                        .clip(sleeveShape)
                        .border(2.dp, containerColor.copy(alpha = 0.75f), sleeveShape)
                        .background(recessedSurface),
                ) {
                    AsyncImage(
                        model = album.usableArtwork ?: album.fullResArtwork,
                        contentDescription = album.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        is TopResult.PlaylistMatch -> {
            val playlist = result.playlist
            val tilt by animateFloatAsState(
                targetValue = if (isHovered) 8f else 5f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 360f),
                label = "playlistStackTilt",
            )
            val coverShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier.size(size),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(size * 0.90f)
                        .rotate(-tilt)
                        .clip(coverShape)
                        .background(accentColor.copy(alpha = 0.30f)),
                )
                Box(
                    modifier = Modifier
                        .size(size * 0.92f)
                        .rotate(tilt * 0.7f)
                        .clip(coverShape)
                        .background(onContainerColor.copy(alpha = 0.14f)),
                )
                Box(
                    modifier = Modifier
                        .size(size * 0.94f)
                        .clip(coverShape)
                        .border(2.dp, containerColor.copy(alpha = 0.7f), coverShape)
                        .background(recessedSurface),
                ) {
                    AsyncImage(
                        model = playlist.usableArtwork ?: playlist.fullResArtwork,
                        contentDescription = playlist.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

private fun resultTitle(result: TopResult): String = when (result) {
    is TopResult.Artist -> result.user.username.orEmpty()
    is TopResult.TrackMatch -> result.track.title.orEmpty()
    is TopResult.Album -> result.playlist.title.orEmpty()
    is TopResult.PlaylistMatch -> result.playlist.title.orEmpty()
}

private fun isResultVerified(result: TopResult): Boolean = when (result) {
    is TopResult.Artist -> result.user.verified
    is TopResult.TrackMatch -> result.track.user?.verified == true
    is TopResult.Album -> result.playlist.user?.verified == true
    is TopResult.PlaylistMatch -> result.playlist.user?.verified == true
}

@Composable
private fun formatTrackCountLabel(count: Int): String =
    if (count == 1) {
        "1 ${str("release_kind_track").lowercase()}"
    } else {
        "$count ${str("profile_tracks").lowercase()}"
    }

@Composable
private fun resultSubtitle(result: TopResult): String? = when (result) {
    is TopResult.Artist -> {
        when {
            result.user.followersCount > 0 ->
                "${formatTopResultCount(result.user.followersCount.toLong())} ${str("profile_followers").lowercase()}"
            result.user.trackCount > 0 ->
                formatTrackCountLabel(result.user.trackCount)
            else -> listOfNotNull(result.user.city, result.user.country)
                .filter { it.isNotBlank() }
                .joinToString(", ")
                .takeIf { it.isNotBlank() }
        }
    }
    is TopResult.TrackMatch -> {
        val artist = result.track.displayArtist.ifBlank { result.track.user?.username.orEmpty() }
        val album = result.track.publisherMetadata?.albumTitle?.takeIf {
            it.isNotBlank() && !it.equals(result.track.title, ignoreCase = true)
        }
        listOfNotNull(artist.takeIf { it.isNotBlank() }, album).joinToString(" · ").takeIf { it.isNotBlank() }
    }
    is TopResult.Album -> {
        val artist = result.artistName?.takeIf { it.isNotBlank() }
            ?: result.playlist.user?.username?.takeIf { it.isNotBlank() }
        val year = result.playlist.releaseDate?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
        artist?.takeUnless { year != null && it.startsWith(year) }
    }
    is TopResult.PlaylistMatch -> {
        result.playlist.user?.username?.takeIf { it.isNotBlank() }
    }
}

@Composable
private fun formatEyebrowBadge(result: TopResult): String? = when (result) {
    is TopResult.Artist -> null
    is TopResult.TrackMatch -> {
        val dur = result.track.effectiveFullDurationMs ?: result.track.durationMs ?: 0L
        if (dur > 0L) formatDuration(dur) else null
    }
    is TopResult.Album -> {
        result.playlist.releaseDate?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
    }
    is TopResult.PlaylistMatch -> {
        val count = (result.playlist.trackCount ?: result.playlist.tracks?.size ?: 0).takeIf { it > 0 }
        count?.let { formatTrackCountLabel(it) }
    }
}

@Composable
private fun formatFooterMeta(result: TopResult, includeEyebrowFallback: Boolean): String? = when (result) {
    is TopResult.Artist -> {
        // Avoid duplicating followers already shown in the subtitle
        when {
            result.user.followersCount > 0 && result.user.trackCount > 0 ->
                formatTrackCountLabel(result.user.trackCount)
            else -> listOfNotNull(result.user.city, result.user.country)
                .filter { it.isNotBlank() }
                .joinToString(", ")
                .takeIf { it.isNotBlank() }
        }
    }
    is TopResult.TrackMatch -> {
        val plays = maxOf(result.track.playCount ?: 0L, result.track.playbackCount.toLong())
        val dur = result.track.effectiveFullDurationMs ?: result.track.durationMs ?: 0L
        when {
            plays > 0L -> "${formatTopResultCount(plays)} ${str("playback_count_formatted")}"
            !result.track.genre.isNullOrBlank() -> result.track.genre
            includeEyebrowFallback && dur > 0L -> formatDuration(dur)
            else -> null
        }
    }
    is TopResult.Album -> {
        val count = (result.playlist.trackCount ?: result.playlist.tracks?.size ?: 0).takeIf { it > 0 }
        count?.let { formatTrackCountLabel(it) }
    }
    is TopResult.PlaylistMatch -> {
        val likes = (result.playlist.likesCount ?: 0).takeIf { it > 0 }
        val count = (result.playlist.trackCount ?: result.playlist.tracks?.size ?: 0).takeIf { it > 0 }
        when {
            likes != null -> "${formatTopResultCount(likes.toLong())} ${str("detail_stats_likes").lowercase()}"
            includeEyebrowFallback && count != null -> formatTrackCountLabel(count)
            else -> null
        }
    }
}

private fun formatTopResultCount(value: Long): String = when {
    value >= 1_000_000_000L -> String.format(Locale.US, "%.1fB", value / 1_000_000_000.0).replace(".0B", "B")
    value >= 1_000_000L -> {
        val m = value / 1_000_000.0
        if (m >= 10.0) "${m.toInt()}M" else String.format(Locale.US, "%.1fM", m).replace(".0M", "M")
    }
    value >= 1_000L -> {
        val k = value / 1_000.0
        if (k >= 10.0) "${k.toInt()}K" else String.format(Locale.US, "%.1fK", k).replace(".0K", "K")
    }
    else -> value.toString()
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${sec.toString().padStart(2, '0')}"
}
