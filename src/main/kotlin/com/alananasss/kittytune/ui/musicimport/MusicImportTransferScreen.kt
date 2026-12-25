@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.musicimport

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.musicimport.MusicApi
import com.alananasss.kittytune.ui.common.rememberAmbientLoop
import com.alananasss.kittytune.ui.setup.Accent
import com.alananasss.kittytune.ui.setup.ScrollingPage
import com.alananasss.kittytune.ui.setup.ShapeBurst
import com.alananasss.kittytune.ui.setup.Wave
import com.alananasss.kittytune.ui.setup.WrittenCheck
import com.alananasss.kittytune.ui.setup.arrive
import com.alananasss.kittytune.ui.setup.swapInPlace
import com.alananasss.kittytune.ui.theme.ExpressiveFlexFonts

@Composable
fun MusicImportTransferScreen(
    onBackClick: (() -> Unit)? = null,
    onDone: () -> Unit,
    previewPlatform: MusicApi? = null,
    viewModel: MusicImportTransferViewModel = viewModel { MusicImportTransferViewModel(AppInstance.application) }
) {
    LaunchedEffect(previewPlatform) {
        if (previewPlatform != null) {
            viewModel.previewMock(previewPlatform)
        } else {
            viewModel.start()
        }
    }

    val isTransferring = viewModel.phase == TransferPhase.STARTING || viewModel.phase == TransferPhase.SYNCING
    val transferInProgressToast = str("music_import_transfer_in_progress_toast")

    val handleBackClick: () -> Unit = {
        if (isTransferring) {
            Toaster.show(transferInProgressToast)
        } else {
            onBackClick?.invoke()
        }
    }

    // Without a way back of its own the screen only holds on to it while the transfer runs; then the window's works again.
    BackHandler(enabled = isTransferring || onBackClick != null, onBack = handleBackClick)

    TransferStage(viewModel.phase, viewModel.platform, viewModel.overallProgress, viewModel.error, if (onBackClick != null) handleBackClick else null, onDone)
}

@Composable
internal fun TransferStage(phase: TransferPhase, platform: MusicApi?, progress: Int, error: String?, onBack: (() -> Unit)?, onDone: () -> Unit) {
    val over = phase == TransferPhase.DONE
    ImportPage(
        if (over) 8 else 7, if (over) 9 else 8, Accent.PRIMARY,
        platform?.let { str(it.labelRes()) } ?: str("music_import_title"),
        if (phase == TransferPhase.STARTING || phase == TransferPhase.SYNCING) str("music_import_transfer_title") else null, onBack,
        mark = { if (platform != null) ServiceBadge(platform, 60.dp) },
    ) {
        AnimatedContent(phase.scene, Modifier.fillMaxSize(), transitionSpec = { swapInPlace() }, label = "transfer") { scene ->
            when (scene) {
                TransferPhase.DONE -> Arrived(onDone)
                TransferPhase.ERROR -> Broken(error) { leaveImport(onBack) }
                TransferPhase.SYNCING -> if (platform != null) UnderWay(platform, progress)
                else -> Unit
            }
        }
    }
}

/** Starting and running look the same. */
private val TransferPhase.scene get() = if (this == TransferPhase.STARTING) TransferPhase.SYNCING else this

/** The songs cross over, and a song as SoundCloud draws it fills up with them. */
@Composable
private fun UnderWay(platform: MusicApi, progress: Int) {
    val cs = MaterialTheme.colorScheme
    val reached = animateFloatAsState(progress / 100f, spring(1f, 40f), label = "transferProgress")
    val shown by remember { derivedStateOf { (reached.value * 100).toInt().coerceIn(0, 100) } }
    ScrollingPage(centered = true, spacing = 14.dp) {
        JourneyScene(platform, true, Modifier.fillMaxWidth().height(250.dp).arrive(0)) { reached.value }
        Text(
            str("music_import_transfer_percent", shown), Modifier.fillMaxWidth().arrive(1).testTag("importPercent"), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.displayMedium.copy(fontFamily = ExpressiveFlexFonts.roundedDisplay, fontWeight = ExpressiveFlexFonts.ROUNDED_WEIGHT),
        )
        Wave(Modifier.fillMaxWidth().height(96.dp).arrive(2), cs.primary, cs.surfaceContainerHighest, playedUntil = reached.value)
        Text(str("music_import_transfer_in_progress"), Modifier.fillMaxWidth().arrive(3), cs.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Arrived(onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val turn = rememberAmbientLoop(24_000)
    Box(Modifier.fillMaxSize()) {
        ShapeBurst(Modifier.fillMaxSize(), listOf(cs.primary, cs.secondary, cs.tertiary, cs.primaryContainer))
        ScrollingPage(centered = true, spacing = 12.dp) {
            Box(Modifier.fillMaxWidth().arrive(0), Alignment.Center) {
                Box(Modifier.size(190.dp).graphicsLayer { rotationZ = turn.value * 360f }.background(cs.primary, MaterialShapes.Cookie12Sided.toShape()))
                WrittenCheck(cs.onPrimary, Modifier.size(104.dp))
            }
            Text(
                str("music_import_transfer_done"), Modifier.fillMaxWidth().padding(top = 16.dp).arrive(1), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.displayMedium.copy(fontFamily = ExpressiveFlexFonts.roundedDisplay, fontWeight = ExpressiveFlexFonts.ROUNDED_WEIGHT),
            )
            Text(str("music_import_transfer_done_subtitle"), Modifier.fillMaxWidth().arrive(2), cs.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            Box(Modifier.fillMaxWidth().padding(top = 20.dp).arrive(3), Alignment.Center) { ImportButton(str("music_import_done"), onDone, Modifier.testTag("importDone")) }
        }
    }
}

@Composable
private fun Broken(error: String?, onLeave: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shake = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shake.animateTo(0f, spring(0.16f, 320f), initialVelocity = 260f) }
    ScrollingPage(centered = true, spacing = 24.dp) {
        Box(Modifier.fillMaxWidth().arrive(0), Alignment.Center) {
            Box(Modifier.size(150.dp).graphicsLayer { rotationZ = shake.value }.background(cs.errorContainer, MaterialShapes.SoftBurst.toShape()), Alignment.Center) {
                Icon(Icons.Rounded.PriorityHigh, null, Modifier.size(66.dp), cs.onErrorContainer)
            }
        }
        Text(
            str(if (error == "authentication_required") "music_import_auth_required" else "music_import_transfer_error"), Modifier.fillMaxWidth().arrive(1),
            textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
        )
        Box(Modifier.fillMaxWidth().arrive(2), Alignment.Center) { ImportButton(str("onboard_back"), onLeave, Modifier.testTag("importLeave")) }
    }
}
