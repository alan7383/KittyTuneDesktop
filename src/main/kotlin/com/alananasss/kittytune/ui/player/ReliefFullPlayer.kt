package com.alananasss.kittytune.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.audio.beat.LiveSpectrum
import com.alananasss.kittytune.audio.listOutputDevices
import com.alananasss.kittytune.core.LocalWindowSeen
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.local.PlayerSliderStyle
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.playbackKey
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.common.LocalAmbientClock
import com.alananasss.kittytune.ui.common.ProvideAmbientClock
import com.alananasss.kittytune.ui.common.withAmbientFrameNanos
import com.alananasss.kittytune.ui.main.OutputDevicePicker
import com.alananasss.kittytune.ui.main.PlaybackSeekBar
import com.alananasss.kittytune.ui.main.rememberShowRemainingTime
import com.alananasss.kittytune.ui.main.volumeIcon
import com.alananasss.kittytune.ui.main.volumePercentLabel
import com.alananasss.kittytune.ui.main.volumeWheel
import com.alananasss.kittytune.ui.player.cover.MusicVideoBackground
import com.alananasss.kittytune.ui.player.cover.MusicVideoState
import com.alananasss.kittytune.ui.theme.ExpressiveFlexFonts
import com.alananasss.kittytune.ui.theme.ThemeState
import com.alananasss.kittytune.util.LinuxAudioManager
import com.alananasss.kittytune.utils.makeTimeString
import com.materialkolor.hct.Hct
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.SamplingMode
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * The Relief full player, after the one of ii-p3drovfx's music app (GPL-3.0, github.com/P3DROVFX/ii-p3drovfx,
 * `NowPlayingRelief.qml`), with its measures:
 *
 * - The page is a contour map in the cover's colour that moves with the music (see [ReliefMotion]), and the cover is
 *   the ground above a certain altitude, so its outline is one of the lines (see [ReliefMap]).
 * - The song's name as large as it fits, which the lyrics replace. The queue and the similar songs open at the
 *   right, while the cover slides aside and gets smaller.
 * - From one song to the next the page stays: the next cover rises as the other sinks, and the ink of its colours
 *   spreads over the map.
 */
@Composable
internal fun ReliefFullPlayer(
    viewModel: PlayerViewModel,
    musicVideo: MusicVideoState,
    quickSettingsOpen: Boolean,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onExit: () -> Unit,
) {
    com.alananasss.kittytune.core.MovesSmoothly()
    // The map fills the page, so the wave and the lyrics over it cost nothing more at the same rate.
    val isSmooth = viewModel.reliefLook.run { isSmooth && !isStill }
    val page = @Composable { ReliefContent(viewModel, musicVideo, quickSettingsOpen, onSearch, onSettings, onExit) }
    if (isSmooth) ProvideAmbientClock(followsDisplay = true, content = page) else page()
}

