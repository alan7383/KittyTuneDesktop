@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
package com.alananasss.kittytune.ui.setup

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.alananasss.kittytune.core.NativeFileDialog
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.LocalMediaRepository
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.common.appPainterResource
import com.alananasss.kittytune.ui.customize.drawMorph
import com.alananasss.kittytune.ui.pet.PetActivity
import com.alananasss.kittytune.ui.pet.PetConfig
import com.alananasss.kittytune.ui.pet.PetSprite
import com.alananasss.kittytune.ui.pet.PetWindowState
import com.alananasss.kittytune.ui.upload.droppedFiles
import kotlinx.coroutines.launch
import java.io.File

/** The scheme's three accents as pairs of a ground and what is drawn on it. */
private val ColorScheme.pairs
    get() = listOf(primary to onPrimary, tertiaryContainer to onTertiaryContainer, secondary to onSecondary, primaryContainer to onPrimaryContainer, tertiary to onTertiary)

// ---------------------------------------------------------------- the desktop

@Composable
internal fun DesktopPage(prefs: PlayerPreferences) {
    observePreferences()
    val cs = MaterialTheme.colorScheme
    val keeps = !prefs.getStopOnTaskClear()

    val background = @Composable { modifier: Modifier, large: Boolean ->
        ActTile(str("onboard_background"), str("onboard_background_body"), keeps, { prefs.setStopOnTaskClear(!it) }, cs.primaryContainer, cs.onPrimaryContainer, modifier.arrive(0).tilt().testTag("deskBackground"), large = large) { ink ->
            ClosingWindowScene(keeps, screen = if (keeps) cs.surface else cs.surfaceContainerHighest, window = if (keeps) cs.surfaceContainerHighest else cs.surfaceContainerLow,
                accent = if (keeps) cs.primary else cs.onSurfaceVariant, onAccent = if (keeps) cs.onPrimary else ink, Modifier.fillMaxSize())
        }
    }
    val mini = @Composable { modifier: Modifier ->
        val on = prefs.getMiniPlayerEnabled()
        ActTile(str("mini_player_title"), str("onboard_mini_body"), on, prefs::setMiniPlayerEnabled, cs.secondaryContainer, cs.onSecondaryContainer, modifier.arrive(1).tilt().testTag("deskMini"), beside = true) {
            MiniPlayerScene(on, screen = if (on) cs.surface else cs.surfaceContainerHighest, window = if (on) cs.surfaceContainerHighest else cs.surfaceContainerLow,
                accent = if (on) cs.primary else cs.onSurfaceVariant, onAccent = if (on) cs.onPrimary else cs.surface, Modifier.fillMaxSize())
        }
    }
    val cat = @Composable { modifier: Modifier ->
        val on = PetWindowState.visible
        val look = remember { PetConfig.load() }
        ActTile(str("onboard_cat_title"), str("onboard_cat_body"), on, { PetWindowState.show(it) }, cs.tertiaryContainer, cs.onTertiaryContainer, modifier.arrive(2).tilt().testTag("deskCat"), beside = true) {
            // The cat itself, in the coat it has: awake and dancing as soon as it is wanted.
            Box(Modifier.fillMaxSize(), Alignment.Center) { PetSprite(if (on) PetActivity.DANCE_BOB else PetActivity.SLEEP, look, corner = 18) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        when {
            maxWidth >= WideSetup && maxHeight >= 420.dp -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
                background(Modifier.weight(1f).fillMaxHeight(), true)
                Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
                    mini(Modifier.weight(1f).fillMaxWidth())
                    cat(Modifier.weight(1f).fillMaxWidth())
                }
            }
            maxWidth >= 560.dp -> ScrollingPage {
                Row(Modifier.height(320.dp), Arrangement.spacedBy(12.dp)) { background(Modifier.weight(1.15f).fillMaxHeight(), false); mini(Modifier.weight(1f).fillMaxHeight()) }
                cat(Modifier.fillMaxWidth().height(250.dp))
            }
            else -> ScrollingPage {
                background(Modifier.fillMaxWidth().height(340.dp), false)
                listOf(mini, cat).forEach { it(Modifier.fillMaxWidth().height(260.dp)) }
            }
        }
    }
}

