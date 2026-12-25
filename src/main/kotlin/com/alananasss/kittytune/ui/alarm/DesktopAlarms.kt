package com.alananasss.kittytune.ui.alarm

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.alarm.AlarmCenter
import com.alananasss.kittytune.data.alarm.AlarmWakeTimer
import com.alananasss.kittytune.data.alarm.MusicAlarm
import com.alananasss.kittytune.ui.player.PlayerViewModel

/** The alarms page of the desktop app. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DesktopAlarmsScreen() {
    val alarms by AlarmCenter.alarms.collectAsState()
    val snooze by AlarmCenter.snooze.collectAsState()
    val wakes by AlarmCenter.wakesComputerFlow.collectAsState(AlarmCenter.wakesComputer)
    val draftSource by AlarmCenter.draftSource.collectAsState()
    val now = rememberMinute()
    var editing by remember { mutableStateOf<MusicAlarm?>(null) }
    LaunchedEffect(draftSource) {
        draftSource?.let {
            editing = newAlarm(it)
            AlarmCenter.draftSource.value = null
        }
    }
    val undo = rememberAlarmUndo(AlarmCenter::delete, AlarmCenter::restore)
    val create = { editing = newAlarm(null) }
    val duplicate = { alarm: MusicAlarm -> AlarmCenter.save(alarm.copy(id = System.currentTimeMillis())) }
    val actions = AlarmActions(
        onCreate = create,
        onEdit = { editing = it },
        onToggle = { alarm, on -> AlarmCenter.setEnabled(alarm.id, on) },
        onDuplicate = duplicate,
        onDelete = undo::delete,
        onCancelSnooze = AlarmCenter::cancelSnooze,
    )
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), Alignment.TopCenter) {
        AlarmGrid(
            alarms, snooze, now, actions,
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp),
            modifier = Modifier.widthIn(max = 1_100.dp),
            minTile = 200.dp,
            header = { AlarmsHeader(alarms, snooze, now, create) },
            notices = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val wake by AlarmWakeTimer.state.collectAsState()
                    if (wakes && (wake == AlarmWakeTimer.State.NEEDS_PERMISSION || wake == AlarmWakeTimer.State.REFUSED)) {
                        val fixable = wake == AlarmWakeTimer.State.NEEDS_PERMISSION
                        AlarmNotice(
                            Icons.Rounded.AlarmOff, str("alarm_wake_blocked_title"),
                            str(if (fixable) "alarm_wake_blocked_text" else "alarm_wake_refused_text"), warning = true,
                        ) {
                            if (fixable) {
                                Button(
                                    AlarmCenter::allowWaking, shapes = ButtonDefaults.shapes(),
                                    colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError),
                                ) { Text(str("alarm_allow")) }
                            }
                        }
                    }
                    AlarmNotice(Icons.Rounded.Bedtime, str("alarm_wake_computer"), str("alarm_wake_computer_text")) {
                        AlarmSwitch(wakes, str("alarm_wake_computer")) { AlarmCenter.wakesComputer = it }
                    }
                }
            },
        )
        SnackbarHost(undo.host, Modifier.align(Alignment.BottomCenter).padding(24.dp).widthIn(max = 480.dp))
    }
    editing?.let { alarm ->
        AlarmSheet(onDismiss = { editing = null }) {
            AlarmEditor(
                alarm = alarm,
                isNew = alarms.none { it.id == alarm.id },
                onSave = { saved, skipUntil ->
                    AlarmCenter.save(saved, skipUntil)
                    editing = null
                },
                onDismiss = { editing = null },
                onDuplicate = { duplicate(alarm); editing = null },
                onDelete = { undo.delete(alarm); editing = null },
            )
        }
    }
}

/** The ringing alarm over the whole window, whatever was open in it. */
@Composable
internal fun AlarmRingingOverlay(player: PlayerViewModel) {
    val ringing by AlarmCenter.ringing.collectAsState()
    // What was ringing stays drawn while it leaves.
    val last = remember { mutableStateOf(ringing) }
    ringing?.let { last.value = it }
    AnimatedVisibility(ringing != null, enter = fadeIn() + scaleIn(initialScale = 0.94f), exit = fadeOut() + scaleOut(targetScale = 0.94f)) {
        val shown = last.value ?: return@AnimatedVisibility
        val track = player.currentTrack?.takeIf { player.isPlaying }
        AlarmRingingScreen(
            alarm = shown.alarm,
            song = track?.let {
                RingingSong(it.title.orEmpty(), it.displayArtist.ifBlank { it.user?.username.orEmpty() }, it.localArtworkUri ?: it.artworkUrl.orEmpty())
            },
            bell = shown.bell,
            now = rememberMinute(),
            onCommand = AlarmCenter::command,
            // Nothing underneath is to be reached through it.
            modifier = Modifier.clickable(remember { MutableInteractionSource() }, indication = null) {},
        )
    }
}