@Composable
private fun ReliefContent(
    viewModel: PlayerViewModel,
    musicVideo: MusicVideoState,
    quickSettingsOpen: Boolean,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onExit: () -> Unit,
) {
    val track = viewModel.uiCurrentTrack ?: return
    var panel by remember { mutableStateOf<ReliefPanel?>(null) }
    val fallback = ThemeState.coverSeedColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val look = viewModel.reliefLook
    val turn = rememberReliefTurn(viewModel)
    val motion = remember { ReliefMotion() }
    motion.look = look
    val tick = rememberReliefTicks(motion, viewModel, isStill = look.isStill)
    val appColor = MaterialTheme.colorScheme.primary

    val aside by animateFloatAsState(if (panel?.isBeside == true) 1f else 0f, tween(MOVE_MS, easing = MOVE_EASING), label = "reliefAside")
    val lyrics by animateFloatAsState(if (panel == ReliefPanel.LYRICS) 1f else 0f, tween(MOVE_MS, easing = MOVE_EASING), label = "reliefLyrics")
    // In few steps: every button follows them.
    val tone by remember(turn) { derivedStateOf { floor(turn.inkSpread * 32f + 0.5f) / 32f } }
    @Composable
    fun painted(song: ReliefSong) = remember(song, if (look.isAppColors || song.seed == null) fallback else null, look.isAppColors, appColor, look.saturation) {
        val (base, ink) = reliefColors(if (look.isAppColors) appColor else song.seed ?: fallback, look.saturation)
        ReliefPaint(song.cover, base, ink)
    }
    val first = painted(turn.from ?: blankSong)
    val next = turn.to?.let { painted(it) }
    val colors = remember(first, next, tone) {
        if (next == null) ReliefColors(first.base, first.ink) else ReliefColors(lerp(first.base, next.base, tone), lerp(first.ink, next.ink, tone))
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val page = remember(maxWidth, maxHeight) { ReliefPage(maxWidth.value, maxHeight.value) }
        ReliefMap(
            motion = motion,
            tick = { tick.intValue },
            // Nothing behind the video is worth drawing while it covers the page.
            frame = { if (musicVideo.isShowing) null else page.frame(first, next, turn, aside, lyrics) },
            sharpness = look.sharpness,
            modifier = Modifier.fillMaxSize(),
        )
        MusicVideoBackground(musicVideo, viewModel.playerPrefs, scrim = colors.base)

        if (aside < 1f && !page.isTiny) {
            val side = page.coverRadius * 1.3f
            CoverWithMoments(
                viewModel,
                Modifier.offset((page.coverX - side / 2f).dp, (page.coverY - side / 2f).dp).size(side.dp).graphicsLayer { alpha = 1f - aside },
            ) {}
        }

        ReliefHead(viewModel, page, colors, panel, { panel = if (panel == it) null else it }, quickSettingsOpen, onSearch, onSettings, onExit)

        val isForward = turn.direction > 0
        val titleAlpha = ((1f - aside * 2.4f) * (1f - lyrics * 2.2f)).coerceIn(0f, 1f)
        if (titleAlpha > 0f) {
            SongChange(track, isForward, Modifier.offset(page.side.dp, page.titleTop.dp).size(page.titleWidth.dp, page.titleRoom.dp).graphicsLayer { alpha = titleAlpha }) { shown ->
                // Around the middle of its room beside the cover, hung from the top of it under the cover.
                Box(Modifier.fillMaxSize(), contentAlignment = if (page.isTiny) Alignment.TopStart else Alignment.CenterStart) {
                    Column {
                        ReliefArtist(shown, if (page.isTiny) 18f else 22f, colors)
                        ReliefTitle(shown.title.orEmpty(), page.titleWidth, 2, page.titleMax, page.titleMin, colors.ink)
                    }
                }
            }
        }
        val nameAlpha = ((aside - 0.45f) / 0.55f).coerceIn(0f, 1f)
        if (nameAlpha > 0f) {
            SongChange(track, isForward, Modifier.offset(page.side.dp, page.nameY.dp).width(page.nameWidth.dp).graphicsLayer { alpha = nameAlpha }) { shown ->
                Column {
                    ReliefTitle(shown.title.orEmpty(), page.nameWidth, 1, if (page.isNarrow) 32f else 72f, if (page.isNarrow) 24f else 44f, colors.ink, lineRatio = 74f / 72f)
                    ReliefArtist(shown, if (page.isNarrow) 16f else 19f, colors)
                }
            }
        }
        if (lyrics > 0f) {
            val palette = remember(colors) { FullPlayerPalette(colors.base, listOf(colors.base), colors.ink, colors.ink.copy(alpha = 0.5f)) }
            Box(
                Modifier
                    .offset(page.side.dp, (page.lyricsTop + (1f - lyrics) * 18f).dp)
                    .size(page.titleWidth.dp, page.lyricsHeight.dp)
                    .graphicsLayer { alpha = lyrics * (1f - aside * 2.4f).coerceIn(0f, 1f) },
            ) { LyricsOnCoverColour(viewModel, palette) }
        }
        if (aside > 0f) {
            // The last panel stays while it leaves.
            var beside by remember { mutableStateOf(ReliefPanel.QUEUE) }
            panel?.takeIf { it.isBeside }?.let { beside = it }
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.glass,
                contentColor = colors.ink,
                modifier = Modifier
                    .offset((page.panelX + (1f - aside) * 24f).dp, PANEL_TOP.dp)
                    .size(page.panelWidth.dp, page.panelHeight.dp)
                    .graphicsLayer { alpha = aside },
            ) {
                when (beside) {
                    ReliefPanel.RELATED -> RelatedSongs(viewModel, track, colors)
                    else -> UpNextList(viewModel, colors.ink, colors.dim, Modifier.fillMaxSize().padding(horizontal = 8.dp), header = false)
                }
            }
        }

        ReliefProgress(viewModel, page, colors)
        ReliefControls(viewModel, page, colors)
    }
}

/** What the tabs at the top open: the lyrics in the title's place, the others beside the cover. */
private enum class ReliefPanel(val isBeside: Boolean) { LYRICS(false), QUEUE(true), RELATED(true) }

private const val MOVE_MS = 600
private val MOVE_EASING = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
private const val PANEL_TOP = 92f
private const val ROOM_TOP = 84f

