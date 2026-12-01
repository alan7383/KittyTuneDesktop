@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.migration

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.UpdateManager
import com.alananasss.kittytune.data.UpdateStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Presents the move from the JVM build to the native KittyTune 2.x (see [com.alananasss.kittytune.data.NativeMigration])
 * and drives it: why it is worth it, what will happen, then the download, the install and the restart.
 *
 * Shown on every start-up of a 1.x build once a native release exists, until the person makes the switch;
 * "Later" only hides it for the current run.
 */
object NativeMigrationPrompt {
    var postponedThisRun by mutableStateOf(false)
        private set

    fun postpone() {
        postponedThisRun = true
    }
}

@Composable
fun NativeMigrationHost() {
    val available by UpdateManager.migrationAvailable.collectAsState()
    val status by UpdateManager.status.collectAsState()
    val progress by UpdateManager.downloadProgress.collectAsState()
    val size by UpdateManager.downloadSize.collectAsState()
    val inFlight = status != UpdateStatus.AVAILABLE && status != UpdateStatus.ERROR &&
        status != UpdateStatus.IDLE && status != UpdateStatus.NO_UPDATE && status != UpdateStatus.CHECKING
    if (!available || (NativeMigrationPrompt.postponedThisRun && !inFlight)) return
    NativeMigrationDialog(
        status = status,
        progress = progress,
        totalSize = size,
        version = UpdateManager.releaseInfo?.versionName?.removePrefix("v").orEmpty(),
        onLater = { NativeMigrationPrompt.postpone() },
    )
}

private class Benefit(val icon: ImageVector, val shape: RoundedPolygon, val title: String, val body: String)

private val benefits = listOf(
    Benefit(Icons.Rounded.Memory, MaterialShapes.Cookie9Sided, "native_migration_benefit_memory_title", "native_migration_benefit_memory_body"),
    Benefit(Icons.Rounded.Eco, MaterialShapes.Clover4Leaf, "native_migration_benefit_cpu_title", "native_migration_benefit_cpu_body"),
    Benefit(Icons.Rounded.Speed, MaterialShapes.SoftBurst, "native_migration_benefit_startup_title", "native_migration_benefit_startup_body"),
    Benefit(Icons.Rounded.DesktopWindows, MaterialShapes.Cookie6Sided, "native_migration_benefit_native_title", "native_migration_benefit_native_body"),
    Benefit(Icons.Rounded.CleaningServices, MaterialShapes.Sunny, "native_migration_benefit_clean_title", "native_migration_benefit_clean_body"),
)

@Composable
fun NativeMigrationDialog(
    status: UpdateStatus,
    progress: Float,
    totalSize: Long,
    version: String,
    onLater: () -> Unit,
) {
    val canLeave = status == UpdateStatus.AVAILABLE || status == UpdateStatus.ERROR || status == UpdateStatus.PAUSED
    val focus = remember { FocusRequester() }
    BackHandler(onBack = { if (canLeave) onLater() })
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { if (canLeave) onLater() },
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        NativeMigrationPanel(
            status = status,
            progress = progress,
            totalSize = totalSize,
            version = version,
            onLater = onLater,
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 880.dp)
                .heightIn(max = 640.dp)
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape && canLeave) {
                        onLater(); true
                    } else false
                },
        )
    }
}

