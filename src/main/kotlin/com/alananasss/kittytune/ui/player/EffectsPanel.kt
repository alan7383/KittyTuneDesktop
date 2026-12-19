@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import com.alananasss.kittytune.core.trackTextInput
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.onClick
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.EscapableAlertDialog
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.KaraokeEngineMode
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.common.SettingsItem
import com.alananasss.kittytune.ui.common.Slider
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.getSettingsShape
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith

data class AudioFxDefinition(
    val id: String,
    val titleKey: String,
    val icon: ImageVector,
    val categoryKey: String,
    val isActive: (AudioEffectsState) -> Boolean,
    val onToggle: (PlayerViewModel, onEarrapeWarning: () -> Unit) -> Unit,
    val onOpenDialog: (() -> Unit)? = null,
    val onSecondaryClick: ((PlayerViewModel) -> Unit)? = null,
    /** Drawn in the error colours while on: an effect that can hurt, not one of the ordinary kind. */
    val isDanger: Boolean = false,
    val presetName: String? = null,
)

private fun AudioFxDefinition.title(): String = presetName ?: str(titleKey)

/** What the effect does on hover, and how to reach its settings when it has any. */
@Composable
private fun AudioFxDefinition.tooltip(): String {
    presetName?.let { return it }
    val description = str("effect_tip_$id")
    return if (onOpenDialog != null) "$description\n${str("effect_tip_adjust")}" else description
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EffectsPanel(viewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    val isPrecise = viewModel.isPreciseSpeedEnabled

    var showBassBoostDialog by remember { mutableStateOf(false) }
    var showEarrapeDialog by remember { mutableStateOf(false) }
    var showEarrapeWarning by remember { mutableStateOf(false) }
    var presetAwaitingWarning by remember { mutableStateOf<String?>(null) }
    var showEightDDialog by remember { mutableStateOf(false) }
    var showMuffledDialog by remember { mutableStateOf(false) }
    var showReverbDialog by remember { mutableStateOf(false) }
    var showRainVolumeDialog by remember { mutableStateOf(false) }
    var showNormalizationDialog by remember { mutableStateOf(false) }
    var showVintageMp3Dialog by remember { mutableStateOf(false) }
    var showVocalRemoverDialog by remember { mutableStateOf(false) }
    var showStemMixer by remember { mutableStateOf(false) }
    var showVocalBoostDialog by remember { mutableStateOf(false) }
    var showFlangerDialog by remember { mutableStateOf(false) }
    var showPartyNextDoorDialog by remember { mutableStateOf(false) }
    var showSuperWideDialog by remember { mutableStateOf(false) }
    var showVinylLoFiDialog by remember { mutableStateOf(false) }
    var showPhaserDialog by remember { mutableStateOf(false) }
    var showMegaphoneDialog by remember { mutableStateOf(false) }
    var showRobotVocoderDialog by remember { mutableStateOf(false) }
    var showChorusDialog by remember { mutableStateOf(false) }
    var showUnderwaterDialog by remember { mutableStateOf(false) }
    var showTranceGateDialog by remember { mutableStateOf(false) }
    var showPingPongDelayDialog by remember { mutableStateOf(false) }
    var showChiptuneDialog by remember { mutableStateOf(false) }
    var showShimmerReverbDialog by remember { mutableStateOf(false) }
    var showRotarySpeakerDialog by remember { mutableStateOf(false) }
    var showTapeSaturationDialog by remember { mutableStateOf(false) }
    var showSubOctaverDialog by remember { mutableStateOf(false) }
    var showEmptyMallDialog by remember { mutableStateOf(false) }
    var showGramophoneDialog by remember { mutableStateOf(false) }
    var showReverseEchoDialog by remember { mutableStateOf(false) }
    var showStadiumDialog by remember { mutableStateOf(false) }
    var showWalkmanDialog by remember { mutableStateOf(false) }
    var showAsmrVocalDialog by remember { mutableStateOf(false) }
    var showNightDriveDialog by remember { mutableStateOf(false) }
    var showStudioEditSheet by remember { mutableStateOf(false) }
    var explorerFilter by remember { mutableStateOf(AudioFxFilter.ALL) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val allEffects = remember {
        listOf(
            AudioFxDefinition(
                id = "bass_boost",
                titleKey = "effect_bass_boost",
                icon = Icons.Rounded.Bolt,
                categoryKey = "category_power_eq",
                isActive = { it.isBassBoostEnabled },
                onToggle = { vm, _ -> vm.toggleBassBoost() },
                onOpenDialog = { showBassBoostDialog = true },
            ),
            AudioFxDefinition(
                id = "sub_octaver",
                titleKey = "effect_sub_octaver",
                icon = Icons.Rounded.Speaker,
                categoryKey = "category_power_eq",
                isActive = { it.isSubOctaverEnabled },
                onToggle = { vm, _ -> vm.toggleSubOctaver() },
                onOpenDialog = { showSubOctaverDialog = true },
            ),
            AudioFxDefinition(
                id = "tape_saturation",
                titleKey = "effect_tape_saturation",
                icon = Icons.Rounded.Whatshot,
                categoryKey = "category_power_eq",
                isActive = { it.isTapeSaturationEnabled },
                onToggle = { vm, _ -> vm.toggleTapeSaturation() },
                onOpenDialog = { showTapeSaturationDialog = true },
            ),
            AudioFxDefinition(
                id = "vocal_boost",
                titleKey = "effect_vocal_boost",
                icon = Icons.Rounded.RecordVoiceOver,
                categoryKey = "category_power_eq",
                isActive = { it.isVocalBoostEnabled },
                onToggle = { vm, _ -> vm.toggleVocalBoost() },
                onOpenDialog = { showVocalBoostDialog = true },
                onSecondaryClick = { showVocalBoostDialog = true },
            ),
            AudioFxDefinition(
                id = "vocal_remover",
                titleKey = "effect_vocal_remover",
                icon = Icons.Rounded.MicOff,
                categoryKey = "category_power_eq",
                isActive = { it.isVocalRemoverEnabled },
                onToggle = { vm, _ -> vm.toggleVocalRemover() },
                onOpenDialog = { showVocalRemoverDialog = true },
                onSecondaryClick = { showVocalRemoverDialog = true },
            ),
            AudioFxDefinition(
                id = "normalization",
                titleKey = "pref_norm_title",
                icon = Icons.AutoMirrored.Rounded.VolumeDown,
                categoryKey = "category_power_eq",
                isActive = { it.isNormalizationEnabled },
                onToggle = { vm, _ -> vm.toggleNormalization() },
                onOpenDialog = { showNormalizationDialog = true },
            ),
            AudioFxDefinition(
                id = "earrape",
                titleKey = "btn_earrape",
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                categoryKey = "category_power_eq",
                isActive = { it.isEarrapeEnabled },
                onToggle = { vm, showWarn ->
                    if (!vm.hasSeenEarrapeWarning()) showWarn() else vm.toggleEarrape()
                },
                onOpenDialog = { showEarrapeDialog = true },
                isDanger = true,
            ),

            AudioFxDefinition(
                id = "eight_d",
                titleKey = "effect_8d",
                icon = Icons.Rounded.SurroundSound,
                categoryKey = "category_spatial",
                isActive = { it.is8DEnabled },
                onToggle = { vm, _ -> vm.toggle8D() },
                onOpenDialog = { showEightDDialog = true },
            ),
            AudioFxDefinition(
                id = "super_wide",
                titleKey = "effect_super_wide",
                icon = Icons.Rounded.SurroundSound,
                categoryKey = "category_spatial",
                isActive = { it.isSuperWideEnabled },
                onToggle = { vm, _ -> vm.toggleSuperWide() },
                onOpenDialog = { showSuperWideDialog = true },
            ),
            AudioFxDefinition(
                id = "chorus",
                titleKey = "effect_chorus",
                icon = Icons.Rounded.Grain,
                categoryKey = "category_spatial",
                isActive = { it.isChorusEnabled },
                onToggle = { vm, _ -> vm.toggleChorus() },
                onOpenDialog = { showChorusDialog = true },
            ),
            AudioFxDefinition(
                id = "flanger",
                titleKey = "effect_flanger",
                icon = Icons.Rounded.Air,
                categoryKey = "category_spatial",
                isActive = { it.isFlangerEnabled },
                onToggle = { vm, _ -> vm.toggleFlanger() },
                onOpenDialog = { showFlangerDialog = true },
            ),
            AudioFxDefinition(
                id = "phaser",
                titleKey = "effect_phaser",
                icon = Icons.Rounded.Waves,
                categoryKey = "category_spatial",
                isActive = { it.isPhaserEnabled },
                onToggle = { vm, _ -> vm.togglePhaser() },
                onOpenDialog = { showPhaserDialog = true },
            ),
            AudioFxDefinition(
                id = "ping_pong",
                titleKey = "effect_ping_pong",
                icon = Icons.Rounded.SyncAlt,
                categoryKey = "category_spatial",
                isActive = { it.isPingPongDelayEnabled },
                onToggle = { vm, _ -> vm.togglePingPongDelay() },
                onOpenDialog = { showPingPongDelayDialog = true },
            ),
            AudioFxDefinition(
                id = "reverse_echo",
                titleKey = "effect_reverse_echo",
                icon = Icons.AutoMirrored.Rounded.CompareArrows,
                categoryKey = "category_spatial",
                isActive = { it.isReverseEchoEnabled },
                onToggle = { vm, _ -> vm.toggleReverseEcho() },
                onOpenDialog = { showReverseEchoDialog = true },
            ),
            AudioFxDefinition(
                id = "reverb",
                titleKey = "effect_reverb",
                icon = Icons.Rounded.GraphicEq,
                categoryKey = "category_spatial",
                isActive = { it.isReverbEnabled },
                onToggle = { vm, _ -> vm.toggleReverb() },
                onOpenDialog = { showReverbDialog = true },
            ),
            AudioFxDefinition(
                id = "shimmer_reverb",
                titleKey = "effect_shimmer_reverb",
                icon = Icons.Rounded.Flare,
                categoryKey = "category_spatial",
                isActive = { it.isShimmerReverbEnabled },
                onToggle = { vm, _ -> vm.toggleShimmerReverb() },
                onOpenDialog = { showShimmerReverbDialog = true },
            ),
            AudioFxDefinition(
                id = "stadium",
                titleKey = "effect_stadium",
                icon = Icons.Rounded.SurroundSound,
                categoryKey = "category_spatial",
                isActive = { it.isStadiumEnabled },
                onToggle = { vm, _ -> vm.toggleStadium() },
                onOpenDialog = { showStadiumDialog = true },
            ),
            AudioFxDefinition(
                id = "rotary_speaker",
                titleKey = "effect_rotary_speaker",
                icon = Icons.AutoMirrored.Rounded.RotateRight,
                categoryKey = "category_spatial",
                isActive = { it.isRotarySpeakerEnabled },
                onToggle = { vm, _ -> vm.toggleRotarySpeaker() },
                onOpenDialog = { showRotarySpeakerDialog = true },
            ),
            AudioFxDefinition(
                id = "asmr_vocal",
                titleKey = "effect_asmr_vocal",
                icon = Icons.Rounded.RecordVoiceOver,
                categoryKey = "category_spatial",
                isActive = { it.isAsmrVocalEnabled },
                onToggle = { vm, _ -> vm.toggleAsmrVocal() },
                onOpenDialog = { showAsmrVocalDialog = true },
            ),
            AudioFxDefinition(
                id = "mono",
                titleKey = "pref_audio_mono",
                icon = Icons.Rounded.Headphones,
                categoryKey = "category_spatial",
                isActive = { it.isMonoEnabled },
                onToggle = { vm, _ -> vm.toggleMono() },
                onOpenDialog = null,
            ),

            AudioFxDefinition(
                id = "rain",
                titleKey = "effect_ambient_sound",
                icon = Icons.Rounded.WaterDrop,
                categoryKey = "category_ambience_filters",
                isActive = { it.isRainEnabled },
                onToggle = { vm, _ -> vm.toggleRain() },
                onOpenDialog = { showRainVolumeDialog = true },
            ),
            AudioFxDefinition(
                id = "underwater",
                titleKey = "effect_underwater",
                icon = Icons.Rounded.Waves,
                categoryKey = "category_ambience_filters",
                isActive = { it.isUnderwaterEnabled },
                onToggle = { vm, _ -> vm.toggleUnderwater() },
                onOpenDialog = { showUnderwaterDialog = true },
            ),
            AudioFxDefinition(
                id = "empty_mall",
                titleKey = "effect_empty_mall",
                icon = Icons.Rounded.Storefront,
                categoryKey = "category_ambience_filters",
                isActive = { it.isEmptyMallEnabled },
                onToggle = { vm, _ -> vm.toggleEmptyMall() },
                onOpenDialog = { showEmptyMallDialog = true },
            ),
            AudioFxDefinition(
                id = "party_next_door",
                titleKey = "effect_party_next_door",
                icon = Icons.Rounded.MeetingRoom,
                categoryKey = "category_ambience_filters",
                isActive = { it.isPartyNextDoorEnabled },
                onToggle = { vm, _ -> vm.togglePartyNextDoor() },
                onOpenDialog = { showPartyNextDoorDialog = true },
            ),
            AudioFxDefinition(
                id = "night_drive",
                titleKey = "effect_night_drive",
                icon = Icons.Rounded.DirectionsCar,
                categoryKey = "category_ambience_filters",
                isActive = { it.isNightDriveEnabled },
                onToggle = { vm, _ -> vm.toggleNightDrive() },
                onOpenDialog = { showNightDriveDialog = true },
            ),
            AudioFxDefinition(
                id = "muffled",
                titleKey = "effect_muffled",
                icon = Icons.Rounded.BlurOn,
                categoryKey = "category_ambience_filters",
                isActive = { it.isMuffledEnabled },
                onToggle = { vm, _ -> vm.toggleMuffled() },
                onOpenDialog = { showMuffledDialog = true },
            ),

            AudioFxDefinition(
                id = "cassette_walkman",
                titleKey = "effect_cassette_walkman",
                icon = Icons.Rounded.Radio,
                categoryKey = "category_retro_vintage",
                isActive = { it.isWalkmanEnabled },
                onToggle = { vm, _ -> vm.toggleWalkman() },
                onOpenDialog = { showWalkmanDialog = true },
            ),
            AudioFxDefinition(
                id = "vinyl_lofi",
                titleKey = "effect_vinyl_lofi",
                icon = Icons.Rounded.Album,
                categoryKey = "category_retro_vintage",
                isActive = { it.isVinylLoFiEnabled },
                onToggle = { vm, _ -> vm.toggleVinylLoFi() },
                onOpenDialog = { showVinylLoFiDialog = true },
            ),
            AudioFxDefinition(
                id = "gramophone",
                titleKey = "effect_gramophone",
                icon = Icons.Rounded.History,
                categoryKey = "category_retro_vintage",
                isActive = { it.isGramophoneEnabled },
                onToggle = { vm, _ -> vm.toggleGramophone() },
                onOpenDialog = { showGramophoneDialog = true },
            ),
            AudioFxDefinition(
                id = "vintage_mp3",
                titleKey = "effect_vintage_mp3",
                icon = Icons.Rounded.Radio,
                categoryKey = "category_retro_vintage",
                isActive = { it.isVintageMp3Enabled },
                onToggle = { vm, _ -> vm.toggleVintageMp3() },
                onOpenDialog = { showVintageMp3Dialog = true },
            ),
            AudioFxDefinition(
                id = "chiptune",
                titleKey = "effect_chiptune",
                icon = Icons.Rounded.Gamepad,
                categoryKey = "category_retro_vintage",
                isActive = { it.isChiptuneEnabled },
                onToggle = { vm, _ -> vm.toggleChiptune() },
                onOpenDialog = { showChiptuneDialog = true },
            ),
            AudioFxDefinition(
                id = "megaphone",
                titleKey = "effect_megaphone",
                icon = Icons.Rounded.Campaign,
                categoryKey = "category_retro_vintage",
                isActive = { it.isMegaphoneEnabled },
                onToggle = { vm, _ -> vm.toggleMegaphone() },
                onOpenDialog = { showMegaphoneDialog = true },
            ),
            AudioFxDefinition(
                id = "robot_vocoder",
                titleKey = "effect_robot_vocoder",
                icon = Icons.Rounded.SmartToy,
                categoryKey = "category_retro_vintage",
                isActive = { it.isRobotVocoderEnabled },
                onToggle = { vm, _ -> vm.toggleRobotVocoder() },
                onOpenDialog = { showRobotVocoderDialog = true },
            ),
            AudioFxDefinition(
                id = "trance_gate",
                titleKey = "effect_trance_gate",
                icon = Icons.Rounded.ElectricBolt,
                categoryKey = "category_retro_vintage",
                isActive = { it.isTranceGateEnabled },
                onToggle = { vm, _ -> vm.toggleTranceGate() },
                onOpenDialog = { showTranceGateDialog = true },
            ),
            // The song split into vocals, drums, bass and the rest, each at its own level (tester's list, 95).
            AudioFxDefinition(
                id = "stem_mixer",
                titleKey = "stems_tile",
                icon = Icons.Rounded.Tune,
                categoryKey = "category_power_eq",
                isActive = { com.alananasss.kittytune.audio.ai.stems.StemMixer.enabled },
                onToggle = { vm, _ ->
                    if (com.alananasss.kittytune.audio.ai.stems.StemMixer.enabled) {
                        com.alananasss.kittytune.audio.ai.stems.StemMixer.enabled = false
                        com.alananasss.kittytune.audio.ai.stems.StemSeparator.cancel()
                    } else showStemMixer = true
                },
                onOpenDialog = { showStemMixer = true },
                onSecondaryClick = { showStemMixer = true },
            )
        )
    }

    // Every effect runs on protected tracks too: the CDM hands back plaintext samples, so the
    // whole DSP chain is in the path.
    // Saved presets have their own cards above; the grid and the full list hold effects.
    val availableEffects = allEffects
    val pinnedTiles = remember(viewModel.pinnedAudioFx, availableEffects) {
        viewModel.pinnedAudioFx.mapNotNull { id -> availableEffects.find { it.id == id } }
    }

    if (showStudioEditSheet) {
        AudioFxExplorer(
            viewModel = viewModel,
            effects = allEffects,
            initialFilter = explorerFilter,
            onToggle = { fx -> fx.onToggle(viewModel) { showEarrapeWarning = true } },
            onDismiss = { showStudioEditSheet = false },
            modifier = modifier,
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
        ) {
            // The tab already says what this is, so the speed card leads (issue #66).
            SpeedCard(viewModel, allowPitch = true)
            Spacer(Modifier.height(24.dp))
            // With nothing saved the section would only hold a hint; the Save button at the bottom is enough.
            AudioFxPresetsSection(
                viewModel = viewModel,
                onNeedsEarrapeWarning = { name ->
                    presetAwaitingWarning = name
                    showEarrapeWarning = true
                },
                showSaveDialog = showSavePresetDialog,
                onDismissSaveDialog = { showSavePresetDialog = false },
            )
            if (viewModel.audioFxPresets.isNotEmpty()) Spacer(Modifier.height(24.dp))

            // Special Effects Header
            val activeCount = allEffects.count { it.isActive(viewModel.effectsState) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp, start = 4.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = str("player_special_effects"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val badgeAlpha by animateFloatAsState(
                            targetValue = if (activeCount > 0) 1f else 0f,
                            label = "badgeAlpha"
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            onClick = {
                                if (activeCount > 0) {
                                    explorerFilter = AudioFxFilter.ACTIVE
                                    showStudioEditSheet = true
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.alpha(badgeAlpha),
                        ) {
                            Text(
                                if (activeCount > 0) str("fx_active_count", activeCount) else str("fx_active_count", 0),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = str("audio_fx_long_press_hint"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    )
                }

                val resetAlpha by animateFloatAsState(
                    targetValue = if (activeCount > 0) 1f else 0f,
                    label = "resetAlpha"
                )
                Tip(str("btn_reset")) {
                    IconButton(
                        onClick = { viewModel.resetAllEffects() },
                        shapes = IconButtonDefaults.shapes(),
                        enabled = activeCount > 0,
                        modifier = Modifier.size(36.dp).alpha(resetAlpha)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = str("btn_reset"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }


            if (pinnedTiles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = str("edit_tiles_subtitle"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                // Every pinned effect at once, in the panel's own scroll. They used to be split into pages of
                // six, which on a full screen meant flipping pages with half the screen empty below, and in a
                // window meant two ways of moving through one list (issue #66).
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    pinnedTiles.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowItems.forEach { fx ->
                                key(fx.id) {
                                    val isActive = fx.isActive(viewModel.effectsState)
                                    FxTile(
                                        label = fx.title(),
                                        icon = fx.icon,
                                        isActive = isActive,
                                        onClick = { fx.onToggle(viewModel) { showEarrapeWarning = true } },
                                        onLongClick = fx.onOpenDialog,
                                        onSecondaryClick = fx.onSecondaryClick?.let { { it(viewModel) } },
                                        modifier = if (rowItems.size == 1) Modifier.fillMaxWidth() else Modifier.weight(1f),
                                        isDanger = fx.isDanger,
                                        tooltip = fx.tooltip(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            AudioFxExportCard(viewModel, allEffects, onOpen = { showExportDialog = true })
            Spacer(Modifier.height(10.dp))

            AudioFxActionsRow(
                onSave = { showSavePresetDialog = true },
                onExplore = {
                    explorerFilter = AudioFxFilter.ALL
                    showStudioEditSheet = true
                },
            )
        }
    }

    // ── Dialogs ──
    AudioFxExportNotifier()
    if (showExportDialog) {
        AudioFxExportDialog(viewModel, allEffects, onDismiss = { showExportDialog = false })
    }

    if (showBassBoostDialog) {
        BassBoostDialog(viewModel = viewModel, onDismiss = { showBassBoostDialog = false })
    }

    if (showEarrapeDialog) {
        EarrapeDialog(viewModel = viewModel, onShowWarning = { showEarrapeWarning = true }, onDismiss = { showEarrapeDialog = false })
    }

    if (showEarrapeWarning) {
        EarrapeWarningDialog(
            viewModel = viewModel,
            onConfirm = {
                val presetName = presetAwaitingWarning
                if (presetName == null) viewModel.toggleEarrape() else viewModel.toggleAudioFxPreset(presetName)
            },
            onDismiss = {
                showEarrapeWarning = false
                presetAwaitingWarning = null
            },
        )
    }

    if (showEightDDialog) {
        EightDDialog(viewModel = viewModel, onDismiss = { showEightDDialog = false })
    }

    if (showMuffledDialog) {
        MuffledDialog(viewModel = viewModel, onDismiss = { showMuffledDialog = false })
    }

    if (showReverbDialog) {
        ReverbDialog(viewModel = viewModel, onDismiss = { showReverbDialog = false })
    }

    if (showRainVolumeDialog) {
        AmbientSoundscapeDialog(viewModel = viewModel, onDismiss = { showRainVolumeDialog = false })
    }

    if (showNormalizationDialog) {
        NormalizationDialog(viewModel = viewModel, onDismiss = { showNormalizationDialog = false })
    }

    if (showVintageMp3Dialog) {
        VintageMp3Dialog(viewModel = viewModel, onDismiss = { showVintageMp3Dialog = false })
    }

    if (showStemMixer) {
        StemMixerDialog(viewModel = viewModel, onDismiss = { showStemMixer = false })
    }
    if (showVocalRemoverDialog) {
        VocalRemoverDialog(viewModel = viewModel, onDismiss = { showVocalRemoverDialog = false })
    }

    if (showVocalBoostDialog) {
        VocalBoostDialog(viewModel = viewModel, onDismiss = { showVocalBoostDialog = false })
    }

    if (showFlangerDialog) {
        FlangerDialog(viewModel = viewModel, onDismiss = { showFlangerDialog = false })
    }

    if (showPartyNextDoorDialog) {
        PartyNextDoorDialog(viewModel = viewModel, onDismiss = { showPartyNextDoorDialog = false })
    }

    if (showSuperWideDialog) {
        SuperWideDialog(viewModel = viewModel, onDismiss = { showSuperWideDialog = false })
    }

    if (showVinylLoFiDialog) {
        VinylLoFiDialog(viewModel = viewModel, onDismiss = { showVinylLoFiDialog = false })
    }

    if (showPhaserDialog) {
        PhaserDialog(viewModel = viewModel, onDismiss = { showPhaserDialog = false })
    }

    if (showMegaphoneDialog) {
        MegaphoneDialog(viewModel = viewModel, onDismiss = { showMegaphoneDialog = false })
    }

    if (showRobotVocoderDialog) {
        RobotVocoderDialog(viewModel = viewModel, onDismiss = { showRobotVocoderDialog = false })
    }

    if (showChorusDialog) {
        ChorusDialog(viewModel = viewModel, onDismiss = { showChorusDialog = false })
    }

    if (showUnderwaterDialog) {
        UnderwaterDialog(viewModel = viewModel, onDismiss = { showUnderwaterDialog = false })
    }

    if (showTranceGateDialog) {
        TranceGateDialog(viewModel = viewModel, onDismiss = { showTranceGateDialog = false })
    }

    if (showPingPongDelayDialog) {
        PingPongDelayDialog(viewModel = viewModel, onDismiss = { showPingPongDelayDialog = false })
    }

    if (showChiptuneDialog) {
        ChiptuneDialog(viewModel = viewModel, onDismiss = { showChiptuneDialog = false })
    }

    if (showShimmerReverbDialog) {
        ShimmerReverbDialog(viewModel = viewModel, onDismiss = { showShimmerReverbDialog = false })
    }

    if (showRotarySpeakerDialog) {
        RotarySpeakerDialog(viewModel = viewModel, onDismiss = { showRotarySpeakerDialog = false })
    }

    if (showTapeSaturationDialog) {
        TapeSaturationDialog(viewModel = viewModel, onDismiss = { showTapeSaturationDialog = false })
    }

    if (showSubOctaverDialog) {
        SubOctaverDialog(viewModel = viewModel, onDismiss = { showSubOctaverDialog = false })
    }

    if (showEmptyMallDialog) {
        EmptyMallDialog(viewModel = viewModel, onDismiss = { showEmptyMallDialog = false })
    }

    if (showGramophoneDialog) {
        GramophoneDialog(viewModel = viewModel, onDismiss = { showGramophoneDialog = false })
    }

    if (showReverseEchoDialog) {
        ReverseEchoDialog(viewModel = viewModel, onDismiss = { showReverseEchoDialog = false })
    }

    if (showStadiumDialog) {
        StadiumDialog(viewModel = viewModel, onDismiss = { showStadiumDialog = false })
    }

    if (showWalkmanDialog) {
        WalkmanDialog(viewModel = viewModel, onDismiss = { showWalkmanDialog = false })
    }

    if (showAsmrVocalDialog) {
        AsmrVocalDialog(viewModel = viewModel, onDismiss = { showAsmrVocalDialog = false })
    }

    if (showNightDriveDialog) {
        NightDriveDialog(viewModel = viewModel, onDismiss = { showNightDriveDialog = false })
    }
}

// ── FxTile ──
/**
 * One effect: its icon over its name, in the app's colours.
 *
 * Every effect used to carry a colour of its own, a purple, an orange, a lime, and was drawn in it when on, with
 * its icon in it when off. A panel of those was a row of unrelated neons, and the text on some of them hardly
 * read. They are all the theme's now, so what is on is the one thing that stands out; only an effect that can
 * hurt, [isDanger], is drawn apart.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FxTile(
    label: String,
    icon: ImageVector,
    isActive: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onSecondaryClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    isDanger: Boolean = false,
    tooltip: String = "",
) {
    val scheme = MaterialTheme.colorScheme
    val activeContainer = if (isDanger) scheme.errorContainer else scheme.secondaryContainer
    val activeContent = if (isDanger) scheme.onErrorContainer else scheme.onSecondaryContainer
    val containerColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isActive,
        selectedColor = activeContainer,
        unselectedColor = scheme.surfaceContainerHigh,
        animationSpec = tween(250),
        label = "containerColor",
    )
    val contentColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isActive,
        selectedColor = activeContent,
        unselectedColor = scheme.onSurface,
        animationSpec = tween(250),
        label = "contentColor",
    )
    val iconColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isActive,
        selectedColor = activeContent,
        unselectedColor = scheme.onSurfaceVariant,
        animationSpec = tween(250),
        label = "iconColor",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isActive) 1.12f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "iconScale"
    )

    val interactionSource = remember { MutableInteractionSource() }
    var longPressConsumed by remember { mutableStateOf(false) }

    if (onLongClick != null) {
        LaunchedEffect(interactionSource, onLongClick) {
            var longPressJob: Job? = null
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        longPressConsumed = false
                        longPressJob = launch {
                            delay(500)
                            longPressConsumed = true
                            onLongClick()
                        }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        longPressJob?.cancel()
                    }
                }
            }
        }
    }

    // The weight or width lands on this box: the tooltip's own wrapper sits between it and the button.
    Box(modifier) {
        Tip(tooltip) {
            FilledTonalButton(
                onClick = {
                    if (!longPressConsumed) onClick()
                    longPressConsumed = false
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .semantics {
                        selected = isActive
                        if (onLongClick != null) {
                            this.onLongClick {
                                onLongClick()
                                true
                            }
                        }
                    }
                    .onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) {
                        if (onSecondaryClick != null) {
                            onSecondaryClick()
                        } else {
                            onLongClick?.invoke()
                        }
                    },
                shapes = ButtonShapes(RoundedCornerShape(22.dp), RoundedCornerShape(14.dp)),
                interactionSource = interactionSource,
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = containerColor, contentColor = contentColor),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier
                            .size(26.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        lineHeight = 14.sp,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Playback speed: the value, whether the pitch moves with it, and the slider. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeedCard(viewModel: PlayerViewModel, allowPitch: Boolean = true) {
    val state = viewModel.playbackControls
    val local = allowPitch && viewModel.supportsPitchControl
    val isPitchActive = allowPitch && state.isPitchEnabled
    val isLinked = state.isPitchEnabled && state.fixedPitch == null
    var panel by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    val speedLabel = str("fx_export_speed")
    val pitchLabel = str("player_pitch")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Speed, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = speedText(state.speed),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = local) { editing = speedLabel }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (state.speed != 1f) {
                    Tip(str("fx_reset_speed")) {
                        IconButton(onClick = { viewModel.setCustomSpeed(1f) }, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = str("fx_reset_speed"), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                val pitchContainerColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
                    selected = isPitchActive,
                    selectedColor = MaterialTheme.colorScheme.primary,
                    unselectedColor = MaterialTheme.colorScheme.surface,
                    animationSpec = spring(),
                    label = "pitchContainer",
                )
                val pitchContentColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
                    selected = isPitchActive,
                    selectedColor = MaterialTheme.colorScheme.onPrimary,
                    unselectedColor = MaterialTheme.colorScheme.onSurface,
                    animationSpec = spring(),
                    label = "pitchContent",
                )
                Surface(
                    onClick = { viewModel.togglePitchEnabled(!isPitchActive) },
                    enabled = local,
                    shape = CircleShape,
                    color = pitchContainerColor,
                    contentColor = pitchContentColor
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedVisibility(visible = isPitchActive) {
                            Row {
                                Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                            }
                        }
                        val pillText = if (isPitchActive && state.fixedPitch != null) {
                            "$pitchLabel · ${speedText(state.playbackPitch)}"
                        } else {
                            pitchLabel
                        }
                        Text(text = pillText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
                if (local) {
                    Spacer(Modifier.width(4.dp))
                    Tip(str("speed_pitch_controls")) {
                        IconButton(onClick = { panel = true }, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.Rounded.Settings, contentDescription = str("speed_pitch_controls"))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Slider(
            value = state.speed,
            onValueChange = { viewModel.setCustomSpeed(it) },
            valueRange = 0.5f..2.0f,
            steps = viewModel.multiplierSteps(state.speed),
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (!local) return
    if (panel) {
        SpeedPitchDialog(
            viewModel = viewModel,
            speedLabel = speedLabel,
            pitchLabel = pitchLabel,
            onEditRatio = { editing = it },
            onDismiss = { panel = false },
        )
    }
    editing?.let { label ->
        val pitch = label == pitchLabel
        val current = if (pitch) state.playbackPitch else state.speed
        var input by remember(label, current) { mutableStateOf(formatMultiplier(current)) }
        val value = parsePlaybackRatio(input)
        val leading = ButtonGroupDefaults.connectedLeadingButtonShapes()
        val trailing = ButtonGroupDefaults.connectedTrailingButtonShapes()
        BackHandler { editing = null }
        BasicAlertDialog(
            onDismissRequest = { editing = null },
            modifier = Modifier.padding(24.dp).widthIn(max = 400.dp).fillMaxWidth(),
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(
                            Modifier.size(44.dp).clip(MaterialShapes.Cookie9Sided.toShape())
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (pitch) Icons.Rounded.MusicNote else Icons.Rounded.Speed,
                                null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Text(label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                    }
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth().trackTextInput(),
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        isError = value == null,
                        shape = RoundedCornerShape(16.dp),
                        supportingText = { Text(str("multiplier_range_hint")) },
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        FilledTonalButton(
                            onClick = { editing = null },
                            shapes = ButtonShapes(leading.shape, leading.pressedShape),
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) { Text(str("btn_cancel"), maxLines = 1) }
                        Button(
                            enabled = value != null,
                            shapes = ButtonShapes(trailing.shape, trailing.pressedShape),
                            modifier = Modifier.weight(1.4f).height(52.dp),
                            onClick = {
                                value?.let { if (pitch) viewModel.changePitch(it) else viewModel.setExactSpeed(it) }
                                editing = null
                            },
                        ) { Text(str("btn_ok"), maxLines = 1) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedPitchDialog(
    viewModel: PlayerViewModel,
    speedLabel: String = str("fx_export_speed"),
    pitchLabel: String = str("player_pitch"),
    onEditRatio: (String) -> Unit = {},
    onDismiss: () -> Unit = {},
) {
    val state = viewModel.playbackControls
    val isLinked = state.isPitchEnabled && state.fixedPitch == null
    val scheme = MaterialTheme.colorScheme
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(state.speed, state.playbackPitch, state.isPitchEnabled) {
        rotation.animateTo(rotation.value + 30f, spring(dampingRatio = 0.55f, stiffness = 180f))
    }

    BackHandler(onBack = onDismiss)
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.padding(24.dp).widthIn(max = 520.dp).fillMaxWidth(),
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(shape = RoundedCornerShape(36.dp), color = scheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().heightIn(max = 780.dp).padding(16.dp)) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))
                            .background(scheme.primaryContainer).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Box(
                                Modifier.size(64.dp)
                                    .graphicsLayer { rotationZ = rotation.value }
                                    .clip(MaterialShapes.Cookie9Sided.toShape())
                                    .background(scheme.onPrimaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Speed,
                                    null,
                                    tint = scheme.primaryContainer,
                                    modifier = Modifier.size(30.dp).graphicsLayer { rotationZ = -rotation.value },
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    str("speed_pitch_controls"),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = scheme.onPrimaryContainer,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        onClick = { onEditRatio(speedLabel) },
                                        shape = CircleShape,
                                        color = scheme.onPrimaryContainer.copy(alpha = 0.12f),
                                        contentColor = scheme.onPrimaryContainer,
                                    ) {
                                        Text(
                                            "$speedLabel · ${speedText(state.speed)}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        )
                                    }
                                    Surface(
                                        onClick = { onEditRatio(pitchLabel) },
                                        shape = CircleShape,
                                        color = scheme.onPrimaryContainer.copy(alpha = 0.12f),
                                        contentColor = scheme.onPrimaryContainer,
                                    ) {
                                        Text(
                                            "$pitchLabel · ${speedText(state.playbackPitch)}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SpeedPitchSliderRow(
                            shape = getSettingsShape(3, 0),
                            icon = Icons.Rounded.Speed,
                            label = speedLabel,
                            value = state.speed,
                            steps = viewModel.multiplierSteps(state.speed),
                            onEdit = { onEditRatio(speedLabel) },
                            onValueChange = viewModel::setCustomSpeed,
                        )
                        SpeedPitchSliderRow(
                            shape = getSettingsShape(3, 1),
                            icon = Icons.Rounded.MusicNote,
                            label = pitchLabel,
                            value = state.playbackPitch,
                            steps = viewModel.multiplierSteps(state.playbackPitch),
                            onEdit = { onEditRatio(pitchLabel) },
                            onValueChange = { viewModel.changePitch(viewModel.snapRatio(it)) },
                        )
                        SettingsItem(
                            shape = getSettingsShape(3, 2),
                            title = str("speed_pitch_link"),
                            subtitle = str("speed_pitch_hint"),
                            icon = if (isLinked) Icons.Rounded.Link else Icons.Rounded.LinkOff,
                            hasSwitch = true,
                            switchState = isLinked,
                            onSwitchChange = viewModel::linkPitch,
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            str("speed_pitch_step"),
                            modifier = Modifier.padding(start = 16.dp),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.primary,
                        )
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ExpressiveConnectedButtonGroup(
                                options = listOf(15, 30, 60),
                                selectedOption = viewModel.speedIntervals,
                                onOptionSelected = viewModel::selectSpeedStep,
                                fillMaxWidth = true,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                checkedContainerColor = scheme.primary,
                                uncheckedContainerColor = scheme.surfaceBright,
                                checkedContentColor = scheme.onPrimary,
                                uncheckedContentColor = scheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                iconProvider = { n ->
                                    if (viewModel.speedIntervals == n) {
                                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                                    }
                                },
                                labelProvider = { n ->
                                    Text(
                                        "${formatMultiplier(1.5f / n)}×",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                val leading = ButtonGroupDefaults.connectedLeadingButtonShapes()
                val trailing = ButtonGroupDefaults.connectedTrailingButtonShapes()
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    Box(Modifier.weight(1f)) {
                        Tip(str("reset_speed_pitch")) {
                            FilledTonalButton(
                                onClick = viewModel::resetPlaybackRatios,
                                shapes = ButtonShapes(leading.shape, leading.pressedShape),
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                            ) {
                                Icon(Icons.Rounded.RestartAlt, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(str("btn_reset"), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            }
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        shapes = ButtonShapes(trailing.shape, trailing.pressedShape),
                        modifier = Modifier.weight(1.5f).height(56.dp),
                    ) {
                        Text(str("btn_close"), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedPitchSliderRow(
    shape: androidx.compose.ui.graphics.Shape,
    icon: ImageVector,
    label: String,
    value: Float,
    steps: Int,
    onEdit: () -> Unit,
    onValueChange: (Float) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(modifier = Modifier.size(42.dp), shape = CircleShape, color = scheme.secondaryContainer) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, modifier = Modifier.size(24.dp), tint = scheme.onSecondaryContainer)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                Surface(
                    onClick = onEdit,
                    shape = CircleShape,
                    color = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(14.dp))
                        Text(speedText(value), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Slider(
                value = value.coerceIn(0.5f, 2f),
                onValueChange = onValueChange,
                valueRange = 0.5f..2f,
                steps = steps,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun DraggablePinnedTilesGrid(
    pinnedList: List<String>,
    allEffects: List<AudioFxDefinition>,
    viewModel: PlayerViewModel,
    onDragStateChanged: (Boolean) -> Unit = {},
    onRemoveFx: (String) -> Unit
) {
    val density = LocalDensity.current

    var currentOrder by remember(pinnedList) { mutableStateOf(pinnedList) }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragTouchOffsetInItem by remember { mutableStateOf(Offset.Zero) }
    var currentFingerPos by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(draggedId) {
        onDragStateChanged(draggedId != null)
    }

    val pinnedDefs = remember(currentOrder, allEffects) {
        currentOrder.mapNotNull { id -> allEffects.find { it.id == id } }
    }

    if (pinnedDefs.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = str("edit_tiles_subtitle"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val spacingDp = 10.dp
    val itemHeightDp = 76.dp

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val totalWidthPx = constraints.maxWidth.toFloat()
        val spacingPx = with(density) { spacingDp.toPx() }
        val itemHeightPx = with(density) { itemHeightDp.toPx() }
        val itemWidthPx = (totalWidthPx - spacingPx) / 2f
        val itemWidthDp = with(density) { itemWidthPx.toDp() }

        val totalRows = (currentOrder.size + 1) / 2
        val totalHeightDp = if (totalRows == 0) 0.dp else (itemHeightDp * totalRows + spacingDp * (totalRows - 1))

        Box(modifier = Modifier.fillMaxWidth().height(totalHeightDp)) {
            pinnedDefs.forEach { fx ->
                val index = currentOrder.indexOf(fx.id)
                if (index == -1) return@forEach

                val isDragging = draggedId == fx.id

                val slotCol = index % 2
                val slotRow = index / 2
                val slotXPx = slotCol * (itemWidthPx + spacingPx)
                val slotYPx = slotRow * (itemHeightPx + spacingPx)

                val targetXPx = if (isDragging) (currentFingerPos.x - dragTouchOffsetInItem.x) else slotXPx
                val targetYPx = if (isDragging) (currentFingerPos.y - dragTouchOffsetInItem.y) else slotYPx

                val animatedXPx by animateFloatAsState(
                    targetValue = targetXPx,
                    animationSpec = if (isDragging) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                    label = "itemX_${fx.id}"
                )
                val animatedYPx by animateFloatAsState(
                    targetValue = targetYPx,
                    animationSpec = if (isDragging) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                    label = "itemY_${fx.id}"
                )

                val scale by animateFloatAsState(
                    targetValue = if (isDragging) 1.08f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy),
                    label = "itemScale_${fx.id}"
                )
                val zIndex = if (isDragging) 100f else 1f

                Box(
                    modifier = Modifier
                        .offset { IntOffset(animatedXPx.roundToInt(), animatedYPx.roundToInt()) }
                        .width(itemWidthDp)
                        .height(itemHeightDp)
                        .zIndex(zIndex)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            shadowElevation = if (isDragging) 16.dp.toPx() else 0f
                            shape = RoundedCornerShape(22.dp)
                            clip = false
                        }
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offsetInItem ->
                                    val curIdx = currentOrder.indexOf(fx.id)
                                    if (curIdx != -1) {
                                        val col = curIdx % 2
                                        val row = curIdx / 2
                                        val itemOriginX = col * (itemWidthPx + spacingPx)
                                        val itemOriginY = row * (itemHeightPx + spacingPx)

                                        draggedId = fx.id
                                        dragTouchOffsetInItem = offsetInItem
                                        currentFingerPos = Offset(itemOriginX + offsetInItem.x, itemOriginY + offsetInItem.y)
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    if (draggedId == fx.id) {
                                        currentFingerPos += dragAmount

                                        val hoveredCol = if (currentFingerPos.x > totalWidthPx / 2f) 1 else 0
                                        val maxRow = (currentOrder.size - 1) / 2
                                        val hoveredRow = (currentFingerPos.y / (itemHeightPx + spacingPx)).toInt().coerceIn(0, maxRow)
                                        val targetIdx = (hoveredRow * 2 + hoveredCol).coerceIn(0, currentOrder.lastIndex)

                                        val curIdx = currentOrder.indexOf(fx.id)
                                        if (curIdx != -1 && targetIdx != curIdx) {
                                            val updated = currentOrder.toMutableList().apply {
                                                removeAt(curIdx)
                                                add(targetIdx, fx.id)
                                            }
                                            currentOrder = updated
                                        }
                                    }
                                },
                                onDragEnd = {
                                    if (draggedId == fx.id) {
                                        viewModel.updatePinnedAudioFx(currentOrder)
                                        draggedId = null
                                    }
                                },
                                onDragCancel = {
                                    if (draggedId == fx.id) {
                                        viewModel.updatePinnedAudioFx(currentOrder)
                                        draggedId = null
                                    }
                                }
                            )
                        }
                ) {
                    ActiveQSTile(
                        fx = fx,
                        isActive = fx.isActive(viewModel.effectsState),
                        onRemove = { onRemoveFx(fx.id) }
                    )
                }
            }
        }
    }
}

// ── ActiveQSTile (Matching Android ActiveQSTile) ──
@Composable
fun ActiveQSTile(
    fx: AudioFxDefinition,
    isActive: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val activeColor = if (fx.isDanger) scheme.errorContainer else scheme.secondaryContainer
    val activeContentColor = if (fx.isDanger) scheme.onErrorContainer else scheme.onSecondaryContainer

    val containerColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isActive,
        selectedColor = activeColor,
        unselectedColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = tween(250),
        label = "activeContainerColor",
    )
    val contentColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isActive,
        selectedColor = activeContentColor,
        unselectedColor = MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(250),
        label = "activeContentColor",
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isActive) activeContentColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = fx.icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = if (isActive) activeContentColor else MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = fx.title(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onRemove,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(30.dp).testTag("audio-fx-remove-${fx.id}")
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(22.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = str("menu_remove"),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

// ── AvailableCategorySection (Matching Android Category Section) ──
@Composable
private fun BassBoostDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Bolt, null) },
        title = { Text(str("effect_bass_boost")) },
        text = {
            Column {
                Text(
                    str("label_intensity", (viewModel.effectsState.bassBoostIntensity * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(16.dp))
                Slider(
                    value = drivePosition(viewModel.effectsState.bassBoostIntensity, 2),
                    onValueChange = {
                        viewModel.setBassBoostIntensity(driveValue(it, 2))
                        if (!viewModel.effectsState.isBassBoostEnabled) viewModel.toggleBassBoost()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                val presets = remember {
                    listOf(
                        0.5f to "50%",
                        1.0f to "100%",
                        2.0f to "200%",
                        5.0f to "500%"
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - viewModel.effectsState.bassBoostIntensity) < 0.001f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (value, _) ->
                        viewModel.setBassBoostIntensity(value)
                        if (!viewModel.effectsState.isBassBoostEnabled) viewModel.toggleBassBoost()
                    },
                    labelProvider = { (_, label) ->
                        Text(text = label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

private fun driveValue(position: Float, exponent: Int): Float {
    val x = position.coerceIn(0f, 1f)
    return 5f * x * x * (if (exponent == 3) x else 1f)
}

private fun drivePosition(value: Float, exponent: Int): Float =
    Math.pow((value / 5f).coerceIn(0f, 1f).toDouble(), 1.0 / exponent).toFloat()

@Composable
private fun EarrapeDialog(viewModel: PlayerViewModel, onShowWarning: () -> Unit, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Rounded.VolumeUp, null) },
        title = { Text(str("btn_earrape")) },
        text = {
            Column {
                Text(
                    str("label_intensity", (viewModel.effectsState.earrapeIntensity * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(16.dp))
                Slider(
                    value = drivePosition(viewModel.effectsState.earrapeIntensity, 3),
                    onValueChange = {
                        viewModel.setEarrapeIntensity(driveValue(it, 3))
                        if (!viewModel.effectsState.isEarrapeEnabled) {
                            if (!viewModel.hasSeenEarrapeWarning()) onShowWarning() else viewModel.toggleEarrape()
                        }
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                val presets = remember {
                    listOf(
                        0.5f to "50%",
                        1.0f to "100%",
                        2.0f to "200%",
                        5.0f to "500%"
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - viewModel.effectsState.earrapeIntensity) < 0.001f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (value, _) ->
                        viewModel.setEarrapeIntensity(value)
                        if (!viewModel.effectsState.isEarrapeEnabled) {
                            if (!viewModel.hasSeenEarrapeWarning()) onShowWarning() else viewModel.toggleEarrape()
                        }
                    },
                    labelProvider = { (_, label) ->
                        Text(text = label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun EarrapeWarningDialog(viewModel: PlayerViewModel, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var countdown by remember { mutableStateOf(5) }
    LaunchedEffect(Unit) {
        while (countdown > 0) {
            delay(1000)
            countdown--
        }
    }
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("warning_title")) },
        text = { Text(str("earrape_warning")) },
        confirmButton = {
            TextButton(shapes = ButtonDefaults.shapes(),
                onClick = {
                    viewModel.setHasSeenEarrapeWarning(true)
                    onConfirm()
                    onDismiss()
                },
                enabled = countdown == 0
            ) {
                Text(if (countdown > 0) "${str("btn_ok")} (${countdown}s)" else str("btn_ok"))
            }
        },
        dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_cancel")) } }
    )
}

@Composable
private fun EightDDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SurroundSound, null) },
        title = { Text(str("effect_8d")) },
        text = {
            Column {
                Text(
                    str("label_speed_8d", (viewModel.effectsState.eightDSpeed * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(16.dp))
                Slider(
                    value = viewModel.effectsState.eightDSpeed,
                    onValueChange = {
                        viewModel.setEightDSpeed(it)
                        if (!viewModel.effectsState.is8DEnabled) viewModel.toggle8D()
                    },
                    valueRange = 0f..1f
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun MuffledDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.BlurOn, null) },
        title = { Text(str("effect_muffled")) },
        text = {
            Column {
                Text(
                    str("label_cutoff", (viewModel.effectsState.muffledIntensity * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(16.dp))
                Slider(
                    value = viewModel.effectsState.muffledIntensity,
                    onValueChange = {
                        viewModel.setMuffledIntensity(it)
                        if (!viewModel.effectsState.isMuffledEnabled) viewModel.toggleMuffled()
                    },
                    valueRange = 0f..1f
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun ReverbDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.GraphicEq, null) },
        title = { Text(str("effect_reverb")) },
        text = {
            Column {
                Text(
                    str("label_intensity", (viewModel.effectsState.reverbIntensity * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(16.dp))
                Slider(
                    value = viewModel.effectsState.reverbIntensity,
                    onValueChange = {
                        viewModel.setReverbIntensity(it)
                        if (!viewModel.effectsState.isReverbEnabled) viewModel.toggleReverb()
                    },
                    valueRange = 0f..1f
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun AmbientSoundscapeDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.WaterDrop, null) },
        title = { Text(str("effect_ambient_sound")) },
        text = {
            Column {
                val currentType = viewModel.effectsState.ambientType
                val volume = viewModel.effectsState.rainVolume

                val rainLabel = str("ambient_rain")
                val fireLabel = str("ambient_fireplace")
                val oceanLabel = str("ambient_ocean")
                val cafeLabel = str("ambient_cafe")

                val ambientOptions = remember(rainLabel, fireLabel, oceanLabel, cafeLabel) {
                    listOf(
                        "rain" to rainLabel,
                        "fireplace" to fireLabel,
                        "ocean" to oceanLabel,
                        "cafe" to cafeLabel
                    )
                }
                val selectedOption = ambientOptions.firstOrNull { it.first == currentType } ?: ambientOptions.first()

                ExpressiveConnectedButtonGroup(
                    options = ambientOptions,
                    selectedOption = selectedOption,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (type, _) ->
                        viewModel.setAmbientType(type)
                        if (!viewModel.effectsState.isRainEnabled) viewModel.toggleRain()
                    },
                    labelProvider = { (_, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                Text(
                    str("label_ambient_volume", (volume * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = volume,
                    onValueChange = {
                        viewModel.setRainVolume(it)
                        if (!viewModel.effectsState.isRainEnabled) viewModel.toggleRain()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_ambient_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun NormalizationDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Rounded.VolumeDown, null) },
        title = { Text(str("pref_norm_title")) },
        text = {
            Column {
                Text(str("pref_norm_sub"), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                val normOptions = listOf(
                    NormalizationLevel.QUIET to str("pref_norm_level_quiet"),
                    NormalizationLevel.NORMAL to str("pref_norm_level_normal"),
                    NormalizationLevel.LOUD to str("pref_norm_level_loud")
                )
                val selectedOption = normOptions.firstOrNull { it.first == viewModel.effectsState.normalizationLevel } ?: normOptions[1]
                ExpressiveConnectedButtonGroup(
                    options = normOptions,
                    selectedOption = selectedOption,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    onOptionSelected = { (level, _) ->
                        viewModel.setNormalizationLevel(level)
                        if (!viewModel.effectsState.isNormalizationEnabled) viewModel.toggleNormalization()
                    },
                    labelProvider = { (_, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                // The per-track trim lives here on purpose: this is the dialog you are in when you
                // decide normalisation is not what you wanted (issue #33). It needs no measuring, so
                // it is right from the first sample rather than a few seconds in.
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(Modifier.height(12.dp))
                Text(
                    str("track_gain_title"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    str("track_gain_sub"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(shapes = IconButtonDefaults.shapes(),
                        onClick = { viewModel.adjustTrackGain(-1) },
                        enabled = viewModel.trackGainDb > com.alananasss.kittytune.audio.TrackGain.MIN_DB
                    ) { Icon(Icons.Rounded.Remove, contentDescription = null) }
                    Text(
                        com.alananasss.kittytune.audio.TrackGain.label(viewModel.trackGainDb),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(shapes = IconButtonDefaults.shapes(),
                        onClick = { viewModel.adjustTrackGain(1) },
                        enabled = viewModel.trackGainDb < com.alananasss.kittytune.audio.TrackGain.MAX_DB
                    ) { Icon(Icons.Rounded.Add, contentDescription = null) }
                }
                if (viewModel.trackGainDb != com.alananasss.kittytune.audio.TrackGain.NONE) {
                    TextButton(shapes = ButtonDefaults.shapes(), onClick = { viewModel.resetTrackGain() }) { Text(str("btn_reset")) }
                }
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun VintageMp3Dialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Radio, null) },
        title = { Text(str("effect_vintage_mp3")) },
        text = {
            Column {
                val compression = viewModel.effectsState.vintageMp3Compression
                val percent = (compression * 100).toInt()
                val bitrateDesc = when {
                    compression < 0.15f -> "128 kbps"
                    compression < 0.40f -> "64 kbps"
                    compression < 0.65f -> "32 kbps"
                    compression < 0.90f -> "16 kbps"
                    else -> "8 kbps"
                }
                Text(
                    str("label_vintage_mp3_compression", percent, bitrateDesc),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(16.dp))
                Slider(
                    value = compression,
                    onValueChange = {
                        viewModel.setVintageMp3Compression(it)
                        if (!viewModel.effectsState.isVintageMp3Enabled) viewModel.toggleVintageMp3()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                val presets = remember {
                    listOf(
                        0.25f to "64k",
                        0.50f to "32k",
                        0.75f to "16k",
                        1.00f to "8k"
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - compression) < 0.12f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (value, _) ->
                        viewModel.setVintageMp3Compression(value)
                        if (!viewModel.effectsState.isVintageMp3Enabled) viewModel.toggleVintageMp3()
                    },
                    labelProvider = { (_, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = str("fx_vintage_mp3_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun VocalRemoverDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val prefs = remember { PlayerPreferences() }
    var engineMode by remember { mutableStateOf(prefs.karaokeEngineMode) }
    val downloadState by com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.downloadState.collectAsState()
    val separationState by com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.separationState.collectAsState()
    val stemVersion by com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.stemVersion.collectAsState()
    val currentTrack = viewModel.currentTrack

    val isProcessing = remember(currentTrack?.id, separationState) {
        val sep = separationState
        currentTrack != null && sep is com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Processing && sep.trackId == currentTrack.id
    }
    val isReady = remember(currentTrack?.id, separationState, stemVersion) {
        val sep = separationState
        if (currentTrack == null) false
        else com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.hasStem(currentTrack.id) ||
                (sep is com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Completed && sep.trackId == currentTrack.id)
    }
    val errorState = remember(currentTrack?.id, separationState) {
        val sep = separationState
        if (currentTrack != null && sep is com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Error && sep.trackId == currentTrack.id) sep
        else null
    }

    // Automatically trigger AI separation when dialog is opened with Mel-Band RoFormer / HTDemucs mode
    LaunchedEffect(currentTrack?.id, engineMode) {
        if (engineMode == KaraokeEngineMode.MEL_BAND_ROFORMER && currentTrack != null) {
            val isProcessingCurrent = separationState is com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Processing &&
                (separationState as com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Processing).trackId == currentTrack.id
            if (com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.isModelReady() &&
                !com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.hasStem(currentTrack.id) &&
                !isProcessingCurrent
            ) {
                viewModel.checkAndTriggerKaraokeSeparation(currentTrack, force = true)
            }
        }
    }

    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.MicOff, null) },
        title = { Text(str("effect_vocal_remover")) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Engine Selector
                val engineOptions = remember {
                    listOf(
                        KaraokeEngineMode.DSP to str("karaoke_mode_dsp_short"),
                        KaraokeEngineMode.MEL_BAND_ROFORMER to str("karaoke_mode_roformer_short"),
                    )
                }
                val selectedOption = engineOptions.firstOrNull { it.first == engineMode }
                ExpressiveConnectedButtonGroup(
                    options = engineOptions,
                    selectedOption = selectedOption,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    onOptionSelected = { opt ->
                        engineMode = opt.first
                        prefs.karaokeEngineMode = opt.first
                        com.alananasss.kittytune.data.MusicManager.applyEffects(viewModel.effectsState)
                        if (opt.first == KaraokeEngineMode.MEL_BAND_ROFORMER) {
                            currentTrack?.let { viewModel.checkAndTriggerKaraokeSeparation(it, force = true) }
                        }
                    },
                    labelProvider = { opt ->
                        Text(opt.second, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (engineMode == KaraokeEngineMode.MEL_BAND_ROFORMER) {
                    if (!com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.isModelReady()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = str("karaoke_model_required_notice"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                when (val state = downloadState) {
                                    is com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.ModelDownloadState.Downloading -> {
                                        LinearProgressIndicator(
                                            progress = { state.progress },
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                                        )
                                        Text(
                                            text = "${(state.progress * 100).toInt()}% (${state.bytesRead / 1048576} Mo / ${state.totalBytes / 1048576} Mo)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    else -> {
                                        FilledTonalButton(
                                            onClick = { com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.startModelDownload() },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                        ) {
                                            Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            val sizeMo = "${com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.MODEL_TOTAL_BYTES / 1048576} Mo"
                                            Text(str("karaoke_download_btn", sizeMo))
                                        }
                                    }
                                }
                            }
                        }
                    } else if (currentTrack != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isReady && !isProcessing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (isProcessing) {
                                    val sep = separationState as com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Processing
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = if (isReady && !isProcessing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    text = str("karaoke_separating_track", (sep.progress * 100).toInt()),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                ) {
                                                    Text(
                                                        text = "${(sep.progress * 100).toInt()}%",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                    )
                                                }
                                                FilledTonalIconButton(
                                                    onClick = {
                                                        com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.cancelSeparation()
                                                        com.alananasss.kittytune.core.Toaster.show(str("karaoke_separation_cancelled"))
                                                    },
                                                    modifier = Modifier.size(28.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = str("btn_cancel"),
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                        }

                                        LinearWavyProgressIndicator(
                                            progress = { sep.progress },
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                                        )

                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.GraphicEq,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Column {
                                                    Text(
                                                        text = sep.statusDetail ?: str("karaoke_dsp_fallback_notice"),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Text(
                                                        text = str("karaoke_cancel_tip"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else if (isReady) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Verified,
                                            contentDescription = null,
                                            tint = if (isReady && !isProcessing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Column {
                                            Text(
                                                text = str("karaoke_stem_studio_ready"),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                            Text(
                                                text = str("karaoke_stem_active"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                            )
                                        }
                                    }
                                } else if (errorState != null) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Warning,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = str("karaoke_separation_failed_title"),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                        Text(
                                            text = errorState.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        FilledTonalButton(
                                            onClick = {
                                                viewModel.checkAndTriggerKaraokeSeparation(currentTrack, force = true)
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(str("btn_retry"))
                                        }
                                    }
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                        )
                                        Column {
                                            Text(
                                                text = str("karaoke_preparing_ai_isolation"),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            Text(
                                                text = str("karaoke_dsp_fallback_notice"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Level Slider
                val level = viewModel.effectsState.vocalRemoverLevel
                val percent = (level * 100).toInt()
                Text(
                    text = str("label_vocal_remover_level", percent),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )

                Slider(
                    value = level,
                    onValueChange = {
                        viewModel.setVocalRemoverLevel(it)
                        if (!viewModel.effectsState.isVocalRemoverEnabled) viewModel.toggleVocalRemover()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth(),
                )

                val presets = remember {
                    listOf(
                        0.50f to "50%",
                        0.80f to "80%",
                        1.00f to "100%",
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - level) < 0.05f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
                    onOptionSelected = { (value, _) ->
                        viewModel.setVocalRemoverLevel(value)
                        if (!viewModel.effectsState.isVocalRemoverEnabled) viewModel.toggleVocalRemover()
                    },
                    labelProvider = { (_, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = if (engineMode == KaraokeEngineMode.MEL_BAND_ROFORMER) {
                        str("karaoke_engine_roformer_desc")
                    } else {
                        str("fx_vocal_remover_desc")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun VocalBoostDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val prefs = remember { PlayerPreferences() }
    val downloadState by com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.downloadState.collectAsState()
    val separationState by com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.separationState.collectAsState()
    val stemVersion by com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.stemVersion.collectAsState()
    val currentTrack = viewModel.currentTrack

    val isProcessing = remember(currentTrack?.id, separationState) {
        val sep = separationState
        currentTrack != null && sep is com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Processing && sep.trackId == currentTrack.id
    }
    val isReady = remember(currentTrack?.id, separationState, stemVersion) {
        val sep = separationState
        if (currentTrack == null) false
        else com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.hasVocalStem(currentTrack.id) ||
                (sep is com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Completed && sep.trackId == currentTrack.id)
    }
    val errorState = remember(currentTrack?.id, separationState) {
        val sep = separationState
        if (currentTrack != null && sep is com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Error && sep.trackId == currentTrack.id) sep
        else null
    }

    // Automatically trigger AI isolation for Acapella Studio when dialog is opened
    LaunchedEffect(currentTrack?.id) {
        if (currentTrack != null && com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.isModelReady()) {
            val isProcessingCurrent = separationState is com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Processing &&
                (separationState as com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Processing).trackId == currentTrack.id
            if (!com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.hasVocalStem(currentTrack.id) &&
                !isProcessingCurrent
            ) {
                viewModel.checkAndTriggerKaraokeSeparation(currentTrack, force = true, requireVocalStem = true)
            }
        }
    }

    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.RecordVoiceOver, null) },
        title = { Text(str("karaoke_acapella_title")) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Acapella Studio Card
                if (!com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.isModelReady()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = str("karaoke_model_required_notice"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            when (val state = downloadState) {
                                is com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.ModelDownloadState.Downloading -> {
                                    LinearProgressIndicator(
                                        progress = { state.progress },
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                                    )
                                    Text(
                                        text = "${(state.progress * 100).toInt()}% (${state.bytesRead / 1048576} Mo / ${state.totalBytes / 1048576} Mo)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                else -> {
                                    FilledTonalButton(
                                        onClick = { com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.startModelDownload() },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        val sizeMo = "${com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.MODEL_TOTAL_BYTES / 1048576} Mo"
                                        Text(str("karaoke_download_btn", sizeMo))
                                    }
                                }
                            }
                        }
                    }
                } else if (currentTrack != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isReady && !isProcessing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (isProcessing) {
                                val sep = separationState as com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.SeparationState.Processing
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = if (isReady && !isProcessing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = str("karaoke_separating_track", (sep.progress * 100).toInt()),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                            ) {
                                                Text(
                                                    text = "${(sep.progress * 100).toInt()}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                            FilledTonalIconButton(
                                                onClick = {
                                                    com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.cancelSeparation()
                                                    com.alananasss.kittytune.core.Toaster.show(str("karaoke_separation_cancelled"))
                                                },
                                                modifier = Modifier.size(28.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = str("btn_cancel"),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }

                                    LinearWavyProgressIndicator(
                                        progress = { sep.progress },
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                                    )

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.GraphicEq,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Column {
                                                Text(
                                                    text = sep.statusDetail ?: str("karaoke_extracting_stems"),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = str("karaoke_cancel_tip"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }
                                }
                            } else if (isReady) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Verified,
                                        contentDescription = null,
                                        tint = if (isReady && !isProcessing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column {
                                        Text(
                                            text = str("karaoke_ai_studio_active"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Text(
                                            text = str("karaoke_pure_vocals_desc"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                        )
                                    }
                                }
                            } else if (errorState != null) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = str("karaoke_separation_failed_title"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                    Text(
                                        text = errorState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            viewModel.checkAndTriggerKaraokeSeparation(currentTrack, force = true, requireVocalStem = true)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(str("btn_retry"))
                                    }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Column {
                                        Text(
                                            text = str("karaoke_preparing_acapella"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text = str("karaoke_dsp_waiting_studio"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Slider
                val level = viewModel.effectsState.vocalBoostIntensity
                val percent = (level * 100).toInt()
                Text(
                    text = if (percent >= 99) "Acapella Studio Pure (100% voix)" else str("label_vocal_boost_level", percent),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (percent >= 99) FontWeight.Bold else FontWeight.Normal,
                    color = if (percent >= 99) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )

                Slider(
                    value = level,
                    onValueChange = {
                        viewModel.setVocalBoostIntensity(it)
                        if (!viewModel.effectsState.isVocalBoostEnabled) viewModel.toggleVocalBoost()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth(),
                )

                val presets = remember {
                    listOf(
                        0.50f to "50%",
                        0.75f to "75%",
                        1.00f to "100% Acapella",
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - level) < 0.05f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
                    onOptionSelected = { (value, _) ->
                        viewModel.setVocalBoostIntensity(value)
                        if (!viewModel.effectsState.isVocalBoostEnabled) viewModel.toggleVocalBoost()
                    },
                    labelProvider = { (_, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = str("karaoke_acapella_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun FlangerDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Air, null) },
        title = { Text(str("effect_flanger")) },
        text = {
            Column {
                val intensity = viewModel.effectsState.flangerIntensity
                val speed = viewModel.effectsState.flangerSpeed

                Text(
                    str("label_flanger_intensity", (intensity * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = intensity,
                    onValueChange = {
                        viewModel.setFlangerIntensity(it)
                        if (!viewModel.effectsState.isFlangerEnabled) viewModel.toggleFlanger()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                Text(
                    str("label_flanger_speed", (speed * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = speed,
                    onValueChange = {
                        viewModel.setFlangerSpeed(it)
                        if (!viewModel.effectsState.isFlangerEnabled) viewModel.toggleFlanger()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val slowLabel = str("preset_flanger_slow")
                val classicLabel = str("preset_flanger_classic")
                val turbineLabel = str("preset_flanger_turbine")
                val presets = remember(slowLabel, classicLabel, turbineLabel) {
                    listOf(
                        Triple(0.60f, 0.25f, slowLabel),
                        Triple(0.75f, 0.50f, classicLabel),
                        Triple(0.95f, 0.85f, turbineLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - intensity) < 0.1f && kotlin.math.abs(it.second - speed) < 0.1f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (presetIntensity, presetSpeed, _) ->
                        viewModel.setFlangerIntensity(presetIntensity)
                        viewModel.setFlangerSpeed(presetSpeed)
                        if (!viewModel.effectsState.isFlangerEnabled) viewModel.toggleFlanger()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = str("fx_flanger_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun PartyNextDoorDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.MeetingRoom, null) },
        title = { Text(str("effect_party_next_door")) },
        text = {
            Column {
                val isolation = viewModel.effectsState.partyNextDoorIsolation
                val reverb = viewModel.effectsState.partyNextDoorReverb
                val rumble = viewModel.effectsState.partyNextDoorBassRumble

                Text(
                    str("label_pnd_isolation", (isolation * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = isolation,
                    onValueChange = {
                        viewModel.setPartyNextDoorIsolation(it)
                        if (!viewModel.effectsState.isPartyNextDoorEnabled) viewModel.togglePartyNextDoor()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_pnd_reverb", (reverb * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = reverb,
                    onValueChange = {
                        viewModel.setPartyNextDoorReverb(it)
                        if (!viewModel.effectsState.isPartyNextDoorEnabled) viewModel.togglePartyNextDoor()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_pnd_rumble", (rumble * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = rumble,
                    onValueChange = {
                        viewModel.setPartyNextDoorBassRumble(it)
                        if (!viewModel.effectsState.isPartyNextDoorEnabled) viewModel.togglePartyNextDoor()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val bathroomLabel = str("preset_pnd_bathroom")
                val hallwayLabel = str("preset_pnd_hallway")
                val nextDoorLabel = str("preset_pnd_next_door")
                val presets = remember(bathroomLabel, hallwayLabel, nextDoorLabel) {
                    listOf(
                        Triple(0.60f, 0.70f, bathroomLabel),
                        Triple(0.30f, 0.35f, hallwayLabel),
                        Triple(0.90f, 0.45f, nextDoorLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - isolation) < 0.1f && kotlin.math.abs(it.second - reverb) < 0.1f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (presetIso, presetRev, _) ->
                        val targetRumble = when {
                            presetIso > 0.8f -> 0.90f
                            presetIso < 0.4f -> 0.50f
                            else -> 0.70f
                        }
                        viewModel.setPartyNextDoorIsolation(presetIso)
                        viewModel.setPartyNextDoorReverb(presetRev)
                        viewModel.setPartyNextDoorBassRumble(targetRumble)
                        if (!viewModel.effectsState.isPartyNextDoorEnabled) viewModel.togglePartyNextDoor()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_party_next_door_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun SuperWideDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SurroundSound, null) },
        title = { Text(str("effect_super_wide")) },
        text = {
            Column {
                val width = viewModel.effectsState.superWideWidth
                val depth = viewModel.effectsState.superWideDepth

                Text(
                    str("label_sw_width", (width * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = width,
                    onValueChange = {
                        viewModel.setSuperWideWidth(it)
                        if (!viewModel.effectsState.isSuperWideEnabled) viewModel.toggleSuperWide()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_sw_depth", (depth * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = depth,
                    onValueChange = {
                        viewModel.setSuperWideDepth(it)
                        if (!viewModel.effectsState.isSuperWideEnabled) viewModel.toggleSuperWide()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val naturalLabel = str("preset_sw_natural")
                val cinematicLabel = str("preset_sw_cinematic")
                val holographicLabel = str("preset_sw_holographic")
                val presets = remember(naturalLabel, cinematicLabel, holographicLabel) {
                    listOf(
                        Triple(0.45f, 0.35f, naturalLabel),
                        Triple(0.70f, 0.60f, cinematicLabel),
                        Triple(1.00f, 0.85f, holographicLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - width) < 0.08f && kotlin.math.abs(it.second - depth) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (presetWidth, presetDepth, _) ->
                        viewModel.setSuperWideWidth(presetWidth)
                        viewModel.setSuperWideDepth(presetDepth)
                        if (!viewModel.effectsState.isSuperWideEnabled) viewModel.toggleSuperWide()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_super_wide_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun VinylLoFiDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Album, null) },
        title = { Text(str("effect_vinyl_lofi")) },
        text = {
            Column {
                val crackles = viewModel.effectsState.vinylCrackles
                val flutter = viewModel.effectsState.vinylFlutter

                Text(
                    str("label_vinyl_crackles", (crackles * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = crackles,
                    onValueChange = {
                        viewModel.setVinylCrackles(it)
                        if (!viewModel.effectsState.isVinylLoFiEnabled) viewModel.toggleVinylLoFi()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_vinyl_flutter", (flutter * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = flutter,
                    onValueChange = {
                        viewModel.setVinylFlutter(it)
                        if (!viewModel.effectsState.isVinylLoFiEnabled) viewModel.toggleVinylLoFi()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val chillLabel = str("preset_vinyl_chill")
                val vintageLabel = str("preset_vinyl_vintage")
                val cassetteLabel = str("preset_vinyl_cassette")
                val presets = remember(chillLabel, vintageLabel, cassetteLabel) {
                    listOf(
                        Triple(0.40f, 0.35f, chillLabel),
                        Triple(0.75f, 0.45f, vintageLabel),
                        Triple(0.35f, 0.80f, cassetteLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - crackles) < 0.08f && kotlin.math.abs(it.second - flutter) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (presetCrackles, presetFlutter, _) ->
                        viewModel.setVinylCrackles(presetCrackles)
                        viewModel.setVinylFlutter(presetFlutter)
                        if (!viewModel.effectsState.isVinylLoFiEnabled) viewModel.toggleVinylLoFi()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_vinyl_lofi_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun PhaserDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Waves, null) },
        title = { Text(str("effect_phaser")) },
        text = {
            Column {
                val speed = viewModel.effectsState.phaserSpeed
                val feedback = viewModel.effectsState.phaserFeedback

                Text(
                    str("label_phaser_speed", (speed * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = speed,
                    onValueChange = {
                        viewModel.setPhaserSpeed(it)
                        if (!viewModel.effectsState.isPhaserEnabled) viewModel.togglePhaser()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_phaser_feedback", (feedback * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = feedback,
                    onValueChange = {
                        viewModel.setPhaserFeedback(it)
                        if (!viewModel.effectsState.isPhaserEnabled) viewModel.togglePhaser()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val cosmicLabel = str("preset_phaser_cosmic")
                val liquidLabel = str("preset_phaser_liquid")
                val daftLabel = str("preset_phaser_daft")
                val presets = remember(cosmicLabel, liquidLabel, daftLabel) {
                    listOf(
                        Triple(0.25f, 0.60f, cosmicLabel),
                        Triple(0.50f, 0.75f, liquidLabel),
                        Triple(0.80f, 0.85f, daftLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - speed) < 0.08f && kotlin.math.abs(it.second - feedback) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (presetSpeed, presetFeedback, _) ->
                        viewModel.setPhaserSpeed(presetSpeed)
                        viewModel.setPhaserFeedback(presetFeedback)
                        if (!viewModel.effectsState.isPhaserEnabled) viewModel.togglePhaser()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_phaser_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun MegaphoneDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Campaign, null) },
        title = { Text(str("effect_megaphone")) },
        text = {
            Column {
                val tone = viewModel.effectsState.megaphoneTone
                val drive = viewModel.effectsState.megaphoneDrive

                Text(
                    str("label_megaphone_tone", (tone * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = tone,
                    onValueChange = {
                        viewModel.setMegaphoneTone(it)
                        if (!viewModel.effectsState.isMegaphoneEnabled) viewModel.toggleMegaphone()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_megaphone_drive", (drive * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = drive,
                    onValueChange = {
                        viewModel.setMegaphoneDrive(it)
                        if (!viewModel.effectsState.isMegaphoneEnabled) viewModel.toggleMegaphone()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val hornLabel = str("preset_megaphone_horn")
                val radioLabel = str("preset_megaphone_radio")
                val walkieLabel = str("preset_megaphone_walkie")
                val presets = remember(hornLabel, radioLabel, walkieLabel) {
                    listOf(
                        Triple(1.00f, 0.85f, hornLabel),
                        Triple(0.05f, 0.20f, radioLabel),
                        Triple(0.60f, 0.60f, walkieLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - tone) < 0.08f && kotlin.math.abs(it.second - drive) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (presetTone, presetDrive, _) ->
                        viewModel.setMegaphoneTone(presetTone)
                        viewModel.setMegaphoneDrive(presetDrive)
                        if (!viewModel.effectsState.isMegaphoneEnabled) viewModel.toggleMegaphone()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_megaphone_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun RobotVocoderDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SmartToy, null) },
        title = { Text(str("effect_robot_vocoder")) },
        text = {
            Column {
                val frequency = viewModel.effectsState.robotFrequency
                val mix = viewModel.effectsState.robotMix

                Text(
                    str("label_robot_frequency", (frequency * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = frequency,
                    onValueChange = {
                        viewModel.setRobotFrequency(it)
                        if (!viewModel.effectsState.isRobotVocoderEnabled) viewModel.toggleRobotVocoder()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_robot_mix", (mix * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = mix,
                    onValueChange = {
                        viewModel.setRobotMix(it)
                        if (!viewModel.effectsState.isRobotVocoderEnabled) viewModel.toggleRobotVocoder()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val cyborgLabel = str("preset_robot_cyborg")
                val daftLabel = str("preset_robot_daft")
                val alienLabel = str("preset_robot_alien")
                val presets = remember(cyborgLabel, daftLabel, alienLabel) {
                    listOf(
                        Triple(0.15f, 0.80f, cyborgLabel),
                        Triple(0.38f, 0.75f, daftLabel),
                        Triple(0.82f, 0.90f, alienLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - frequency) < 0.08f && kotlin.math.abs(it.second - mix) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (presetFreq, presetMix, _) ->
                        viewModel.setRobotFrequency(presetFreq)
                        viewModel.setRobotMix(presetMix)
                        if (!viewModel.effectsState.isRobotVocoderEnabled) viewModel.toggleRobotVocoder()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_robot_vocoder_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun ChorusDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Grain, null) },
        title = { Text(str("effect_chorus")) },
        text = {
            Column {
                val rate = viewModel.effectsState.chorusRate
                val depth = viewModel.effectsState.chorusDepth

                Text(
                    str("label_chorus_rate", (rate * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = rate,
                    onValueChange = {
                        viewModel.setChorusRate(it)
                        if (!viewModel.effectsState.isChorusEnabled) viewModel.toggleChorus()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_chorus_depth", (depth * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = depth,
                    onValueChange = {
                        viewModel.setChorusDepth(it)
                        if (!viewModel.effectsState.isChorusEnabled) viewModel.toggleChorus()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val junoLabel = str("preset_chorus_juno")
                val dreamLabel = str("preset_chorus_dream")
                val shimmerLabel = str("preset_chorus_shimmer")
                val presets = remember(junoLabel, dreamLabel, shimmerLabel) {
                    listOf(
                        Triple(0.30f, 0.70f, junoLabel),
                        Triple(0.15f, 0.90f, dreamLabel),
                        Triple(0.75f, 0.45f, shimmerLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - rate) < 0.08f && kotlin.math.abs(it.second - depth) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pRate, pDepth, _) ->
                        viewModel.setChorusRate(pRate)
                        viewModel.setChorusDepth(pDepth)
                        if (!viewModel.effectsState.isChorusEnabled) viewModel.toggleChorus()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_chorus_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun UnderwaterDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Waves, null) },
        title = { Text(str("effect_underwater")) },
        text = {
            Column {
                val depth = viewModel.effectsState.underwaterDepth
                val bubbles = viewModel.effectsState.underwaterBubbles

                Text(
                    str("label_underwater_depth", (depth * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = depth,
                    onValueChange = {
                        viewModel.setUnderwaterDepth(it)
                        if (!viewModel.effectsState.isUnderwaterEnabled) viewModel.toggleUnderwater()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_underwater_bubbles", (bubbles * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = bubbles,
                    onValueChange = {
                        viewModel.setUnderwaterBubbles(it)
                        if (!viewModel.effectsState.isUnderwaterEnabled) viewModel.toggleUnderwater()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val submergedLabel = str("preset_underwater_submerged")
                val abyssLabel = str("preset_underwater_abyss")
                val scubaLabel = str("preset_underwater_scuba")
                val presets = remember(submergedLabel, abyssLabel, scubaLabel) {
                    listOf(
                        Triple(0.45f, 0.30f, submergedLabel),
                        Triple(0.85f, 0.60f, abyssLabel),
                        Triple(0.50f, 0.90f, scubaLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - depth) < 0.08f && kotlin.math.abs(it.second - bubbles) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pDepth, pBubbles, _) ->
                        viewModel.setUnderwaterDepth(pDepth)
                        viewModel.setUnderwaterBubbles(pBubbles)
                        if (!viewModel.effectsState.isUnderwaterEnabled) viewModel.toggleUnderwater()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_underwater_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun TranceGateDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.ElectricBolt, null) },
        title = { Text(str("effect_trance_gate")) },
        text = {
            Column {
                val speed = viewModel.effectsState.tranceGateSpeed
                val pattern = viewModel.effectsState.tranceGatePattern
                val mix = viewModel.effectsState.tranceGateMix

                Text(
                    str("label_trance_gate_speed", (speed * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = speed,
                    onValueChange = {
                        viewModel.setTranceGateSpeed(it)
                        if (!viewModel.effectsState.isTranceGateEnabled) viewModel.toggleTranceGate()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    str("label_trance_gate_pattern", (pattern * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = pattern,
                    onValueChange = {
                        viewModel.setTranceGatePattern(it)
                        if (!viewModel.effectsState.isTranceGateEnabled) viewModel.toggleTranceGate()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    str("label_trance_gate_mix", (mix * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = mix,
                    onValueChange = {
                        viewModel.setTranceGateMix(it)
                        if (!viewModel.effectsState.isTranceGateEnabled) viewModel.toggleTranceGate()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val t16Label = str("preset_trance_gate_16")
                val dropLabel = str("preset_trance_gate_drop")
                val tremoloLabel = str("preset_trance_gate_tremolo")
                val presets = remember(t16Label, dropLabel, tremoloLabel) {
                    listOf(
                        Triple(0.65f, 0.90f, t16Label),
                        Triple(0.40f, 1.00f, dropLabel),
                        Triple(0.30f, 0.05f, tremoloLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - speed) < 0.08f && kotlin.math.abs(it.second - pattern) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pSpeed, pPattern, _) ->
                        viewModel.setTranceGateSpeed(pSpeed)
                        viewModel.setTranceGatePattern(pPattern)
                        viewModel.setTranceGateMix(0.90f)
                        if (!viewModel.effectsState.isTranceGateEnabled) viewModel.toggleTranceGate()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_trance_gate_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun PingPongDelayDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SyncAlt, null) },
        title = { Text(str("effect_ping_pong")) },
        text = {
            Column {
                val delayTime = viewModel.effectsState.pingPongDelayTime
                val feedback = viewModel.effectsState.pingPongFeedback

                Text(
                    str("label_ping_pong_time", (delayTime * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = delayTime,
                    onValueChange = {
                        viewModel.setPingPongDelayTime(it)
                        if (!viewModel.effectsState.isPingPongDelayEnabled) viewModel.togglePingPongDelay()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_ping_pong_feedback", (feedback * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = feedback,
                    onValueChange = {
                        viewModel.setPingPongFeedback(it)
                        if (!viewModel.effectsState.isPingPongDelayEnabled) viewModel.togglePingPongDelay()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val dubLabel = str("preset_ping_pong_dub")
                val bounceLabel = str("preset_ping_pong_bounce")
                val slapLabel = str("preset_ping_pong_slap")
                val presets = remember(dubLabel, bounceLabel, slapLabel) {
                    listOf(
                        Triple(0.45f, 0.65f, dubLabel),
                        Triple(0.70f, 0.72f, bounceLabel),
                        Triple(0.10f, 0.35f, slapLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - delayTime) < 0.08f && kotlin.math.abs(it.second - feedback) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pTime, pFb, _) ->
                        viewModel.setPingPongDelayTime(pTime)
                        viewModel.setPingPongFeedback(pFb)
                        if (!viewModel.effectsState.isPingPongDelayEnabled) viewModel.togglePingPongDelay()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_ping_pong_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun ChiptuneDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Gamepad, null) },
        title = { Text(str("effect_chiptune")) },
        text = {
            Column {
                val bits = viewModel.effectsState.chiptuneBits
                val sr = viewModel.effectsState.chiptuneSampleRate

                Text(
                    str("label_chiptune_bits", (bits * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = bits,
                    onValueChange = {
                        viewModel.setChiptuneBits(it)
                        if (!viewModel.effectsState.isChiptuneEnabled) viewModel.toggleChiptune()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_chiptune_sr", (sr * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = sr,
                    onValueChange = {
                        viewModel.setChiptuneSampleRate(it)
                        if (!viewModel.effectsState.isChiptuneEnabled) viewModel.toggleChiptune()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val gameboyLabel = str("preset_chiptune_gameboy")
                val nesLabel = str("preset_chiptune_nes")
                val arcadeLabel = str("preset_chiptune_arcade")
                val presets = remember(gameboyLabel, nesLabel, arcadeLabel) {
                    listOf(
                        Triple(0.45f, 0.40f, gameboyLabel),
                        Triple(0.70f, 0.65f, nesLabel),
                        Triple(0.90f, 0.85f, arcadeLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - bits) < 0.08f && kotlin.math.abs(it.second - sr) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pBits, pSr, _) ->
                        viewModel.setChiptuneBits(pBits)
                        viewModel.setChiptuneSampleRate(pSr)
                        if (!viewModel.effectsState.isChiptuneEnabled) viewModel.toggleChiptune()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_chiptune_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun ShimmerReverbDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Flare, null) },
        title = { Text(str("effect_shimmer_reverb")) },
        text = {
            Column {
                val size = viewModel.effectsState.shimmerSize
                val mix = viewModel.effectsState.shimmerMix

                Text(
                    str("label_shimmer_size", (size * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = size,
                    onValueChange = {
                        viewModel.setShimmerSize(it)
                        if (!viewModel.effectsState.isShimmerReverbEnabled) viewModel.toggleShimmerReverb()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_shimmer_mix", (mix * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = mix,
                    onValueChange = {
                        viewModel.setShimmerMix(it)
                        if (!viewModel.effectsState.isShimmerReverbEnabled) viewModel.toggleShimmerReverb()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val cloudLabel = str("preset_shimmer_cloud")
                val angelLabel = str("preset_shimmer_angel")
                val hallLabel = str("preset_shimmer_hall")
                val presets = remember(cloudLabel, angelLabel, hallLabel) {
                    listOf(
                        Triple(0.65f, 0.60f, cloudLabel),
                        Triple(0.85f, 0.85f, angelLabel),
                        Triple(0.50f, 0.25f, hallLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - size) < 0.08f && kotlin.math.abs(it.second - mix) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pSize, pMix, _) ->
                        viewModel.setShimmerSize(pSize)
                        viewModel.setShimmerMix(pMix)
                        if (!viewModel.effectsState.isShimmerReverbEnabled) viewModel.toggleShimmerReverb()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_shimmer_reverb_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun RotarySpeakerDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Rounded.RotateRight, null) },
        title = { Text(str("effect_rotary_speaker")) },
        text = {
            Column {
                val speed = viewModel.effectsState.rotarySpeed
                val depth = viewModel.effectsState.rotaryDepth

                Text(
                    str("label_rotary_speed", (speed * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = speed,
                    onValueChange = {
                        viewModel.setRotarySpeed(it)
                        if (!viewModel.effectsState.isRotarySpeakerEnabled) viewModel.toggleRotarySpeaker()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_rotary_depth", (depth * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = depth,
                    onValueChange = {
                        viewModel.setRotaryDepth(it)
                        if (!viewModel.effectsState.isRotarySpeakerEnabled) viewModel.toggleRotarySpeaker()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val choraleLabel = str("preset_rotary_chorale")
                val tremoloLabel = str("preset_rotary_tremolo")
                val psychLabel = str("preset_rotary_psychedelic")
                val presets = remember(choraleLabel, tremoloLabel, psychLabel) {
                    listOf(
                        Triple(0.15f, 0.65f, choraleLabel),
                        Triple(0.75f, 0.80f, tremoloLabel),
                        Triple(0.50f, 0.95f, psychLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - speed) < 0.08f && kotlin.math.abs(it.second - depth) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pSpeed, pDepth, _) ->
                        viewModel.setRotarySpeed(pSpeed)
                        viewModel.setRotaryDepth(pDepth)
                        if (!viewModel.effectsState.isRotarySpeakerEnabled) viewModel.toggleRotarySpeaker()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_rotary_speaker_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun TapeSaturationDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Whatshot, null) },
        title = { Text(str("effect_tape_saturation")) },
        text = {
            Column {
                val warmth = viewModel.effectsState.tapeWarmth
                val exciter = viewModel.effectsState.tapeExciter

                Text(
                    str("label_tape_warmth", (warmth * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = warmth,
                    onValueChange = {
                        viewModel.setTapeWarmth(it)
                        if (!viewModel.effectsState.isTapeSaturationEnabled) viewModel.toggleTapeSaturation()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_tape_exciter", (exciter * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = exciter,
                    onValueChange = {
                        viewModel.setTapeExciter(it)
                        if (!viewModel.effectsState.isTapeSaturationEnabled) viewModel.toggleTapeSaturation()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val warmLabel = str("preset_tape_warm")
                val studerLabel = str("preset_tape_studer")
                val exciterLabel = str("preset_tape_exciter")
                val presets = remember(warmLabel, studerLabel, exciterLabel) {
                    listOf(
                        Triple(0.60f, 0.40f, warmLabel),
                        Triple(0.80f, 0.65f, studerLabel),
                        Triple(0.40f, 0.90f, exciterLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - warmth) < 0.08f && kotlin.math.abs(it.second - exciter) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pWarmth, pExciter, _) ->
                        viewModel.setTapeWarmth(pWarmth)
                        viewModel.setTapeExciter(pExciter)
                        if (!viewModel.effectsState.isTapeSaturationEnabled) viewModel.toggleTapeSaturation()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_tape_saturation_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun SubOctaverDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Speaker, null) },
        title = { Text(str("effect_sub_octaver")) },
        text = {
            Column {
                val level = viewModel.effectsState.subOctaverLevel
                val cutoff = viewModel.effectsState.subOctaverCutoff

                Text(
                    str("label_sub_level", (level * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = level,
                    onValueChange = {
                        viewModel.setSubOctaverLevel(it)
                        if (!viewModel.effectsState.isSubOctaverEnabled) viewModel.toggleSubOctaver()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_sub_cutoff", (cutoff * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = cutoff,
                    onValueChange = {
                        viewModel.setSubOctaverCutoff(it)
                        if (!viewModel.effectsState.isSubOctaverEnabled) viewModel.toggleSubOctaver()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val b808Label = str("preset_sub_808")
                val deepLabel = str("preset_sub_deep")
                val punchLabel = str("preset_sub_punch")
                val presets = remember(b808Label, deepLabel, punchLabel) {
                    listOf(
                        Triple(0.80f, 0.65f, b808Label),
                        Triple(0.65f, 0.20f, deepLabel),
                        Triple(0.90f, 0.85f, punchLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - level) < 0.08f && kotlin.math.abs(it.second - cutoff) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pLevel, pCutoff, _) ->
                        viewModel.setSubOctaverLevel(pLevel)
                        viewModel.setSubOctaverCutoff(pCutoff)
                        if (!viewModel.effectsState.isSubOctaverEnabled) viewModel.toggleSubOctaver()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_sub_octaver_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun EmptyMallDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Storefront, null) },
        title = { Text(str("effect_empty_mall")) },
        text = {
            Column {
                val distance = viewModel.effectsState.emptyMallDistance
                val reverb = viewModel.effectsState.emptyMallReverb

                Text(
                    str("label_empty_mall_distance", (distance * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = distance,
                    onValueChange = {
                        viewModel.setEmptyMallDistance(it)
                        if (!viewModel.effectsState.isEmptyMallEnabled) viewModel.toggleEmptyMall()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_empty_mall_reverb", (reverb * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = reverb,
                    onValueChange = {
                        viewModel.setEmptyMallReverb(it)
                        if (!viewModel.effectsState.isEmptyMallEnabled) viewModel.toggleEmptyMall()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val m1995Label = str("preset_mall_1995")
                val distantLabel = str("preset_mall_distant")
                val liminalLabel = str("preset_mall_liminal")
                val presets = remember(m1995Label, distantLabel, liminalLabel) {
                    listOf(
                        Triple(0.65f, 0.60f, m1995Label),
                        Triple(0.90f, 0.75f, distantLabel),
                        Triple(0.45f, 0.85f, liminalLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - distance) < 0.08f && kotlin.math.abs(it.second - reverb) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pDist, pRev, _) ->
                        viewModel.setEmptyMallDistance(pDist)
                        viewModel.setEmptyMallReverb(pRev)
                        if (!viewModel.effectsState.isEmptyMallEnabled) viewModel.toggleEmptyMall()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_empty_mall_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun GramophoneDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.History, null) },
        title = { Text(str("effect_gramophone")) },
        text = {
            Column {
                val age = viewModel.effectsState.gramophoneAge
                val horn = viewModel.effectsState.gramophoneHorn

                Text(
                    str("label_gramophone_age", (age * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = age,
                    onValueChange = {
                        viewModel.setGramophoneAge(it)
                        if (!viewModel.effectsState.isGramophoneEnabled) viewModel.toggleGramophone()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_gramophone_horn", (horn * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = horn,
                    onValueChange = {
                        viewModel.setGramophoneHorn(it)
                        if (!viewModel.effectsState.isGramophoneEnabled) viewModel.toggleGramophone()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val shellacLabel = str("preset_gramo_shellac")
                val cylLabel = str("preset_gramo_cylinder")
                val falloutLabel = str("preset_gramo_fallout")
                val presets = remember(shellacLabel, cylLabel, falloutLabel) {
                    listOf(
                        Triple(0.60f, 0.65f, shellacLabel),
                        Triple(0.85f, 0.90f, cylLabel),
                        Triple(0.40f, 0.40f, falloutLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - age) < 0.08f && kotlin.math.abs(it.second - horn) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pAge, pHorn, _) ->
                        viewModel.setGramophoneAge(pAge)
                        viewModel.setGramophoneHorn(pHorn)
                        if (!viewModel.effectsState.isGramophoneEnabled) viewModel.toggleGramophone()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_gramophone_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun ReverseEchoDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Rounded.CompareArrows, null) },
        title = { Text(str("effect_reverse_echo")) },
        text = {
            Column {
                val time = viewModel.effectsState.reverseEchoTime
                val fb = viewModel.effectsState.reverseEchoFeedback

                Text(
                    str("label_reverse_time", (time * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = time,
                    onValueChange = {
                        viewModel.setReverseEchoTime(it)
                        if (!viewModel.effectsState.isReverseEchoEnabled) viewModel.toggleReverseEcho()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_reverse_feedback", (fb * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = fb,
                    onValueChange = {
                        viewModel.setReverseEchoFeedback(it)
                        if (!viewModel.effectsState.isReverseEchoEnabled) viewModel.toggleReverseEcho()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val psychLabel = str("preset_reverse_psych")
                val ghostLabel = str("preset_reverse_ghost")
                val tameLabel = str("preset_reverse_tame")
                val presets = remember(psychLabel, ghostLabel, tameLabel) {
                    listOf(
                        Triple(0.55f, 0.60f, psychLabel),
                        Triple(0.85f, 0.75f, ghostLabel),
                        Triple(0.35f, 0.45f, tameLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - time) < 0.08f && kotlin.math.abs(it.second - fb) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pTime, pFb, _) ->
                        viewModel.setReverseEchoTime(pTime)
                        viewModel.setReverseEchoFeedback(pFb)
                        if (!viewModel.effectsState.isReverseEchoEnabled) viewModel.toggleReverseEcho()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_reverse_echo_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun StadiumDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SurroundSound, null) },
        title = { Text(str("effect_stadium")) },
        text = {
            Column {
                val size = viewModel.effectsState.stadiumSize
                val atmosphere = viewModel.effectsState.stadiumAtmosphere

                Text(
                    str("label_stadium_size", (size * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = size,
                    onValueChange = {
                        viewModel.setStadiumSize(it)
                        if (!viewModel.effectsState.isStadiumEnabled) viewModel.toggleStadium()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_stadium_atmosphere", (atmosphere * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = atmosphere,
                    onValueChange = {
                        viewModel.setStadiumAtmosphere(it)
                        if (!viewModel.effectsState.isStadiumEnabled) viewModel.toggleStadium()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val s50kLabel = str("preset_stadium_50k")
                val arenaLabel = str("preset_stadium_arena")
                val festivalLabel = str("preset_stadium_festival")
                val presets = remember(s50kLabel, arenaLabel, festivalLabel) {
                    listOf(
                        Triple(0.75f, 0.70f, s50kLabel),
                        Triple(0.55f, 0.50f, arenaLabel),
                        Triple(0.90f, 0.85f, festivalLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - size) < 0.08f && kotlin.math.abs(it.second - atmosphere) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pSize, pAtm, _) ->
                        viewModel.setStadiumSize(pSize)
                        viewModel.setStadiumAtmosphere(pAtm)
                        if (!viewModel.effectsState.isStadiumEnabled) viewModel.toggleStadium()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_stadium_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun WalkmanDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Radio, null) },
        title = { Text(str("effect_cassette_walkman")) },
        text = {
            Column {
                val drive = viewModel.effectsState.walkmanDrive
                val hiss = viewModel.effectsState.walkmanHiss

                Text(
                    str("label_walkman_drive", (drive * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = drive,
                    onValueChange = {
                        viewModel.setWalkmanDrive(it)
                        if (!viewModel.effectsState.isWalkmanEnabled) viewModel.toggleWalkman()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_walkman_hiss", (hiss * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = hiss,
                    onValueChange = {
                        viewModel.setWalkmanHiss(it)
                        if (!viewModel.effectsState.isWalkmanEnabled) viewModel.toggleWalkman()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val w1984Label = str("preset_walkman_1984")
                val chromeLabel = str("preset_walkman_chrome")
                val lofiLabel = str("preset_walkman_lofi")
                val presets = remember(w1984Label, chromeLabel, lofiLabel) {
                    listOf(
                        Triple(0.65f, 0.40f, w1984Label),
                        Triple(0.45f, 0.20f, chromeLabel),
                        Triple(0.85f, 0.75f, lofiLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - drive) < 0.08f && kotlin.math.abs(it.second - hiss) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pDrive, pHiss, _) ->
                        viewModel.setWalkmanDrive(pDrive)
                        viewModel.setWalkmanHiss(pHiss)
                        if (!viewModel.effectsState.isWalkmanEnabled) viewModel.toggleWalkman()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_walkman_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun AsmrVocalDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.RecordVoiceOver, null) },
        title = { Text(str("effect_asmr_vocal")) },
        text = {
            Column {
                val proximity = viewModel.effectsState.asmrProximity
                val air = viewModel.effectsState.asmrAir

                Text(
                    str("label_asmr_proximity", (proximity * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = proximity,
                    onValueChange = {
                        viewModel.setAsmrProximity(it)
                        if (!viewModel.effectsState.isAsmrVocalEnabled) viewModel.toggleAsmrVocal()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_asmr_air", (air * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = air,
                    onValueChange = {
                        viewModel.setAsmrAir(it)
                        if (!viewModel.effectsState.isAsmrVocalEnabled) viewModel.toggleAsmrVocal()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val whisperLabel = str("preset_asmr_whisper")
                val studioLabel = str("preset_asmr_studio")
                val sheenLabel = str("preset_asmr_sheen")
                val presets = remember(whisperLabel, studioLabel, sheenLabel) {
                    listOf(
                        Triple(0.85f, 0.60f, whisperLabel),
                        Triple(0.50f, 0.45f, studioLabel),
                        Triple(0.70f, 0.90f, sheenLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - proximity) < 0.08f && kotlin.math.abs(it.second - air) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pProx, pAir, _) ->
                        viewModel.setAsmrProximity(pProx)
                        viewModel.setAsmrAir(pAir)
                        if (!viewModel.effectsState.isAsmrVocalEnabled) viewModel.toggleAsmrVocal()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_asmr_vocal_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}

@Composable
private fun NightDriveDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    EscapableAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.DirectionsCar, null) },
        title = { Text(str("effect_night_drive")) },
        text = {
            Column {
                val cabin = viewModel.effectsState.nightDriveCabin
                val road = viewModel.effectsState.nightDriveRoad

                Text(
                    str("label_night_drive_cabin", (cabin * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = cabin,
                    onValueChange = {
                        viewModel.setNightDriveCabin(it)
                        if (!viewModel.effectsState.isNightDriveEnabled) viewModel.toggleNightDrive()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))

                Text(
                    str("label_night_drive_road", (road * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = road,
                    onValueChange = {
                        viewModel.setNightDriveRoad(it)
                        if (!viewModel.effectsState.isNightDriveEnabled) viewModel.toggleNightDrive()
                    },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                val sedanLabel = str("preset_night_sedan")
                val hwyLabel = str("preset_night_highway")
                val coupeLabel = str("preset_night_coupe")
                val presets = remember(sedanLabel, hwyLabel, coupeLabel) {
                    listOf(
                        Triple(0.60f, 0.45f, sedanLabel),
                        Triple(0.80f, 0.70f, hwyLabel),
                        Triple(0.45f, 0.35f, coupeLabel)
                    )
                }
                val selectedPreset = presets.firstOrNull {
                    kotlin.math.abs(it.first - cabin) < 0.08f && kotlin.math.abs(it.second - road) < 0.08f
                }
                ExpressiveConnectedButtonGroup(
                    options = presets,
                    selectedOption = selectedPreset,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                    onOptionSelected = { (pCab, pRoad, _) ->
                        viewModel.setNightDriveCabin(pCab)
                        viewModel.setNightDriveRoad(pRoad)
                        if (!viewModel.effectsState.isNightDriveEnabled) viewModel.toggleNightDrive()
                    },
                    labelProvider = { (_, _, label) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                Text(
                    text = str("fx_night_drive_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_ok")) } }
    )
}
