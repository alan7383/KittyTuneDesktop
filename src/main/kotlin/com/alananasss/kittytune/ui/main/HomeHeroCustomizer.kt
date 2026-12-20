@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.graphics.shapes.RoundedPolygon
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.local.HomeHeroAccent
import com.alananasss.kittytune.data.local.HomeHeroConfig
import com.alananasss.kittytune.data.local.HomeHeroShape
import com.alananasss.kittytune.data.local.HomeHeroShortcutStyle
import com.alananasss.kittytune.data.local.HomeHeroStyle
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.common.SettingsSwitch
import com.alananasss.kittytune.ui.theme.ExpressiveFlexFonts
import com.alananasss.kittytune.ui.theme.animatePaletteColor
import java.time.LocalTime

/**
 * The Header tab of the Home customizer: a live preview of the real [HomeHeroBannerContent] on top, then the
 * style gallery, avatar shape, accent, shortcuts, the header's elements and the custom greeting.
 *
 * The preview only follows what is *chosen*. It used to follow the pointer too (hovering a style tried it on),
 * and each style has its own height, so scrolling quickly over the gallery made the preview grow and shrink
 * under the pointer and the whole page jump. Clicking is the only way the preview changes now.
 */
@Composable
internal fun HomeHeroCustomizerBody(
    config: HomeHeroConfig,
    greetingDraft: String,
    previewData: HomeHeroData,
    onConfigChange: (HomeHeroConfig) -> Unit,
    onGreetingDraftChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    fun update(transform: HomeHeroConfig.() -> HomeHeroConfig) {
        onConfigChange(config.transform())
    }
    val previewConfig = remember(config, greetingDraft) { config.copy(customGreeting = greetingDraft) }
    val scheme = MaterialTheme.colorScheme
    val palette = resolveHeroPalette(config.accent, scheme)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Live preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(scheme.surfaceContainerLowest)
                .padding(vertical = 8.dp),
        ) {
            HeroPreviewStage(data = previewData, config = previewConfig)
        }

        // Style gallery
        CustomizerSection(title = str("home_hero_section_style")) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cols = when {
                    maxWidth >= 760.dp -> HomeHeroStyle.entries.size
                    maxWidth >= 460.dp -> 3
                    else -> 2
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HomeHeroStyle.entries.chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { style ->
                                HeroStylePresetCard(
                                    style = style,
                                    selected = config.style == style,
                                    palette = palette,
                                    avatarShape = config.avatarShape,
                                    onClick = { update { copy(style = style) } },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        // Avatar shape beside accent & shortcuts on wide windows
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val twoCols = maxWidth >= 680.dp
            val shapeBlock: @Composable (Modifier) -> Unit = { m ->
                CustomizerSection(title = str("home_hero_section_shape"), modifier = m) {
                    val cols = if (twoCols || maxWidth >= 480.dp) 6 else 4
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(scheme.surfaceContainer)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HomeHeroShape.entries.chunked(cols).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { shape ->
                                    ShapeSwatchCell(
                                        heroShape = shape,
                                        selected = config.avatarShape == shape,
                                        palette = palette,
                                        onClick = { update { copy(avatarShape = shape) } },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
            val toneAndShortcutsBlock: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CustomizerSection(title = str("home_hero_section_accent")) {
                        ExpressiveConnectedButtonGroup(
                            options = HomeHeroAccent.entries,
                            selectedOption = config.accent,
                            onOptionSelected = { accent -> update { copy(accent = accent) } },
                            fillMaxWidth = true,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            uncheckedContainerColor = scheme.surfaceContainer,
                            checkedContainerColor = scheme.secondaryContainer,
                            checkedContentColor = scheme.onSecondaryContainer,
                            iconProvider = { accent ->
                                val swatch = resolveHeroPalette(accent, scheme).accent
                                Box(Modifier.size(10.dp).clip(CircleShape).background(swatch))
                            },
                            labelProvider = { accent ->
                                Text(
                                    text = str(accent.titleKey()),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                    CustomizerSection(title = str("home_hero_section_shortcuts")) {
                        ExpressiveConnectedButtonGroup(
                            options = HomeHeroShortcutStyle.entries,
                            selectedOption = config.shortcutStyle,
                            onOptionSelected = { s -> update { copy(shortcutStyle = s) } },
                            fillMaxWidth = true,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                            uncheckedContainerColor = scheme.surfaceContainer,
                            checkedContainerColor = scheme.secondaryContainer,
                            checkedContentColor = scheme.onSecondaryContainer,
                            labelProvider = { s ->
                                Text(
                                    text = str(s.titleKey()),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
            if (twoCols) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    shapeBlock(Modifier.weight(1f))
                    toneAndShortcutsBlock(Modifier.weight(1f))
                }
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    shapeBlock(Modifier.fillMaxWidth())
                    toneAndShortcutsBlock(Modifier.fillMaxWidth())
                }
            }
        }

        // What the header shows
        CustomizerSection(title = str("home_hero_section_elements")) {
            val toggles = listOf(
                HeroToggleSpec(str("home_hero_toggle_avatar"), Icons.Rounded.AccountCircle, MaterialShapes.Cookie9Sided, config.showAvatar) { update { copy(showAvatar = it) } },
                HeroToggleSpec(str("home_hero_toggle_date"), Icons.Rounded.CalendarMonth, MaterialShapes.Clover4Leaf, config.showDate) { update { copy(showDate = it) } },
                HeroToggleSpec(str("home_hero_toggle_clock"), Icons.Rounded.Schedule, MaterialShapes.Sunny, config.showClock) { update { copy(showClock = it) } },
                HeroToggleSpec(str("home_hero_toggle_greeting"), Icons.Rounded.WavingHand, MaterialShapes.Flower, config.showGreeting) { update { copy(showGreeting = it) } },
                HeroToggleSpec(str("home_hero_toggle_week"), Icons.Rounded.ViewWeek, MaterialShapes.Cookie12Sided, config.showWeekStrip) { update { copy(showWeekStrip = it) } },
                HeroToggleSpec(str("home_hero_toggle_ornament"), Icons.Rounded.AutoAwesome, MaterialShapes.SoftBurst, config.showOrnament) { update { copy(showOrnament = it) } },
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cols = if (maxWidth >= 600.dp) 3 else 2
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    toggles.chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { spec -> HeroFeatureToggleTile(spec, Modifier.weight(1f)) }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        // Custom greeting
        if (config.showGreeting) {
            val autoPlaceholder = resolveGreetingLine(
                customGreeting = "",
                hourOfDay = (previewData.nowTime ?: LocalTime.now()).hour,
                morning = str("home_greeting_morning"),
                afternoon = str("home_greeting_afternoon"),
                evening = str("home_greeting_evening"),
                appendComma = false,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.size(40.dp).clip(MaterialShapes.Gem.toShape()).background(scheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Edit, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = str("home_hero_custom_greeting_label"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurfaceVariant,
                    )
                    BasicTextField(
                        value = greetingDraft,
                        onValueChange = { raw ->
                            val clipped = raw.replace('\n', ' ').take(HomeHeroConfig.MAX_CUSTOM_GREETING_LENGTH)
                            onGreetingDraftChange(clipped)
                            update { copy(customGreeting = clipped) }
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(scheme.secondary),
                        modifier = Modifier.fillMaxWidth().trackTextInput(),
                        decorationBox = { inner ->
                            if (greetingDraft.isEmpty()) {
                                Text(
                                    text = autoPlaceholder,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            inner()
                        },
                    )
                }
                if (greetingDraft.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            onGreetingDraftChange("")
                            update { copy(customGreeting = "") }
                        },
                        modifier = Modifier.size(32.dp).pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/**
 * The app's settings switch, with its check and cross, in the secondary tone the customizer uses for every
 * "on" state so it reads against secondary containers.
 */
@Composable
internal fun HomeCustomizerSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    SettingsSwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        checkedIconTint = scheme.secondary,
        colors = SwitchDefaults.colors(
            checkedThumbColor = scheme.onSecondary,
            checkedTrackColor = scheme.secondary,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = scheme.outline,
            uncheckedTrackColor = scheme.surfaceContainerHighest,
        ),
    )
}

@Composable
internal fun CustomizerSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )
        content()
    }
}

internal data class HeroToggleSpec(
    val title: String,
    val icon: ImageVector,
    val activePolygon: RoundedPolygon,
    val checked: Boolean,
    val onToggle: (Boolean) -> Unit,
)

@Composable
internal fun HeroFeatureToggleTile(
    spec: HeroToggleSpec,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val bg = animatePaletteColor(
        selected = spec.checked,
        selectedColor = scheme.secondaryContainer,
        unselectedColor = scheme.surfaceContainer,
        animationSpec = tween(160),
        label = "heroToggleBg",
    )
    val fg by animateColorAsState(
        if (spec.checked) scheme.onSecondaryContainer else scheme.onSurface,
        tween(160),
        label = "heroToggleFg",
    )
    val iconBg by animateColorAsState(
        if (spec.checked) scheme.secondary else scheme.surfaceContainerHighest,
        tween(160),
        label = "heroToggleIconBg",
    )
    val iconFg by animateColorAsState(
        if (spec.checked) scheme.onSecondary else scheme.onSurfaceVariant,
        tween(160),
        label = "heroToggleIconFg",
    )
    val iconShape = rememberMorphingPolygonShape(
        from = MaterialShapes.Circle,
        to = spec.activePolygon,
        active = spec.checked,
    )
    Row(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = ripple()) { spec.onToggle(!spec.checked) }
            .padding(start = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(iconShape).background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(spec.icon, contentDescription = null, tint = iconFg, modifier = Modifier.size(18.dp))
        }
        Text(
            text = spec.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // The row owns the click; the switch only shows the state, so a click can never fire twice.
        HomeCustomizerSwitch(checked = spec.checked, onCheckedChange = null)
    }
}

@Composable
private fun ShapeSwatchCell(
    heroShape: HomeHeroShape,
    selected: Boolean,
    palette: HomeHeroPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = animatePaletteColor(
        selected = selected,
        selectedColor = scheme.secondaryContainer,
        unselectedColor = if (hovered) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh,
        animationSpec = tween(130),
        label = "shapeSwatchBg",
    )
    val glyphColor by animateColorAsState(
        if (selected) palette.accent else scheme.onSurfaceVariant.copy(alpha = 0.72f),
        tween(130),
        label = "shapeGlyphColor",
    )
    val ringAlpha = if (selected) 1f else 0f
    val glyphScale by animateFloatAsState(
        targetValue = if (hovered && !selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "shapeSwatchScale",
    )
    val swatchShape = heroShape.toPolygon().toShape()
    Box(
        modifier = modifier
            .height(50.dp)
            .padding(2.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (ringAlpha > 0f) {
            DashedSelectionRing(
                color = scheme.secondary,
                cornerRadius = 16.dp,
                strokeWidth = 2.dp,
                modifier = Modifier.fillMaxSize().offset(0.dp, 0.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(bg)
                .pointerHoverIcon(PointerIcon.Hand)
                .hoverable(interaction)
                .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(26.dp)
                    .graphicsLayer { scaleX = glyphScale; scaleY = glyphScale }
                    .clip(swatchShape)
                    .background(glyphColor),
            )
        }
    }
}

/** Preset card with a crisp schematic miniature, offset selection ring, and bottom-center pill (`LockPresetStrip`). */
@Composable
private fun HeroStylePresetCard(
    style: HomeHeroStyle,
    selected: Boolean,
    palette: HomeHeroPalette,
    avatarShape: HomeHeroShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    val pillBg = animatePaletteColor(
        selected = selected,
        selectedColor = scheme.secondaryContainer,
        unselectedColor = scheme.surfaceContainerHigh,
        animationSpec = tween(140),
        label = "presetPillBg",
    )
    val pillFg = if (selected) scheme.onSecondaryContainer else scheme.onSurface

    Box(modifier.height(110.dp)) {
        if (selected) {
            DashedSelectionRing(
                color = scheme.secondary,
                cornerRadius = 24.dp,
                strokeWidth = 2.5.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(if (hovered && !selected) scheme.surfaceContainerHigh else scheme.surfaceContainer)
                .pointerHoverIcon(PointerIcon.Hand)
                .hoverable(interaction)
                .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick),
        ) {
            // Miniature schematic
            HeroStyleMiniature(
                style = style,
                palette = palette,
                avatarShape = avatarShape,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 30.dp),
            )
            // Bottom-center name pill
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 7.dp)
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(pillBg)
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (selected) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = pillFg, modifier = Modifier.size(12.dp))
                }
                Text(
                    text = str(style.titleKey()),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = pillFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun HeroStyleMiniature(
    style: HomeHeroStyle,
    palette: HomeHeroPalette,
    avatarShape: HomeHeroShape,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val lineStrong = scheme.onSurface.copy(alpha = 0.78f)
    val lineSoft = scheme.onSurfaceVariant.copy(alpha = 0.36f)
    val tile = scheme.surfaceContainerHighest
    val shape = avatarShape.toPolygon().toShape()

    when (style) {
        HomeHeroStyle.CLASSIC -> Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(28.dp).clip(shape).background(palette.accent))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.width(28.dp).height(4.dp).clip(CircleShape).background(palette.accent))
                    Box(Modifier.width(42.dp).height(6.dp).clip(CircleShape).background(lineSoft))
                    Box(Modifier.width(36.dp).height(8.dp).clip(CircleShape).background(lineStrong))
                }
            }
            Column(Modifier.weight(0.95f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(topStart = 7.dp, topEnd = 2.dp, bottomStart = 2.dp, bottomEnd = 2.dp)).background(tile))
                    Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(topStart = 2.dp, topEnd = 7.dp, bottomStart = 2.dp, bottomEnd = 2.dp)).background(tile))
                }
                Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp, bottomStart = 7.dp, bottomEnd = 7.dp)).background(palette.container))
            }
        }
        HomeHeroStyle.SHAPES -> Box(
            modifier.clip(RoundedCornerShape(14.dp)).background(tile),
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 12.dp, y = 12.dp)
                    .size(56.dp)
                    .clip(MaterialShapes.Clover4Leaf.toShape())
                    .background(palette.accent),
            )
            Column(
                Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.width(56.dp).height(8.dp).clip(CircleShape).background(lineStrong))
                Box(Modifier.width(38.dp).height(7.dp).clip(CircleShape).background(palette.pill))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(7) { i ->
                        Box(
                            Modifier
                                .size(if (i == 4) 8.dp else 4.dp)
                                .clip(if (i == 4) MaterialShapes.Sunny.toShape() else CircleShape)
                                .background(if (i == 4) palette.accent else if (i < 4) lineStrong.copy(alpha = 0.5f) else lineSoft),
                        )
                    }
                }
            }
        }
        HomeHeroStyle.EDITORIAL -> Column(
            modifier.clip(RoundedCornerShape(14.dp)).background(tile).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(32.dp).height(3.dp).clip(CircleShape).background(lineSoft))
                Box(Modifier.size(12.dp).clip(shape).background(palette.container))
            }
            Text(
                text = "KITTY",
                fontFamily = ExpressiveFlexFonts.editorialItalic,
                fontSize = 16.sp,
                fontWeight = ExpressiveFlexFonts.EDITORIAL_WEIGHT,
                color = palette.accent,
                maxLines = 1,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(lineSoft))
                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(lineSoft))
            }
        }
        HomeHeroStyle.BENTO -> Row(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                Modifier.weight(1.4f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(tile).padding(8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(22.dp).clip(shape).background(palette.accent))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.width(26.dp).height(4.dp).clip(CircleShape).background(lineSoft))
                        Box(Modifier.width(34.dp).height(7.dp).clip(CircleShape).background(lineStrong))
                    }
                }
            }
            Box(
                Modifier.weight(0.8f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(palette.container),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(30.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(palette.accent))
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).width(26.dp).height(6.dp).clip(CircleShape).background(palette.pill))
            }
        }
        HomeHeroStyle.COMPACT -> Column(
            modifier,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(16.dp).clip(shape).background(palette.accent))
                Box(Modifier.width(44.dp).height(6.dp).clip(CircleShape).background(lineStrong))
                Spacer(Modifier.weight(1f))
                Box(Modifier.width(24.dp).height(9.dp).clip(CircleShape).background(palette.container))
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.width(32.dp).height(11.dp).clip(CircleShape).background(tile))
                Box(Modifier.width(28.dp).height(11.dp).clip(CircleShape).background(tile))
                Box(Modifier.width(30.dp).height(11.dp).clip(CircleShape).background(palette.container))
            }
        }
    }
}