/** Where everything is on a page of this size, in dp: the measures of ii's 1280×800 prototype, hung from the edges. */
internal class ReliefPage(val width: Float, val height: Float) {
    /** The panels take the whole width; the cover sits above the title; the controls take two rows. */
    val isNarrow = width < 1_100f
    val isTiny = width < 760f
    val isStacked = width < 600f
    val side = if (isStacked) 16f else 32f
    /** The controls hang from here. */
    val foot = height - if (isStacked) 60f else 0f
    val progressY = foot - 154f
    private val room = (foot - 178f - ROOM_TOP).coerceAtLeast(120f)
    private val grown = min(304f / 244f, max(1f, min(width / 1_280f, height / 800f)))

    val coverRadius = if (isTiny) min(170f, min(width * 0.3f, room * 0.25f)) else (if (isNarrow) 190f else 244f * grown) * min(1f, room / 538f)
    val coverX = if (isTiny) width / 2f else if (isNarrow) width - coverRadius - 60f else width - 396f
    val coverY = if (isTiny) ROOM_TOP + coverRadius * 1.05f else 330f + (height - 800f) * 0.48f

    private val titleY = if (isTiny) coverY + coverRadius * 1.15f else 373f + (height - 800f) * 0.5f
    val titleWidth = if (isTiny) width - side * 2f else max(200f, min(640f * max(1f, width / 1_280f), coverX - coverRadius * 0.88f - side))
    /** The title's room: as tall as what is free around its middle, or what is left under the cover. */
    val titleTop = if (isTiny) titleY else max(ROOM_TOP, titleY - room / 2f)
    val titleRoom = if (isTiny) max(80f, progressY - 28f - titleY) else max(80f, 2f * (titleY - titleTop))
    val titleMax = max(24f, min(if (isTiny) 72f else if (isNarrow) 120f else 172f, floor((min(titleRoom, room) - 40f) / 2f / TITLE_LINE)))
    val titleMin = min(titleMax, if (isTiny) 34f else if (isNarrow) 64f else 96f)
    val lyricsTop = if (isTiny) titleY - 4f else ROOM_TOP + 8f
    val lyricsHeight = max(80f, progressY - (if (isTiny) 28f else 34f) - lyricsTop)

    val panelWidth = if (isNarrow) width - side * 2f else 644f
    val panelX = width - side - panelWidth
    /** Under a full-width panel the song is one small line above the progress. */
    val panelHeight = max(80f, foot - 190f - (if (isNarrow) 74f else 0f) - PANEL_TOP)
    val nameY = foot - if (isNarrow) 254f else 312f
    val nameWidth = if (isNarrow) width - side * 2f else max(200f, panelX - side * 2f)
    private val asideRadius = if (isNarrow) coverRadius else max(40f, min(184f * max(1f, grown * 1.1f), min((nameY - 68f) * 0.438f, panelX * 0.305f)))
    private val asideX = if (isNarrow) -coverRadius * 2f else panelX * 0.45f
    private val asideY = if (isNarrow) coverY else 68f + (nameY - 68f) * 0.486f

    /** The map for this moment: the cover between its two places, and the two songs between theirs. */
    fun frame(from: ReliefPaint, to: ReliefPaint?, turn: ReliefTurn, aside: Float, lyrics: Float): ReliefFrame {
        fun between(a: Float, b: Float, t: Float = aside) = a + (b - a) * t
        val x = between(coverX, asideX)
        val y = between(coverY, asideY)
        val r = between(coverRadius, asideRadius)
        val focus = between(340f / 244f, 262f / 184f)
        val way = turn.direction
        val outR = if (to == null) r else r * (1f - 0.3f * turn.ease(0f, 0.7f))
        val inR = r * (0.72f + 0.28f * turn.ease(0.1f, 1f))
        val calm = if (isTiny && aside < 0.5f) {
            floatArrayOf(width / 2f, titleY + 80f, width * 0.8f, 180f)
        } else {
            floatArrayOf(
                between(titleWidth * 0.424f, panelX + panelWidth * 0.52f),
                between(titleY, PANEL_TOP + panelHeight / 2f - 11f),
                between(titleWidth * 0.675f, panelWidth * 0.776f),
                between(between(260f, max(280f, room * 0.56f), lyrics), 370f + (height - 800f) / 2f).coerceAtLeast(60f),
            )
        }
        return ReliefFrame(
            width, height,
            from = ReliefSummit(
                from.cover, from.base, from.ink,
                x = if (to == null) x else x - way * width * 0.16f * turn.ease(0f, 0.75f), y = y,
                radius = outR, focus = outR * focus,
                rise = if (to == null) 1f else 1f - turn.ease(0f, 0.62f),
            ),
            to = to?.let {
                ReliefSummit(
                    it.cover, it.base, it.ink,
                    x = x + way * width * 0.26f * (1f - turn.ease(0.1f, 1f)), y = y,
                    radius = inR, focus = inR * focus, rise = turn.ease(0.14f, 0.72f),
                )
            },
            spread = turn.inkSpread,
            originX = if (way > 0) width else 0f,
            grain = grown,
            footStart = foot - 260f,
            calm = calm,
        )
    }
}

