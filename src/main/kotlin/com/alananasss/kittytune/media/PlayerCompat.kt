package com.alananasss.kittytune.media

import androidx.compose.animation.core.FastOutSlowInEasing
import com.alananasss.kittytune.audio.AudioEngine
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.StreamResolver
import com.alananasss.kittytune.data.PlaybackTrackKey
import com.alananasss.kittytune.data.playbackKey
import com.alananasss.kittytune.data.SessionManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.player.AudioEffectsState
import com.alananasss.kittytune.ui.player.EqualizerState
import com.alananasss.kittytune.utils.SignedUrl
import com.alananasss.kittytune.audio.automix.AutomixManager
import com.alananasss.kittytune.audio.automix.AutomixPlan
import com.alananasss.kittytune.data.local.PlayerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/**
 * Where the two gain ramps live, as fractions of the fade.
 *
 * Equal power needs **both** ramps over the *same* span: `out = cos(θ)` and `in = sin(θ)` with one
 * `θ`, and their squares only sum to a constant if both are the same function of progress. These two
 * used to span `[0, 0.6]` and `[0.4, 1]` — overlapping, but not identically — so the sum fell to
 * about 0.13 halfway through and the mix sagbed roughly 9 dB at exactly the moment it existed to be
 * seamless. The overlap was real; the arithmetic around it was not.
 *
 * A 40% span keeps the shape those numbers were reaching for: the outgoing track holds full for the
 * first third, the two genuinely blend across the middle, and the incoming is alone for the last
 * third. The point of a crossfade is that the sum does not move, and only a shared span achieves it.
 */
/** The ramp back from a mix's tempo and key: 60 steps of 40 ms, 2.4 s in all. */
private const val STRETCH_RAMP_STEPS = 60
private const val STRETCH_RAMP_STEP_MS = 40L

internal const val CROSSFADE_SPAN_START = 0.3f
internal const val CROSSFADE_SPAN_END = 0.7f

/**
 * The crossfade's two gain ramps, at file level so the mix glow can be lit by the same numbers the
 * ears hear.
 *
 * A second copy of this in the UI would be a second opinion about when a track is audible, and the
 * two would slowly stop agreeing — which is the one thing a glow like that must not do. The span
 * constants above are shared for the same reason: when the engine's overlap was corrected, the glow
 * had to be corrected with it, in the same commit, or it would have been lighting a fade that no
 * longer existed.
 */
internal fun equalPowerIn(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return sin(t * (Math.PI / 2.0).toFloat())
}

internal fun equalPowerOut(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return cos(t * (Math.PI / 2.0).toFloat())
}

/** Metadata attached to a media item (title/artist/artwork for the notification & UI). */
class MediaMetadata private constructor(
    val title: String?,
    val artist: String?,
    val artworkUri: String?,
    val artworkData: ByteArray?,
) {
    class Builder {
        private var title: String? = null
        private var artist: String? = null
        private var artworkUri: String? = null
        private var artworkData: ByteArray? = null
        fun setTitle(v: CharSequence?) = apply { title = v?.toString() }
        fun setArtist(v: CharSequence?) = apply { artist = v?.toString() }
        fun setArtworkUri(v: Any?) = apply { artworkUri = v?.toString() }
        fun setArtworkData(data: ByteArray?, pictureType: Int) = apply { artworkData = data }
        fun build() = MediaMetadata(title, artist, artworkUri, artworkData)
    }

    companion object {
        const val PICTURE_TYPE_FRONT_COVER = 3
    }
}

class RequestMetadata(val mediaUri: String?)

class MediaItem private constructor(
    val mediaId: String,
    val uri: String?,
    val mediaMetadata: MediaMetadata,
    val requestMetadata: RequestMetadata,
    val track: Track?,
    val mimeType: String? = null,
) {
    class Builder {
        private var mediaId: String = ""
        private var uri: String? = null
        private var metadata: MediaMetadata = MediaMetadata.Builder().build()
        private var track: Track? = null
        private var mimeType: String? = null
        fun setUri(v: Any?) = apply { uri = v?.toString() }
        fun setMediaId(v: String) = apply { mediaId = v }
        fun setMediaMetadata(v: MediaMetadata) = apply { metadata = v }
        fun setTrack(v: Track?) = apply { track = v }
        fun setMimeType(v: String?) = apply { mimeType = v }
        fun build() = MediaItem(mediaId, uri, metadata, RequestMetadata(uri), track, mimeType)
    }
}

/** The incoming recording and the gain ramp of the same live transition. */
internal data class CrossfadePlayback(val id: Long, val incomingTrack: PlaybackTrackKey?, val progress: Float = 0f)

class Player {

    interface Listener {
        fun onIsPlayingChanged(isPlaying: Boolean) {}
        fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {}
        fun onPlaybackStateChanged(playbackState: Int) {}
        fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {}
        fun onPositionDiscontinuity(oldPosition: PositionInfo, newPosition: PositionInfo, reason: Int) {}
        fun onPlayerError(error: Throwable) {}
    }

    class PositionInfo(val positionMs: Long)

    companion object {
        const val STATE_IDLE = 1
        const val STATE_BUFFERING = 2
        const val STATE_READY = 3
        const val STATE_ENDED = 4

        const val REPEAT_MODE_OFF = 0
        const val REPEAT_MODE_ONE = 1
        const val REPEAT_MODE_ALL = 2

        const val MEDIA_ITEM_TRANSITION_REASON_REPEAT = 0
        const val MEDIA_ITEM_TRANSITION_REASON_AUTO = 1
        const val MEDIA_ITEM_TRANSITION_REASON_SEEK = 2
        const val MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED = 3

        const val DISCONTINUITY_REASON_SEEK = 1
        const val DISCONTINUITY_REASON_SEEK_ADJUSTMENT = 2

        const val TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED = 0

        /** How often the prebuffer TTL is checked. */
        private const val PREBUFFER_TTL_CHECK_MS = 10_000L
        /** Prebuffered engines older than this are released if not consumed by a crossfade. */
        private const val PREBUFFER_TTL_MS = 60_000L
    }

