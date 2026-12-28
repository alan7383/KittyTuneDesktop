@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.upload

import androidx.compose.foundation.Image
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.alananasss.kittytune.ui.common.ScrollableColumn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.alananasss.kittytune.core.NativeFileDialog
import com.alananasss.kittytune.core.droppedPayload
import com.alananasss.kittytune.core.image.SkiaImages
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.audio.AudioEngine
import com.alananasss.kittytune.data.StreamResolver
import com.alananasss.kittytune.domain.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.util.Base64

/*
 * What the upload page needs from the computer: choosing and dropping files, reading them, and playing the preview.
 * The rest of the page is the same as on a phone.
 */

internal typealias Picture = org.jetbrains.skia.Image

internal val AUDIO_EXTENSIONS = listOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "aiff")
private val IMAGE_EXTENSIONS = listOf("jpg", "jpeg", "png", "webp")

internal fun decodePicture(file: File): Picture? = runCatching { SkiaImages.decode(file) }.getOrNull()

internal fun Picture.toJpegBase64(): String =
    Base64.getEncoder().encodeToString(SkiaImages.encode(this, SkiaImages.Format.JPEG, quality = 85, jpegBackground = 0xFF000000.toInt()))

@Composable
internal fun PictureImage(picture: Picture, modifier: Modifier = Modifier) {
    val bitmap = remember(picture) { picture.toComposeImageBitmap() }
    Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
}

/** What a music file says of itself. */
internal data class AudioTags(
    val seconds: Int, val title: String?, val artist: String?, val album: String?, val genre: String?,
    val year: String?, val composer: String?, val isrc: String?, val artwork: Picture?,
)

internal fun readAudioTags(file: File): AudioTags? = runCatching {
    val audio = AudioFileIO.read(file)
    fun tag(key: FieldKey) = runCatching { audio.tag?.getFirst(key)?.trim()?.takeIf { it.isNotBlank() } }.getOrNull()
    AudioTags(
        seconds = audio.audioHeader?.trackLength ?: 0,
        title = tag(FieldKey.TITLE), artist = tag(FieldKey.ARTIST), album = tag(FieldKey.ALBUM), genre = tag(FieldKey.GENRE),
        year = tag(FieldKey.YEAR), composer = tag(FieldKey.COMPOSER), isrc = tag(FieldKey.ISRC),
        artwork = runCatching { audio.tag?.firstArtwork?.binaryData?.let(SkiaImages::decode) }.getOrNull(),
    )
}.getOrNull()

internal class UploadPickers(val audio: () -> Unit, val artwork: () -> Unit, val storefront: () -> Unit, val more: () -> Unit = {})

private fun picturePicker(chosen: (File) -> Unit): () -> Unit = {
    NativeFileDialog.launch { openFile(str("upload_choose_artwork"), NativeFileDialog.FileType("Images", IMAGE_EXTENSIONS))?.let(chosen) }
}

@Composable
internal fun rememberPicturePicker(chosen: (File) -> Unit): () -> Unit = remember { picturePicker(chosen) }

@Composable
internal fun rememberUploadPickers(viewModel: UploadViewModel): UploadPickers = remember(viewModel) {
    fun songs(chosen: (List<File>) -> Unit): () -> Unit = {
        NativeFileDialog.launch { openFiles(str("upload_choose_audio"), NativeFileDialog.FileType("Audio", AUDIO_EXTENSIONS)).let(chosen) }
    }
    UploadPickers(
        audio = songs(viewModel::onFilesSelected),
        artwork = picturePicker(viewModel::onArtworkSelected),
        storefront = picturePicker(viewModel::onStorefrontImageSelected),
        more = songs(viewModel::addWaiting),
    )
}