/**
 * A choice acted out: the whole tile is the switch, and its scene plays what being on, or off, comes down to. With
 * [beside], the scene stands next to the words when the tile is much wider than it is tall.
 */
@Composable
internal fun ActTile(
    title: String, body: String, on: Boolean, onChange: (Boolean) -> Unit, ground: Color, ink: Color, modifier: Modifier,
    large: Boolean = false, beside: Boolean = false, scene: @Composable (ink: Color) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    val color by animateColorAsState(if (on) ground else cs.surfaceContainerHigh, label = "actGround")
    val content by animateColorAsState(if (on) ink else cs.onSurface, label = "actInk")
    val corner by animateDpAsState(if (hovered) 48.dp else if (on) 36.dp else 24.dp, spring(0.65f, 380f), label = "actCorner")
    Surface(on, onChange, modifier, shape = RoundedCornerShape(corner), color = color, contentColor = content, interactionSource = pointer) {
        BoxWithConstraints(Modifier.padding(if (large) 24.dp else 20.dp)) {
            val besideIt = beside && maxWidth > maxHeight * 1.7f && maxWidth >= 380.dp
            val big = large || besideIt
            val words = @Composable { modifier: Modifier ->
                Column(modifier) {
                    if (besideIt) SwitchMark(on, content, color)
                    if (besideIt) Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f), style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (!besideIt) SwitchMark(on, content, color)
                    }
                    Text(body, color = quieter(content, color), style = if (big && this@BoxWithConstraints.maxHeight >= 170.dp) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            if (besideIt) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp)) {
                words(Modifier.weight(1f).fillMaxHeight())
                Box(Modifier.weight(1.15f).fillMaxHeight()) { scene(content) }
            } else Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) { scene(content) }
                Spacer(Modifier.height(if (large) 18.dp else 12.dp))
                words(Modifier.fillMaxWidth())
            }
        }
    }
}

/** On, a check on a cookie; off, an empty ring. */
@Composable
internal fun SwitchMark(on: Boolean, ink: Color, ground: Color) {
    val at = animateFloatAsState(if (on) 1f else 0f, spring(0.5f, 380f), label = "switchMark")
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val path = remember { Path() }
    Box(Modifier.size(36.dp).drawBehind {
        val filled = at.value.coerceIn(0f, 1f)
        drawCircle(ink.copy(alpha = 0.5f * (1 - filled)), size.width / 2 - 2.dp.toPx(), style = Stroke(2.5.dp.toPx()))
        drawMorph(morph, filled, path, ink.copy(alpha = filled), center, size.width * (0.6f + 0.4f * at.value), 60f * at.value)
    }, Alignment.Center) {
        Icon(Icons.Rounded.Check, null, Modifier.size(20.dp).graphicsLayer { scaleX = at.value; scaleY = at.value }, ground)
    }
}

// ---------------------------------------------------------------- the sound

