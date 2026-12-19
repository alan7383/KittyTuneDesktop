@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.onClick
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.local.HomeHeroConfig
import com.alananasss.kittytune.data.local.HomeHeroShortcutStyle
import com.alananasss.kittytune.data.local.HomeHeroStyle
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.ui.common.ArtistCircleShimmer
import com.alananasss.kittytune.ui.common.GroupedTrackRowShimmer
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerShape
import com.alananasss.kittytune.ui.common.ShimmerShelfHeader
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.SquareCardShimmer
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.home.HomeLink
import com.alananasss.kittytune.ui.home.HomeSection
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.theme.ExpressiveFlexFonts
import com.alananasss.kittytune.ui.theme.animatePaletteColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Customizable Material 3 Expressive hero at the top of the Home page.
 *
 * Its look is set in the Home customizer, reachable from the expressive pill directly beneath the hero,
 * the card closing the feed, or Settings › Appearance.
 */
@Composable
internal fun HomeHeroBanner(
    user: User?,
    shortcuts: HomeSection?,
    playerViewModel: PlayerViewModel,
    onCustomize: (() -> Unit)? = null,
) {
    val prefs = remember { PlayerPreferences() }
    val config by prefs.homeHeroConfigFlow().collectAsState(initial = prefs.getHomeHeroConfig())
    val likedTracks by LikeRepository.likedTracks.collectAsState()
    val guestLabel = str("guest_user")
    val likedLabel = str("lib_liked_tracks")

    val shortcutColumns = (shortcuts?.columns ?: 2).coerceIn(1, 4)
    val shortcutItems = remember(shortcuts, likedLabel) {
        if (shortcuts == null) emptyList()
        else {
            val raw: List<Any> = shortcuts.content.take(shortcutColumns * (shortcuts.rows ?: 2)) +
                listOfNotNull(shortcuts.action)
            raw.mapIndexed { idx, tile ->
                when (tile) {
                    is HomeLink -> HomeHeroShortcutItem(
                        key = "action_$idx",
                        title = tile.caption?.takeIf { it.isNotBlank() && !it.equals("Your likes", true) } ?: likedLabel,
                        artworkUrl = null,
                        isAction = true,
                        onClick = {
                            if (tile.url?.contains("likes") == true) playerViewModel.navigateToPlaylistId = "likes"
                        },
                    )
                    is Track -> HomeHeroShortcutItem(
                        key = "track_${tile.id}_$idx",
                        title = tile.title.orEmpty(),
                        artworkUrl = tile.fullResArtwork,
                        onClick = { openHomeItem(tile, shortcuts, playerViewModel) },
                        onSecondaryClick = { playerViewModel.showTrackOptions(tile) },
                    )
                    is Playlist -> HomeHeroShortcutItem(
                        key = "playlist_${tile.id}_$idx",
                        title = tile.title.orEmpty(),
                        artworkUrl = tile.usableArtwork ?: tile.artworkUrl?.replace("large", "t500x500"),
                        onClick = { openHomeItem(tile, shortcuts, playerViewModel) },
                        onSecondaryClick = { playerViewModel.showPlaylistOptions(tile) },
                    )
                    is User -> HomeHeroShortcutItem(
                        key = "user_${tile.id}_$idx",
                        title = tile.username.orEmpty(),
                        artworkUrl = tile.avatarUrl.getHighResAvatarUrl(),
                        isCircle = true,
                        onClick = { openHomeItem(tile, shortcuts, playerViewModel) },
                    )
                    else -> HomeHeroShortcutItem(key = "other_$idx", title = "", artworkUrl = null)
                }
            }.filter { it.title.isNotBlank() || it.isAction }
        }
    }

    val currentTrack = playerViewModel.currentTrack
    val data = HomeHeroData(
        username = user?.username?.takeIf { it.isNotBlank() } ?: guestLabel,
        avatarUrl = user?.avatarUrl?.takeUnless { it.isDefaultAvatar() }.getHighResAvatarUrl(),
        bannerUrl = user?.bannerUrl,
        verified = user?.verified == true,
        shortcuts = shortcutItems,
        shortcutColumns = shortcutColumns,
        likedCount = likedTracks.size,
        currentTrackTitle = currentTrack?.title?.takeIf { it.isNotBlank() },
        currentTrackArtwork = currentTrack?.fullResArtwork,
        isPlaying = playerViewModel.isPlaying,
    )

    val openProfile: (() -> Unit)? = user?.let { me -> { playerViewModel.navigateToPlaylistId = me.profileNavId } }

    HomeHeroBannerContent(
        data = data,
        config = config,
        onOpenProfile = openProfile,
        onCustomize = onCustomize,
    )
}

/**
 * Pure, view-model-free hero renderer shared by [HomeHeroBanner], the live customizer preview, and render tests.
 */
