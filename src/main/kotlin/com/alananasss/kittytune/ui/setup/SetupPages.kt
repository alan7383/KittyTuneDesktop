@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.setup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.graphics.shapes.Morph
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppLanguage
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.theme.ThemePalettes
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.common.SettingsItem
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.appPainterResource
import com.alananasss.kittytune.ui.customize.*
import com.alananasss.kittytune.ui.theme.ExpressiveFlexFonts
import com.alananasss.kittytune.ui.theme.WINDOWS_ACCENT
import com.alananasss.kittytune.ui.theme.parseMaterialKolorPaletteStyle
import com.materialkolor.PaletteStyle
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- hello

/** The greeting in the reader's own language first, then in a few others, which need no translating. */
private val greetings = listOf("Bonjour", "Hello", "Olá", "Hallo", "Szia", "こんにちは", "Привет", "Merhaba", "Xin chào")

@Composable
internal fun HelloPage(message: String?) {
    val cs = MaterialTheme.colorScheme
    val own = str("onboard_hello_greeting")
    val all = remember(own) { listOf(own) + (greetings - own) }
    var shown by remember(own) { mutableIntStateOf(0) }
    LaunchedEffect(all) { while (true) { delay(3_000); shown = (shown + 1) % all.size } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val large = if (maxWidth >= WideSetup && maxHeight >= 380.dp) 120 else 80
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            AnimatedContent(
                all[shown], contentAlignment = Alignment.Center, label = "greeting",
                // The letters bring themselves in; only the word before has to go.
                transitionSpec = { EnterTransition.None togetherWith (fadeOut(tween(220)) + scaleOut(tween(260), 1.12f)) using SizeTransform(clip = false) },
            ) {
                BouncingWord(it, LocalTextStyle.current.copy(fontSize = large.sp, lineHeight = (large * 1.1f).sp, fontFamily = ExpressiveFlexFonts.roundedDisplay, fontWeight = ExpressiveFlexFonts.ROUNDED_WEIGHT))
            }
            Text(
                str("onboard_welcome_title").replace('\n', ' '), Modifier.arrive(5), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                color = cs.onSurfaceVariant,
            )
            PlayableWave(Modifier.padding(top = 28.dp).widthIn(max = 620.dp).fillMaxWidth().height(if (large > 100) 130.dp else 64.dp).arrive(7), cs.primary, cs.primary.copy(alpha = 0.35f))
            if (message != null) Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = cs.tertiary)
        }
    }
}

// ---------------------------------------------------------------- language

/** How each language says hello, and the shape it says it from. */
private val AppLanguage.greeting: String?
    get() = when (this) {
        AppLanguage.SYSTEM -> null
        AppLanguage.FRENCH -> "Bonjour"
        AppLanguage.ENGLISH -> "Hello"
        AppLanguage.GERMAN -> "Hallo"
        AppLanguage.HUNGARIAN -> "Szia"
        AppLanguage.RUSSIAN -> "Привет"
        AppLanguage.VIETNAMESE -> "Xin chào"
        AppLanguage.TURKISH -> "Merhaba"
        AppLanguage.BRAZILIAN_PORTUGUESE -> "Olá"
    }

private val languageShapes = listOf(
    MaterialShapes.Gem, MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Pentagon, MaterialShapes.Flower,
    MaterialShapes.Cookie6Sided, MaterialShapes.Sunny, MaterialShapes.Clover8Leaf, MaterialShapes.Heart,
)