/** What is heard between two songs, how loud each one is, and what comes after the last. */
@Composable
internal fun SoundPage(prefs: PlayerPreferences) {
    observePreferences()
    val cs = MaterialTheme.colorScheme
    val fades = prefs.getCrossfadeEnabled()
    val between = @Composable { modifier: Modifier ->
        val stage = cs.stage()
        Surface(modifier.arrive(0), RoundedCornerShape(36.dp), stage.ground, stage.ink) {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(14.dp)) {
                SongChangeScene(fades, stage.mark, stage.onMark, stage.ink, stage.ground, stage.ink, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 4.dp))
                AnimatedContent(fades, transitionSpec = { swapInPlace() }, label = "changeWords") { shown ->
                    Text(str(if (shown) "onboard_mix_fade_body" else "onboard_mix_cut_body"), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                ChoiceSlider(
                    listOf(
                        Choice(false, str("onboard_mix_cut"), Icons.Rounded.ContentCut, stage.mark, stage.onMark, "mixCut"),
                        Choice(true, str("onboard_mix_fade"), Icons.Rounded.BlurOn, stage.mark, stage.onMark, "mixFade"),
                    ),
                    fades, stage.ink.copy(alpha = 0.1f), stage.ink, prefs::setCrossfadeEnabled,
                )
            }
        }
    }
    val level = @Composable { modifier: Modifier ->
        val effects = prefs.getLastEffects()
        val on = effects.isNormalizationEnabled
        ActTile(str("pref_norm_title"), str("pref_norm_sub"), on, { prefs.saveEffects(effects.copy(isNormalizationEnabled = it)) }, cs.secondaryContainer, cs.onSecondaryContainer,
            modifier.arrive(1).tilt().testTag("soundLevel"), beside = true) { ink -> LevelScene(on, if (on) cs.secondaryStage().mark else cs.onSurfaceVariant, ink, Modifier.fillMaxSize()) }
    }
    val endless = @Composable { modifier: Modifier ->
        val on = prefs.getAutoplayEnabled()
        ActTile(str("pref_autoplay"), str("pref_autoplay_sub"), on, prefs::setAutoplayEnabled, cs.tertiaryContainer, cs.onTertiaryContainer, modifier.arrive(2).tilt().testTag("soundEndless"), beside = true) {
            EndlessScene(on, if (on) cs.showingOn(cs.tertiaryContainer, cs.onTertiaryContainer) else cs.showingOn(cs.surfaceContainerHigh, cs.onSurface), Modifier.fillMaxSize())
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        when {
            maxWidth >= 560.dp && maxHeight >= 420.dp -> Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
                between(Modifier.weight(1.35f).fillMaxWidth())
                Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) { level(Modifier.weight(1f).fillMaxHeight()); endless(Modifier.weight(1f).fillMaxHeight()) }
            }
            maxWidth >= 560.dp -> ScrollingPage {
                between(Modifier.fillMaxWidth().height(300.dp))
                Row(Modifier.height(220.dp), Arrangement.spacedBy(12.dp)) { level(Modifier.weight(1f).fillMaxHeight()); endless(Modifier.weight(1f).fillMaxHeight()) }
            }
            else -> ScrollingPage {
                between(Modifier.fillMaxWidth().height(320.dp))
                level(Modifier.fillMaxWidth().height(230.dp))
                endless(Modifier.fillMaxWidth().height(230.dp))
            }
        }
    }
}

/** One answer of a [ChoiceSlider], and the colours of what slides under it. */
internal class Choice<T>(val value: T, val label: String, val icon: ImageVector, val thumb: Color, val ink: Color, val tag: String)