@Composable
internal fun HomeHeroBannerContent(
    data: HomeHeroData,
    config: HomeHeroConfig,
    modifier: Modifier = Modifier,
    onOpenProfile: (() -> Unit)? = null,
    onCustomize: (() -> Unit)? = null,
    isPreview: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val palette = remember(config.accent, scheme) { resolveHeroPalette(config.accent, scheme) }
    val locale = rememberHeroLocale()
    val today = remember(data.nowDate) { data.nowDate ?: LocalDate.now() }
    val liveTime = rememberLiveHeroTime(enabled = config.showClock && !isPreview, fixed = data.nowTime)
    val morning = str("home_greeting_morning")
    val afternoon = str("home_greeting_afternoon")
    val evening = str("home_greeting_evening")
    val hasShortcuts = config.shortcutStyle != HomeHeroShortcutStyle.HIDDEN && data.shortcuts.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(tween(durationMillis = 260, easing = FastOutSlowInEasing)),
    ) {
        val renderStyle: @Composable (HomeHeroStyle) -> Unit = { activeStyle ->
            when (activeStyle) {
                HomeHeroStyle.CLASSIC -> ClassicHeroLayout(
                    data, config, palette, today, liveTime, locale, morning, afternoon, evening, hasShortcuts,
                    onOpenProfile,
                )
                HomeHeroStyle.SHAPES -> ShapesHeroLayout(
                    data, config, palette, today, liveTime, locale, morning, afternoon, evening, hasShortcuts,
                    onOpenProfile, isPreview,
                )
                HomeHeroStyle.EDITORIAL -> EditorialHeroLayout(
                    data, config, palette, today, liveTime, locale, morning, afternoon, evening, hasShortcuts,
                    onOpenProfile,
                )
                HomeHeroStyle.BENTO -> BentoHeroLayout(
                    data, config, palette, today, liveTime, locale, morning, afternoon, evening, hasShortcuts,
                    onOpenProfile, isPreview,
                )
                HomeHeroStyle.COMPACT -> CompactHeroLayout(
                    data, config, palette, today, liveTime, locale, morning, afternoon, evening, hasShortcuts,
                    onOpenProfile,
                )
            }
        }

        if (isPreview) {
            // A plain cross-fade with no size transform: the outer animateContentSize owns the height, so a style
            // switch never bounces the content below the preview.
            AnimatedContent(
                targetState = config.style,
                transitionSpec = {
                    (fadeIn(tween(200, delayMillis = 60)) togetherWith fadeOut(tween(120))) using null
                },
                contentAlignment = Alignment.TopStart,
                label = "heroPreviewStyleSwitch",
            ) { renderStyle(it) }
        } else {
            renderStyle(config.style)
        }

        if (!isPreview && onCustomize != null) {
            HomeHeroCustomizeStrip(
                onClick = onCustomize,
                modifier = Modifier.padding(horizontal = 20.dp).padding(top = 8.dp),
            )
        }
    }
}

/**
 * Discoverable expressive trigger positioned directly beneath the hero so users immediately spot
 * that the Home page can be tailored, without sitting at the very top edge or overlapping the card.
 *
 * Uses Material 3 `secondary` / `secondaryContainer` roles to match [HomeCustomizeCard] and keep
 * high contrast on dynamic palettes where `primary` and `primaryContainer` sit close together.
 */