/** Every language greets from its own tile, and the page rearranges itself around the one that is picked. */
@Composable
internal fun LanguagePage(prefs: PlayerPreferences) {
    observePreferences()
    val current = prefs.getAppLanguage()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (maxWidth < 600.dp) 2 else 3
        val rows = AppLanguage.entries.chunked(columns)
        val height = maxOf(maxHeight, 100.dp * rows.size)
        ScrollingPage {
            Column(Modifier.fillMaxWidth().height(height).selectableGroup(), Arrangement.spacedBy(10.dp)) {
                rows.forEach { row ->
                    val tall by animateFloatAsState(if (current in row) 1.45f else 1f, spring(0.7f, 260f), label = "languageRow")
                    Row(Modifier.weight(tall), Arrangement.spacedBy(10.dp)) {
                        row.forEach { language ->
                            val wide by animateFloatAsState(if (language == current) 1.7f else 1f, spring(0.7f, 260f), label = "languageTile")
                            LanguageTile(language, language == current, Modifier.weight(wide).fillMaxHeight().arrive(language.ordinal / 2).tilt().testTag("language-${language.code}")) {
                                prefs.setAppLanguage(language)
                                Strings.appLanguage = language.code
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageTile(language: AppLanguage, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val ground by animateColorAsState(if (isSelected) cs.primary else if (hovered) cs.secondaryContainer else cs.surfaceContainerHigh, label = "languageGround")
    val ink = if (isSelected) cs.onPrimary else if (hovered) cs.onSecondaryContainer else cs.onSurface
    val corner by animateDpAsState(if (isSelected) 44.dp else if (hovered) 36.dp else 24.dp, spring(0.7f, 400f), label = "languageCorner")
    val grown = animateFloatAsState(if (isSelected) 1f else if (hovered) 0.45f else 0f, spring(0.6f, 220f), label = "languageShape")
    val morph = remember(language) { Morph(languageShapes[language.ordinal], languageShapes[language.ordinal]) }
    val path = remember { Path() }
    Surface(onClick, modifier.semantics { selected = isSelected }, shape = RoundedCornerShape(corner), color = ground, contentColor = ink, interactionSource = interaction) {
        Box(Modifier.fillMaxSize().drawBehind {
            val side = size.height * (0.95f + 0.4f * grown.value)
            drawMorph(morph, 0f, path, ink.copy(alpha = 0.07f + 0.07f * grown.value.coerceIn(0f, 1f)), Offset(size.width - side * 0.28f, size.height * 0.62f), side, -18f + 40f * grown.value)
        }.padding(horizontal = 22.dp, vertical = 14.dp)) {
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                if (language.greeting == null) Icon(Icons.Rounded.DesktopWindows, null, Modifier.padding(bottom = 6.dp).size(34.dp))
                else BasicText(
                    language.greeting!!, Modifier.weight(1f, fill = false), maxLines = 1, color = { ink },
                    style = MaterialTheme.typography.displaySmall.copy(fontFamily = ExpressiveFlexFonts.roundedDisplay, fontWeight = ExpressiveFlexFonts.ROUNDED_WEIGHT, lineHeight = 1.15.em),
                    autoSize = TextAutoSize.StepBased(18.sp, if (isSelected) 60.sp else 34.sp, 1.sp),
                )
                Text(str(language.labelKey), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (isSelected || hovered) ink else cs.onSurfaceVariant)
            }
            androidx.compose.animation.AnimatedVisibility(isSelected, Modifier.align(Alignment.TopEnd), enter = scaleIn(spring(0.5f, 400f)) + fadeIn(), exit = scaleOut() + fadeOut()) {
                Box(Modifier.size(38.dp).background(ink, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), ground) }
            }
        }
    }
}

// ---------------------------------------------------------------- the look

/** The app as it will be on one side, everything that changes it on the other. */
@Composable
internal fun LookPage(prefs: PlayerPreferences) {
    observePreferences()
    val theme by currentTheme()
    val isDark = theme.mode == AppThemeMode.DARK || (theme.mode == AppThemeMode.SYSTEM && isSystemInDarkTheme())
    val fromWindows = theme.style.startsWith(WINDOWS_ACCENT)
    // A colour, a style or a palette chosen here is meant to be seen, not hidden under the cover's colours.
    val choosing = { if (prefs.getTrackDynamicTheme()) prefs.setTrackDynamicTheme(false) }
    ForgetPreviews(theme)

    val preview = @Composable { modifier: Modifier -> ThemePreview(rememberCurrentLook(theme), modifier.clip(RoundedCornerShape(18.dp))) }
    val seeds = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CoverColours(prefs)
            PanelLabel(str("theme_source_own"))
            SeedPicker(prefs, theme.seed, onPick = {
                choosing()
                if (fromWindows) prefs.setColorStyle(parseMaterialKolorPaletteStyle(theme.style).name)
            })
            if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) SettingsItem(
                shape = RoundedCornerShape(20.dp), icon = Icons.Rounded.DesktopWindows,
                title = str("theme_source_windows"), subtitle = str("theme_source_windows_sub"), hasSwitch = true, switchState = fromWindows,
                onSwitchChange = {
                    choosing()
                    val style = parseMaterialKolorPaletteStyle(theme.style).name
                    prefs.setColorStyle(if (it) "$WINDOWS_ACCENT $style" else style)
                },
            )
        }
    }
    var pointed by remember { mutableStateOf<String?>(null) }
    val swatches = @Composable {
        val style = parseMaterialKolorPaletteStyle(theme.style).takeIf { theme.palette == null }
        val styles = styleSwatches(theme, theme.seed, isDark)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PanelLabel(str("theme_style_title"))
            SwatchGrid(PaletteStyle.entries, style, { it.label }, { styles[it] }, onHover = { pointed = it?.label }) {
                choosing()
                prefs.setColorStyle(if (fromWindows) "$WINDOWS_ACCENT ${it.name}" else it.name)
            }
            Spacer(Modifier.height(4.dp))
            PanelLabel(str("theme_source_palette"))
            SwatchGrid(ThemePalettes.all, ThemePalettes.byId(theme.palette), { it.name }, { it.swatch(isDark) }, onHover = { pointed = it?.name }) {
                choosing()
                prefs.applyPalette(it, isDark)
            }
        }
    }
    val caption = @Composable {
        SwatchCaption(pointed ?: ThemePalettes.byId(theme.palette)?.name ?: parseMaterialKolorPaletteStyle(theme.style).label, null)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Whatever the height, the first colours stay in sight under the preview.
        val previewWidth = ((maxHeight - (if (maxHeight >= 560.dp) 320.dp else 230.dp)) * PREVIEW_RATIO).coerceAtLeast(200.dp)
        if (maxWidth >= WideSetup) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel(Modifier.weight(3f).fillMaxHeight().arrive(0)) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(18.dp)) {
                    preview(Modifier.align(Alignment.CenterHorizontally).widthIn(max = previewWidth).fillMaxWidth())
                    seeds()
                }
            }
            Panel(Modifier.weight(2f).fillMaxHeight().arrive(1)) {
                Column(Modifier.padding(20.dp), Arrangement.spacedBy(14.dp)) {
                    BrightnessPills(prefs, Brightness.of(theme))
                    val scroll = rememberScrollState()
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))) {
                        Box(Modifier.verticalScroll(scroll).padding(end = 14.dp)) { swatches() }
                        VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                    }
                    caption()
                }
            }
        } else ScrollingPage {
            preview(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 420.dp).fillMaxWidth())
            Panel { Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) { BrightnessPills(prefs, Brightness.of(theme)); seeds() } }
            Panel { Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) { caption(); swatches() } }
        }
    }
}