/** Every answer on one track. What slides under them is the choice itself. */
@Composable
internal fun <T> ChoiceSlider(choices: List<Choice<T>>, current: T, track: Color, rest: Color, onChange: (T) -> Unit) {
    val index = choices.indexOfFirst { it.value == current }
    val at = animateFloatAsState(index.toFloat(), spring(0.68f, 320f), label = "choiceSlider")
    val thumb by animateColorAsState(choices[index].thumb, label = "choiceThumb")
    BoxWithConstraints {
        // Without room for a word next to it, the icon stands above.
        val stacked = maxWidth / choices.size < 170.dp
        Row(
            Modifier.fillMaxWidth().height(72.dp).background(track, CircleShape).padding(6.dp).selectableGroup().drawBehind {
                // Stretches while it travels, like something being pulled across.
                val apart = kotlin.math.abs(at.value - index).coerceIn(0f, 1f)
                val own = size.width / choices.size
                val width = own * (1f + 0.6f * apart * (1f - apart))
                val x = (own * at.value + (own - width) / 2).coerceIn(0f, size.width - width)
                drawRoundRect(thumb, Offset(x, 0f), Size(width, size.height), CornerRadius(size.height / 2))
            },
        ) {
            choices.forEach { choice ->
                val color by animateColorAsState(if (choice.value == current) choice.ink else rest, label = "choiceInk")
                val base = Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(choice.value == current, role = Role.RadioButton) { onChange(choice.value) }.testTag(choice.tag).padding(horizontal = 14.dp)
                val label = @Composable {
                    Text(choice.label, color = color, style = if (stacked) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        maxLines = if (stacked) 1 else 2, overflow = TextOverflow.Ellipsis)
                }
                if (stacked) Column(base, Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Icon(choice.icon, null, Modifier.size(22.dp), color); label() }
                else Row(base, Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { Icon(choice.icon, null, Modifier.size(24.dp), color); label() }
            }
        }
    }
}

// ---------------------------------------------------------------- local music

/** One large folder to drop music into, and the shelf it lands on. */
@Composable
internal fun LibraryPage(prefs: PlayerPreferences, account: AccountState) {
    observePreferences()
    val folders = prefs.getLocalMediaUris().toList()
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }

    // Adding a folder is saying yes to local music: it is turned on and read at once.
    fun add(added: List<File>) {
        if (added.isEmpty()) return
        added.forEach { prefs.addLocalMediaUri(it.absolutePath) }
        prefs.setLocalMediaEnabled(true)
        LocalMediaRepository.startScan()
    }
    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) { dragging = true }
            override fun onExited(event: DragAndDropEvent) { dragging = false }
            override fun onEnded(event: DragAndDropEvent) { dragging = false }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                dragging = false
                val dropped = droppedFiles(event).filter { it.isDirectory }
                add(dropped)
                return dropped.isNotEmpty()
            }
        }
    }
    val zone = @Composable { modifier: Modifier ->
        DropZone(dragging, modifier.dragAndDropTarget({ true }, target)) {
            scope.launch { NativeFileDialog.openFolder(str("pref_local_add"))?.let { add(listOf(it)) } }
        }
    }
    val cs = MaterialTheme.colorScheme
    // Songs are moved to an account, so without one there is nowhere to move them.
    val stage = cs.stage()
    val transfer: (@Composable (Modifier) -> Unit)? = if (!account.connected) null else { modifier ->
        ImportTile(account.imported, stage, modifier.arrive(2).tilt().testTag("libraryImport")) { account.importing = true }
    }
    val shelved = folders.isNotEmpty()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxHeight
        if (maxWidth >= 600.dp) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
            zone(Modifier.weight(3f).fillMaxHeight())
            if (shelved || transfer != null) {
                val side = Modifier.weight(if (shelved) 2f else 1.6f).fillMaxHeight()
                // Short of room for both, the side scrolls rather than squeezing either.
                if (height >= 480.dp || !shelved || transfer == null) Column(side, Arrangement.spacedBy(12.dp)) {
                    if (shelved) FolderShelf(prefs, folders, Modifier.weight(1.3f).fillMaxWidth())
                    transfer?.invoke(Modifier.weight(1f).fillMaxWidth())
                } else Box(side) {
                    ScrollingPage {
                        FolderShelf(prefs, folders, Modifier.fillMaxWidth().height(280.dp))
                        transfer(Modifier.fillMaxWidth().height(300.dp))
                    }
                }
            }
        } else ScrollingPage {
            zone(Modifier.fillMaxWidth().height(if (!shelved && transfer == null) height else 280.dp))
            if (shelved) FolderShelf(prefs, folders, Modifier.fillMaxWidth().height(260.dp))
            transfer?.invoke(Modifier.fillMaxWidth().height(300.dp))
        }
    }
}