// ── The songs ───────────────────────────────────────────────────────────────

/** One song on the map: its cover and its colour, if it has any. */
internal class ReliefSong(val cover: FluidTexture, val seed: Color?)

/** A song with the pair of colours the page takes from it. */
internal class ReliefPaint(val cover: FluidTexture, val base: Color, val ink: Color)

/** The page's colours, halfway between two songs while one gives way to the other. */
@Stable
private class ReliefColors(val base: Color, val ink: Color) {
    /** Dark glass over the map. */
    val glass = Color(base.red * 0.72f, base.green * 0.72f, base.blue * 0.72f, 0.86f)
    val dim = ink.copy(alpha = 0.72f)
}

/** The ground and the lines, from a cover's colour: its hue, deep and vivid enough for near-white words on it. */
internal fun reliefColors(seed: Color, saturation: Float = 1f): Pair<Color, Color> {
    val hct = Hct.fromInt(seed.toArgb())
    // Brought out as far as the cover has a hue at all: a grey one stays grey.
    val hued = ((hct.chroma - 6.0) / 14.0).coerceIn(0.0, 1.0)
    val chroma = max(hct.chroma, hct.chroma + (VIVID - hct.chroma) * hued) * saturation
    return Color(Hct.from(hct.hue, chroma, 36.0).toInt()) to Color(Hct.from(hct.hue, min(chroma, 8.0), 97.0).toInt())
}

private const val VIVID = 64.0

/** The passage from one song to the next: [p] goes from 0 (only [from]) to 1, then the two change places. */
@Stable
internal class ReliefTurn {
    var from by mutableStateOf<ReliefSong?>(null)
    var to by mutableStateOf<ReliefSong?>(null)
    var p by mutableFloatStateOf(0f)
    /** -1 going back to a previous song: all of it mirrored. */
    var direction by mutableIntStateOf(1)

    /** How far the next song's ink is over the page. */
    val inkSpread: Float get() = if (to == null) 0f else ease(-0.1f, 1f)

    fun ease(start: Float, end: Float): Float {
        val x = ((p - start) / (end - start)).coerceIn(0f, 1f)
        return x * x * x * (x * (x * 6f - 15f) + 10f)
    }
}

private const val TURN_SECONDS = 1.1f

/** The cover is drawn at most about 600 dp wide. */
private const val COVER_PX = 720

private data class ReliefTarget(val song: Any?, val artwork: String?, val index: Int)

/**
 * Follows the playing song. Each passage ends before the next begins, and songs skipped meanwhile are left out, so
 * the page never jumps however fast they are skipped.
 */
@Composable
private fun rememberReliefTurn(viewModel: PlayerViewModel): ReliefTurn {
    val turn = remember { ReliefTurn() }
    val clock = LocalAmbientClock.current
    LaunchedEffect(viewModel, clock) {
        var shown: ReliefTarget? = null
        snapshotFlow {
            viewModel.uiCurrentTrack?.let { ReliefTarget(it.playbackKey(), it.fullResArtwork, viewModel.uiCurrentQueueIndex) }
        }.conflate().collect { target ->
            val before = shown
            if (target == null) return@collect
            shown = target
            if (before != null && before.song == target.song && before.artwork == target.artwork) return@collect
            turn.direction = if (before != null && target.index < before.index) -1 else 1
            val url = target.artwork?.takeIf { it.isNotBlank() }
            val cover = url?.let { loadTexture(it, COVER_PX) }
            val seed = url?.let { withContext(Dispatchers.IO) { runCatching { ArtworkPalette.extractTrackColors(it) }.getOrNull() } }?.seedColor
            val song = ReliefSong(cover ?: blankCover, seed?.let { Color(it) })
            if (turn.from == null) {
                turn.from = song
                return@collect
            }
            turn.p = 0f
            turn.to = song
            var last = withAmbientFrameNanos(clock) { it }
            while (turn.p < 1f) {
                withAmbientFrameNanos(clock) { now ->
                    turn.p = (turn.p + ((now - last) / 1e9f).coerceIn(0f, 0.1f) / TURN_SECONDS).coerceAtMost(1f)
                    last = now
                }
            }
            turn.from = song
            turn.to = null
            turn.p = 0f
        }
    }
    return turn
}

/** What stands on the summit while a cover loads, and for good on a song without one. */
private val blankCover: FluidTexture by lazy {
    org.jetbrains.skia.Surface.makeRaster(ImageInfo.makeN32Premul(4, 4)).use { surface ->
        surface.canvas.clear(0xFF2A2A2E.toInt())
        val image = surface.makeImageSnapshot()
        FluidTexture(image, image.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR), 4f, 4f)
    }
}