/** The app dressed in the cover of what is playing. Its covers take turns giving their colour while it is on. */
@Composable
private fun CoverColours(prefs: PlayerPreferences) {
    val cs = MaterialTheme.colorScheme
    val on = prefs.getTrackDynamicTheme()
    val ground by animateColorAsState(if (on) cs.tertiaryContainer else cs.surfaceContainerHighest, label = "coverGround")
    val ink = if (on) cs.onTertiaryContainer else cs.onSurface
    Surface(on, prefs::setTrackDynamicTheme, Modifier.fillMaxWidth().testTag("lookCover"), shape = RoundedCornerShape(24.dp), color = ground, contentColor = ink) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            QueueScene(on, cs.showingOn(if (on) cs.tertiaryContainer else cs.surfaceContainerHighest, ink), Modifier.size(132.dp, 54.dp))
            Column(Modifier.weight(1f)) {
                Text(str("onboard_cover_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(str("pref_dynamic_theme_merged_sub"), color = quieter(ink, if (on) cs.tertiaryContainer else cs.surfaceContainerHighest), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            SwitchMark(on, ink, ground)
        }
    }
}

/** The four brightnesses as pills; the one in use takes the room it needs to say its name. */
@Composable
private fun BrightnessPills(prefs: PlayerPreferences, current: Brightness) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(56.dp).selectableGroup(), Arrangement.spacedBy(6.dp)) {
        Brightness.entries.forEach { brightness ->
            val isCurrent = brightness == current
            val weight by animateFloatAsState(if (isCurrent) 2.6f else 1f, spring(0.8f, 500f), label = "pillWeight")
            Box(Modifier.weight(weight)) {
                Tip(str(brightness.labelKey), enabled = !isCurrent) {
                    Surface(
                        { prefs.setBrightness(brightness) }, Modifier.fillMaxSize().semantics { selected = isCurrent }, shape = CircleShape,
                        color = if (isCurrent) cs.primary else cs.surfaceContainerHighest, contentColor = if (isCurrent) cs.onPrimary else cs.onSurface,
                    ) {
                        Row(Modifier.padding(horizontal = 10.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                            Icon(brightness.icon, str(brightness.labelKey), Modifier.size(24.dp))
                            if (isCurrent) Text(str(brightness.labelKey), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- the account

private enum class AccountView { CHOICE, LOGIN, CONNECTED }

@Composable
internal fun AccountPage(state: AccountState, login: @Composable (onSuccess: () -> Unit, onCancel: () -> Unit) -> Unit, onGuest: () -> Unit) {
    val view = if (state.loggingIn) AccountView.LOGIN else if (state.connected) AccountView.CONNECTED else AccountView.CHOICE
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxHeight
        ScrollingPage(centered = true) {
            AnimatedContent(view, transitionSpec = { swapInPlace() }, label = "setupAccount") { shown ->
                when (shown) {
                    AccountView.LOGIN -> login(state::loggedIn) { state.loggingIn = false }
                    AccountView.CONNECTED -> ConnectedAccount(state, height)
                    AccountView.CHOICE -> AccountChoices(onSoundCloud = { state.loggingIn = true }, onGuest, height, guestSelected = state.guest)
                }
            }
        }
    }
}

/** The two ways in, side by side: a song waiting to be played, and a ghost. The one pointed at takes some room from the other. */
@Composable
internal fun AccountChoices(onSoundCloud: () -> Unit, onGuest: () -> Unit, height: Dp, soundCloudTitle: String = str("login_soundcloud"), guestSelected: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val soundCloudPointer = remember { MutableInteractionSource() }
    val guestPointer = remember { MutableInteractionSource() }
    val overSoundCloud by soundCloudPointer.collectIsHoveredAsState()
    val overGuest by guestPointer.collectIsHoveredAsState()

    val stage = cs.stage()
    val soundCloud = @Composable { modifier: Modifier ->
        DoorCard(onSoundCloud, soundCloudPointer, overSoundCloud, stage.ground, stage.ink, modifier.arrive(0).tilt().testTag("setupSoundCloud")) {
            val played by animateFloatAsState(if (overSoundCloud) 0.86f else 0.38f, spring(0.9f, 60f), label = "soundCloudPlayed")
            Icon(appPainterResource("icons/soundcloud.svg"), null, Modifier.size(64.dp, 40.dp), stage.mark)
            Wave(Modifier.fillMaxWidth().weight(1f).padding(vertical = 14.dp), stage.mark, stage.mark.copy(alpha = 0.35f), played, bar = 9.dp, gap = 6.dp)
            DoorWords("SoundCloud", str("onboard_soundcloud_body"), stage.ground)
            StagePill(soundCloudTitle, overSoundCloud, stage.mark, stage.onMark)
        }
    }
    val guest = @Composable { modifier: Modifier ->
        val ground = if (guestSelected) cs.tertiaryContainer else cs.surfaceContainerHigh
        DoorCard(onGuest, guestPointer, overGuest, ground, if (guestSelected) cs.onTertiaryContainer else cs.onSurface, modifier.arrive(1).tilt().testTag("setupGuest")) {
            GuestGhost(if (guestSelected) cs.onTertiaryContainer else cs.tertiary, if (guestSelected) cs.tertiaryContainer else cs.onTertiary, overGuest || guestSelected, Modifier.fillMaxWidth().weight(1f).padding(bottom = 10.dp))
            DoorWords(str("onboard_guest_mode"), str(if (guestSelected) "onboard_guest_selected" else "onboard_guest_body"), ground)
            StagePill(str("login_guest"), overGuest, if (guestSelected) cs.onTertiaryContainer else cs.secondaryContainer, if (guestSelected) cs.tertiaryContainer else cs.onSecondaryContainer)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) Row(Modifier.height(maxOf(height, 330.dp)), Arrangement.spacedBy(12.dp)) {
            val left by animateFloatAsState(if (overSoundCloud) 1.6f else if (overGuest) 1.1f else 1.4f, spring(0.7f, 260f), label = "doorWidth")
            soundCloud(Modifier.weight(left).fillMaxHeight())
            guest(Modifier.weight(1f).fillMaxHeight())
        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            soundCloud(Modifier.fillMaxWidth().height(330.dp))
            guest(Modifier.fillMaxWidth().height(330.dp))
        }
    }
}

@Composable
private fun DoorCard(onClick: () -> Unit, pointer: MutableInteractionSource, hovered: Boolean, ground: Color, ink: Color, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val corner by animateDpAsState(if (hovered) 52.dp else 36.dp, spring(0.7f, 400f), label = "doorCorner")
    val color by animateColorAsState(ground, label = "doorGround")
    Surface(onClick, modifier, shape = RoundedCornerShape(corner), color = color, contentColor = ink, interactionSource = pointer) {
        Column(Modifier.padding(horizontal = 28.dp, vertical = 24.dp), content = content)
    }
}

@Composable
private fun DoorWords(title: String, body: String, ground: Color) {
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(body, Modifier.padding(top = 2.dp, bottom = 16.dp), quieter(LocalContentColor.current, ground), style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
}

/** Who is listening, as large as the page allows, with what they can still change at their side. */
@Composable
private fun ConnectedAccount(state: AccountState, height: Dp) {
    val cs = MaterialTheme.colorScheme
    val profile = state.profile
    val stage = cs.stage()
    val who = @Composable { modifier: Modifier ->
        Surface(modifier.arrive(0), RoundedCornerShape(36.dp), stage.ground, stage.ink) {
            Box {
                Wave(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.42f), stage.mark.copy(alpha = 0.18f), bar = 12.dp, gap = 8.dp, fromBottom = true)
                Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    Avatar(profile, Modifier.weight(1f, fill = false).heightIn(max = 190.dp).aspectRatio(1f))
                    when {
                        profile != null -> Text(profile.username.orEmpty(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        state.failed -> Text(str("error_generic"), style = MaterialTheme.typography.titleMedium)
                        else -> LoadingIndicator(Modifier.size(44.dp))
                    }
                    if (state.failed) Button({ state.revision++ }, shapes = ButtonDefaults.shapes()) { Text(str("btn_retry")) }
                    else Row(Modifier.background(stage.mark, CircleShape).padding(start = 12.dp, end = 18.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(20.dp), stage.onMark)
                        Text(str("onboard_account_success"), color = stage.onMark, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    val change = @Composable { modifier: Modifier ->
        SideDoor(str("onboard_account_switch"), { state.loggingIn = true }, modifier.arrive(1).tilt().testTag("setupSwitch")) { hovered ->
            val turn by animateFloatAsState(if (hovered) 180f else 0f, spring(0.6f, 200f), label = "switchTurn")
            Box(Modifier.fillMaxHeight().aspectRatio(1f).background(cs.secondaryContainer, MaterialShapes.Cookie7Sided.toShape()), Alignment.Center) {
                Icon(Icons.Rounded.Sync, null, Modifier.fillMaxSize(0.46f).graphicsLayer { rotationZ = turn }, cs.onSecondaryContainer)
            }
        }
    }
    val leave = @Composable { modifier: Modifier ->
        SideDoor(str("onboard_guest_mode"), { state.continueAsGuest() }, modifier.arrive(2).tilt().testTag("setupLeave")) { hovered ->
            GuestGhost(cs.tertiary, cs.onTertiary, hovered, Modifier.fillMaxHeight().aspectRatio(1f))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) Row(Modifier.height(maxOf(height, 300.dp)), Arrangement.spacedBy(12.dp)) {
            who(Modifier.weight(2f).fillMaxHeight())
            Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) { change(Modifier.weight(1f)); leave(Modifier.weight(1f)) }
        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            who(Modifier.fillMaxWidth().height(320.dp))
            Row(Modifier.height(170.dp), Arrangement.spacedBy(12.dp)) { change(Modifier.weight(1f)); leave(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun SideDoor(label: String, onClick: () -> Unit, modifier: Modifier, scene: @Composable (hovered: Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    val corner by animateDpAsState(if (hovered) 44.dp else 28.dp, spring(0.7f, 400f), label = "sideCorner")
    Surface(onClick, modifier.fillMaxSize(), shape = RoundedCornerShape(corner), color = cs.surfaceContainerHigh, contentColor = cs.onSurface, interactionSource = pointer) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).heightIn(max = 130.dp), Alignment.Center) { scene(hovered) }
            Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The picture of whoever is signed in, or the ghost's silhouette for want of one. */
@Composable
internal fun Avatar(profile: User?, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(modifier.clip(MaterialShapes.Cookie9Sided.toShape()).background(cs.primary), Alignment.Center) {
        Icon(appPainterResource("icons/kittytune.svg"), null, Modifier.fillMaxSize(0.52f), cs.onPrimary)
        val picture = profile?.avatarUrl
        if (!picture.isNullOrBlank()) coil3.compose.AsyncImage(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

// ---------------------------------------------------------------- done

@Composable
internal fun FinishPage(prefs: PlayerPreferences, account: AccountState, nextHovered: Boolean) {
    observePreferences()
    val theme by currentTheme()
    val cs = MaterialTheme.colorScheme
    val morph = remember { Morph(MaterialShapes.SoftBurst, MaterialShapes.Cookie12Sided) }
    val path = remember { Path() }
    val arrival = remember { Animatable(0f) }
    LaunchedEffect(Unit) { arrival.animateTo(1f, spring(0.6f, 220f)) }
    val answer = animateFloatAsState(if (nextHovered) 1f else 0f, spring(0.7f, 300f), label = "finishShape")
    val ground by animateColorAsState(if (nextHovered) cs.primary else cs.primaryContainer, label = "finishGround")
    val check by animateColorAsState(if (nextHovered) cs.onPrimary else cs.onPrimaryContainer, label = "finishCheck")
    // The song the setup was about, ready behind it all; it swells when it is about to be played.
    val swell by animateFloatAsState(if (nextHovered) 1f else 0.5f, spring(0.6f, 160f), label = "finishWave")
    Box(Modifier.fillMaxSize()) {
        Wave(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.4f), cs.primary.copy(alpha = 0.12f), alive = swell, bar = 12.dp, gap = 10.dp, fromBottom = true)
        ShapeBurst(Modifier.fillMaxSize(), listOf(cs.primary, cs.tertiary, cs.secondary, cs.primaryContainer, cs.tertiaryContainer))
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val short = maxHeight < 430.dp
    ScrollingPage(centered = true) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (short) 10.dp else 14.dp), Alignment.CenterHorizontally) {
            Box(
                Modifier.size(if (short) 124.dp else 208.dp).graphicsLayer { val at = 0.82f + 0.18f * arrival.value; scaleX = at; scaleY = at }.drawBehind {
                    drawMorph(morph, answer.value.coerceIn(0f, 1f), path, ground, center, size.width, answer.value * 12f - (1f - arrival.value) * 8f)
                },
                Alignment.Center,
            ) { WrittenCheck(check, Modifier.size(if (short) 64.dp else 108.dp)) }
            Text(str("onboard_ready_title"), Modifier.arrive(3), fontSize = if (short) 38.sp else 52.sp, lineHeight = if (short) 42.sp else 56.sp, fontFamily = ExpressiveFlexFonts.roundedDisplay, fontWeight = ExpressiveFlexFonts.ROUNDED_WEIGHT, textAlign = TextAlign.Center)
            FlowRow(Modifier.arrive(4), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(str(prefs.getAppLanguage().labelKey), Icons.Rounded.Language)
                Chip(ThemePalettes.byId(theme.palette)?.name ?: parseMaterialKolorPaletteStyle(theme.style).label, Icons.Rounded.Palette)
                if (account.connected) Chip(account.profile?.username ?: "SoundCloud", Icons.Rounded.Person)
                else if (account.guest) Chip(str("onboard_guest_mode"), Icons.Rounded.Person)
            }
            Text(str("onboard_replay_body"), Modifier.widthIn(max = 560.dp).arrive(5), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
    }
}

@Composable
private fun Chip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = cs.secondaryContainer, contentColor = cs.onSecondaryContainer) {
        Row(Modifier.padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