    private val listeners = mutableListOf<Listener>()
    private val items = mutableListOf<MediaItem>()
    private var currentIndex = 0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var resolveJob: Job? = null
    
    var onCompletion: (() -> Unit)? = null
    var onError: ((Throwable) -> Unit)? = null

    // Declared before [activeEngine]: binding the first engine during construction already publishes its format.
    private val _currentAudioFormat = kotlinx.coroutines.flow.MutableStateFlow<com.alananasss.kittytune.audio.SourceAudioFormat?>(null)

    /** What the playing engine's stream carries, for the codec badge and the audio-path diagnostics. */
    val currentAudioFormat: kotlinx.coroutines.flow.StateFlow<com.alananasss.kittytune.audio.SourceAudioFormat?> = _currentAudioFormat

    @Volatile
    var activeEngine = AudioEngine()

    @Volatile
    private var fadingEngine: AudioEngine? = null

    /**
     * Identifies the transition that currently owns [activeEngine] and [fadingEngine].
     *
     * A crossfade prepares its incoming engine in a coroutine, and a listener can skip again
     * while that is still running. Cancelling the old job is not enough: cancellation is only
     * observed at a suspension point, so the superseded job could still reach its `prepare()`
     * or `play()` afterwards and leave a third engine decoding alongside the new track. Every
     * transition bumps this id, and a job may only touch the engines while its id is current.
     */
    @Volatile
    private var transitionId = 0L

    @Volatile var isCrossfadingOut = false
    private val _crossfadePlayback = MutableStateFlow<CrossfadePlayback?>(null)
    internal val crossfadePlayback = _crossfadePlayback.asStateFlow()

    var lastEffectsState: AudioEffectsState? = null
        private set
    var lastEqualizerState: EqualizerState? = null
        private set

    fun reapplyEffects() {
        lastEffectsState?.let { applyEffects(it) }
    }

    fun reapplyEqualizer() {
        lastEqualizerState?.let { applyEqualizer(it) }
    }

    private data class PrebufferedTransition(
        val engine: AudioEngine,
        val trackKey: PlaybackTrackKey,
        val plan: AutomixPlan?,
        /** Wall-clock ms when the prebuffer was stored, for TTL eviction. */
        val createdAtMs: Long = System.currentTimeMillis(),
    )

    @Volatile
    private var prebufferedTransition: PrebufferedTransition? = null
    private var prebufferJob: Job? = null
    private var crossfadeJob: Job? = null

    /**
     * Prebuffered engines that aren't consumed by a crossfade within this TTL are released to avoid
     * holding ~1.5-2 MB of native DSP + FFmpeg state for a track the user never skipped to. The
     * prebuffer is re-created on demand if the user does skip later, so the cost of early release
     * is one re-resolve, not a lost feature (audit Phase 2 RAM gain).
     */
    private val prebufferTtlJob: Job = scope.launch {
        while (isActive) {
            delay(PREBUFFER_TTL_CHECK_MS)
            val expired = synchronized(this@Player) {
                prebufferedTransition?.takeIf { it.isExpired() }?.also { prebufferedTransition = null }
            }
            stopAndRelease(expired?.engine)
        }
    }

    private fun PrebufferedTransition.isExpired() = System.currentTimeMillis() - createdAtMs > PREBUFFER_TTL_MS

    private fun PrebufferedTransition.matches(trackKey: PlaybackTrackKey?) =
        this.trackKey == trackKey && !isExpired() &&
            (engine.state == AudioEngine.State.READY || engine.state == AudioEngine.State.BUFFERING)

    fun isPrebuffered(track: Track): Boolean {
        return prebufferedTransition?.matches(track.playbackKey()) == true
    }

    fun releasePrebuffered() {
        // Taking the reference and clearing the slot must be one step: a crossfade adopting the
        // prebuffer at the same instant would otherwise have its engine stopped from under it.
        val pb = synchronized(this) {
            prebufferJob?.cancel()
            prebufferJob = null
            prebufferedTransition.also { prebufferedTransition = null }
        } ?: return
        stopAndRelease(pb.engine)
    }