/** Takes a track or a cover dropped anywhere on the page. */
@Composable
internal fun Modifier.dropsUploads(viewModel: UploadViewModel, onOver: (Boolean) -> Unit): Modifier {
    val target = remember(viewModel) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) = onOver(true)
            override fun onExited(event: DragAndDropEvent) = onOver(false)
            override fun onEnded(event: DragAndDropEvent) = onOver(false)
            override fun onDrop(event: DragAndDropEvent): Boolean {
                onOver(false)
                val files = droppedFiles(event)
                val audio = files.filter { it.extension.lowercase() in AUDIO_EXTENSIONS }
                val image = files.firstOrNull { it.extension.lowercase() in IMAGE_EXTENSIONS }
                viewModel.onFilesSelected(audio)
                image?.let(viewModel::onArtworkSelected)
                return audio.isNotEmpty() || image != null
            }
        }
    }
    return dragAndDropTarget(shouldStartDragAndDrop = { true }, target = target)
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal fun droppedFiles(event: DragAndDropEvent): List<File> = event.droppedPayload?.files.orEmpty().map(::File)

/** Plays the part of the track listeners will hear first. */
internal class SnippetPlayer(private val scope: CoroutineScope, private val viewModel: UploadViewModel) {
    private val engine = AudioEngine()
    private var job: Job? = null
    var isPlaying by mutableStateOf(false)
        private set
    var isLoading by mutableStateOf(false)
        private set

    init {
        engine.onCompletion = { isPlaying = false }
        engine.onError = { stop() }
    }

    fun toggle() = if (isPlaying || isLoading) stop() else play()

    fun stop() {
        job?.cancel()
        job = null
        runCatching { engine.stop() }
        isPlaying = false
        isLoading = false
    }

    private fun play() {
        isLoading = true
        job = scope.launch {
            try {
                val source = viewModel.selectedFile?.absolutePath ?: withContext(Dispatchers.IO) {
                    StreamResolver.resolveStream(
                        Track(id = viewModel.editingTrackId ?: 0L, title = viewModel.title, artworkUrl = null, durationMs = viewModel.trackDurationSeconds * 1000L, user = null),
                    )
                } ?: return@launch
                engine.setMediaItem(url = source, startPositionMs = viewModel.snippetStartSeconds * 1000L)
                engine.prepare()
                engine.play()
                isLoading = false
                isPlaying = true
                delay((viewModel.snippetEndSeconds - viewModel.snippetStartSeconds) * 1000L)
                engine.stop()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
            isLoading = false
            isPlaying = false
        }
    }

    fun release() {
        stop()
        runCatching { engine.release() }
    }
}

@Composable
internal fun rememberSnippetPlayer(viewModel: UploadViewModel): SnippetPlayer {
    val scope = rememberCoroutineScope()
    val player = remember(viewModel) { SnippetPlayer(scope, viewModel) }
    DisposableEffect(player) { onDispose { player.release() } }
    return player
}

/** A scrolling page, which leaves room at its end for the player floating over it. */
@Composable
internal fun UploadPage(
    modifier: Modifier = Modifier, state: ScrollState = rememberScrollState(), padding: PaddingValues = PaddingValues(bottom = 32.dp),
    vertical: Arrangement.Vertical = Arrangement.Top, horizontal: Alignment.Horizontal = Alignment.Start, content: @Composable ColumnScope.() -> Unit,
) = ScrollableColumn(modifier, state, verticalArrangement = vertical, horizontalAlignment = horizontal, contentPadding = padding, content = content)

/** What opens over the page: a dialog on a computer, a sheet on a phone. */
@Composable
internal fun UploadPanel(title: String, onClose: () -> Unit, width: Dp = 520.dp, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.widthIn(max = width)) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.Close, str("btn_close")) }
                }
                Spacer(Modifier.height(12.dp))
                content()
            }
        }
    }
}

/** Called when an upload starts. A computer lets the app finish it by itself. */
@Suppress("UNUSED_PARAMETER")
internal fun keepUploading(viewModel: UploadViewModel) = Unit
