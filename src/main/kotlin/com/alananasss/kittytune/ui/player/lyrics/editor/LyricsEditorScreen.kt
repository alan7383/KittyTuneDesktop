package com.alananasss.kittytune.ui.player.lyrics.editor

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.lyrics.CustomLyricsStore
import com.alananasss.kittytune.data.lyrics.LrcLibPublisher
import com.alananasss.kittytune.data.network.GeniusClient
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.lyrics.LyricSinger
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Where the lyrics editor lives (tester's list, 28, 29 and 87): the editor while it is open, and while its preview
 * plays a small bar to come back to it. Placed once, over the whole window.
 */
@Composable
fun LyricsEditorHost(viewModel: PlayerViewModel) {
    val editor = viewModel.lyricsEditor ?: return
    if (viewModel.lyricsEditorPreview) LyricsPreviewBar(viewModel) else LyricsEditorDialog(viewModel, editor)
}

/** While the preview plays in the real lyrics views: what is going on, and the way back. */
@Composable
private fun LyricsPreviewBar(viewModel: PlayerViewModel) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().padding(top = 56.dp), contentAlignment = Alignment.TopCenter) {
        Surface(shape = CircleShape, color = scheme.inverseSurface, shadowElevation = 12.dp) {
            Row(Modifier.padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Visibility, null, tint = scheme.inverseOnSurface, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(str("lyrics_editor_preview_banner"), color = scheme.inverseOnSurface, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(14.dp))
                Button(onClick = { viewModel.endLyricsPreview() }, shapes = ButtonDefaults.shapes()) { Text(str("lyrics_editor_back")) }
                Spacer(Modifier.width(6.dp))
                FilledTonalButton(onClick = { viewModel.saveLyricsEditor() }, shapes = ButtonDefaults.shapes()) { Text(str("lyrics_editor_save")) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LyricsEditorDialog(viewModel: PlayerViewModel, editor: LyricsEditorState) {
    val scheme = MaterialTheme.colorScheme
    var publishing by remember { mutableStateOf(false) }
    var askPublish by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val track = viewModel.uiCurrentTrack

    Dialog(onDismissRequest = { viewModel.closeLyricsEditor() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = scheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.92f),
        ) {
            Column(Modifier.fillMaxSize().padding(20.dp)) {
                // The stages, and what to do with the result.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(scheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.TouchApp, null, tint = scheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(str("lyrics_editor_title"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            listOfNotNull(track?.title, track?.displayArtist?.takeIf { it.isNotBlank() }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ExpressiveConnectedButtonGroup(
                        options = EditorStage.entries.toList(),
                        selectedOption = editor.stage,
                        onOptionSelected = { stage ->
                            if (stage != EditorStage.TEXT && editor.stage == EditorStage.TEXT) editor.applyText()
                            editor.stage = stage
                        },
                        uncheckedContainerColor = scheme.surfaceContainerHighest,
                        labelProvider = {
                            Text(
                                str(
                                    when (it) {
                                        EditorStage.TEXT -> "lyrics_editor_stage_text"
                                        EditorStage.SYNC -> "lyrics_editor_stage_sync"
                                        EditorStage.DUET -> "lyrics_editor_stage_duet"
                                    }
                                )
                            )
                        },
                    )
                    Spacer(Modifier.width(16.dp))
                    OutlinedButton(
                        onClick = {
                            if (editor.stage == EditorStage.TEXT) editor.applyText()
                            viewModel.previewLyricsEditor()
                        },
                        enabled = editor.timedCount > 0,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.Rounded.Visibility, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str("lyrics_editor_preview"))
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = { askPublish = true },
                        enabled = !publishing && editor.timedCount > 0,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        if (publishing) LoadingIndicator(Modifier.size(18.dp)) else Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(if (publishing) "lyrics_editor_publishing" else "lyrics_editor_publish"))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { viewModel.saveLyricsEditor() }, enabled = editor.timedCount > 0, shapes = ButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str("lyrics_editor_save"))
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { viewModel.closeLyricsEditor() }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Close, str("btn_close"))
                    }
                }
                Spacer(Modifier.height(16.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (editor.stage) {
                        EditorStage.TEXT -> TextStage(viewModel, editor)
                        EditorStage.SYNC -> SyncStage(viewModel, editor)
                        EditorStage.DUET -> DuetStage(editor)
                    }
                }
            }
        }
    }

    if (askPublish) {
        AlertDialog(
            onDismissRequest = { askPublish = false },
            title = { Text(str("lyrics_editor_publish_title")) },
            text = { Text(str("lyrics_editor_publish_desc")) },
            confirmButton = {
                Button(
                    onClick = {
                        askPublish = false
                        val t = track
                        if (!editor.prepareOutput(requireComplete = true) || t == null) {
                            Toaster.show(str("lyrics_editor_publish_incomplete"))
                        } else {
                            val lines = editor.build(viewModel.duration)
                            publishing = true
                            scope.launch {
                                val result = LrcLibPublisher.publish(
                                    LrcLibPublisher.Submission(
                                        trackName = t.title.orEmpty(),
                                        artistName = t.displayArtist.ifBlank { t.user?.username.orEmpty() },
                                        albumName = t.publisherMetadata?.albumTitle.orEmpty(),
                                        durationSeconds = (viewModel.duration / 1000).toInt(),
                                        plainLyrics = LyricsEditorExport.toPlain(lines),
                                        syncedLyrics = LyricsEditorExport.toLrc(lines),
                                    )
                                )
                                publishing = false
                                when (result) {
                                    LrcLibPublisher.Result.Published -> Toaster.confirm(str("lyrics_editor_published"))
                                    is LrcLibPublisher.Result.Failed -> Toaster.show(str("lyrics_editor_publish_failed", result.message))
                                }
                            }
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(str("lyrics_editor_publish")) }
            },
            dismissButton = {
                TextButton(onClick = { askPublish = false }, shapes = ButtonDefaults.shapes()) { Text(str("btn_cancel")) }
            },
        )
    }
}

// ─── Text ──────────────────────────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TextStage(viewModel: PlayerViewModel, editor: LyricsEditorState) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var fetching by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = editor.text,
            onValueChange = { editor.text = it },
            placeholder = { Text(str("lyrics_editor_text_hint")) },
            textStyle = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
            shape = RoundedCornerShape(24.dp),
            // Marked as text input, or every letter typed here would also fire the app's one-key shortcuts
            // (L likes the playing track, R reposts it…).
            modifier = Modifier.weight(1f).fillMaxHeight().trackTextInput(),
        )
        Spacer(Modifier.width(20.dp))
        Column(Modifier.width(300.dp).fillMaxHeight()) {
            Text(str("lyrics_editor_text_hint"), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(
                onClick = {
                    val t = viewModel.uiCurrentTrack
                    if (t != null) {
                        fetching = true
                        scope.launch {
                            val query = listOf(t.title.orEmpty(), t.displayArtist).filter { it.isNotBlank() }.joinToString(" ")
                            val hit = GeniusClient.search(query).firstOrNull()
                            val text = hit?.let { GeniusClient.lyrics(it.id) }
                            fetching = false
                            if (text.isNullOrBlank()) Toaster.show(str("lyrics_editor_genius_none"))
                            else editor.text = LyricsEditorText.clean(text)
                        }
                    }
                },
                enabled = !fetching,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (fetching) {
                    LoadingIndicator(Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(str("lyrics_editor_from_genius"))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { editor.text = LyricsEditorText.clean(editor.text) },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(str("lyrics_editor_clean")) }
            Spacer(Modifier.height(24.dp))
            Text(str("lyrics_editor_mode"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            ExpressiveConnectedButtonGroup(
                options = SyncMode.entries.toList(),
                selectedOption = editor.mode,
                onOptionSelected = { editor.mode = it },
                fillMaxWidth = true,
                uncheckedContainerColor = scheme.surfaceContainerHighest,
                labelProvider = { Text(str(if (it == SyncMode.LINE) "lyrics_editor_mode_line" else "lyrics_editor_mode_word")) },
            )
            Spacer(Modifier.weight(1f))
            if (CustomLyricsStore.has(editor.trackId)) {
                TextButton(
                    onClick = {
                        viewModel.deleteCustomLyrics()
                        viewModel.closeLyricsEditor()
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str("lyrics_editor_delete_custom"))
                }
                Spacer(Modifier.height(8.dp))
            }
            Button(
                onClick = {
                    editor.applyText()
                    editor.stage = EditorStage.SYNC
                },
                enabled = editor.text.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(str("lyrics_editor_start_sync"), fontWeight = FontWeight.Bold) }
        }
    }
}

// ─── Timing ────────────────────────────────────────────────────────────────────────────────────────────────

/** The playhead as the engine has it this instant, not the value the UI last copied. */
private fun playhead(): Long = MusicManager.player.currentPosition.coerceAtLeast(0L)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SyncStage(viewModel: PlayerViewModel, editor: LyricsEditorState) {
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    var position by remember { mutableLongStateOf(playhead()) }
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        while (true) {
            position = playhead()
            delay(50)
        }
    }
    LaunchedEffect(editor.cursor) {
        if (editor.lines.isNotEmpty()) {
            listState.animateScrollToItem((editor.cursor - 2).coerceIn(0, editor.lines.lastIndex))
        }
    }
    val tap = { editor.tap(playhead()) }
    val undo = { editor.undo()?.let { viewModel.seekTo((it - 2_000).coerceAtLeast(0)) } }
    // Space, the arrows and P are the app's own shortcuts (play / pause, seek), handled by the window before any
    // view sees them: the editor takes them first while it is timing, as the sleep screen does with Space.
    androidx.compose.runtime.DisposableEffect(editor) {
        val previous = com.alananasss.kittytune.core.GlobalShortcutDispatcher.interceptor
        com.alananasss.kittytune.core.GlobalShortcutDispatcher.interceptor = { e ->
            if (e.type != KeyEventType.KeyDown) false
            else when (e.key) {
                Key.Spacebar -> { tap(); true }
                Key.DirectionLeft -> { viewModel.seekTo((playhead() - 3_000).coerceAtLeast(0)); true }
                Key.DirectionRight -> { viewModel.seekTo(playhead() + 3_000); true }
                Key.P -> { viewModel.togglePlayPause(); true }
                else -> false
            }
        }
        onDispose { com.alananasss.kittytune.core.GlobalShortcutDispatcher.interceptor = previous }
    }

    Column(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.Spacebar -> { tap(); true }
                    Key.Enter, Key.NumPadEnter -> { editor.stampEnd(playhead()); true }
                    Key.Backspace -> { undo(); true }
                    Key.DirectionLeft -> { viewModel.seekTo((playhead() - 3_000).coerceAtLeast(0)); true }
                    Key.DirectionRight -> { viewModel.seekTo(playhead() + 3_000); true }
                    Key.P -> { viewModel.togglePlayPause(); true }
                    else -> false
                }
            },
    ) {
        // The lines, the next one to stamp held near the middle.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 120.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(editor.lines) { index, line ->
                    val nextStart = editor.lines.getOrNull(index + 1)?.start
                    val start = line.start
                    SyncLine(
                        line = line,
                        isNext = index == editor.cursor,
                        wordCursor = if (index == editor.cursor) editor.wordCursor else -1,
                        mode = editor.mode,
                        playing = start != null && position >= start && (line.end?.let { position < it } ?: true) &&
                            (nextStart?.let { position < it } ?: true),
                        onClick = {
                            editor.moveTo(index)
                            start?.let { viewModel.seekTo((it - 1_500).coerceAtLeast(0)) }
                            runCatching { focus.requestFocus() }
                        },
                    )
                }
            }
            Text(
                str("lyrics_editor_progress", editor.timedCount, editor.lines.size),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            )
        }
        Text(
            str(if (editor.mode == SyncMode.LINE) "lyrics_editor_keys" else "lyrics_editor_keys_word"),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        )
        TransportBar(
            viewModel = viewModel,
            position = position,
            onTap = { tap(); runCatching { focus.requestFocus() } },
            onEnd = { editor.stampEnd(playhead()); runCatching { focus.requestFocus() } },
            onUndo = { undo(); runCatching { focus.requestFocus() } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncLine(line: EditorLine, isNext: Boolean, wordCursor: Int, mode: SyncMode, playing: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        when {
            isNext -> scheme.primaryContainer
            playing -> scheme.secondaryContainer
            else -> Color.Transparent
        },
        label = "syncLine",
    )
    val alpha by animateFloatAsState(if (isNext || playing || line.start == null) 1f else 0.55f, label = "syncLineAlpha")
    Row(
        Modifier
            .widthIn(max = 900.dp)
            .fillMaxWidth()
            .padding(vertical = 3.dp, horizontal = 24.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = if (isNext) 14.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            line.start?.let { LyricsEditorExport.stamp(it) } ?: "--:--.--",
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.labelMedium,
            color = if (line.start != null) scheme.primary else scheme.outline,
            modifier = Modifier.width(76.dp),
        )
        val style = if (isNext) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium
        if (mode == SyncMode.WORD && isNext) {
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                line.words.forEachIndexed { i, w ->
                    Text(
                        w.text,
                        style = style,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            i < wordCursor -> scheme.onPrimaryContainer
                            i == wordCursor -> scheme.primary
                            else -> scheme.onPrimaryContainer.copy(alpha = 0.45f)
                        },
                    )
                }
            }
        } else {
            Text(
                if (line.isBackground) "(${line.text})" else line.text,
                style = style,
                fontWeight = if (isNext) FontWeight.Bold else FontWeight.SemiBold,
                fontStyle = if (line.isBackground) FontStyle.Italic else null,
                color = (if (isNext) scheme.onPrimaryContainer else scheme.onSurface).copy(alpha = alpha),
                modifier = Modifier.weight(1f),
            )
        }
        if (line.isBackground) {
            Text(str("lyrics_editor_backing"), style = MaterialTheme.typography.labelSmall, color = scheme.tertiary)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TransportBar(viewModel: PlayerViewModel, position: Long, onTap: () -> Unit, onEnd: () -> Unit, onUndo: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val duration = viewModel.duration.coerceAtLeast(1L)
    var dragging by remember { mutableStateOf<Float?>(null) }
    var volume by remember { mutableFloatStateOf(viewModel.volume) }
    val speeds = listOf(0.5f, 0.75f, 1f)
    Surface(shape = RoundedCornerShape(28.dp), color = scheme.surfaceContainerHigh) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(LyricsEditorExport.stamp(position), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = dragging ?: (position.toFloat() / duration).coerceIn(0f, 1f),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { viewModel.seekTo((it * duration).toLong()) }
                        dragging = null
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Text(
                    LyricsEditorExport.stamp(duration),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { viewModel.togglePlayPause() }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp)) {
                    Icon(if (viewModel.uiIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                }
                Spacer(Modifier.width(12.dp))
                Text(str("lyrics_editor_speed"), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                ExpressiveConnectedButtonGroup(
                    options = speeds,
                    selectedOption = viewModel.uiPlaybackSpeed.takeIf { it in speeds },
                    onOptionSelected = { viewModel.setCustomSpeed(it) },
                    uncheckedContainerColor = scheme.surfaceContainerHighest,
                    labelProvider = { Text(if (it == 1f) "1×" else "$it×") },
                )
                Spacer(Modifier.width(16.dp))
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Slider(
                    value = volume,
                    onValueChange = {
                        volume = it
                        viewModel.updateVolume(it)
                    },
                    modifier = Modifier.width(140.dp).padding(horizontal = 8.dp),
                )
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = onUndo, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str("lyrics_editor_undo"))
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(onClick = onEnd, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardReturn, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str("lyrics_editor_end"))
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onTap, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(52.dp).widthIn(min = 160.dp)) {
                    Icon(Icons.Rounded.TouchApp, null)
                    Spacer(Modifier.width(8.dp))
                    Text(str("lyrics_editor_tap"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ─── Singers ───────────────────────────────────────────────────────────────────────────────────────────────

/** Who sings each line (tester's list, 87): to make a duet, or to fix one the app split wrongly. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DuetStage(editor: LyricsEditorState) {
    val scheme = MaterialTheme.colorScheme
    val singers = listOf(LyricSinger.DEFAULT, LyricSinger.SINGER_1, LyricSinger.SINGER_2, LyricSinger.BOTH)
    Column(Modifier.fillMaxSize()) {
        Text(str("lyrics_editor_singer_hint"), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(editor.lines) { index, line ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(scheme.surfaceContainerHigh)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        line.start?.let { LyricsEditorExport.stamp(it) } ?: "--:--.--",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.primary,
                        modifier = Modifier.width(76.dp),
                    )
                    Text(
                        if (line.isBackground) "(${line.text})" else line.text,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = when (line.singer) {
                            LyricSinger.SINGER_2 -> TextAlign.End
                            LyricSinger.BOTH -> TextAlign.Center
                            else -> TextAlign.Start
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                    ExpressiveConnectedButtonGroup(
                        options = singers,
                        selectedOption = line.singer,
                        onOptionSelected = { editor.setSinger(index, it) },
                        uncheckedContainerColor = scheme.surfaceContainerHighest,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        labelProvider = {
                            Text(
                                str(
                                    when (it) {
                                        LyricSinger.SINGER_1 -> "lyrics_editor_singer_1"
                                        LyricSinger.SINGER_2 -> "lyrics_editor_singer_2"
                                        LyricSinger.BOTH -> "lyrics_editor_singer_both"
                                        else -> "lyrics_editor_singer_none"
                                    }
                                ),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    ExpressiveConnectedButtonGroup(
                        options = listOf(true),
                        selectedOption = line.isBackground.takeIf { it },
                        onOptionSelected = { editor.setBackground(index, !line.isBackground) },
                        uncheckedContainerColor = scheme.surfaceContainerHighest,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        labelProvider = { Text(str("lyrics_editor_backing"), style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
        }
    }
}