/** The dialog's content, on its own so it can be rendered without a window (see NativeMigrationRenderTest). */
@Composable
internal fun NativeMigrationPanel(
    status: UpdateStatus,
    progress: Float,
    totalSize: Long,
    version: String,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val canLeave = status == UpdateStatus.AVAILABLE || status == UpdateStatus.ERROR || status == UpdateStatus.PAUSED
    run {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = modifier,
        ) {
            Row(Modifier.fillMaxWidth()) {
                MigrationHero(
                    version = version,
                    working = !canLeave,
                    modifier = Modifier.width(320.dp).fillMaxHeight().padding(12.dp),
                )
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Column(
                        Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 28.dp, top = 28.dp, bottom = 8.dp),
                    ) {
                        Text(
                            str("native_migration_title"),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            str("native_migration_subtitle"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(24.dp))
                        SectionLabel(str("native_migration_benefits_title"))
                        BenefitGroup()
                        Spacer(Modifier.height(24.dp))
                        SectionLabel(str("native_migration_steps_title"))
                        Steps()
                        Spacer(Modifier.height(16.dp))
                        DataSafeCard()
                    }
                    MigrationActions(
                        status = status,
                        progress = progress,
                        totalSize = totalSize,
                        onLater = onLater,
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 24.dp, top = 8.dp, bottom = 20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
    )
}

/** The benefits as one grouped list: large outer corners, small inner ones, 2 dp apart. */
@Composable
private fun BenefitGroup() {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        benefits.forEachIndexed { index, benefit ->
            val top = if (index == 0) 24.dp else 6.dp
            val bottom = if (index == benefits.lastIndex) 24.dp else 6.dp
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(benefit.shape.toShape())
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                    )
                    Icon(benefit.icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(str(benefit.title), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        str(benefit.body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Steps() {
    val steps = listOf("native_migration_step_download", "native_migration_step_install", "native_migration_step_restart")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(start = 4.dp)) {
        steps.forEachIndexed { index, key ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(str(key), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun DataSafeCard() {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Shield, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
        Spacer(Modifier.width(12.dp))
        Text(
            str("native_migration_data_safe"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}

/** What the person can do now, which follows the update's own status. */
@Composable
private fun MigrationActions(
    status: UpdateStatus,
    progress: Float,
    totalSize: Long,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val onNix = remember { UpdateManager.isRunningOnNix() }
    val aurPackage = remember { com.alananasss.kittytune.data.NativeMigration.foreignArchPackage }
    fun start() = scope.launch { UpdateManager.downloadUpdate() }
    fun openRelease() = com.alananasss.kittytune.core.openUrl(
        UpdateManager.releaseInfo?.releaseUrl ?: "https://github.com/alan7383/KittyTuneDesktop/releases"
    )
    AnimatedContent(
        targetState = status,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
        contentKey = { it.ordinal },
        modifier = modifier,
        label = "migrationActions",
    ) { state ->
        when (state) {
            UpdateStatus.DOWNLOADING -> Column {
                LinearWavyProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                ActionRow(
                    message = str("native_migration_downloading", downloadLabel(progress, totalSize)),
                    secondary = str("native_migration_cancel") to { UpdateManager.cancelDownload() },
                )
            }
            UpdateStatus.INSTALLING, UpdateStatus.WAITING_FOR_AUTH -> Row(verticalAlignment = Alignment.CenterVertically) {
                LoadingIndicator(Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    str(if (state == UpdateStatus.WAITING_FOR_AUTH) "native_migration_waiting_auth" else "native_migration_installing"),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            UpdateStatus.READY_TO_INSTALL -> ActionRow(
                message = str("native_migration_ready"),
                icon = Icons.Rounded.CheckCircle,
                primary = str("native_migration_restart") to { UpdateManager.restartApp() },
            )
            UpdateStatus.MULTIPLE_INSTANCES -> ActionRow(
                message = str("native_migration_instances"),
                icon = Icons.Rounded.WarningAmber,
                secondary = str("native_migration_cancel") to { UpdateManager.cancelDownload() },
                primary = str("native_migration_close_instances") to { UpdateManager.killInstancesAndContinue() },
            )
            UpdateStatus.AUTH_FAILED -> ActionRow(
                message = str("native_migration_auth_failed"),
                icon = Icons.Rounded.WarningAmber,
                secondary = str("native_migration_cancel") to { UpdateManager.cancelDownload() },
                primary = str("native_migration_retry") to { UpdateManager.retryInstall() },
            )
            UpdateStatus.ERROR -> ActionRow(
                message = str("native_migration_error"),
                icon = Icons.Rounded.WarningAmber,
                secondary = str("native_migration_manual") to { openRelease() },
                primary = str("native_migration_retry") to { start() },
            )
            else -> if (aurPackage != null) {
                ActionRow(
                    message = str("native_migration_aur", aurPackage),
                    icon = Icons.Rounded.Info,
                    primary = str("native_migration_got_it") to onLater,
                )
            } else if (onNix) {
                ActionRow(
                    message = str("native_migration_nix"),
                    secondary = str("native_migration_later") to onLater,
                    primary = str("native_migration_open_release") to { openRelease() },
                )
            } else {
                ActionRow(
                    secondary = str("native_migration_later") to onLater,
                    primary = str("native_migration_start") to { start() },
                    primaryIcon = Icons.AutoMirrored.Rounded.ArrowForward,
                )
            }
        }
    }
}

@Composable
private fun ActionRow(
    message: String? = null,
    icon: ImageVector? = null,
    secondary: Pair<String, () -> Unit>? = null,
    primary: Pair<String, () -> Unit>? = null,
    primaryIcon: ImageVector? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
        }
        if (message != null) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (secondary != null) {
            if (primary != null) {
                TextButton(onClick = secondary.second, shapes = ButtonDefaults.shapes()) { Text(secondary.first) }
            } else {
                OutlinedButton(onClick = secondary.second, shapes = ButtonDefaults.shapes()) { Text(secondary.first) }
            }
            Spacer(Modifier.width(8.dp))
        }
        if (primary != null) {
            Button(onClick = primary.second, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(52.dp)) {
                Text(primary.first, style = MaterialTheme.typography.titleMedium)
                if (primaryIcon != null) {
                    Spacer(Modifier.width(8.dp))
                    Icon(primaryIcon, null, Modifier.size(20.dp))
                }
            }
        }
    }
}

private fun downloadLabel(progress: Float, totalSize: Long): String {
    val percent = (progress.coerceIn(0f, 1f) * 100).toInt()
    if (totalSize <= 0) return "$percent %"
    fun mb(bytes: Long) = String.format(java.util.Locale.ROOT, "%.1f", bytes / (1024.0 * 1024.0))
    return "$percent % · ${mb((totalSize * progress.coerceIn(0f, 1f)).toLong())} / ${mb(totalSize)} MB"
}

/**
 * The left panel: a shape that keeps morphing from one Material shape to the next around a rocket, a few
 * shapes drifting around it, and the "Java, JVM, AWT" to "Native" change spelled out underneath.
 */
@Composable
private fun MigrationHero(version: String, working: Boolean, modifier: Modifier = Modifier) {
    val shapes = remember {
        listOf(MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny, MaterialShapes.Cookie12Sided)
    }
    var index by remember { mutableIntStateOf(0) }
    val morphProgress = remember { Animatable(0f) }
    LaunchedEffect(working) {
        while (true) {
            delay(if (working) 400 else 1_800)
            morphProgress.snapTo(0f)
            morphProgress.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessVeryLow))
            index = (index + 1) % shapes.size
            morphProgress.snapTo(0f)
        }
    }
    val morph = remember(index) { Morph(shapes[index], shapes[(index + 1) % shapes.size]) }
    val motion = rememberInfiniteTransition(label = "migrationHero")
    val spin by motion.animateFloat(0f, 360f, infiniteRepeatable(tween(30_000, easing = LinearEasing)), label = "spin")
    val drift by motion.animateFloat(-1f, 1f, infiniteRepeatable(tween(2_800), RepeatMode.Reverse), label = "drift")

    Column(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Drawn in onPrimaryContainer over primaryContainer: in the app's dark schemes primary is about as light
        // as the container itself, while the "on" colour contrasts in both.
        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.onPrimaryContainer) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bolt, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primaryContainer)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (version.isBlank()) str("native_migration_badge") else "KittyTune $version",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primaryContainer,
                )
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .offset(x = (-96).dp, y = (-92 + drift * 6).dp)
                    .size(36.dp)
                    .graphicsLayer { rotationZ = -spin * 2f }
                    .clip(MaterialShapes.Pill.toShape())
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
            )
            Box(
                Modifier
                    .offset(x = 100.dp, y = (86 - drift * 8).dp)
                    .size(48.dp)
                    .graphicsLayer { rotationZ = spin * 1.5f }
                    .clip(MaterialShapes.Cookie6Sided.toShape())
                    .background(MaterialTheme.colorScheme.secondaryContainer)
            )
            Box(
                Modifier
                    .offset(x = 92.dp, y = (-80 + drift * 4).dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            )
            Box(
                Modifier
                    .offset(x = (-88).dp, y = (92 - drift * 5).dp)
                    .size(22.dp)
                    .graphicsLayer { rotationZ = spin * 3f }
                    .clip(MaterialShapes.Gem.toShape())
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            )
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(172.dp)
                        .graphicsLayer { rotationZ = spin }
                        .clip(MorphShape(morph, morphProgress.value))
                        .background(MaterialTheme.colorScheme.onPrimaryContainer)
                )
                Icon(
                    Icons.Rounded.RocketLaunch, null,
                    Modifier.size(72.dp).offset(y = (drift * 3).dp),
                    tint = MaterialTheme.colorScheme.primaryContainer,
                )
            }
        }
        FromToChips()
    }
}

/** "Java · JVM · AWT", struck through, becoming "Native · Nucleus". */
@Composable
private fun FromToChips() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)) {
            Text(
                "Java · JVM · AWT",
                style = MaterialTheme.typography.labelLarge.copy(textDecoration = TextDecoration.LineThrough),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        Icon(
            Icons.AutoMirrored.Rounded.ArrowForward, null,
            Modifier.size(18.dp).graphicsLayer { rotationZ = 90f },
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.tertiary) {
            Text(
                str("native_migration_native_chip"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** A [Morph] between two normalised Material shapes, at [progress], scaled to the component. */
private class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val cubics = morph.asCubics(progress)
        if (cubics.isEmpty()) return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
        val w = size.width
        val h = size.height
        path.moveTo(cubics.first().anchor0X * w, cubics.first().anchor0Y * h)
        for (c in cubics) {
            path.cubicTo(c.control0X * w, c.control0Y * h, c.control1X * w, c.control1Y * h, c.anchor1X * w, c.anchor1Y * h)
        }
        path.close()
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean = other is MorphShape && other.morph === morph && other.progress == progress
    override fun hashCode(): Int = 31 * System.identityHashCode(morph) + progress.hashCode()
}