private val blankSong by lazy { ReliefSong(blankCover, null) }

/**
 * Lets [motion] hear the music and moves it, until the music stops and everything has settled. It steps about thirty
 * times a second, and the page's clock, which may be as quick as the display, shows it on its way from one step to
 * the next. The state changes with each drawing.
 */
@Composable
private fun rememberReliefTicks(motion: ReliefMotion, viewModel: PlayerViewModel, isStill: Boolean): androidx.compose.runtime.MutableIntState {
    val ticks = remember { mutableIntStateOf(0) }
    val spectrum = remember { LiveSpectrum() }
    val isSeen = LocalWindowSeen.current
    val clock = LocalAmbientClock.current
    LaunchedEffect(motion, isSeen, isStill, clock) {
        if (!isSeen || isStill) return@LaunchedEffect
        snapshotFlow { viewModel.uiIsPlaying }.collectLatest { playing ->
            var stepped = 0L
            while (playing || motion.settling) {
                withAmbientFrameNanos(clock) { now ->
                    // After a pause or a long stall it goes on from where it was.
                    if (now - stepped > STEP_NANOS * 4) stepped = now - STEP_NANOS
                    while (now - stepped >= STEP_NANOS) {
                        stepped += STEP_NANOS
                        if (playing) hear(motion, spectrum, viewModel, aheadMs = (STEP_NANOS - (now - stepped)) / 1e6)
                        motion.step(playing, spectrum.bands.takeIf { spectrum.heard }, STEP_NANOS / 1e9f)
                    }
                    motion.show((now - stepped).toFloat() / STEP_NANOS)
                    ticks.intValue++
                }
            }
        }
    }
    return ticks
}

/**
 * What plays [aheadMs] from now, when the step it makes is fully shown: the decoder is that far ahead, so a kick is
 * seen as it is heard.
 */
private fun hear(motion: ReliefMotion, spectrum: LiveSpectrum, viewModel: PlayerViewModel, aheadMs: Double) {
    val player = MusicManager.player
    // Another device's sound never passes through here.
    val isHere = !viewModel.isRemotePlayback
    val heardMs = if (isHere) player.audiblePosition + aheadMs else 0.0
    // Twice as often as the map steps, so no hit falls between.
    for (ago in HEARD_AGO_MS) {
        spectrum.step { isHere && player.liveBeat.readHeard(heardMs - ago, it) }
        if (spectrum.heard) motion.hear(spectrum.levels, spectrum.bands)
    }
}

private const val STEP_NANOS = 31_000_000L
private val HEARD_AGO_MS = doubleArrayOf(16.0, 0.0)

// ── The words ───────────────────────────────────────────────────────────────

/** One song's words leave to one side while the next one's come from the other. */
@Composable
private fun SongChange(track: Track, isForward: Boolean, modifier: Modifier, content: @Composable (Track) -> Unit) {
    AnimatedContent(
        targetState = track,
        contentKey = { it.playbackKey() },
        transitionSpec = {
            val way = if (isForward) 1 else -1
            (fadeIn(tween(600, delayMillis = 300)) + slideInHorizontally(tween(900, easing = MOVE_EASING)) { way * it / 8 })
                .togetherWith(fadeOut(tween(400)) + slideOutHorizontally(tween(550)) { -way * it / 10 })
        },
        label = "reliefSong",
        modifier = modifier,
    ) { content(it) }
}

@Composable
private fun ReliefArtist(track: Track, size: Float, colors: ReliefColors) {
    Text(
        track.displayArtist,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = with(LocalDensity.current) { size.dp.toSp() }),
        fontWeight = FontWeight.SemiBold,
        color = colors.ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private const val TITLE_LINE = 150f / 172f

internal class TitleFit(val size: Float, val lines: List<String>, val isCut: Boolean)

/**
 * The largest size at which [text] fits [width] in up to [maxLines] lines, broken where it gets largest. Under
 * [minSize] it stays at it and is cut. [measure] gives the width of a text set at size 1.
 */
internal fun fitTitle(text: String, width: Float, maxLines: Int, maxSize: Float, minSize: Float, measure: (String) -> Float): TitleFit {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty() || width <= 0f) return TitleFit(maxSize, listOf(text), false)
    fun sizeOf(line: String) = min(maxSize, floor(width / max(0.01f, measure(line))))
    fun line(from: Int, to: Int) = words.subList(from, to).joinToString(" ")
    val whole = line(0, words.size)
    var best = TitleFit(sizeOf(whole), listOf(whole), false)
    if (best.size < maxSize && maxLines > 1) {
        for (i in 1 until words.size) {
            val lines = listOf(line(0, i), line(i, words.size))
            val size = lines.minOf(::sizeOf)
            // Equal sizes: the first line takes as many words as it can.
            if (size >= best.size) best = TitleFit(size, lines, false)
        }
    }
    if (best.size >= minSize) return best
    // Too long even at the smallest: fill the first line, cut the last.
    if (maxLines < 2 || words.size < 2) return TitleFit(minSize, listOf(whole), true)
    var first = 1
    while (first < words.size - 1 && measure(line(0, first + 1)) * minSize <= width) first++
    return TitleFit(minSize, listOf(line(0, first), line(first, words.size)), true)
}