/** The way to bring over what is kept at another service. It opens the transfer right there. */
@Composable
private fun ImportTile(done: Boolean, stage: Stage, modifier: Modifier, onClick: () -> Unit) {
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    val corner by animateDpAsState(if (hovered) 48.dp else 36.dp, spring(0.65f, 380f), label = "importCorner")
    Surface(onClick, modifier, shape = RoundedCornerShape(corner), color = stage.ground, contentColor = stage.ink, interactionSource = pointer) {
        Column(Modifier.padding(20.dp)) {
            ImportScene(stage.mark, Modifier.weight(1f).fillMaxWidth())
            Text(str(if (done) "music_import_transfer_done" else "music_import_title"), Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(str(if (done) "music_import_transfer_done_subtitle" else "onboard_import_body"), Modifier.padding(top = 2.dp, bottom = 14.dp), quieter(stage.ink, stage.ground), style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            StagePill(str("onboard_import_open"), hovered, stage.mark, stage.onMark)
        }
    }
}

@Composable
private fun DropZone(dragging: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    val open = animateFloatAsState(if (dragging) 1.25f else if (hovered) 0.8f else 0.15f, spring(0.55f, 200f), label = "folderOpen")
    val ground by animateColorAsState(if (dragging) cs.primaryContainer else cs.tertiaryContainer, label = "dropGround")
    val ink = if (dragging) cs.onPrimaryContainer else cs.onTertiaryContainer
    val edge = animateDpAsState(if (dragging) 10.dp else 14.dp, spring(0.6f, 300f), label = "dropEdge")
    Surface(onClick, modifier.arrive(0).tilt().testTag("libraryAdd"), shape = RoundedCornerShape(36.dp), color = ground, contentColor = ink, interactionSource = pointer) {
        Column(
            Modifier.drawBehind {
                val inset = edge.value.toPx()
                val dash = 12.dp.toPx()
                drawRoundRect(
                    ink.copy(alpha = if (dragging) 0.8f else 0.35f), Offset(inset, inset),
                    Size(size.width - inset * 2, size.height - inset * 2), CornerRadius(36.dp.toPx() - inset),
                    Stroke(2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), open.value * dash * 3)),
                )
            }.padding(32.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally,
        ) {
            RecordFolder({ open.value }, back = ink, front = lerp(ink, ground, 0.22f), mark = ground,
                records = cs.showingOn(ground, ink).let { listOf(it.first(), it[it.lastIndex / 2], cs.inverseSurface to cs.inverseOnSurface) }, Modifier.weight(1f).fillMaxWidth())
            Text(str("onboard_library_drop"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
            StagePill(str("pref_local_add"), hovered || dragging, ink, ground)
        }
    }
}

/** The folders already chosen, whether they show in the library, and how reading them is going. */
@Composable
private fun FolderShelf(prefs: PlayerPreferences, folders: List<String>, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val scanning by LocalMediaRepository.isScanning.collectAsState()
    val progress by LocalMediaRepository.scanProgress.collectAsState()
    val shown = prefs.getLocalMediaEnabled()
    Panel(modifier.arrive(1)) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(str("pref_local_enable"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2)
                Switch(shown, prefs::setLocalMediaEnabled, Modifier.testTag("libraryShow"))
            }
            Column(Modifier.weight(1f).alpha(if (shown) 1f else 0.5f).clip(RoundedCornerShape(20.dp)).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                folders.forEachIndexed { i, path ->
                    key(path) {
                        val (ground, ink) = cs.pairs[i % cs.pairs.size]
                        val file = File(path)
                        Row(Modifier.fillMaxWidth().background(cs.surfaceContainerLow, RoundedCornerShape(20.dp)).padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            // A record sleeve seen from its spine side, one colour per folder.
                            Box(Modifier.size(52.dp).background(ground, RoundedCornerShape(14.dp)), Alignment.Center) {
                                Text(file.name.take(1).uppercase(), color = ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(file.name.ifEmpty { path }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(file.parent.orEmpty(), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.StartEllipsis)
                            }
                            IconButton({ prefs.removeLocalMediaUri(path) }, modifier = Modifier.testTag("libraryRemove-$i"), shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.Close, str("btn_delete")) }
                        }
                    }
                }
            }
            AnimatedContent(scanning, transitionSpec = { swapInPlace() }, label = "scan") { busy ->
                if (busy) Column(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                    LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                    Text(progress, color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(progress.ifEmpty { str("pref_local_info") }, Modifier.weight(1f), color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge, maxLines = 2)
                    FilledTonalIconButton(LocalMediaRepository::startScan, modifier = Modifier.size(48.dp), shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.Refresh, str("pref_local_scan")) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Discord

/** The listener's profile the way friends come across it, with the music on it or without. */
@Composable
internal fun DiscordPage(prefs: PlayerPreferences, account: AccountState) {
    observePreferences()
    val cs = MaterialTheme.colorScheme
    val shared = prefs.getDiscordRpcEnabled()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxOf(maxHeight, 340.dp)
        val wide = maxWidth >= 600.dp
        ScrollingPage {
            Column(Modifier.height(height), Arrangement.spacedBy(12.dp)) {
                Surface(Modifier.weight(1f).fillMaxWidth().arrive(0), RoundedCornerShape(36.dp), cs.surfaceContainerHigh) {
                    Row(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
                        if (wide) Friends(shared, account, Modifier.weight(2f).fillMaxHeight())
                        ProfileCard(shared, account, Modifier.weight(3f).fillMaxHeight())
                    }
                }
                Box(Modifier.arrive(1)) { ChoiceSlider(
                    listOf(
                        Choice(true, str("onboard_discord_share"), Icons.Rounded.Groups, cs.primary, cs.onPrimary, "discordShare"),
                        Choice(false, str("onboard_discord_quiet"), Icons.Rounded.VisibilityOff, cs.secondary, cs.onSecondary, "discordQuiet"),
                    ),
                    shared, cs.surfaceContainerHigh, cs.onSurfaceVariant, prefs::setDiscordRpcEnabled,
                ) }
            }
        }
    }
}

/** A friend list with nobody's name on it: only the listener is someone. */
@Composable
private fun Friends(shared: Boolean, account: AccountState, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    BoxWithConstraints(modifier) {
        val row = 62.dp
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.height(36.dp).padding(start = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Icon(appPainterResource("icons/discord.svg"), null, Modifier.size(24.dp), cs.primary)
                Text("Discord", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            val fitting = ((this@BoxWithConstraints.maxHeight - 44.dp) / (row + 8.dp)).toInt().coerceIn(1, 7)
            val ground by animateColorAsState(if (shared) cs.stage().ground else cs.surfaceContainerHighest, label = "friendGround")
            Row(Modifier.fillMaxWidth().height(row).background(ground, RoundedCornerShape(20.dp)).padding(10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Avatar(account.profile, Modifier.size(42.dp))
                Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                    Name(account, MaterialTheme.typography.titleSmall)
                    AnimatedVisibility(shared) { Wave(Modifier.widthIn(max = 130.dp).fillMaxWidth().height(14.dp), cs.stage().mark, bar = 3.dp, gap = 3.dp) }
                }
            }
            val blank = cs.onSurface.copy(alpha = 0.14f)
            repeat(fitting - 1) { i ->
                val fade = 1f - (i + 1f) / (fitting + 1f)
                Row(Modifier.fillMaxWidth().height(row).padding(10.dp).alpha(fade), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(blank, listOf(MaterialShapes.Clover4Leaf, MaterialShapes.Cookie6Sided, MaterialShapes.Flower)[i % 3].toShape()))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.fillMaxWidth(listOf(0.62f, 0.44f, 0.54f)[i % 3]).height(10.dp).background(blank, CircleShape))
                        Box(Modifier.fillMaxWidth(listOf(0.38f, 0.6f, 0.3f)[i % 3]).height(8.dp).background(blank, CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
private fun Name(account: AccountState, style: androidx.compose.ui.text.TextStyle) =
    Text(account.profile?.username?.takeIf { it.isNotBlank() } ?: str("app_name"), style = style, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun ProfileCard(shared: Boolean, account: AccountState, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val morph = remember { Morph(MaterialShapes.Cookie12Sided, MaterialShapes.Cookie12Sided) }
    val path = remember { Path() }
    BoxWithConstraints(modifier.clip(RoundedCornerShape(24.dp)).background(cs.surface)) {
        val banner = (maxHeight * 0.3f).coerceAtMost(130.dp)
        val picture = (maxHeight * 0.3f).coerceIn(64.dp, 116.dp)
        Box(Modifier.fillMaxWidth().height(banner).clip(androidx.compose.ui.graphics.RectangleShape).background(cs.primary).drawBehind {
            for ((x, side) in listOf(0.72f to 1.5f, 0.94f to 0.9f, 0.52f to 0.6f)) drawMorph(morph, 0f, path, cs.onPrimary.copy(alpha = 0.12f),
                Offset(size.width * x, size.height * (0.35f + 0.4f * (side % 1f))), size.height * side, x * 90f)
        })
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Spacer(Modifier.height(banner - picture * 0.55f))
            Box {
                Avatar(account.profile, Modifier.size(picture).background(cs.surface, MaterialShapes.Cookie9Sided.toShape()).padding(6.dp))
                Box(Modifier.align(Alignment.BottomEnd).offset((-4).dp, (-4).dp).size(28.dp).background(cs.surface, CircleShape).padding(5.dp).background(Color(0xFF3BA55D), CircleShape))
            }
            Spacer(Modifier.height(6.dp))
            Name(account, MaterialTheme.typography.headlineSmall)
            if (this@BoxWithConstraints.maxHeight >= 380.dp) for (part in listOf(0.7f, 0.46f)) {
                Box(Modifier.padding(top = 12.dp).fillMaxWidth(part).height(10.dp).background(cs.surfaceContainerHigh, CircleShape))
            }
            Spacer(Modifier.weight(1f))
            AnimatedContent(
                shared, contentAlignment = Alignment.BottomCenter, label = "activity",
                transitionSpec = {
                    (scaleIn(spring(0.55f, 260f), 0.7f) + slideInVertically(spring(0.6f, 260f)) { it / 2 } + fadeIn()) togetherWith (scaleOut(targetScale = 0.8f) + fadeOut()) using SizeTransform(clip = false)
                },
            ) { on ->
                if (on) Row(Modifier.fillMaxWidth().background(cs.stage().ground, RoundedCornerShape(24.dp)).padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp).background(cs.stage().mark, RoundedCornerShape(16.dp)), Alignment.Center) {
                        Icon(appPainterResource("icons/kittytune.svg"), null, Modifier.size(40.dp), cs.stage().onMark)
                    }
                    Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                        Text(str("app_name"), color = cs.stage().ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Wave(Modifier.fillMaxWidth().height(30.dp), cs.stage().mark, cs.stage().mark.copy(alpha = 0.35f), playedUntil = 0.4f, bar = 4.dp, gap = 3.dp)
                    }
                } else Box(Modifier.fillMaxWidth().height(88.dp).background(cs.surfaceContainerHigh, RoundedCornerShape(24.dp)), Alignment.Center) {
                    Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(30.dp), cs.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- protected tracks

@Composable
internal fun ProtectedPage(onConfigure: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    val corner by animateDpAsState(if (hovered) 52.dp else 36.dp, spring(0.7f, 400f), label = "lockCorner")
    val lock = @Composable { modifier: Modifier ->
        PadlockScene(hovered, body = cs.secondaryStage().mark, onBody = cs.secondaryStage().onMark, shackle = cs.onSecondaryContainer, silent = cs.onSecondaryContainer.copy(alpha = 0.5f), modifier)
    }
    val words = @Composable {
        Text(str("onboard_drm_what"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(str("onboard_drm_explanation"), style = MaterialTheme.typography.bodyLarge)
        StagePill(str("onboard_drm_action"), hovered, cs.secondaryStage().mark, cs.secondaryStage().onMark, Modifier.padding(vertical = 6.dp))
        Text(str("onboard_drm_later"), color = quieter(cs.onSecondaryContainer, cs.secondaryContainer), style = MaterialTheme.typography.bodyMedium)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height: Dp = maxHeight
        val wide = maxWidth >= 600.dp
        ScrollingPage {
            Surface(onConfigure, Modifier.fillMaxWidth().heightIn(min = height).arrive(0).tilt().testTag("setupProtected"), shape = RoundedCornerShape(corner), color = cs.secondaryContainer,
                contentColor = cs.onSecondaryContainer, interactionSource = pointer) {
                if (wide) Row(Modifier.heightIn(min = height).padding(32.dp), Arrangement.spacedBy(32.dp), Alignment.CenterVertically) {
                    lock(Modifier.weight(1f).height(minOf(height - 64.dp, 460.dp)))
                    Column(Modifier.weight(1.1f), Arrangement.spacedBy(12.dp)) { words() }
                } else Column(Modifier.padding(24.dp), Arrangement.spacedBy(12.dp)) {
                    lock(Modifier.fillMaxWidth().height(220.dp))
                    words()
                }
            }
        }
    }
}