    fun prebufferTransition(item: MediaItem, nextTrack: Track, automixPlan: AutomixPlan? = null) {
        val previous = synchronized(this) {
            if (isCrossfadingOut || prebufferJob?.isActive == true || isPrebuffered(nextTrack)) return
            val stale = prebufferedTransition
            prebufferedTransition = null
            prebufferJob = scope.launch {
                var candidate: AudioEngine? = null
                try {
                    val rawUrl = item.uri?.takeIf {
                        if (it.startsWith("metrofuse-deezer://")) true
                        else if (SignedUrl.isNetworkUrl(it)) !SignedUrl.isExpired(it)
                        else if (it.startsWith("file:")) runCatching { java.io.File(java.net.URI(it)).exists() }.getOrDefault(false)
                        else java.io.File(it).exists()
                    } ?: withContext(Dispatchers.IO) { StreamResolver.resolveStream(nextTrack) } ?: return@launch

                    val url = if (rawUrl.startsWith("metrofuse-deezer://")) {
                        com.alananasss.kittytune.audio.providers.deezer.DeezerAudioProxy.getPlayableUrlFromDeezerUri(rawUrl)
                    } else {
                        rawUrl
                    }
                    val headers = buildHeaders(nextTrack)
                    val cached = com.alananasss.kittytune.data.TrackLoudnessRepository.getLoudness(nextTrack.id)
                    if (!isActive) return@launch

                    val engine = createEngine().also { candidate = it }
                    if (cached != null) engine.setTrackLoudness(cached.integratedLufs, cached.truePeakDb)
                    if (automixPlan != null) engine.setStretcherRatio(automixPlan.tempoRatio, automixPlan.pitchRatio)

                    val startPos = automixPlan?.incomingStartMs ?: 0L
                    engine.setVolume(0f)
                    engine.setMediaItem(url, headers, startPos, nextTrack.id, expectedDuration(nextTrack), localStemSource = nextTrack.source == "local")
                    engine.prepare()

                    synchronized(this@Player) {
                        if (!isActive || fadingEngine != null) return@launch
                        prebufferedTransition = PrebufferedTransition(engine, nextTrack.playbackKey(), automixPlan)
                        candidate = null
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The transition can still load the stream on demand.
                } finally {
                    stopAndRelease(candidate)
                }
            }
            stale
        }
        stopAndRelease(previous?.engine)
    }

    var playWhenReady: Boolean = false
        set(value) {
            val changed = field != value
            field = value
            // The outgoing track of a crossfade too: left alone it went on fading out after a pause, which
            // sounded like the pause had not worked, and the next press — meant as a second pause — resumed.
            if (value) {
                activeEngine.play()
                fadingEngine?.play()
            } else {
                activeEngine.pause()
                fadingEngine?.pause()
            }
            if (changed) { listeners.forEach { it.onPlayWhenReadyChanged(value, 1) } }
        }

    var repeatMode: Int = REPEAT_MODE_OFF

    val isPlaying: Boolean get() = activeEngine.isPlaying
    internal val isReadyForPlayback: Boolean get() = activeEngine.state == AudioEngine.State.READY
    val currentPosition: Long get() = activeEngine.positionMs
    internal val isSeekPending: Boolean get() = activeEngine.isSeekPending

    /** Live beat grid of the track being heard (the Kitty pet dances on it). */
    val liveBeat: com.alananasss.kittytune.audio.beat.LiveBeatTracker get() = activeEngine.liveBeat

    /** [currentPosition] minus what still waits in the output line: the moment being heard. */
    val audiblePosition: Long get() = activeEngine.audiblePositionMs()
    val duration: Long get() = activeEngine.durationMs
    val isLoading: Boolean get() = activeEngine.state == AudioEngine.State.BUFFERING

    /** Latest per-deck multipliers applied during an active crossfade so mute/unmute updates both decks immediately. */
    @Volatile
    private var crossfadeInGain: Float = 1f
    @Volatile
    private var crossfadeOutGain: Float = 0f

    /** The slider's position, 0..1. Engines are given [volumeAmplitude], never this directly. */
    var volume: Float = 1f
        set(value) {
            field = value
            val amp = volumeAmplitude
            val fading = fadingEngine
            if (fading == null) {
                activeEngine.setVolume(amp)
            } else if (amp <= 0f) {
                // Mute silences both crossfading decks immediately without waiting for the next step tick.
                activeEngine.setVolume(0f)
                fading.setVolume(0f)
            } else {
                activeEngine.setVolume(amp * crossfadeInGain)
                fading.setVolume(amp * crossfadeOutGain)
            }
        }

    private val volumeAmplitude: Float
        get() = com.alananasss.kittytune.audio.VolumeCurve.sliderToAmplitude(volume)

    /**
     * The current track's own trim, in dB. Re-applied whenever playback moves to an engine, since
     * crossfade swaps between two of them and only one carries the trim at a time (issue #33).
     */
    var trackGainDb: Float = 0f
        set(value) {
            field = value
            activeEngine.setTrackGainDb(value)
        }

    val mediaItemCount: Int get() = items.size
    val currentMediaItem: MediaItem? get() = items.getOrNull(currentIndex)
    val currentMediaItemIndex: Int get() = currentIndex

    init {
        bindEngine(activeEngine)
    }
    
    /** What the instant skip-silence loop moves: always the engine that is playing now. */
    private val silenceTarget = object : com.alananasss.kittytune.audio.silence.SkipSilence.Target {
        override val activeProcessor get() = activeEngine.silenceSkip
        override val positionMs get() = activeEngine.positionMs
        override val durationMs get() = activeEngine.durationMs
        override fun seekTo(positionMs: Long) = this@Player.seekTo(positionMs)
    }

    private fun bindEngine(eng: AudioEngine) {
        _currentAudioFormat.value = eng.sourceFormat
        eng.onSourceFormat = { format -> if (eng === activeEngine) _currentAudioFormat.value = format }
        eng.silenceSkip.onLongSilence = {
            com.alananasss.kittytune.audio.silence.SkipSilence.onLongSilence(silenceTarget, eng.silenceSkip)
        }
        eng.onPlayingChanged = { playing ->
            if (eng === activeEngine) listeners.forEach { it.onIsPlayingChanged(playing) }
        }
        eng.onStateChanged = stateChanged@{ st ->
            if (eng !== activeEngine) return@stateChanged
            val mapped = when (st) {
                AudioEngine.State.BUFFERING -> STATE_BUFFERING
                AudioEngine.State.READY -> STATE_READY
                AudioEngine.State.ENDED -> STATE_ENDED
                AudioEngine.State.IDLE -> STATE_IDLE
            }
            listeners.forEach { it.onPlaybackStateChanged(mapped) }
        }
        eng.onError = { err ->
            if (eng === activeEngine) {
                onError?.invoke(err)
                listeners.forEach { it.onPlayerError(err) }
            }
        }
        eng.onCompletion = completion@{
            if (eng !== activeEngine) return@completion
            val trackId = currentMediaItem?.track?.id ?: com.alananasss.kittytune.data.MusicManager.currentTrack?.id
            trackId?.let { id ->
                val lufs = eng.getIntegratedLoudness()
                val tp = eng.getMaxTruePeakDb()
                if (lufs > -60f && lufs < 0f) {
                    com.alananasss.kittytune.data.TrackLoudnessRepository.saveLoudness(id, lufs, tp)
                }
            }
            onCompletion?.invoke()
        }
        eng.onReResolveUrl = { failedUrl ->
            val track = currentMediaItem?.track ?: com.alananasss.kittytune.data.MusicManager.currentTrack
            track?.let { t ->
                // Only throw the cache away when it is still holding the URL that just failed.
                // Otherwise the queue's prefetch has already refreshed it and can answer without
                // a round-trip — which is the difference between a seek resuming now and a seek
                // waiting on two SoundCloud requests.
                if (StreamResolver.cachedStreamUrl(t) == failedUrl) {
                    StreamResolver.evictStream(t)
                }
                withContext(Dispatchers.IO) {
                    StreamResolver.resolveStream(t)
                }
            }
        }
    }

    private fun unbindEngine(eng: AudioEngine) {
        eng.onPlayingChanged = null
        eng.onStateChanged = null
        eng.onError = null
        eng.onCompletion = null
        eng.onReResolveUrl = null
        eng.silenceSkip.onLongSilence = null
        eng.onSourceFormat = null
    }

    private fun isCurrentTransition(id: Long): Boolean = transitionId == id

    private fun stopAndRelease(engine: AudioEngine?) {
        if (engine == null) return
        try {
            engine.release()
        } catch (_: Exception) {
        }
    }

    private fun expectedDuration(track: com.alananasss.kittytune.domain.Track?): Long? = when {
        track == null -> null
        // A YouTube song can have a negative id too: only without another source does it mean the user's own file.
        track.source == "local" || (track.id < 0L && (track.source.isNullOrBlank() || track.source == "soundcloud")) -> -1L
        else -> track.effectiveFullDurationMs
    }

    private fun createEngine() = AudioEngine().also { engine ->
        lastEffectsState?.let(engine::applyEffects)
        lastEqualizerState?.let(engine::applyEqualizer)
        engine.setTrackGainDb(trackGainDb)
        engine.setVolume(volumeAmplitude)
    }

    fun addListener(l: Listener) { if (!listeners.contains(l)) listeners.add(l) }
    fun removeListener(l: Listener) { listeners.remove(l) }

    fun setMediaItemUrl(url: String, headers: Map<String, String>, startPositionMs: Long = 0L) {
        interruptCrossfade(replaceActive = true)
        val track = currentMediaItem?.track
        activeEngine.setMediaItem(url, headers, startPositionMs, track?.id, localStemSource = track?.source == "local")
    }

    fun setMediaItem(item: MediaItem, startPositionMs: Long = 0L) {
        val transition = interruptCrossfade(replaceActive = true)

        synchronized(this) {
            items.clear()
            items.add(item)
            currentIndex = 0
        }

        val uriStr = item.uri
        val isDirectUrl = uriStr != null && (
            uriStr.startsWith("http://") ||
            uriStr.startsWith("https://") ||
            uriStr.startsWith("file:") ||
            uriStr.startsWith("metrofuse-deezer://") ||
            java.io.File(uriStr).exists()
        ) && !SignedUrl.isExpired(uriStr)

        if (isDirectUrl && uriStr != null) {
            val url = if (uriStr.startsWith("metrofuse-deezer://")) {
                com.alananasss.kittytune.audio.providers.deezer.DeezerAudioProxy.getPlayableUrlFromDeezerUri(uriStr)
            } else {
                uriStr
            }
            val headers = buildHeaders(item.track)
            val track = item.track
            if (track != null) {
                val cached = kotlinx.coroutines.runBlocking { com.alananasss.kittytune.data.TrackLoudnessRepository.getLoudness(track.id) }
                if (cached != null) {
                    activeEngine.setTrackLoudness(cached.integratedLufs, cached.truePeakDb)
                } else {
                    activeEngine.clearTrackLoudness()
                }
            } else {
                activeEngine.clearTrackLoudness()
            }
            activeEngine.setVolume(volumeAmplitude)
            activeEngine.setTrackGainDb(trackGainDb)
            activeEngine.setMediaItem(url, headers, startPositionMs, track?.id, expectedDuration(track), localStemSource = track?.source == "local")
        } else {
            activeEngine.stop()
        }

        loadCurrent(startPositionMs, transition)
        listeners.forEach { it.onMediaItemTransition(currentMediaItem, MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) }
    }

    fun crossfadeToMediaItem(
        item: MediaItem,
        startPositionMs: Long,
        crossfadeDurationMs: Long,
        automixPlan: AutomixPlan? = null,
        pairPlan: com.alananasss.kittytune.audio.automix.TransitionPlan? = null,
    ) {
        val transition: Long
        lateinit var oldEngine: AudioEngine
        lateinit var newEngine: AudioEngine
        var effectivePlan: AutomixPlan? = null
        var isAdopted = false
        val enginesToRelease = mutableListOf<AudioEngine>()

        // Swap the state under the same monitor the transition setup uses. A superseded job can
        // then either finish its setup before us (and we replace it) or see that its id is stale
        // and never touch an engine at all; it can no longer start playback behind our back.
        synchronized(this) {
            transition = ++transitionId
            crossfadeJob?.cancel()
            resolveJob?.cancel()
            prebufferJob?.cancel()
            prebufferJob = null

            val outgoingTrackId = currentMediaItem?.track?.id?.toString()
            effectivePlan = automixPlan?.takeIf {
                it.currentId == outgoingTrackId && it.nextId == item.track?.id?.toString()
            }

            items.clear()
            items.add(item)
            currentIndex = 0

            // The previous fade is over the moment another transition begins.
            fadingEngine?.let {
                it.setVolume(0f)
                enginesToRelease.add(it)
                activeEngine.setVolume(volumeAmplitude)
                activeEngine.resetDuckMix()
                activeEngine.resetMixSweep()
                activeEngine.setStemTransition(null)
                activeEngine.setStretcherRatio(1f, 1f)
            }
            fadingEngine = null

            oldEngine = activeEngine
            unbindEngine(oldEngine)

            val targetTrackKey = item.track?.playbackKey()
            val pre = prebufferedTransition?.takeIf { it.matches(targetTrackKey) }
            isAdopted = pre != null
            if (!isAdopted) {
                prebufferedTransition?.let { enginesToRelease.add(it.engine) }
            }
            prebufferedTransition = null

            newEngine = pre?.engine ?: createEngine()
            if (isAdopted) {
                lastEffectsState?.let(newEngine::applyEffects)
                lastEqualizerState?.let(newEngine::applyEqualizer)
            }
            newEngine.setVolume(0f)
            newEngine.setStretcherRatio(effectivePlan?.tempoRatio ?: 1f, effectivePlan?.pitchRatio ?: 1f)
            val desiredStart = effectivePlan?.incomingStartMs ?: startPositionMs
            if (pre != null && desiredStart != (pre.plan?.incomingStartMs ?: 0L)) {
                newEngine.seekTo(desiredStart)
            }

            crossfadeInGain = 0f
            crossfadeOutGain = 1f
            activeEngine = newEngine
            bindEngine(newEngine)
            fadingEngine = oldEngine
            isCrossfadingOut = true

            _crossfadePlayback.value = CrossfadePlayback(transition, targetTrackKey)
            AutomixManager.setMixBeatsLeft(null)
            AutomixManager.setIsAutomixing(effectivePlan != null)
            if (effectivePlan == null) AutomixManager.clearPlan()
        }

        enginesToRelease.forEach(::stopAndRelease)

        listeners.forEach { it.onMediaItemTransition(currentMediaItem, MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) }

        val actualStartPos = effectivePlan?.incomingStartMs ?: startPositionMs

        startCrossfade(
            transitionId = transition,
            newEngine = newEngine,
            oldEngine = oldEngine,
            item = item,
            startPositionMs = actualStartPos,
            crossfadeDurationMs = crossfadeDurationMs,
            effectivePlan = effectivePlan,
            isAdopted = isAdopted,
            pairPlan = pairPlan.takeIf { effectivePlan == null && it?.isAuto == false },
        )
    }

    private fun startCrossfade(
        transitionId: Long,
        newEngine: AudioEngine,
        oldEngine: AudioEngine,
        item: MediaItem,
        startPositionMs: Long,
        crossfadeDurationMs: Long,
        effectivePlan: AutomixPlan?,
        isAdopted: Boolean,
        pairPlan: com.alananasss.kittytune.audio.automix.TransitionPlan? = null,
    ) {
        synchronized(this) {
            // Do not let a superseded transition replace the job handle of the one that
            // actually owns the engines: cancelling it later must cancel the live fade.
            if (!isCurrentTransition(transitionId)) return
            crossfadeJob = scope.launch {
                try {
                    if (!isAdopted) {
                        val rawUrl = item.uri?.takeIf {
                            if (it.startsWith("metrofuse-deezer://")) true
                            else if (SignedUrl.isNetworkUrl(it)) !SignedUrl.isExpired(it)
                            else if (it.startsWith("file:")) runCatching { java.io.File(java.net.URI(it)).exists() }.getOrDefault(false)
                            else java.io.File(it).exists()
                        } ?: item.track?.let { withContext(Dispatchers.IO) { StreamResolver.resolveStream(it) } }

                        // The listener may have skipped while we were resolving. Do not stop or
                        // start anything for a transition the player has already replaced.
                        if (!isActive || !isCurrentTransition(transitionId)) return@launch

                        if (rawUrl == null) {
                            withContext(Dispatchers.Main) {
                                if (!isCurrentTransition(transitionId)) return@withContext
                                interruptCrossfade()
                                listeners.forEach { it.onPlaybackStateChanged(STATE_ENDED) }
                            }
                            return@launch
                        }
                        val url = if (rawUrl.startsWith("metrofuse-deezer://")) {
                            com.alananasss.kittytune.audio.providers.deezer.DeezerAudioProxy.getPlayableUrlFromDeezerUri(rawUrl)
                        } else {
                            rawUrl
                        }
                        val headers = buildHeaders(item.track)
                        val track = item.track

                        // Resolve the loudness before taking the transition lock: this is a database
                        // read, and holding the lock across it would stall the next skip.
                        val cachedLoudness = track?.let {
                            com.alananasss.kittytune.data.TrackLoudnessRepository.getLoudness(it.id)
                        }

                        synchronized(this@Player) {
                            if (!isActive || !isCurrentTransition(transitionId)) return@launch
                            // Defensive: only the transition that still owns this pair may use it.
                            if (activeEngine !== newEngine || fadingEngine !== oldEngine) return@launch

                            if (track != null) {
                                if (cachedLoudness != null) {
                                    newEngine.setTrackLoudness(cachedLoudness.integratedLufs, cachedLoudness.truePeakDb)
                                } else {
                                    newEngine.clearTrackLoudness()
                                    com.alananasss.kittytune.data.TrackLoudnessRepository.scanTrackAsync(track, url, headers) { scanned ->
                                        if (isCurrentTransition(transitionId) && currentMediaItem?.track?.id == track.id) {
                                            newEngine.updateTrackLoudness(scanned.integratedLufs, scanned.truePeakDb)
                                        }
                                    }
                                }
                            } else {
                                newEngine.clearTrackLoudness()
                            }

                            newEngine.setMediaItem(url, headers, startPositionMs, track?.id, expectedDuration(track), localStemSource = track?.source == "local")
                            newEngine.prepare()
                        }
                    }

                    synchronized(this@Player) {
                        if (!isActive || !isCurrentTransition(transitionId)) return@launch
                        if (activeEngine !== newEngine || fadingEngine !== oldEngine) return@launch
                        newEngine.setVolume(0f)
                        newEngine.setTrackGainDb(trackGainDb)

                        if (playWhenReady) newEngine.play()
                    }

                    var waitCount = 0
                    while (newEngine.state == AudioEngine.State.BUFFERING && waitCount < 50) {
                        delay(100)
                        waitCount++
                    }

                    if (newEngine.state != AudioEngine.State.READY || !isCurrentTransition(transitionId)) return@launch

                    // The tempo the Mix presets quantize to, and the length a saved pair plan asks for in bars
                    // when there is no automix plan to carry it (a manual skip or a plain crossfade).
                    val mixBpm = AutomixManager.automixDebugInfo.value?.outBpm ?: 0f
                    val pairDurationMs = pairPlan?.let { plan ->
                        if (plan.preset == com.alananasss.kittytune.audio.automix.TransitionPreset.NONE) 2_000L
                        else if (mixBpm > 0f) (plan.bars.beats * (60_000f / mixBpm)).toLong().coerceIn(2_000L, 30_000L)
                        else null
                    }
                    val transitionDuration = effectivePlan?.overlapMs ?: pairDurationMs ?: crossfadeDurationMs
                    val mixStyle = effectivePlan?.transitionStyle ?: pairPlan?.toEngineStyle()
                    val mixCurves = effectivePlan?.exactCurves
                        ?: pairPlan?.takeIf { it.preset == com.alananasss.kittytune.audio.automix.TransitionPreset.CUSTOM }
                    var remainingMs = oldEngine.durationMs - oldEngine.positionMs
                    if (remainingMs < 0) remainingMs = 0

                    val actualCrossfadeMs = if (effectivePlan != null) {
                        if (oldEngine.isPlaying) {
                            if (remainingMs > 0 && remainingMs < transitionDuration) remainingMs.coerceAtLeast(1000L)
                            else transitionDuration
                        } else 0L
                    } else if (oldEngine.isPlaying && remainingMs > 0 && remainingMs < transitionDuration) {
                        remainingMs
                    } else if (!oldEngine.isPlaying || remainingMs == 0L) {
                        0L
                    } else {
                        transitionDuration
                    }

                    val bassDuckingEnabled = PlayerPreferences().getAutomixBassDuckingEnabled()
                    // Both songs separated: the transition swaps their parts instead of fading whole songs
                    // (tester's list, 76). Without that, an ordinary transition.
                    val stemSwap = effectivePlan != null && com.alananasss.kittytune.audio.ai.stems.StemMixer.transitionsEnabled &&
                        listOf(oldEngine.stemTrackKey(), newEngine.stemTrackKey()).all { key ->
                            key != null && com.alananasss.kittytune.audio.ai.stems.StemSeparator.isComplete(key)
                        }

                    if (actualCrossfadeMs > 0L) {
                        val steps = (actualCrossfadeMs / 15L).toInt().coerceIn(50, 800)
                        val delayMs = (actualCrossfadeMs / steps).coerceAtLeast(5L)
                        val mixBeats = com.alananasss.kittytune.audio.automix.CrossfadeShaper.beatsFor(actualCrossfadeMs, mixBpm, mixStyle)
                        var outgoingSpeed = 1f

                        for (i in 0..steps) {
                            if (!isActive || !isCurrentTransition(transitionId)) break
                            if (fadingEngine !== oldEngine) break

                            // Paused mid-fade: hold the fade where it is, so it resumes rather than having finished
                            // in silence.
                            var pauseWait = 0
                            while (!playWhenReady && isActive && isCurrentTransition(transitionId) && pauseWait < 600) {
                                delay(50)
                                pauseWait++
                            }

                            if (!isActive || !isCurrentTransition(transitionId) || fadingEngine !== oldEngine) break

                            if (oldEngine.state == AudioEngine.State.ENDED || oldEngine.state == AudioEngine.State.IDLE) break

                            val progress = i.toFloat() / steps
                            // A Mix style (or a hand-drawn Custom seam) shapes every control of both decks; a
                            // plain crossfade keeps its own equal-power pair.
                            val controls = com.alananasss.kittytune.audio.automix.CrossfadeShaper.shape(
                                mixStyle, mixCurves, progress, mixBeats, mixBpm,
                            )
                            val fadeOut = controls?.fadeOut ?: equalPowerOut(CROSSFADE_SPAN_START, CROSSFADE_SPAN_END, progress)
                            val fadeIn = controls?.fadeIn ?: equalPowerIn(CROSSFADE_SPAN_START, CROSSFADE_SPAN_END, progress)

                            synchronized(this@Player) {
                                if (!isActive || !isCurrentTransition(transitionId)) return@launch
                                val targetVolume = volumeAmplitude
                                _crossfadePlayback.value = _crossfadePlayback.value?.copy(progress = progress)
                                if (stemSwap) {
                                    // The parts carry the blend: both decks at full volume, each part on its curve.
                                    crossfadeInGain = 1f
                                    crossfadeOutGain = 1f
                                    newEngine.setVolume(targetVolume)
                                    oldEngine.setVolume(targetVolume)
                                    oldEngine.setStemTransition(com.alananasss.kittytune.audio.ai.stems.StemTransition.outgoing(progress))
                                    newEngine.setStemTransition(com.alananasss.kittytune.audio.ai.stems.StemTransition.incoming(progress))
                                } else {
                                    crossfadeInGain = fadeIn
                                    crossfadeOutGain = fadeOut
                                    newEngine.setVolume(targetVolume * fadeIn)
                                    oldEngine.setVolume(targetVolume * fadeOut)
                                }

                                if (stemSwap) {
                                    // No duck or sweep: the bass swap and the parts already do that work.
                                } else if (controls != null) {
                                    oldEngine.setDuckMix(controls.duckOut)
                                    newEngine.setDuckMix(controls.duckIn)
                                    oldEngine.setMixSweep(controls.sweepModeOut, controls.sweepHzOut, controls.sweepQ)
                                    newEngine.setMixSweep(controls.sweepModeIn, controls.sweepHzIn, controls.sweepQ)
                                    if (controls.speedOut != outgoingSpeed) {
                                        // MELT: the outgoing record slows down, speed and pitch together.
                                        outgoingSpeed = controls.speedOut
                                        oldEngine.setStretcherRatio(outgoingSpeed, outgoingSpeed)
                                    }
                                } else if (effectivePlan != null && bassDuckingEnabled) {
                                    oldEngine.setDuckMix(equalPowerIn(0.45f, 1f, progress))
                                    newEngine.setDuckMix(1f - equalPowerIn(0f, 0.55f, progress))
                                }
                            }

                            delay(delayMs)
                        }
                    }
                } finally {
                    val retired = synchronized(this@Player) {
                        if (!isCurrentTransition(transitionId)) {
                            // The replacement owns both deck references and has already detached the old one.
                            null
                        } else {
                            newEngine.setVolume(volumeAmplitude)
                            oldEngine.setVolume(0f)
                            newEngine.setStemTransition(null)
                            oldEngine.setStemTransition(null)
                            newEngine.resetDuckMix()
                            newEngine.resetMixSweep()
                            fadingEngine = null
                            crossfadeJob = null
                            clearMixPlayback()

                            if (effectivePlan != null) {
                                val releaseBpm = AutomixManager.automixDebugInfo.value?.inBpm ?: 0f
                                val releaseSchedule = if (effectivePlan.tempoSyncEnabled && effectivePlan.tempoRatio != 1f) {
                                    com.alananasss.kittytune.audio.automix.MixTransitionPresets.tempoReleaseSchedule(
                                        fromSpeed = effectivePlan.tempoRatio,
                                        toSpeed = 1f,
                                        bpm = releaseBpm,
                                    )
                                } else emptyList()
                                if (releaseSchedule.isNotEmpty()) {
                                    // A synced tempo walks home over 32 beats at no more than 0.5 %/s, so its return is
                                    // never heard as a pitch bend; a harmonic correction walks home alongside it.
                                    scope.launch {
                                        val startPitch = effectivePlan.pitchRatio
                                        val lastIndex = (releaseSchedule.size - 1).coerceAtLeast(1)
                                        var previousAtMs = 0L
                                        for ((index, step) in releaseSchedule.withIndex()) {
                                            delay((step.atMs - previousAtMs).coerceAtLeast(0L))
                                            previousAtMs = step.atMs
                                            val frac = if (releaseSchedule.size == 1) 1f else index.toFloat() / lastIndex
                                            if (!applyCrossfadeTempo(transitionId, newEngine, step.speed, startPitch + frac * (1f - startPitch))) return@launch
                                        }
                                        applyCrossfadeTempo(transitionId, newEngine, 1f, 1f)
                                    }
                                } else if (effectivePlan.tempoRatio != 1f || effectivePlan.pitchRatio != 1f) {
                                    // Back to the track's own tempo and key, in steps too small to hear. Ten jumps of a
                                    // fifth of a second each made the start of a mixed-in track warble, as if it were
                                    // playing at a lower quality for its first seconds (issue #66).
                                    scope.launch {
                                        val startTempo = effectivePlan.tempoRatio
                                        val startPitch = effectivePlan.pitchRatio
                                        for (step in 1..STRETCH_RAMP_STEPS) {
                                            delay(STRETCH_RAMP_STEP_MS)
                                            val frac = FastOutSlowInEasing.transform(step.toFloat() / STRETCH_RAMP_STEPS)
                                            val curTempo = startTempo + frac * (1f - startTempo)
                                            val curPitch = startPitch + frac * (1f - startPitch)
                                            if (!applyCrossfadeTempo(transitionId, newEngine, curTempo, curPitch)) return@launch
                                        }
                                        applyCrossfadeTempo(transitionId, newEngine, 1f, 1f)
                                    }
                                }
                            }
                            oldEngine
                        }
                    }
                    stopAndRelease(retired)
                }
            }
        }
    }

    fun addMediaItem(item: MediaItem) { items.add(item) }
    fun addMediaItems(newItems: List<MediaItem>) { items.addAll(newItems) }
    fun removeMediaItem(index: Int) { if (index in items.indices) items.removeAt(index) }

    fun prepare() { activeEngine.prepare() }

        fun play() {
        playWhenReady = true
        activeEngine.play()
        fadingEngine?.play()
    }
    fun pause() {
        playWhenReady = false
        activeEngine.pause()
        fadingEngine?.pause()
    }

    private fun applyCrossfadeTempo(id: Long, engine: AudioEngine, tempo: Float, pitch: Float): Boolean = synchronized(this) {
        if (!isCurrentTransition(id)) return false
        engine.setStretcherRatio(tempo, pitch)
        true
    }

    private fun clearMixPlayback() {
        _crossfadePlayback.value = null
        AutomixManager.setIsAutomixing(false)
        AutomixManager.clearPlan()
        isCrossfadingOut = false
    }

    fun cancelCrossfade() {
        interruptCrossfade()
    }

    private fun interruptCrossfade(replaceActive: Boolean = false): Long {
        val transition: Long
        val enginesToRelease = mutableListOf<AudioEngine>()
        synchronized(this) {
            transition = ++transitionId
            crossfadeJob?.cancel()
            crossfadeJob = null
            resolveJob?.cancel()
            resolveJob = null
            prebufferJob?.cancel()
            prebufferJob = null
            prebufferedTransition?.let { enginesToRelease.add(it.engine) }
            prebufferedTransition = null
            if (replaceActive && (fadingEngine != null || activeEngine.state == AudioEngine.State.BUFFERING)) {
                // An interrupted mix or unopened stream may have a worker blocked in a read.
                // Give a direct selection a decoder that can start independently of it.
                unbindEngine(activeEngine)
                activeEngine.setVolume(0f)
                enginesToRelease.add(activeEngine)
                activeEngine = createEngine()
                bindEngine(activeEngine)
            } else {
                activeEngine.setVolume(volumeAmplitude)
                activeEngine.resetDuckMix()
                activeEngine.resetMixSweep()
                activeEngine.setStemTransition(null)
                activeEngine.setStretcherRatio(1f, 1f)
            }
            fadingEngine?.let {
                it.setVolume(0f)
                enginesToRelease.add(it)
            }
            fadingEngine = null
            clearMixPlayback()
        }
        enginesToRelease.forEach(::stopAndRelease)
        return transition
    }

    fun stop() {
        interruptCrossfade(replaceActive = true)
        activeEngine.stop()
    }

    fun release() {
        interruptCrossfade()
        scope.cancel()
        activeEngine.release()
    }

    fun seekTo(positionMs: Long) {
        activeEngine.seekTo(positionMs)
        val pi = PositionInfo(positionMs)
        listeners.forEach { it.onPositionDiscontinuity(pi, pi, DISCONTINUITY_REASON_SEEK) }
    }

    fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        if (mediaItemIndex in items.indices) {
            val transition = interruptCrossfade(replaceActive = true)
            currentIndex = mediaItemIndex
            loadCurrent(positionMs, transition)
            listeners.forEach { it.onMediaItemTransition(currentMediaItem, MEDIA_ITEM_TRANSITION_REASON_AUTO) }
        }
    }