@Composable
private fun ReliefTitle(text: String, width: Float, maxLines: Int, maxSize: Float, minSize: Float, ink: Color, lineRatio: Float = TITLE_LINE) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = remember {
        TextStyle(fontFamily = ExpressiveFlexFonts.roundedDisplay, fontWeight = ExpressiveFlexFonts.ROUNDED_WEIGHT, letterSpacing = (-0.03).em)
    }
    val fit = remember(text, width, maxLines, maxSize, minSize, density) {
        fitTitle(text, width, maxLines, maxSize, minSize) {
            val measured = measurer.measure(it, style.copy(fontSize = 100.sp), softWrap = false, maxLines = 1)
            measured.size.width / with(density) { 100.sp.toPx() }
        }
    }
    Column {
        for (line in fit.lines) {
            Box(Modifier.height((fit.size * lineRatio).dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    line,
                    style = style.copy(fontSize = with(density) { fit.size.dp.toSp() }),
                    color = ink,
                    softWrap = false,
                    maxLines = 1,
                    overflow = if (fit.isCut) TextOverflow.Ellipsis else TextOverflow.Visible,
                    // The first letter's own margin taken off, and the line's box shorter than its letters' room.
                    modifier = Modifier.offset(x = (-fit.size * 0.045f).dp).wrapContentHeight(unbounded = true),
                )
            }
        }
    }
}

// ── The buttons ─────────────────────────────────────────────────────────────

/** Which ends of a button are round: the two of it, or one when it is joined to others. */
private enum class Joined { NO, START, MIDDLE, END }

