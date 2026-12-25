package com.alananasss.kittytune.ui.player.cover

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.LocalWindowSeen
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.cover.Bars
import com.alananasss.kittytune.data.cover.LoopClock
import com.alananasss.kittytune.data.cover.MusicVideoFinder
import com.alananasss.kittytune.data.cover.SongClock
import com.alananasss.kittytune.data.cover.excerptOf
import com.alananasss.kittytune.data.cover.followsSong
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.playbackKey
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlin.math.max
import kotlin.math.roundToInt

/** The music video behind the full player: nothing until a picture of the playing song's video is there. */
@Stable
internal class MusicVideoState {
    var frame by mutableStateOf<ImageBitmap?>(null)
    var bars by mutableStateOf(Bars.None)

    /** Changes only when the video comes or goes, so the player does not recompose with every picture. */
    val isShowing by derivedStateOf { frame != null }
}

/**
 * Looks up the playing song's music video and keeps its pictures on the song. A video cut differently from the song
 * could only drift away from it, so an excerpt of that one loops instead.
 */
@Composable
internal fun rememberMusicVideo(viewModel: PlayerViewModel): MusicVideoState {
    val state = remember { MusicVideoState() }
    val prefs = viewModel.playerPrefs
    val enabled by prefs.musicVideoBackgroundFlow().collectAsState(initial = prefs.getMusicVideoBackgroundEnabled())
    val blurred by prefs.musicVideoBlurFlow().collectAsState(initial = prefs.getMusicVideoBlurEnabled())
    val track = viewModel.uiCurrentTrack
    val key = track?.playbackKey()
    val isWindowSeen = LocalWindowSeen.current

    LaunchedEffect(key, enabled) { state.frame = null }
    LaunchedEffect(key, enabled, blurred, isWindowSeen) {
        if (track == null || !enabled || !isWindowSeen) return@LaunchedEffect
        state.bars = Bars.None
        val maxHeight = if (blurred) BLURRED_HEIGHT else SHARP_HEIGHT
        for (fresh in listOf(false, true)) {
            val video = MusicVideoFinder.find(track, maxHeight, fresh) ?: break
            val song = SongClock()
            val loop = LoopClock(excerptOf(video.lengthMs))
            try {
                decodeMusicVideo(
                    url = video.url,
                    maxDimension = if (blurred) BLURRED_DIMENSION else SHARP_DIMENSION,
                    minFrameGapMs = FRAME_GAP_MS,
                    targetMs = {
                        val playing = viewModel.uiIsPlaying
                        val transition = !viewModel.isRemotePlayback && MusicManager.isCrossfadingOut
                        val songMs = song.position(viewModel.uiCurrentPosition, playing, viewModel.uiPlaybackSpeed, transition)
                        val loopMs = loop.position(playing)
                        if (followsSong(video.lengthMs, viewModel.uiDuration)) songMs else loopMs
                    },
                    onBars = { state.bars = it },
                    emit = { state.frame = it },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w("MusicVideo", "Could not play the music video: ${e.javaClass.simpleName}")
            }
        }
        state.frame = null
    }
    return state
}

/** Draws the video over whatever background is under it, with a [scrim] the player's text stays readable on. */
@Composable
internal fun MusicVideoBackground(state: MusicVideoState, prefs: PlayerPreferences, scrim: Color = Color.Black) {
    val blurred by prefs.musicVideoBlurFlow().collectAsState(initial = prefs.getMusicVideoBlurEnabled())
    val alpha by animateFloatAsState(if (state.isShowing) 1f else 0f, tween(500), label = "musicVideo")
    if (!state.isShowing) return
    Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) {
        val sides by animateFloatAsState(state.bars.sides, tween(BARS_ZOOM_MS), label = "sideBars")
        val ends by animateFloatAsState(state.bars.ends, tween(BARS_ZOOM_MS), label = "endBars")
        Canvas(Modifier.fillMaxSize().then(if (blurred) Modifier.blur(40.dp) else Modifier)) {
            state.frame?.let { drawFilling(it, Bars(sides, ends)) }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to scrim.copy(alpha = 0.50f),
                    0.35f to scrim.copy(alpha = 0.42f),
                    1f to scrim.copy(alpha = 0.72f),
                )
            )
        )
    }
}

/** Fills the canvas with [frame], leaving out its black [bars] and whatever does not fit. */
private fun DrawScope.drawFilling(frame: ImageBitmap, bars: Bars) {
    val width = frame.width * (1 - 2 * bars.sides)
    val height = frame.height * (1 - 2 * bars.ends)
    val scale = max(size.width / width, size.height / height)
    if (!scale.isFinite() || scale <= 0f) return
    val shown = IntSize(
        (size.width / scale).roundToInt().coerceIn(1, frame.width),
        (size.height / scale).roundToInt().coerceIn(1, frame.height),
    )
    drawImage(
        image = frame,
        srcOffset = IntOffset((frame.width - shown.width) / 2, (frame.height - shown.height) / 2),
        srcSize = shown,
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
    )
}

private const val BARS_ZOOM_MS = 600
private const val SHARP_HEIGHT = 720
private const val SHARP_DIMENSION = 1280
private const val BLURRED_HEIGHT = 360
private const val BLURRED_DIMENSION = 480

/** Halves 50 and 60 fps videos. Anything over 33 would also halve the usual 24 to 30 fps ones, which then stutter. */
private const val FRAME_GAP_MS = 30L