/**
 * The live preview, on a stage as tall as the tallest header style.
 *
 * Each style has its own height (Compact is a third of Shapes), and the preview sits above everything else
 * on the tab. Sized to the style alone, picking a shorter one pulled the whole page up under the finger and
 * a taller one pushed it down: the gallery you had just tapped jumped away. The stage measures every style
 * with the current settings and keeps the tallest height, so a style change only animates inside it.
 */
@Composable
internal fun HeroPreviewStage(
    data: HomeHeroData,
    config: HomeHeroConfig,
    modifier: Modifier = Modifier,
) {
    SubcomposeLayout(modifier.fillMaxWidth()) { constraints ->
        val loose = constraints.copy(minHeight = 0)
        var tallest = 0
        for (style in HomeHeroStyle.entries) {
            val probe = config.copy(style = style)
            subcompose("measure_${style.name}") {
                HomeHeroBannerContent(data = data, config = probe, isPreview = true)
            }.forEach { tallest = maxOf(tallest, it.measure(loose).height) }
        }
        val live = subcompose("live") {
            HomeHeroBannerContent(data = data, config = config, isPreview = true)
        }.map { it.measure(loose) }
        val height = maxOf(tallest, live.maxOfOrNull { it.height } ?: 0)
        layout(constraints.maxWidth, height) {
            live.forEach { it.place(0, (height - it.height) / 2) }
        }
    }
}