    private fun loadCurrent(startPositionMs: Long, transition: Long) {
        val item = currentMediaItem ?: return

        resolveJob = scope.launch {
            val rawUrl = item.uri?.takeIf {
                if (it.startsWith("metrofuse-deezer://")) true
                else if (SignedUrl.isNetworkUrl(it)) !SignedUrl.isExpired(it)
                else if (it.startsWith("file:")) runCatching { java.io.File(java.net.URI(it)).exists() }.getOrDefault(false)
                else java.io.File(it).exists()
            }
                ?: item.track?.let { withContext(Dispatchers.IO) { StreamResolver.resolveStream(it) } }
            if (!isActive || !isCurrentTransition(transition)) return@launch
            if (rawUrl == null) {
                synchronized(this@Player) {
                    if (!isCurrentTransition(transition)) return@launch
                    activeEngine.stop()
                }
                listeners.forEach { it.onPlaybackStateChanged(STATE_ENDED) }
                return@launch
            }
            val url = if (rawUrl.startsWith("metrofuse-deezer://")) {
                com.alananasss.kittytune.audio.providers.deezer.DeezerAudioProxy.getPlayableUrlFromDeezerUri(rawUrl)
            } else {
                rawUrl
            }
            val headers = buildHeaders(item.track)

            val track = item.track
            // Leave the database read outside the transition lock so a quick skip never waits
            // behind it; the ownership check happens again below, before anything is touched.
            val cached = track?.let {
                com.alananasss.kittytune.data.TrackLoudnessRepository.getLoudness(it.id)
            }
            if (!isActive || !isCurrentTransition(transition)) return@launch

            synchronized(this@Player) {
                if (!isCurrentTransition(transition)) return@launch
                val engine = activeEngine

                if (track != null) {
                    if (cached != null) {
                        engine.setTrackLoudness(cached.integratedLufs, cached.truePeakDb)
                    } else {
                        engine.clearTrackLoudness()
                        com.alananasss.kittytune.data.TrackLoudnessRepository.scanTrackAsync(track, url, headers) { scanned ->
                            if (isCurrentTransition(transition) && currentMediaItem?.track?.id == track.id) {
                                engine.updateTrackLoudness(scanned.integratedLufs, scanned.truePeakDb)
                            }
                        }
                    }
                } else {
                    engine.clearTrackLoudness()
                }

                engine.setVolume(volumeAmplitude)
                engine.setTrackGainDb(trackGainDb)
                if (engine.currentUrl != url) {
                    engine.setMediaItem(url, headers, startPositionMs, track?.id, expectedDuration(track), localStemSource = track?.source == "local")
                    engine.prepare()
                    if (playWhenReady) engine.play()
                } else {
                    if (engine.state == AudioEngine.State.IDLE) {
                        engine.prepare()
                        if (playWhenReady) engine.play()
                    }
                }
            }
        }
    }

    /** The request headers a stream for [track] is opened with. */
    fun buildHeaders(track: Track?): Map<String, String> {
        val headers = mutableMapOf("User-Agent" to "SoundCloud/2025.12.10-release (Android 10; Android)")
        if (track?.source != "youtube") {
            headers["Origin"] = "https://soundcloud.com"
            headers["Referer"] = "https://soundcloud.com/"
        }
        return headers
    }
    
    fun applyEffects(state: AudioEffectsState) {
        lastEffectsState = state
        activeEngine.applyEffects(state)
        fadingEngine?.applyEffects(state)
    }

    fun applyEqualizer(state: EqualizerState) {
        lastEqualizerState = state
        activeEngine.applyEqualizer(state)
        fadingEngine?.applyEqualizer(state)
    }

    fun onKaraokeStemReady(trackId: Long) {
        activeEngine.onKaraokeStemReady(trackId)
        fadingEngine?.onKaraokeStemReady(trackId)
    }
}

typealias PlayerCompat = Player