@Composable
private fun HomeHeroCustomizeStrip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val active = hovered || pressed

    val pillBg = animatePaletteColor(
        selected = active,
        selectedColor = scheme.secondaryContainer,
        unselectedColor = scheme.surfaceContainer,
        animationSpec = tween(170),
        label = "heroCustomizeStripBg",
    )
    val pillBorder = animatePaletteColor(
        selected = active,
        selectedColor = scheme.onSecondaryContainer.copy(alpha = 0.24f),
        unselectedColor = scheme.outlineVariant.copy(alpha = 0.28f),
        animationSpec = tween(170),
        label = "heroCustomizeStripBorder",
    )
    val badgeBg = animatePaletteColor(
        selected = active,
        selectedColor = scheme.secondary,
        unselectedColor = scheme.secondaryContainer,
        animationSpec = tween(170),
        label = "heroCustomizeBadgeBg",
    )
    val badgeTint = animatePaletteColor(
        selected = active,
        selectedColor = scheme.onSecondary,
        unselectedColor = scheme.onSecondaryContainer,
        animationSpec = tween(170),
        label = "heroCustomizeBadgeTint",
    )
    val labelTint = animatePaletteColor(
        selected = active,
        selectedColor = scheme.onSecondaryContainer,
        unselectedColor = scheme.onSurface,
        animationSpec = tween(170),
        label = "heroCustomizeLabelTint",
    )
    val arrowTint = animatePaletteColor(
        selected = active,
        selectedColor = scheme.onSecondaryContainer,
        unselectedColor = scheme.onSurfaceVariant,
        animationSpec = tween(170),
        label = "heroCustomizeArrowTint",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "heroCustomizeScale",
    )
    val turn by animateFloatAsState(
        targetValue = if (active) 36f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow),
        label = "heroCustomizeTurn",
    )
    val arrowShift by animateFloatAsState(
        targetValue = if (active) 3f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "heroCustomizeArrow",
    )
    val badgeShape = rememberMorphingPolygonShape(
        from = MaterialShapes.Cookie7Sided,
        to = MaterialShapes.Sunny,
        active = active,
    )
    val tailColor = scheme.outlineVariant.copy(alpha = 0.26f)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, tailColor))),
        )
        Row(
            modifier = Modifier
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .height(36.dp)
                .clip(CircleShape)
                .background(pillBg)
                .border(1.dp, pillBorder, CircleShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .hoverable(interaction)
                .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick)
                .padding(start = 5.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer { rotationZ = turn }
                    .clip(badgeShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.DashboardCustomize,
                    contentDescription = null,
                    tint = badgeTint,
                    modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = -turn },
                )
            }
            Text(
                text = str("home_customizer_title"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = labelTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = arrowTint,
                modifier = Modifier.size(15.dp).offset(x = arrowShift.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 1. CLASSIC — the original KittyTune hero, now customizable
// ---------------------------------------------------------------------------
@Composable
private fun ClassicHeroLayout(
    data: HomeHeroData,
    config: HomeHeroConfig,
    palette: HomeHeroPalette,
    today: LocalDate,
    liveTime: java.time.LocalTime,
    locale: Locale,
    morning: String,
    afternoon: String,
    evening: String,
    hasShortcuts: Boolean,
    onOpenProfile: (() -> Unit)?,
) {
    val dateLabel = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale)).uppercase(locale)
    }
    val greeting = resolveGreetingLine(config.customGreeting, liveTime.hour, morning, afternoon, evening, appendComma = true)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val availWidth = maxWidth
        val wide = availWidth >= 820.dp && hasShortcuts
        val identity: @Composable (Modifier) -> Unit = { m ->
            Row(m, verticalAlignment = Alignment.CenterVertically) {
                if (config.showAvatar) {
                    MorphingHeroAvatar(
                        avatarUrl = data.avatarUrl,
                        heroShape = config.avatarShape,
                        ringColor = palette.ring,
                        size = if (availWidth >= 600.dp) AVATAR_SIZE else 96.dp,
                        ringWidth = if (availWidth >= 600.dp) RING else 5.dp,
                        onClick = onOpenProfile,
                    )
                    Spacer(Modifier.width(if (availWidth >= 600.dp) 24.dp else 16.dp))
                }
                Column(Modifier.weight(1f)) {
                    if (config.showDate || config.showClock) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (config.showDate) {
                                Text(
                                    text = dateLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.accent,
                                    letterSpacing = TextUnit(1.8f, TextUnitType.Sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                            if (config.showClock) {
                                HeroTonePill(
                                    text = liveTime.format(TIME_24H_FORMATTER),
                                    containerColor = palette.pill,
                                    contentColor = palette.onPill,
                                    height = 24.dp,
                                    leadingIcon = Icons.Rounded.Schedule,
                                )
                            }
                        }
                    }
                    if (config.showGreeting) {
                        Text(
                            text = greeting,
                            style = if (availWidth >= 600.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = data.username,
                            style = if (availWidth >= 600.dp) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (data.verified) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Rounded.Verified, null, tint = palette.accent, modifier = Modifier.size(30.dp))
                        }
                    }
                }
            }
        }
        if (wide) {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 20.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                identity(Modifier.weight(1f))
                Spacer(Modifier.width(24.dp))
                HeroShortcutsBlock(data.shortcuts, data.shortcutColumns, config.shortcutStyle, palette, config.avatarShape, Modifier.weight(1f))
            }
        } else {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                identity(Modifier.fillMaxWidth())
                if (hasShortcuts) {
                    HeroShortcutsBlock(data.shortcuts, data.shortcutColumns, config.shortcutStyle, palette, config.avatarShape, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 2. SHAPES — inspired by ii-p3drovfx DateShapesWidget.qml
// ---------------------------------------------------------------------------
@Composable
private fun ShapesHeroLayout(
    data: HomeHeroData,
    config: HomeHeroConfig,
    palette: HomeHeroPalette,
    today: LocalDate,
    liveTime: java.time.LocalTime,
    locale: Locale,
    morning: String,
    afternoon: String,
    evening: String,
    hasShortcuts: Boolean,
    onOpenProfile: (() -> Unit)?,
    isPreview: Boolean,
) {
    val weekday = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("EEEE", locale)).replaceFirstChar { it.titlecase(locale) }
    }
    val month = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("MMMM", locale)).replaceFirstChar { it.titlecase(locale) }
    }
    val dayNum = remember(today) { today.dayOfMonth.toString() }
    val greeting = resolveGreetingLine(config.customGreeting, liveTime.hour, morning, afternoon, evening, appendComma = false)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val availWidth = maxWidth
        val wide = availWidth >= 820.dp && hasShortcuts
        val card: @Composable (Modifier) -> Unit = { m ->
            val cardInteraction = remember { MutableInteractionSource() }
            val hovered by cardInteraction.collectIsHoveredAsState()
            val ornamentSize = if (availWidth >= 560.dp) 216.dp else 164.dp
            val morphShape = rememberMorphingPolygonShape(
                from = MaterialShapes.Clover4Leaf,
                to = MaterialShapes.Cookie12Sided,
                active = hovered && !isPreview,
            )
            val showBleeding = config.showOrnament
            val reserveEnd = if (showBleeding) ornamentSize * 0.68f else 0.dp
            Box(
                modifier = m
                    .heightIn(min = 212.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(palette.cardSurface)
                    .hoverable(cardInteraction),
            ) {
                if (showBleeding) {
                    val bleedOffset = ornamentSize * 0.24f
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = bleedOffset, y = bleedOffset)
                            .requiredSize(ornamentSize)
                            .clip(morphShape)
                            .background(palette.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (config.showDate) {
                            Text(
                                text = dayNum,
                                fontFamily = ExpressiveFlexFonts.condensedDigits,
                                fontSize = if (availWidth >= 560.dp) 96.sp else 72.sp,
                                lineHeight = 0.9.em,
                                fontWeight = ExpressiveFlexFonts.CONDENSED_WEIGHT,
                                color = palette.onAccent,
                                modifier = Modifier.offset(x = -bleedOffset * 0.45f, y = -bleedOffset * 0.45f),
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, top = 16.dp, bottom = 16.dp, end = 20.dp + reserveEnd),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (config.showAvatar) {
                            MorphingHeroAvatar(
                                avatarUrl = data.avatarUrl,
                                heroShape = config.avatarShape,
                                ringColor = palette.ring,
                                size = 46.dp,
                                ringWidth = 3.dp,
                                onClick = onOpenProfile,
                            )
                        }
                        Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (config.showGreeting) {
                                Text(
                                    text = greeting,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.onCardSubtle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (config.showClock) {
                                HeroTonePill(
                                    text = liveTime.format(TIME_24H_FORMATTER),
                                    containerColor = palette.container,
                                    contentColor = palette.onContainer,
                                    height = 24.dp,
                                    leadingIcon = Icons.Rounded.Schedule,
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = data.username,
                            fontFamily = ExpressiveFlexFonts.roundedDisplay,
                            fontSize = if (availWidth >= 560.dp) 36.sp else 28.sp,
                            lineHeight = 1.02.em,
                            fontWeight = ExpressiveFlexFonts.ROUNDED_WEIGHT,
                            color = palette.onCardSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (data.verified) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Rounded.Verified, null, tint = palette.accent, modifier = Modifier.size(26.dp))
                        }
                    }

                    if (config.showDate) {
                        HeroTonePill(
                            text = "$weekday · $month",
                            trailingText = today.year.toString(),
                            containerColor = palette.pill,
                            contentColor = palette.onPill,
                            height = 32.dp,
                        )
                    }

                    if (config.showWeekStrip) {
                        Spacer(Modifier.height(2.dp))
                        WeekShapeStrip(today = today, locale = locale, palette = palette)
                    }
                }
            }
        }
        HeroContainerPair(wide, hasShortcuts, data, config, palette, card)
    }
}

// ---------------------------------------------------------------------------
// 3. EDITORIAL — inspired by ii-p3drovfx DateBannerWidget.qml & PosterMediaWidget.qml
// ---------------------------------------------------------------------------
@Composable
private fun EditorialHeroLayout(
    data: HomeHeroData,
    config: HomeHeroConfig,
    palette: HomeHeroPalette,
    today: LocalDate,
    liveTime: java.time.LocalTime,
    locale: Locale,
    morning: String,
    afternoon: String,
    evening: String,
    hasShortcuts: Boolean,
    onOpenProfile: (() -> Unit)?,
) {
    val greeting = resolveGreetingLine(config.customGreeting, liveTime.hour, morning, afternoon, evening, appendComma = false)
        .uppercase(locale)
    val shortDate = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("dd MMM yyyy", locale))
    }
    val weekday = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("EEEE", locale)).replaceFirstChar { it.titlecase(locale) }
    }
    val weekNum = remember(today, locale) { today.weekOfYear(locale) }
    val dayOfYear = today.dayOfYear
    val daysInYear = today.lengthOfYear()

    val facts = buildList {
        if (config.showDate) {
            add(str("home_hero_fact_date") to shortDate)
            if (config.showWeekStrip) {
                add(str("home_hero_fact_week") to "W$weekNum · $dayOfYear/$daysInYear")
            } else {
                add(str("home_hero_fact_day") to weekday)
            }
        }
        if (config.showClock) {
            add(str("home_hero_fact_time") to liveTime.format(TIME_24H_FORMATTER))
        } else if (data.likedCount > 0) {
            add(str("home_hero_fact_liked") to data.likedCount.toString())
        }
        val track = data.currentTrackTitle
        if (track != null) {
            add(str("home_hero_fact_playing") to track)
        } else if (data.likedCount > 0 && config.showClock) {
            add(str("home_hero_fact_liked") to data.likedCount.toString())
        } else {
            add(str("home_hero_fact_day") to weekday)
        }
    }.distinctBy { it.first }.take(4)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val availWidth = maxWidth
        val wide = availWidth >= 820.dp && hasShortcuts
        val card: @Composable (Modifier) -> Unit = { m ->
            Box(
                modifier = m
                    .heightIn(min = 212.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(palette.cardSurface),
            ) {
                if (config.showOrnament) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 52.dp, y = (-52).dp)
                            .requiredSize(188.dp)
                            .clip(MaterialShapes.SoftBurst.toShape())
                            .background(palette.accent.copy(alpha = 0.08f)),
                    )
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (config.showGreeting) {
                                Text(
                                    text = greeting,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.onCardSubtle,
                                    letterSpacing = TextUnit(1.6f, TextUnitType.Sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (data.verified) {
                                Icon(Icons.Rounded.Verified, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (config.showAvatar) {
                                MorphingHeroAvatar(
                                    avatarUrl = data.avatarUrl,
                                    heroShape = config.avatarShape,
                                    ringColor = palette.ring,
                                    size = 42.dp,
                                    ringWidth = 2.5.dp,
                                    onClick = onOpenProfile,
                                )
                            }
                        }
                    }

                    Text(
                        text = data.username.uppercase(locale),
                        fontFamily = ExpressiveFlexFonts.editorialItalic,
                        fontSize = if (availWidth >= 560.dp) 42.sp else 34.sp,
                        lineHeight = 0.94.em,
                        fontWeight = ExpressiveFlexFonts.EDITORIAL_WEIGHT,
                        color = palette.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (facts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            facts.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                                ) {
                                    pair.forEach { (label, value) ->
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text(
                                                text = label.uppercase(locale),
                                                fontFamily = FontFamily.Monospace,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.onCardSubtle,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = value,
                                                fontFamily = FontFamily.Monospace,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = palette.onCardSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
        HeroContainerPair(wide, hasShortcuts, data, config, palette, card)
    }
}

// ---------------------------------------------------------------------------
// 4. BENTO — inspired by ii-p3drovfx DateStackWidget.qml + modular Clock/Dashboard grids
// ---------------------------------------------------------------------------
@Composable
private fun BentoHeroLayout(
    data: HomeHeroData,
    config: HomeHeroConfig,
    palette: HomeHeroPalette,
    today: LocalDate,
    liveTime: java.time.LocalTime,
    locale: Locale,
    morning: String,
    afternoon: String,
    evening: String,
    hasShortcuts: Boolean,
    onOpenProfile: (() -> Unit)?,
    isPreview: Boolean,
) {
    val greeting = resolveGreetingLine(config.customGreeting, liveTime.hour, morning, afternoon, evening, appendComma = false)
    val weekday = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("EEEE", locale)).replaceFirstChar { it.titlecase(locale) }
    }
    val monthPillText = remember(today, locale, config.showClock) {
        if (config.showClock && config.showDate) {
            today.format(DateTimeFormatter.ofPattern("d MMM", locale))
        } else {
            today.format(DateTimeFormatter.ofPattern("MMMM", locale)).replaceFirstChar { it.titlecase(locale) }
        }
    }
    val showDateTile = config.showDate || config.showClock
    val cookiePrimaryText = if (config.showClock) liveTime.format(TIME_24H_FORMATTER) else "%02d".format(today.dayOfMonth)

    val identityTile: @Composable (Modifier) -> Unit = { m ->
        Box(
            modifier = m
                .height(212.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            if (config.showOrnament) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = 92.dp)
                        .requiredSize(280.dp)
                        .clip(MaterialShapes.Cookie12Sided.toShape())
                        .background(palette.accent.copy(alpha = 0.09f)),
                )
            }
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                if (config.showAvatar) {
                    MorphingHeroAvatar(
                        avatarUrl = data.avatarUrl,
                        heroShape = config.avatarShape,
                        ringColor = palette.ring,
                        size = 96.dp,
                        ringWidth = 5.dp,
                        onClick = onOpenProfile,
                    )
                }
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (config.showGreeting) {
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = palette.onCardSubtle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = data.username,
                            fontFamily = ExpressiveFlexFonts.roundedDisplay,
                            fontSize = 36.sp,
                            lineHeight = 1.02.em,
                            fontWeight = ExpressiveFlexFonts.ROUNDED_WEIGHT,
                            color = palette.onCardSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (data.verified) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Rounded.Verified, null, tint = palette.accent, modifier = Modifier.size(26.dp))
                        }
                    }
                    val statusText = data.currentTrackTitle?.takeIf { data.isPlaying }
                        ?: data.likedCount.takeIf { it > 0 }?.let { "$it · ${str("lib_liked_tracks")}" }
                    if (statusText != null) {
                        Spacer(Modifier.height(4.dp))
                        HeroTonePill(
                            text = statusText,
                            containerColor = palette.pill,
                            contentColor = palette.onPill,
                            height = 28.dp,
                            leadingIcon = if (data.currentTrackTitle != null && data.isPlaying) Icons.Rounded.GraphicEq else null,
                        )
                    }
                }
            }
        }
    }

    val cookieTile: @Composable (Modifier) -> Unit = { m ->
        val interaction = remember { MutableInteractionSource() }
        val hovered by interaction.collectIsHoveredAsState()
        val cookieShape = rememberMorphingPolygonShape(
            from = MaterialShapes.Cookie9Sided,
            to = MaterialShapes.Cookie12Sided,
            active = hovered && !isPreview,
        )
        Box(
            modifier = m
                .height(212.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(palette.container)
                .hoverable(interaction)
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().align(Alignment.TopStart),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = weekday,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.onContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (config.showWeekStrip && config.showDate) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "W${today.weekOfYear(locale)}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.onContainer.copy(alpha = 0.72f),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(124.dp)
                    .clip(cookieShape)
                    .background(palette.accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = cookiePrimaryText,
                    fontFamily = ExpressiveFlexFonts.condensedDigits,
                    fontSize = if (config.showClock) 38.sp else 70.sp,
                    lineHeight = 0.9.em,
                    fontWeight = ExpressiveFlexFonts.CONDENSED_WEIGHT,
                    color = palette.onAccent,
                    maxLines = 1,
                )
            }
            if (config.showDate) {
                HeroTonePill(
                    text = monthPillText,
                    containerColor = lerp(palette.container, palette.onContainer, 0.16f),
                    contentColor = palette.onContainer,
                    height = 28.dp,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val availWidth = maxWidth
        val ultraWide = availWidth >= 1120.dp && hasShortcuts
        val splitIdentity = availWidth >= 560.dp && showDateTile
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (ultraWide) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    identityTile(Modifier.weight(1.3f))
                    if (showDateTile) cookieTile(Modifier.width(188.dp))
                    HeroShortcutsBlock(
                        items = data.shortcuts,
                        columns = data.shortcutColumns,
                        style = config.shortcutStyle,
                        palette = palette,
                        avatarShape = config.avatarShape,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                if (splitIdentity) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        identityTile(Modifier.weight(1f))
                        cookieTile(Modifier.width(188.dp))
                    }
                } else {
                    identityTile(Modifier.fillMaxWidth())
                    if (showDateTile) cookieTile(Modifier.fillMaxWidth())
                }
                if (hasShortcuts) {
                    val cols = if (availWidth >= 820.dp && data.shortcuts.size >= 3) 3 else data.shortcutColumns
                    HeroShortcutsBlock(
                        items = data.shortcuts,
                        columns = cols,
                        style = config.shortcutStyle,
                        palette = palette,
                        avatarShape = config.avatarShape,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 6. COMPACT — airy At-a-Glance single-row header with slim shortcut strip
// ---------------------------------------------------------------------------
@Composable
private fun CompactHeroLayout(
    data: HomeHeroData,
    config: HomeHeroConfig,
    palette: HomeHeroPalette,
    today: LocalDate,
    liveTime: java.time.LocalTime,
    locale: Locale,
    morning: String,
    afternoon: String,
    evening: String,
    hasShortcuts: Boolean,
    onOpenProfile: (() -> Unit)?,
) {
    val greeting = resolveGreetingLine(config.customGreeting, liveTime.hour, morning, afternoon, evening, appendComma = true)
    val dateLabel = remember(today, locale) {
        today.format(DateTimeFormatter.ofPattern("EEE d MMM", locale)).replaceFirstChar { it.titlecase(locale) }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (config.showAvatar) {
                MorphingHeroAvatar(
                    avatarUrl = data.avatarUrl,
                    heroShape = config.avatarShape,
                    ringColor = palette.ring,
                    size = 48.dp,
                    ringWidth = 3.dp,
                    onClick = onOpenProfile,
                )
            }
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (config.showGreeting) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Text(
                    text = data.username,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (data.verified) {
                    Icon(Icons.Rounded.Verified, null, tint = palette.accent, modifier = Modifier.size(20.dp))
                }
            }
            if (config.showDate) {
                HeroTonePill(
                    text = dateLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    height = 32.dp,
                )
            }
            if (config.showClock) {
                HeroTonePill(
                    text = liveTime.format(TIME_24H_FORMATTER),
                    containerColor = palette.container,
                    contentColor = palette.onContainer,
                    height = 32.dp,
                    leadingIcon = Icons.Rounded.Schedule,
                )
            }
        }
        if (hasShortcuts) {
            HeroShortcutsBlock(
                items = data.shortcuts,
                columns = data.shortcuts.size,
                style = config.shortcutStyle,
                palette = palette,
                avatarShape = config.avatarShape,
                compactRow = true,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            )
        }
    }
}

@Composable
private fun HeroContainerPair(
    wide: Boolean,
    hasShortcuts: Boolean,
    data: HomeHeroData,
    config: HomeHeroConfig,
    palette: HomeHeroPalette,
    primary: @Composable (Modifier) -> Unit,
    primaryWeight: Float = 1.05f,
) {
    if (wide) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            primary(Modifier.weight(primaryWeight))
            HeroShortcutsBlock(
                items = data.shortcuts,
                columns = data.shortcutColumns,
                style = config.shortcutStyle,
                palette = palette,
                avatarShape = config.avatarShape,
                modifier = Modifier.weight(1f),
            )
        }
    } else {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            primary(Modifier.fillMaxWidth())
            if (hasShortcuts) {
                HeroShortcutsBlock(
                    items = data.shortcuts,
                    columns = data.shortcutColumns,
                    style = config.shortcutStyle,
                    palette = palette,
                    avatarShape = config.avatarShape,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private val AVATAR_SIZE: Dp = 148.dp
private val RING: Dp = 7.dp
private val GAP: Dp = 4.dp

/** Mirrors [HomeFeed] and respects the active [HomeHeroConfig] style & avatar shape while loading. */
@Composable
internal fun HomeScreenShimmer(modifier: Modifier = Modifier) {
    val prefs = remember { PlayerPreferences() }
    val config = remember { prefs.getHomeHeroConfig() }
    val avatarShape = config.avatarShape.toPolygon().toShape()
    val scheme = MaterialTheme.colorScheme
    ShimmerHost(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 0.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(30.dp),
            userScrollEnabled = false,
        ) {
            item(key = "hero_shimmer") {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val availWidth = maxWidth
                    val showShortcuts = config.shortcutStyle != HomeHeroShortcutStyle.HIDDEN
                    val wide = availWidth >= 820.dp && showShortcuts
                    val shortcuts: @Composable (Modifier) -> Unit = { m ->
                        Column(m, verticalArrangement = Arrangement.spacedBy(GAP)) {
                            repeat(2) { r ->
                                Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                                    repeat(2) { c ->
                                        val isLikes = r == 1 && c == 1
                                        val shape = shortcutTileShape(r, 1, c, 1, config.shortcutStyle)
                                        Row(
                                            Modifier
                                                .weight(1f)
                                                .height(68.dp)
                                                .clip(shape)
                                                .background(if (isLikes) scheme.primaryContainer.copy(alpha = 0.35f) else scheme.surfaceContainer)
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ShimmerBox(
                                                modifier = Modifier.size(52.dp),
                                                shape = if (isLikes) avatarShape else RoundedCornerShape(14.dp),
                                                tone = if (isLikes) ShimmerTone.Accent else ShimmerTone.OnContainer,
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            ShimmerLine(
                                                Modifier.fillMaxWidth(if (isLikes) 0.56f else 0.72f).height(13.dp),
                                                tone = ShimmerTone.OnContainer,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    when (config.style) {
                        HomeHeroStyle.COMPACT -> Column(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (config.showAvatar) ShimmerShape(avatarShape, Modifier.size(48.dp), ShimmerTone.Accent)
                                ShimmerLine(Modifier.width(240.dp).height(24.dp))
                                Spacer(Modifier.weight(1f))
                                ShimmerBox(Modifier.width(110.dp).height(32.dp), CircleShape)
                            }
                            if (showShortcuts) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    repeat(4) { ShimmerBox(Modifier.width(136.dp).height(44.dp), CircleShape) }
                                }
                            }
                        }
                        HomeHeroStyle.SHAPES, HomeHeroStyle.EDITORIAL -> {
                            val slab: @Composable (Modifier) -> Unit = { m ->
                                ShimmerBox(m.height(212.dp), RoundedCornerShape(32.dp))
                            }
                            if (wide) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    slab(Modifier.weight(1.05f))
                                    shortcuts(Modifier.weight(1f))
                                }
                            } else {
                                Column(
                                    Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 20.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    slab(Modifier.fillMaxWidth())
                                    if (showShortcuts) shortcuts(Modifier.fillMaxWidth())
                                }
                            }
                        }
                        HomeHeroStyle.BENTO -> Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ShimmerBox(Modifier.weight(1.3f).height(212.dp), RoundedCornerShape(32.dp))
                            if (config.showDate || config.showClock) {
                                ShimmerBox(Modifier.width(188.dp).height(212.dp), RoundedCornerShape(32.dp), ShimmerTone.Accent)
                            }
                            if (availWidth >= 1120.dp && showShortcuts) shortcuts(Modifier.weight(1f))
                        }
                        HomeHeroStyle.CLASSIC -> {
                            val identity: @Composable (Modifier) -> Unit = { m ->
                                Row(m, verticalAlignment = Alignment.CenterVertically) {
                                    if (config.showAvatar) {
                                        Box(
                                            Modifier.size(AVATAR_SIZE).clip(avatarShape).background(scheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            ShimmerShape(avatarShape, Modifier.size(AVATAR_SIZE - RING * 2), ShimmerTone.Accent)
                                        }
                                        Spacer(Modifier.width(24.dp))
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        ShimmerLine(Modifier.width(148.dp).height(13.dp), tone = ShimmerTone.Accent)
                                        ShimmerLine(Modifier.width(210.dp).height(26.dp))
                                        ShimmerLine(Modifier.width(172.dp).height(38.dp))
                                    }
                                }
                            }
                            if (wide) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 20.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    identity(Modifier.weight(1f))
                                    Spacer(Modifier.width(24.dp))
                                    shortcuts(Modifier.weight(1f))
                                }
                            } else {
                                Column(
                                    Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(20.dp),
                                ) {
                                    identity(Modifier.fillMaxWidth())
                                    if (showShortcuts) shortcuts(Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }
            }

            item(key = "continue_shimmer") {
                Column {
                    ShimmerShelfHeader(
                        modifier = Modifier.padding(horizontal = HOME_GUTTER, vertical = 6.dp).padding(bottom = 6.dp),
                        badgeIndex = 2,
                        titleWidth = 180.dp,
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = HOME_GUTTER),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        userScrollEnabled = false,
                    ) {
                        items(6) { idx ->
                            Row(
                                Modifier
                                    .width(270.dp)
                                    .height(64.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(scheme.surfaceContainerHigh),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ShimmerBox(Modifier.size(64.dp), RoundedCornerShape(0.dp), ShimmerTone.OnContainer)
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    ShimmerLine(Modifier.fillMaxWidth(if (idx % 2 == 0) 0.78f else 0.62f).height(13.dp), tone = ShimmerTone.OnContainer)
                                    ShimmerLine(Modifier.fillMaxWidth(0.42f).height(10.dp), tone = ShimmerTone.OnContainer)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "cards_shimmer") {
                Column {
                    ShimmerShelfHeader(
                        modifier = Modifier.padding(horizontal = HOME_GUTTER, vertical = 6.dp).padding(bottom = 6.dp),
                        badgeIndex = 0,
                        titleWidth = 220.dp,
                        subtitleWidth = 150.dp,
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = HOME_GUTTER),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        userScrollEnabled = false,
                    ) {
                        items(8) { idx -> SquareCardShimmer(width = 172.dp, cornerRadius = 18.dp, index = idx) }
                    }
                }
            }

            item(key = "wall_shimmer") {
                Column {
                    ShimmerShelfHeader(
                        modifier = Modifier.padding(horizontal = HOME_GUTTER, vertical = 6.dp).padding(bottom = 6.dp),
                        badgeIndex = 3,
                        titleWidth = 200.dp,
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = HOME_GUTTER),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        userScrollEnabled = false,
                    ) {
                        items(4) {
                            Column(Modifier.width(340.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                repeat(3) { row ->
                                    GroupedTrackRowShimmer(
                                        index = row,
                                        count = 3,
                                        artworkSize = 50.dp,
                                        showDuration = false,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "artists_shimmer") {
                Column {
                    ShimmerShelfHeader(
                        modifier = Modifier.padding(horizontal = HOME_GUTTER, vertical = 6.dp).padding(bottom = 6.dp),
                        badgeIndex = 1,
                        titleWidth = 164.dp,
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = HOME_GUTTER),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        userScrollEnabled = false,
                    ) {
                        items(8) { idx -> ArtistCircleShimmer(size = 148.dp, innerSize = 118.dp, index = idx, showSubtitle = true) }
                    }
                }
            }
        }
    }
}