/** Dark glass over the map, or solid ink when [selected]. */
@Composable
private fun ReliefButton(
    icon: ImageVector,
    label: String,
    colors: ReliefColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    joined: Joined = Joined.NO,
    width: Dp = Dp.Unspecified,
    height: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    innerCorner: Dp = 8.dp,
    roundCorner: Dp = height / 2,
) {
    val start by animateDpAsState(if (selected || joined == Joined.NO || joined == Joined.START) roundCorner else innerCorner, spring(0.7f, 600f), label = "reliefStart")
    val end by animateDpAsState(if (selected || joined == Joined.NO || joined == Joined.END) roundCorner else innerCorner, spring(0.7f, 600f), label = "reliefEnd")
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
        color = if (selected) colors.ink else colors.glass,
        contentColor = if (selected) colors.base else colors.ink,
        // Never left lit by the keyboard's focus after a click.
        modifier = modifier.height(height).focusProperties { canFocus = false },
    ) {
        Row(
            Modifier.then(if (text != null) Modifier.padding(horizontal = 20.dp) else Modifier.width(if (width == Dp.Unspecified) height else width)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(iconSize))
            if (text != null) {
                Text(
                    text,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/** The way out, where the music comes from and where it goes; the tabs, the settings and the menu. */
@Composable
private fun ReliefHead(
    viewModel: PlayerViewModel,
    page: ReliefPage,
    colors: ReliefColors,
    panel: ReliefPanel?,
    onPanel: (ReliefPanel) -> Unit,
    quickSettingsOpen: Boolean,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onExit: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = page.side.dp, end = page.side.dp, top = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReliefButton(Icons.Rounded.ExpandMore, str("lyrics_exit_fullscreen"), colors, onExit)
            val origin = viewModel.uiCurrentContext?.displayText?.takeIf { it.isNotBlank() }
            if (origin != null && !page.isTiny) {
                ReliefButton(
                    Icons.AutoMirrored.Rounded.QueueMusic, origin, colors,
                    onClick = {
                        if (viewModel.canNavigateToContext()) {
                            viewModel.navigateToContext()
                            onExit()
                        }
                    },
                    text = origin.takeUnless { page.isNarrow }, iconSize = 20.dp,
                    modifier = Modifier.weight(1f, fill = false).widthIn(max = 320.dp),
                )
            }
            if (!page.isStacked) {
                var isOpen by remember { mutableStateOf(false) }
                val output = rememberOutputName(viewModel, isOpen)
                Box(Modifier.weight(1f, fill = false)) {
                    OutputDevicePicker(
                        onSelect = { viewModel.changeOutputDevice(it) },
                        externalExpanded = isOpen,
                        onExternalDismiss = { isOpen = false },
                    ) { picker ->
                        ReliefButton(
                            if (output.second) Icons.Rounded.Headphones else Icons.Rounded.Speaker, output.first, colors,
                            onClick = { isOpen = true }, text = output.first.takeUnless { page.isNarrow }, iconSize = 20.dp,
                            modifier = picker.widthIn(max = 320.dp),
                        )
                    }
                }
            }
        }
        com.alananasss.kittytune.ui.together.TogetherSyncBadge()
        com.alananasss.kittytune.ui.together.TogetherReactionButton(tint = colors.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            @Composable
            fun tab(of: ReliefPanel, icon: ImageVector, label: String, joined: Joined) = ReliefButton(
                icon, label, colors, { onPanel(of) }, text = label.takeUnless { page.isNarrow }, selected = panel == of, joined = joined, iconSize = 20.dp,
            )
            tab(ReliefPanel.LYRICS, Icons.Rounded.Lyrics, str("player_lyrics"), Joined.START)
            tab(ReliefPanel.QUEUE, Icons.AutoMirrored.Rounded.QueueMusic, str("player_queue"), Joined.MIDDLE)
            tab(ReliefPanel.RELATED, Icons.Rounded.AutoAwesomeMotion, str("full_player_related"), Joined.END)
        }
        if (panel == ReliefPanel.LYRICS) {
            ReliefButton(Icons.Rounded.Search, str("lyrics_manual_search"), colors, onSearch, selected = viewModel.isSearchingLyrics, iconSize = 20.dp)
        }
        ReliefButton(Icons.Rounded.Tune, str("pref_lyrics_title"), colors, onSettings, selected = quickSettingsOpen, iconSize = 20.dp)
        ReliefButton(
            Icons.Rounded.MoreVert, str("btn_more"), colors, selected = viewModel.showMenuSheet,
            onClick = { viewModel.uiCurrentTrack?.let { viewModel.showTrackOptions(it, fromPlayer = true) } },
        )
    }
}

/** What the sound comes out of, and whether it is headphones. Asked again once the menu that changes it closes. */
@Composable
private fun rememberOutputName(viewModel: PlayerViewModel, isMenuOpen: Boolean): Pair<String, Boolean> {
    val standard = str("pref_audio_device_default")
    val local by produceState(standard to false, isMenuOpen, standard) {
        if (isMenuOpen) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val id = PlayerPreferences().getAudioDevice().ifEmpty { LinuxAudioManager.getDefaultSinkId().orEmpty() }
                listOutputDevices().firstOrNull { it.id == id }?.let { it.label to it.isHeadphones }
            }.getOrNull() ?: (standard to false)
        }
    }
    return viewModel.playbackDeviceLabel?.let { it to false } ?: local
}

/** The two times and the wave between them. */
@Composable
private fun ReliefProgress(viewModel: PlayerViewModel, page: ReliefPage, colors: ReliefColors) {
    Box(Modifier.offset(page.side.dp, (page.progressY - 24f).dp).size((page.width - page.side * 2f).dp, 48.dp), contentAlignment = Alignment.Center) {
        PlaybackSeekBar(
            viewModel = viewModel,
            colors = SliderDefaults.colors(thumbColor = colors.ink, activeTrackColor = colors.ink, inactiveTrackColor = lerp(colors.ink, colors.base, 0.58f)),
            style = PlayerSliderStyle.WAVY,
        ) { position, duration, slider ->
            val showRemaining = rememberShowRemainingTime()
            val width = if (duration >= 3_600_000L) 80.dp else 56.dp
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReliefTime(makeTimeString(position), colors, TextAlign.Start, Modifier.width(width))
                Box(Modifier.weight(1f)) { slider(Modifier.fillMaxWidth()) }
                ReliefTime(
                    if (showRemaining) "-" + makeTimeString(duration - position) else makeTimeString(duration), colors, TextAlign.End,
                    Modifier.width(width).clip(RoundedCornerShape(6.dp)).clickable { PlayerPreferences().setShowRemainingTime(!showRemaining) },
                )
            }
        }
    }
}

@Composable
private fun ReliefTime(text: String, colors: ReliefColors, align: TextAlign, modifier: Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.ExtraBold,
        color = colors.ink,
        textAlign = align,
        maxLines = 1,
        softWrap = false,
        modifier = modifier,
    )
}

/** The transport at the left, and at the right the heart, shuffle, repeat and the volume. */
@Composable
private fun ReliefControls(viewModel: PlayerViewModel, page: ReliefPage, colors: ReliefColors) {
    val isPlaying = viewModel.uiIsPlaying
    val transport: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ReliefButton(
                Icons.Rounded.SkipPrevious, str("player_previous"), colors, { viewModel.smartPrevious() },
                joined = Joined.START, width = 80.dp, height = 72.dp, iconSize = 32.dp, innerCorner = 14.dp,
            )
            ReliefButton(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, str("player_play_pause"), colors, { viewModel.togglePlayPause() },
                selected = true, width = 128.dp, height = 72.dp, iconSize = 38.dp, roundCorner = if (isPlaying) 26.dp else 36.dp,
            )
            ReliefButton(
                Icons.Rounded.SkipNext, str("player_next"), colors, { viewModel.playNext() },
                joined = Joined.END, width = 80.dp, height = 72.dp, iconSize = 32.dp, innerCorner = 14.dp,
            )
        }
    }
    val modes: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            ReliefButton(
                if (viewModel.uiIsLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, str("player_like"), colors, { viewModel.toggleLike() },
                joined = Joined.START, height = 52.dp,
            )
            ReliefButton(
                Icons.Rounded.Shuffle, str("player_button_shuffle"), colors, { viewModel.toggleShuffle() },
                selected = viewModel.uiShuffleEnabled, joined = Joined.MIDDLE, height = 52.dp,
            )
            ReliefButton(
                if (viewModel.uiRepeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, str("player_button_repeat"), colors,
                { viewModel.toggleRepeatMode() }, selected = viewModel.uiRepeatMode != RepeatMode.NONE, joined = Joined.MIDDLE, height = 52.dp,
            )
            ReliefVolume(viewModel, colors)
        }
    }
    if (page.isStacked) {
        Column(
            Modifier.fillMaxWidth().offset(y = (page.foot - 96f).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            transport()
            modes()
        }
        return
    }
    Row(
        Modifier.offset(y = (page.foot - 96f).dp).fillMaxWidth().padding(horizontal = page.side.dp).height(72.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        transport()
        Box(Modifier.weight(1f).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            AudioQualityPill(
                viewModel = viewModel,
                contentColor = colors.ink,
                showLogo = viewModel.fullPlayerShowSourceLogo,
                showCodec = viewModel.fullPlayerShowCodec,
            )
        }
        modes()
    }
}

/** A click mutes and the wheel turns it up and down, the level in the icon's place for a moment. */
@Composable
private fun ReliefVolume(viewModel: PlayerViewModel, colors: ReliefColors) {
    val volume = viewModel.uiVolume.coerceIn(0f, 1f)
    var turned by remember { mutableIntStateOf(0) }
    var showsLevel by remember { mutableStateOf(false) }
    LaunchedEffect(turned) {
        if (turned == 0) return@LaunchedEffect
        showsLevel = true
        delay(LEVEL_SHOWN_MS)
        showsLevel = false
    }
    OutputDevicePicker(onSelect = { viewModel.changeOutputDevice(it) }) { picker ->
        Box(
            picker.volumeWheel(
                currentVolume = { viewModel.uiVolume },
                onVolumeChange = {
                    viewModel.updateVolume(it)
                    viewModel.persistVolumeSoon()
                    turned++
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            ReliefButton(
                volumeIcon(volume), str("volume_title"), if (showsLevel) ReliefColors(colors.base, Color.Transparent) else colors,
                { viewModel.toggleMute() }, joined = Joined.END, height = 52.dp,
            )
            if (showsLevel) {
                Text(volumePercentLabel(volume), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.ink)
            }
        }
    }
}

private const val LEVEL_SHOWN_MS = 1_200L

/** Songs like this one; a click plays one right away and keeps the queue after it. */
@Composable
private fun RelatedSongs(viewModel: PlayerViewModel, track: Track, colors: ReliefColors) {
    val songs by produceState<List<Track>?>(null, track.id) {
        value = null
        // Only SoundCloud's own songs have any.
        value = if (track.id <= 0L) emptyList() else withContext(Dispatchers.IO) {
            try {
                RetrofitClient.create().getRelatedTracks(track.id, limit = RELATED_LIMIT).collection
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
    val found = songs
    if (found.isNullOrEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (found == null) CircularProgressIndicator(color = colors.ink)
            else Text(str("full_player_related_none"), style = MaterialTheme.typography.titleMedium, color = colors.dim)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
        itemsIndexed(found, key = { i, song -> "$i-${song.id}" }) { _, song ->
            SongRow(song, colors.ink, colors.dim) {
                viewModel.insertNext(listOf(song))
                viewModel.playNext()
            }
        }
    }
}

private const val RELATED_LIMIT = 30
