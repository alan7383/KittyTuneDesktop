package com.alananasss.kittytune.audio

import com.alananasss.kittytune.audio.ai.stems.StemCacheKey
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.player.AudioEffectsState
import com.alananasss.kittytune.ui.player.EqualizerState
import com.alananasss.kittytune.utils.Logger
import com.alananasss.kittytune.utils.SignedUrl
import com.alananasss.kittytune.data.YoutubeAudioResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.Frame
import org.bytedeco.javacv.FrameGrabber
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import javax.sound.sampled.AudioFormat as JavaAudioFormat

/**
 * How far a per-track trim may go, in dB (issue #33).
 *
 * Cut goes further than boost because that is the safe direction and the common case: a track that
 * is too loud can always be brought down, while a boost is capped by what the output line's own gain
 * control will accept — usually +6 dB, and asking for more just clamps.
 */
const val TRACK_GAIN_MIN_DB = -12f
const val TRACK_GAIN_MAX_DB = 6f

/**
 * When opening a non-fMP4 HLS stream (such as MP3 or ADTS segments) mid-track, FFmpeg starts
 * `grabber.timestamp` at `0` rather than at the segment's track time, whereas fMP4 fragments
 * with `tfdt` report the global timestamp directly. Returns [originMs] when timestamps
 * reset near zero so seek pruning and progress tracking stay aligned with track time.
 */
internal fun resolveHlsTimestampOffsetMs(
    isHls: Boolean,
    originMs: Long,
    firstFrameRawTsUs: Long,
): Long {
    if (!isHls || originMs <= 1_000L) return 0L
    val firstRawMs = firstFrameRawTsUs / 1000L
    return if (firstRawMs < originMs - 1_500L) originMs else 0L
}

/**
 * @param isolated a deck that plays outside the player (the transition editor's preview): it never touches the
 *   app-wide state the playing track owns, so no AI-detection tap, no AI verdict reset, no karaoke hand-over.
 */
class AudioEngine(private val isolated: Boolean = false) {

    enum class State { IDLE, BUFFERING, READY, ENDED }

    var onStateChanged: ((State) -> Unit)? = null
    var onPlayingChanged: ((Boolean) -> Unit)? = null

    /** Reports changes to the opened stream's format, including a bitrate learned during playback. */
    var onSourceFormat: ((SourceAudioFormat?) -> Unit)? = null

    /** What the open stream carries (codec, rate, depth...), or null before one is opened. */
    @Volatile
    var sourceFormat: SourceAudioFormat? = null
        private set

    /** The rate every stream is converted to before the effects and the output line. */
    val outputRateHz: Int get() = outputSampleRate
    var onCompletion: (() -> Unit)? = null
    var onError: ((Throwable) -> Unit)? = null

    /** The length the track's service gives, see [com.alananasss.kittytune.data.AudioFileCheck.endedTooEarly]. */
    @Volatile
    private var expectedDurationMs: Long? = null

    @Volatile
    var isPlaying: Boolean = false
        private set

    @Volatile
    var state: State = State.IDLE
        private set

    @Volatile
    private var decodedPositionMs = 0L

    val positionMs: Long get() = seekRequest.get()?.positionMs ?: decodedPositionMs
    internal val isSeekPending: Boolean get() = seekRequest.get()?.warmUp == false

    @Volatile
    var durationMs: Long = 0L
        private set

    private val outputSampleRate = 44100
    private val outputChannels = 2

    private class EffectNodes {
        val fx = FxAudioProcessor()
        val equalizer = EqualizerAudioProcessor()
        val reverb = ReverbAudioProcessor()
        val eightD = EightDAudioProcessor()
        val earrape = EarrapeAudioProcessor()
        val normalization = NormalizationAudioProcessor()
        val mono = MonoAudioProcessor()
        val vintageMp3 = VintageMp3AudioProcessor()
        val vocalRemover = VocalRemoverAudioProcessor()
        // The song rebuilt from its separated parts at the listener's levels (tester's list, 95).
        val stemMixer = com.alananasss.kittytune.audio.ai.stems.StemMixerAudioProcessor()
        val vocalBoost = VocalBoostAudioProcessor()
        val flanger = FlangerAudioProcessor()
        val partyNextDoor = PartyNextDoorAudioProcessor()
        val superWide = SuperWideAudioProcessor()
        val vinylLoFi = VinylLoFiAudioProcessor()
        val phaser = PhaserAudioProcessor()
        val megaphone = MegaphoneRadioAudioProcessor()
        val robotVocoder = RobotVocoderAudioProcessor()
        val chorus = ChorusAudioProcessor()
        val underwater = UnderwaterAudioProcessor()
        val tranceGate = TranceGateAudioProcessor()
        val pingPongDelay = PingPongDelayAudioProcessor()
        val chiptune = ChiptuneAudioProcessor()
        val shimmerReverb = ShimmerReverbAudioProcessor()
        val rotarySpeaker = RotarySpeakerAudioProcessor()
        val tapeSaturation = TapeSaturationAudioProcessor()
        val subOctaver = SubOctaverAudioProcessor()
        val emptyMall = EmptyMallAudioProcessor()
        val gramophone = GramophoneAudioProcessor()
        val reverseEcho = ReverseEchoAudioProcessor()
        val stadium = StadiumAudioProcessor()
        val walkman = CassetteWalkmanAudioProcessor()
        val asmrVocal = AsmrVocalAudioProcessor()
        val nightDrive = NightDriveAudioProcessor()
    }

    // Share the lazy initializer lock with track metadata writers so the first block sees their latest values.
    private val effectStateLock = Any()
    private var vocalTrackId: Long? = null
    private var stemCacheKey: StemCacheKey? = null
    private var vocalPositionMs = 0L
    private var trackLoudness: Pair<Float, Float>? = null
    private val effectNodes = lazy(effectStateLock) {
        EffectNodes().apply {
            vocalRemover.setTrack(vocalTrackId)
            vocalBoost.setTrack(vocalTrackId)
            stemMixer.setStemKey(stemCacheKey)
            stemMixer.seekToPositionMs(vocalPositionMs)
            vocalRemover.seekToPositionMs(vocalPositionMs)
            vocalBoost.seekToPositionMs(vocalPositionMs)
            trackLoudness?.let { (lufs, peak) -> normalization.setTrackLoudness(lufs, peak) }
        }
    }

    private fun seekVocalProcessors(positionMs: Long) = synchronized(effectStateLock) {
        vocalPositionMs = positionMs
        if (effectNodes.isInitialized()) {
            vocalRemover.seekToPositionMs(positionMs)
            vocalBoost.seekToPositionMs(positionMs)
            stemMixer.seekToPositionMs(positionMs)
        }
    }
    private val fx get() = effectNodes.value.fx
    private val equalizer get() = effectNodes.value.equalizer
    private val reverb get() = effectNodes.value.reverb
    private val eightD get() = effectNodes.value.eightD
    private val earrape get() = effectNodes.value.earrape
    private val normalization get() = effectNodes.value.normalization
    private val mono get() = effectNodes.value.mono
    private val vintageMp3 get() = effectNodes.value.vintageMp3
    private val vocalRemover get() = effectNodes.value.vocalRemover
    private val stemMixer get() = effectNodes.value.stemMixer
    private val vocalBoost get() = effectNodes.value.vocalBoost
    private val flanger get() = effectNodes.value.flanger
    private val partyNextDoor get() = effectNodes.value.partyNextDoor
    private val superWide get() = effectNodes.value.superWide
    private val vinylLoFi get() = effectNodes.value.vinylLoFi
    private val phaser get() = effectNodes.value.phaser
    private val megaphone get() = effectNodes.value.megaphone
    private val robotVocoder get() = effectNodes.value.robotVocoder
    private val chorus get() = effectNodes.value.chorus
    private val underwater get() = effectNodes.value.underwater
    private val tranceGate get() = effectNodes.value.tranceGate
    private val pingPongDelay get() = effectNodes.value.pingPongDelay
    private val chiptune get() = effectNodes.value.chiptune
    private val shimmerReverb get() = effectNodes.value.shimmerReverb
    private val rotarySpeaker get() = effectNodes.value.rotarySpeaker
    private val tapeSaturation get() = effectNodes.value.tapeSaturation
    private val subOctaver get() = effectNodes.value.subOctaver
    private val emptyMall get() = effectNodes.value.emptyMall
    private val gramophone get() = effectNodes.value.gramophone
    private val reverseEcho get() = effectNodes.value.reverseEcho
    private val stadium get() = effectNodes.value.stadium
    private val walkman get() = effectNodes.value.walkman
    private val asmrVocal get() = effectNodes.value.asmrVocal
    private val nightDrive get() = effectNodes.value.nightDrive
    val automixDuck = com.alananasss.kittytune.audio.automix.AutomixDuckAudioProcessor()

    /** The Mix transitions' sweep filter (RISE high-pass, WAVE band-pass, a Custom seam's filter legs). */
    val mixSweep = com.alananasss.kittytune.audio.automix.MixSweepAudioProcessor()

    /** The transition editor preview's filter legs (state-variable, driven by a 0..1 fraction). Dry when idle. */
    val transitionSweep = com.alananasss.kittytune.audio.automix.TransitionSweepAudioProcessor()

    /** The transition editor preview's effect tail (damped feedback delay). Dry when idle. */
    val transitionEffects = com.alananasss.kittytune.audio.automix.TransitionEffectsAudioProcessor()

    /**
     * ArtifactNet AI-music tap (issue #41): transparent pass-through that collects the
     * first seconds of PCM for on-device AI detection. First in the chain so it
     * analyzes the cleanest signal, before any effect touches it.
     */
    val aiDetection = com.alananasss.kittytune.audio.ai.AiDetectionAudioProcessor()

    /**
     * Real-time tempo and beat grid of this engine's track: the Kitty pet dances on it. Fed by a
     * pass-through tap right after the AI one, on the clean decoded signal, and anchored in media
     * time on every start and seek ([LiveBeatTracker.onFlush]).
     */
    val liveBeat = com.alananasss.kittytune.audio.beat.LiveBeatTracker()
    private val liveBeatTap = com.alananasss.kittytune.audio.beat.LiveBeatAudioProcessor(liveBeat)

    /**
     * Skip silence (see [com.alananasss.kittytune.audio.silence.SkipSilence]). After the taps, which want the
     * track as it is, and before every effect, so a reverb tail or a fade is never mistaken for silence.
     */
    val silenceSkip = com.alananasss.kittytune.audio.silence.SilenceSkipAudioProcessor()

    // An empty list marks release, including a graph still being configured on the decoder.
    private val initializedDsp = AtomicReference<List<AudioProcessor>?>(null)
    private val chain: List<AudioProcessor> by lazy {
        listOfNotNull(
            aiDetection.takeUnless { isolated },
            liveBeatTap,
            silenceSkip,
            automixDuck,
            mixSweep,
            transitionSweep,
            transitionEffects,
            stemMixer, fx, equalizer, reverb, eightD, earrape, normalization, mono,
            vintageMp3, vocalRemover, vocalBoost, flanger, partyNextDoor,
            superWide, vinylLoFi, phaser, megaphone, robotVocoder, chorus,
            underwater, tranceGate, pingPongDelay, chiptune, shimmerReverb,
            rotarySpeaker, tapeSaturation, subOctaver, emptyMall, gramophone,
            reverseEcho, stadium, walkman, asmrVocal, nightDrive
        ).also { processors ->
            try {
                val format = AudioFormat(outputSampleRate, outputChannels)
                processors.forEach { it.configure(format) }
                if (!initializedDsp.compareAndSet(null, processors)) {
                    throw InterruptedException("Audio engine released while preparing DSP")
                }
            } catch (failure: Throwable) {
                processors.forEach { runCatching { it.reset() } }
                throw failure
            }
        }
    }
    private val stretcherState = lazy { TimeStretcher(outputSampleRate, outputChannels) }
    private val stretcher get() = stretcherState.value

    /**
     * Catches the inter-sample overshoot lossy decoders leave above full scale, before
     * the 16-bit conversion turns it into flat-topped crackle. See [PeakLimiter].
     */
    private val limiterState = lazy { PeakLimiter(outputSampleRate, outputChannels) }
    private val limiter get() = limiterState.value

    private data class DspSettings(
        val effects: AudioEffectsState = AudioEffectsState(),
        val equalizer: EqualizerState? = null,
        val speed: Float = 1f,
        val pitch: Float = 1f,
    )

    private val dspSettings = AtomicReference(DspSettings())
    private var appliedDspSettings: DspSettings? = null

    @Volatile
    private var volume: Float = 1f

    /**
     * Per-track trim in dB, added on top of [volume] (issue #33).
     *
     * Kept apart from [volume] so the slider keeps meaning what it says: the trim belongs to the
     * track and follows it, the slider belongs to the session. Applied in [outputGain] right
     * before writing to the output line (with soft-knee headroom for positive boosts), leaving
     * the line's native `MASTER_GAIN` at unity.
     */
    @Volatile
    private var trackGainDb: Float = 0f

    private val outputGain = OutputGainStage(outputSampleRate, outputChannels)

    private class SeekRequest(val positionMs: Long, val warmUp: Boolean = false)

    // Keep the latest target visible until the decoder has applied that specific request.
    private val seekRequest = AtomicReference<SeekRequest?>()

    @Volatile
    private var paused = true

    @Volatile
    private var stopFlag = false

    /**
     * Terminal state, set by [release]. A released engine must never produce sound again: the
     * player may have already moved on to a newer engine, and a late coroutine (a superseded
     * crossfade, a cancelled load) reaching [setMediaItem]/[prepare]/[play] afterwards used to
     * revive it as an invisible third stream playing over the selected track (issue #95).
     */
    @Volatile
    private var released = false

    @Volatile
    private var activeWorkerId = 0L

    @Volatile
    var pendingDeviceSwap = false

    private var worker: Thread? = null

    @Volatile
    private var output: BufferedAudioOutput? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    var currentUrl: String? = null
        private set
    private var currentHeaders: Map<String, String> = emptyMap()
    private var hlsAdapter: HlsStreamAdapter? = null
    private var progressiveStreamBacked = false
    private var progressiveTotalBytes: Long? = null

    /**
     * License token of the track being prepared, for a Widevine-protected (`ctr-encrypted-hls`) stream.
     *
     * It is resolved alongside the URL and cached by track id, so it is read here rather than threaded
     * through every `setMediaItem` call site. Absent for ordinary streams, which is the common case.
     */
    private var licenseToken: String? = null
    private var sourceAnalysisPending = false

    init {
        aiDetection.setPreferences(PlayerPreferences())
        if (!isolated && !com.alananasss.kittytune.audio.ai.AiDetectionManager.isModelLoaded() &&
            com.alananasss.kittytune.audio.ai.AiDetectionManager.isModelReady() &&
            com.alananasss.kittytune.audio.ai.AiDetectionManager.isDetectionWanted()
        ) {
            com.alananasss.kittytune.audio.ai.AiDetectionManager.initAsync()
        }
    }


    @Synchronized
    fun setMediaItem(
        url: String,
        headers: Map<String, String> = emptyMap(),
        startPositionMs: Long = 0L,
        trackId: Long? = null,
        expectedDurationMs: Long? = null,
        localStemSource: Boolean = false,
    ) {
        if (released) return
        stopInternal()
        this.expectedDurationMs = expectedDurationMs
        // New track: restart AI collection from zero and drop the previous verdict,
        // mirroring the Android MusicManager resetForNewTrack + resetResult pair.
        aiDetection.resetForNewTrack()
        if (!isolated) com.alananasss.kittytune.audio.ai.AiDetectionManager.resetResult()
        synchronized(effectStateLock) {
            vocalTrackId = trackId
            stemCacheKey = StemCacheKey.forSource(trackId, url, localStemSource)
            if (effectNodes.isInitialized()) {
                vocalRemover.setTrack(trackId)
                stemMixer.setStemKey(stemCacheKey)
                vocalBoost.setTrack(trackId)
            }
            seekVocalProcessors(startPositionMs.coerceAtLeast(0L))
        }
        if (trackId != null && !isolated) {
            com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.notifyTrackChanged(trackId)
        }
        currentUrl = url
        currentHeaders = headers
        clearSourceFormat()
        decodedPositionMs = startPositionMs
        durationMs = 0L
        liveBeat.onFlush(startPositionMs.toDouble())
        seekRequest.set(startPositionMs.takeIf { it > 0L }?.let { SeekRequest(it) })
        if (startPositionMs > 0) {
            aiDetection.notifySeek(startPositionMs)
        }
        Logger.e("AudioEngine", "setMediaItem called with url: $url")

        try {
            licenseToken = trackId?.let { id ->
                runCatching { com.alananasss.kittytune.data.MusicManager.getDrmToken(id) }.getOrNull()
            }
            // A protected URL decodes in-process like any other stream: the CDM sidecar decrypts each
            // fragment into the FFmpeg path, so the whole DSP chain runs.
            // The previous track's stream no longer needs its DRM session (and the CDM behind it).
            hlsAdapter?.retire()
            progressiveStreamBacked = false
            progressiveTotalBytes = null
            hlsAdapter = if (url.contains(".m3u8")) {
                HlsHeadCache.take(url, ::reResolveUrl)?.also {
                    it.licenseToken = licenseToken
                }
            } else null
            Logger.e("AudioEngine", "hlsAdapter initialized: ${hlsAdapter != null}")
        } catch (e: Exception) {
            Logger.e("AudioEngine", "Failed to init HlsStreamAdapter: ${e.message}")
            hlsAdapter = null
        }

        sourceAnalysisPending = true

        setState(State.BUFFERING)
    }

    /**
     * Decode threads that were superseded and have not exited yet.
     *
     * A worker only notices it has been replaced between reads, so one stuck in a slow read outlives
     * the track change that replaced it. Each holds an [FFmpegFrameGrabber], which is the largest
     * thing this class allocates, so they have to be waited for rather than forgotten — skipping
     * from track to track otherwise stacks up grabbers until the heap runs out (issue #33).
     */
    private val windingDown = java.util.concurrent.CopyOnWriteArrayList<Thread>()

    private fun reapFinishedWorkers() {
        windingDown.removeAll(windingDown.filter { !it.isAlive })
    }

    /**
     * Blocks until the workers this one replaced have finished, or until [PREDECESSOR_WAIT_MS] runs
     * out between them.
     *
     * Runs on the new decode thread rather than in [prepare], so a caller changing tracks is never
     * made to wait. The budget is generous next to the 3 s read timeout the grabber is opened with
     * and short next to how long a listener will tolerate silence.
     */
    private fun awaitPredecessors(workerId: Long) {
        val deadline = System.currentTimeMillis() + PREDECESSOR_WAIT_MS
        for (thread in windingDown) {
            if (activeWorkerId != workerId) return
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) break
            try {
                thread.join(remaining)
            } catch (_: InterruptedException) {
                return
            }
        }
        reapFinishedWorkers()
        if (windingDown.isNotEmpty()) {
            Logger.e(
                "AudioEngine",
                "${windingDown.size} decode worker(s) still winding down after ${PREDECESSOR_WAIT_MS}ms"
            )
        }
    }

    @Synchronized
    fun prepare() {
        if (released) return
        val url = currentUrl ?: return
        stopFlag = false
        val newWorkerId = ++activeWorkerId
        val headers = currentHeaders
        // Still alive after ENDED: it is playing out the last half second it had buffered.
        val endingWorker = worker?.takeIf { it.isAlive }
        worker = thread(name = "kittytune-audio-$newWorkerId", isDaemon = true) {
            // One grabber open at a time: the predecessors are holding theirs until they notice
            // they have been replaced.
            awaitPredecessors(newWorkerId)
            if (stopFlag || activeWorkerId != newWorkerId) return@thread
            runDecodeLoop(newWorkerId, url, headers, endingWorker)
        }
    }

    /**
     * Waits for a worker that reached the end of its track to finish playing what it had buffered.
     *
     * ENDED is announced when decoding ends, up to ~600 ms before the last sample is heard, so that a song on
     * repeat can reopen in the meantime. Its first samples have to wait for the old line to run dry, or the
     * start plays over the end like a crossfade nobody asked for.
     */
    private fun awaitTail(endingWorker: Thread, workerId: Long) {
        val deadline = System.currentTimeMillis() + TAIL_WAIT_MS
        while (endingWorker.isAlive && !stopFlag && activeWorkerId == workerId) {
            if (System.currentTimeMillis() >= deadline) return
            endingWorker.join(20)
        }
    }

    @Volatile
    private var pausedTimestamp = 0L

    private var warmUpJob: kotlinx.coroutines.Job? = null

    private companion object {
        /**
         * How long a new decode worker waits for the ones it replaced, in total.
         *
         * Longer than the grabber's 3 s read timeout, so a worker blocked on a stalled CDN has
         * time to come back and release; short enough that a track change never appears stuck.
         */
        private const val PREDECESSOR_WAIT_MS = 4_000L

        /** Just past the longest [BufferedAudioOutput.close] can take to drain. */
        private const val TAIL_WAIT_MS = 2_500L

        /** How long a pause has to last before resuming reconnects instead of trusting the socket. */
        const val RECONNECT_AFTER_PAUSE_MS = 30_000L

        /** Just past the point where resuming would reconnect, so we get there first. */
        const val WARM_UP_START_DELAY_MS = RECONNECT_AFTER_PAUSE_MS + 2_000L

        /** Under the ~3 minute life of a SoundCloud signature, so the stream never goes stale. */
        const val WARM_UP_INTERVAL_MS = 2 * 60 * 1000L

        /**
         * How many times a pause is worth refreshing. Roughly half an hour: past that, someone has
         * walked away rather than paused, and reconnecting on a timer all night to save them two
         * seconds is not a trade worth making.
         */
        const val WARM_UP_ROUNDS = 15

        /**
         * Recovery attempts allowed for a warm-up. Unbounded retries are right when a listener is
         * waiting for the sound to come back; here nobody is, and an offline machine would
         * otherwise reopen the stream every two seconds for as long as it stayed paused.
         */
        const val WARM_UP_RECOVERY_ATTEMPTS = 2

        /**
         * Re-resolve tries allowed while opening a track. Bounded so a genuinely unplayable
         * track still surfaces an error (and lets the queue move on) instead of spinning.
         */
        const val INITIAL_OPEN_ATTEMPTS = 3
    }

    fun play() {
        if (released) return
        warmUpJob?.cancel()
        warmUpJob = null
        val pausedFor = if (paused && pausedTimestamp > 0L) System.currentTimeMillis() - pausedTimestamp else 0L
        paused = false
        pausedTimestamp = 0L
        output?.setPaused(false)

        // The decode loop can exit on its own — a recovery that ran out of attempts, an
        // unexpected throw — without ever reaching ENDED. The engine then still looks READY
        // while nothing is feeding the line, and pressing play did nothing at all: the
        // "stop a song, come back later, it never starts" report in issue #27. Restarting
        // whenever no worker is alive covers that regardless of how the thread went away.
        val workerAlive = worker?.isAlive == true

        if (state == State.ENDED) {
            setState(State.BUFFERING)
            prepare()
        } else if (!workerAlive && currentUrl != null) {
            Logger.e("AudioEngine", "play() with no live decoder; re-preparing at $positionMs ms")
            setState(State.BUFFERING)
            seekRequest.compareAndSet(null, SeekRequest(decodedPositionMs))
            prepare()
        } else if (pausedFor > RECONNECT_AFTER_PAUSE_MS && currentUrl?.startsWith("http") == true) {
            // A CDN keep-alive rarely survives even half a minute, and SoundCloud's signed
            // URLs expire outright. Seeking forces a clean reconnect instead of a stall.
            seekTo(positionMs)
        }
        setPlaying(true)
    }

    fun pause() {
        paused = true
        pausedTimestamp = System.currentTimeMillis()
        output?.setPaused(true)
        setPlaying(false)
        scheduleWarmUp()
    }

    /**
     * Keeps a paused network stream connected, so pressing play is instant.
     *
     * [play] reconnects whenever the pause outlasted [RECONNECT_AFTER_PAUSE_MS] — a signed
     * SoundCloud URL dies in about three minutes and the CDN socket rarely survives even half of
     * that — and that reconnect is the couple of seconds between pressing play and hearing
     * anything (issue #33). It cannot be skipped, but it can be paid for while nobody is
     * listening, which is what this does.
     */
    private fun scheduleWarmUp() {
        warmUpJob?.cancel()
        if (currentUrl?.startsWith("http") != true) return
        warmUpJob = scope.launch {
            kotlinx.coroutines.delay(WARM_UP_START_DELAY_MS)
            var round = 0
            while (round < WARM_UP_ROUNDS && paused) {
                warmUpAfterPause()
                round++
                kotlinx.coroutines.delay(WARM_UP_INTERVAL_MS)
            }
        }
    }

    /**
     * Asks the decode loop to reconnect at the current position while staying paused.
     *
     * The loop services a seek request before it checks the pause flag, so this reuses the seek
     * path — which already re-signs an expired URL — rather than adding a second way to reopen a
     * stream. The pause clock is reset by that path on success, not here, so a warm-up that failed
     * still leaves [play] to reconnect the usual way.
     */
    @Synchronized
    private fun warmUpAfterPause() {
        if (!paused || pausedTimestamp <= 0L) return
        if (currentUrl?.startsWith("http") != true) return
        if (worker?.isAlive != true) return
        val request = SeekRequest(decodedPositionMs, warmUp = true)
        if (seekRequest.compareAndSet(null, request)) {
            Logger.e("AudioEngine", "Warming up paused stream at ${request.positionMs} ms")
        }
    }

    fun seekTo(ms: Long) {
        if (released) return
        val coerced = ms.coerceAtLeast(0)
        seekRequest.set(SeekRequest(coerced))
        aiDetection.notifySeek(coerced)
        seekVocalProcessors(coerced)
    }

    fun setVolume(v: Float) {
        if (released) return
        volume = if (v <= 0.001f) 0f else v.coerceIn(0f, 1f)
    }

    /** @param db the current track's trim, clamped to [TRACK_GAIN_MIN_DB]..[TRACK_GAIN_MAX_DB]. */
    fun setTrackGainDb(db: Float) {
        if (released) return
        trackGainDb = db.coerceIn(TRACK_GAIN_MIN_DB, TRACK_GAIN_MAX_DB)
    }

    fun getVolume(): Float = volume

    /**
     * The media position being heard right now: [positionMs] is where decoding is, and the output
     * line (plus the time-stretcher) still holds what plays next. Used to put the pet's dance steps
     * on the beats the listener hears rather than on the ones being decoded.
     */
    fun audiblePositionMs(): Long {
        val out = output ?: return positionMs
        val samplesPerSecond = outputSampleRate * outputChannels
        val queuedSamples = out.queuedSamples() + if (stretcherState.isInitialized()) stretcher.available() else 0
        val queuedMs = queuedSamples * 1000L / samplesPerSecond
        return (positionMs - queuedMs).coerceAtLeast(0L)
    }

    fun setTrackLoudness(lufs: Float, truePeakDb: Float = 0f) = synchronized(effectStateLock) {
        trackLoudness = lufs to truePeakDb
        if (effectNodes.isInitialized()) normalization.setTrackLoudness(lufs, truePeakDb)
    }

    /** For a loudness learnt while the track already plays: glides rather than resets. */
    fun updateTrackLoudness(lufs: Float, truePeakDb: Float = 0f) = synchronized(effectStateLock) {
        trackLoudness = lufs to truePeakDb
        if (effectNodes.isInitialized()) normalization.updateTrackLoudness(lufs, truePeakDb)
    }

    fun clearTrackLoudness() = synchronized(effectStateLock) {
        trackLoudness = null
        if (effectNodes.isInitialized()) normalization.clearTrackLoudness()
    }

    fun getIntegratedLoudness(): Float =
        if (effectNodes.isInitialized()) normalization.getIntegratedLoudness() else -70f

    fun getMaxTruePeakDb(): Float =
        if (effectNodes.isInitialized()) normalization.getMaxTruePeakDb() else -120f

    @Synchronized
    fun stop() {
        stopInternal()
        aiDetection.resetForNewTrack()
        if (!isolated) com.alananasss.kittytune.audio.ai.AiDetectionManager.resetResult()
        currentUrl = null
        currentHeaders = emptyMap()
        clearSourceFormat()
        sourceAnalysisPending = false
        decodedPositionMs = 0L
        durationMs = 0L
        seekRequest.set(null)
        setState(State.IDLE)
    }

    /** The badge describes what is playing: never the previous track while the next one opens or after it failed. */
    private fun clearSourceFormat() {
        if (sourceFormat == null) return
        sourceFormat = null
        onSourceFormat?.invoke(null)
    }

    @Synchronized
    private fun publishSourceFormat(workerId: Long, format: SourceAudioFormat?) {
        if (stopFlag || activeWorkerId != workerId || sourceFormat == format) return
        sourceFormat = format
        onSourceFormat?.invoke(format)
    }

    fun release() {
        if (released) return
        released = true
        stop()
        lineCloser.close()
        // Without this the CDM daemon (in WSL) would stay up until it noticed it was idle.
        hlsAdapter?.retire()
        aiDetection.resetForNewTrack()
        if (!isolated) com.alananasss.kittytune.audio.ai.AiDetectionManager.resetResult()
        // Terminal: this engine is being discarded. stopInternal() only flush()es the
        // chain, which keeps native DSP state (normalisation handle, ebur128 histograms)
        // allocated. Every crossfade releases an engine, so without this reset each
        // played track leaked ~0.4 MB of native memory (issue #66: 500 MB -> 1 GB+).
        initializedDsp.getAndSet(emptyList())?.forEach { runCatching { it.reset() } }
        scope.coroutineContext[Job]?.cancel()
        com.alananasss.kittytune.utils.NativeMemoryManager.trim()
    }

    fun onKaraokeStemReady(trackId: Long) {
        synchronized(effectStateLock) {
            if (released || (vocalTrackId != null && vocalTrackId != trackId)) return
            vocalTrackId = trackId
            if (effectNodes.isInitialized()) {
                vocalRemover.setTrack(trackId)
                vocalBoost.setTrack(trackId)
                val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
                val isAiMode = prefs.karaokeEngineMode == com.alananasss.kittytune.data.local.KaraokeEngineMode.MEL_BAND_ROFORMER
                vocalRemover.setKaraokeAiMode(isAiMode)
                vocalBoost.setKaraokeAiMode(isAiMode)
            }
        }
        com.alananasss.kittytune.audio.ai.karaoke.KaraokeManager.loadStemSync(trackId)
        synchronized(effectStateLock) {
            if (!released && vocalTrackId == trackId) seekVocalProcessors(positionMs)
        }
    }

    fun applyEffects(state: AudioEffectsState) {
        // Callers can resubmit the same state after changing the separate karaoke preference.
        val snapshot = state.copy()
        dspSettings.updateAndGet {
            it.copy(effects = snapshot, speed = state.speed, pitch = state.playbackPitch)
        }
    }

    private fun applyEffectsNow(state: AudioEffectsState) {
        fx.setEffects(state.isMuffledEnabled, state.isBassBoostEnabled)
        fx.setBassBoostGain(state.bassBoostIntensity)
        fx.setMuffledCutoff(state.muffledIntensity)
        reverb.setEnabled(state.isReverbEnabled)
        reverb.setDecay(state.reverbIntensity)
        eightD.setEnabled(state.is8DEnabled)
        eightD.setSpeed(state.eightDSpeed)
        earrape.setEnabled(state.isEarrapeEnabled)
        earrape.setIntensity(state.earrapeIntensity)
        normalization.setParameters(state.isNormalizationEnabled, state.normalizationLevel)
        mono.setEnabled(state.isMonoEnabled)

        vintageMp3.setEnabled(state.isVintageMp3Enabled)
        vintageMp3.setCompression(state.vintageMp3Compression)

        val prefs = com.alananasss.kittytune.data.local.PlayerPreferences()
        val isAiMode = prefs.karaokeEngineMode == com.alananasss.kittytune.data.local.KaraokeEngineMode.MEL_BAND_ROFORMER
        vocalRemover.setKaraokeAiMode(isAiMode)
        vocalRemover.setEnabled(state.isVocalRemoverEnabled)
        vocalRemover.setSuppressionLevel(state.vocalRemoverLevel)

        vocalBoost.setKaraokeAiMode(isAiMode)
        vocalBoost.setEnabled(state.isVocalBoostEnabled)
        vocalBoost.setIntensity(state.vocalBoostIntensity)

        flanger.setEnabled(state.isFlangerEnabled)
        flanger.setIntensity(state.flangerIntensity)
        flanger.setSpeed(state.flangerSpeed)

        partyNextDoor.setEnabled(state.isPartyNextDoorEnabled)
        partyNextDoor.setIsolation(state.partyNextDoorIsolation)
        partyNextDoor.setReverb(state.partyNextDoorReverb)
        partyNextDoor.setBassRumble(state.partyNextDoorBassRumble)

        superWide.setEnabled(state.isSuperWideEnabled)
        superWide.setWidth(state.superWideWidth)
        superWide.setDepth(state.superWideDepth)

        vinylLoFi.setEnabled(state.isVinylLoFiEnabled)
        vinylLoFi.setCrackles(state.vinylCrackles)
        vinylLoFi.setFlutter(state.vinylFlutter)

        phaser.setEnabled(state.isPhaserEnabled)
        phaser.setSpeed(state.phaserSpeed)
        phaser.setFeedback(state.phaserFeedback)

        megaphone.setEnabled(state.isMegaphoneEnabled)
        megaphone.setTone(state.megaphoneTone)
        megaphone.setDrive(state.megaphoneDrive)

        robotVocoder.setEnabled(state.isRobotVocoderEnabled)
        robotVocoder.setFrequency(state.robotFrequency)
        robotVocoder.setMix(state.robotMix)

        chorus.setEnabled(state.isChorusEnabled)
        chorus.setRate(state.chorusRate)
        chorus.setDepth(state.chorusDepth)

        underwater.setEnabled(state.isUnderwaterEnabled)
        underwater.setDepth(state.underwaterDepth)
        underwater.setBubbles(state.underwaterBubbles)

        tranceGate.setEnabled(state.isTranceGateEnabled)
        tranceGate.setSpeed(state.tranceGateSpeed)
        tranceGate.setPattern(state.tranceGatePattern)
        tranceGate.setMix(state.tranceGateMix)

        pingPongDelay.setEnabled(state.isPingPongDelayEnabled)
        pingPongDelay.setDelayTime(state.pingPongDelayTime)
        pingPongDelay.setFeedback(state.pingPongFeedback)

        chiptune.setEnabled(state.isChiptuneEnabled)
        chiptune.setBits(state.chiptuneBits)
        chiptune.setSampleRateDown(state.chiptuneSampleRate)

        shimmerReverb.setEnabled(state.isShimmerReverbEnabled)
        shimmerReverb.setSize(state.shimmerSize)
        shimmerReverb.setShimmerMix(state.shimmerMix)

        rotarySpeaker.setEnabled(state.isRotarySpeakerEnabled)
        rotarySpeaker.setSpeed(state.rotarySpeed)
        rotarySpeaker.setDepth(state.rotaryDepth)

        tapeSaturation.setEnabled(state.isTapeSaturationEnabled)
        tapeSaturation.setWarmth(state.tapeWarmth)
        tapeSaturation.setExciter(state.tapeExciter)

        subOctaver.setEnabled(state.isSubOctaverEnabled)
        subOctaver.setSubLevel(state.subOctaverLevel)
        subOctaver.setSubCutoff(state.subOctaverCutoff)

        emptyMall.setEnabled(state.isEmptyMallEnabled)
        emptyMall.setDistance(state.emptyMallDistance)
        emptyMall.setGlassReverb(state.emptyMallReverb)

        gramophone.setEnabled(state.isGramophoneEnabled)
        gramophone.setAge(state.gramophoneAge)
        gramophone.setHorn(state.gramophoneHorn)

        reverseEcho.setEnabled(state.isReverseEchoEnabled)
        reverseEcho.setTime(state.reverseEchoTime)
        reverseEcho.setFeedback(state.reverseEchoFeedback)

        stadium.setEnabled(state.isStadiumEnabled)
        stadium.setStadiumSize(state.stadiumSize)
        stadium.setAtmosphere(state.stadiumAtmosphere)

        walkman.setEnabled(state.isWalkmanEnabled)
        walkman.setDrive(state.walkmanDrive)
        walkman.setTapeHiss(state.walkmanHiss)

        asmrVocal.setEnabled(state.isAsmrVocalEnabled)
        asmrVocal.setProximity(state.asmrProximity)
        asmrVocal.setAirSheen(state.asmrAir)

        nightDrive.setEnabled(state.isNightDriveEnabled)
        nightDrive.setCabinWidth(state.nightDriveCabin)
        nightDrive.setRoadRumble(state.nightDriveRoad)

        limiter.setCeiling(peakLimiterCeilingFor(state))
    }


    /**
     * The engine's processing stages in signal order, each with whether it is acting on the sound right now:
     * the audio-path diagnostics show it live.
     */
    fun dspStages(): List<Pair<String, Boolean>> {
        val settings = dspSettings.get()
        val effects = settings.effects
        val mixing = com.alananasss.kittytune.audio.automix.AutomixManager.isAutomixing.value
        val fxOn = effectToggles.any { runCatching { it.invoke(effects) == true }.getOrDefault(false) }
        return listOf(
            "AI-detection tap" to (!isolated && com.alananasss.kittytune.audio.ai.AiDetectionManager.isDetectionWanted()),
            "Live-beat tap" to true,
            "Silence skip" to (com.alananasss.kittytune.audio.silence.SkipSilence.trimEnabled ||
                com.alananasss.kittytune.audio.silence.SkipSilence.instantEnabled),
            "Automix · bass duck" to mixing,
            "Automix · sweep filter" to mixing,
            "Player FX" to fxOn,
            "Equalizer" to (settings.equalizer?.isEnabled == true),
            "LUFS normalization" to effects.isNormalizationEnabled,
            "Time stretch" to (effects.speed != 1f || effects.playbackPitch != 1f),
            "Peak limiter" to true,
        )
    }

    fun applyEqualizer(state: EqualizerState) {
        val snapshot = state.copy(bandGainsDb = state.bandGainsDb.toList())
        dspSettings.updateAndGet { it.copy(equalizer = snapshot) }
    }

    private fun applyEqualizerNow(state: EqualizerState) {
        equalizer.setParameters(
            enabled = state.isEnabled,
            preampDb = state.preampDb,
            gainsDb = state.bandGainsDb.toFloatArray(),
        )
    }

    /** The track the stem mixer of this deck plays, for an automix transition to check it is separated. */
    internal fun stemTrackKey(): StemCacheKey? = synchronized(effectStateLock) { stemCacheKey }

    /** Levels of the separated parts for a transition on this deck (tester's list, 76); null hands back. */
    fun setStemTransition(gains: FloatArray?) {
        stemMixer.transitionGains = gains
    }

    fun setDuckMix(fraction: Float) {
        automixDuck.setMix(fraction)
    }

    fun resetDuckMix() {
        automixDuck.resetGain()
    }

    /** Runs the transition sweep filter in [mode] at [cutoffHz] (null keeps the last cutoff). */
    fun setMixSweep(mode: com.alananasss.kittytune.audio.automix.MixSweepAudioProcessor.FilterMode, cutoffHz: Float?, q: Float) {
        mixSweep.setMode(mode)
        if (cutoffHz != null) mixSweep.setSweep(cutoffHz, q)
    }

    /** Glides the sweep filter home and out of the path once the transition is over. */
    fun resetMixSweep() {
        mixSweep.resetSweep()
    }

    fun setStretcherRatio(tempoRatio: Float, pitchRatio: Float) {
        dspSettings.updateAndGet { settings ->
            val baseSpeed = settings.effects.speed
            val basePitch = settings.effects.playbackPitch
            settings.copy(
                speed = (baseSpeed * tempoRatio).coerceIn(0.5f, 2.0f),
                pitch = (basePitch * pitchRatio).coerceIn(0.5f, 2.0f),
            )
        }
    }


    /**
     * Asked for a freshly signed URL for the loaded track; receives the URL that just failed (or
     * expired) so the owner can tell a stale cache entry from one already refreshed elsewhere.
     */
    var onReResolveUrl: (suspend (failedUrl: String) -> String?)? = null

    private fun requireCurrentWorker(workerId: Long) {
        if (released || stopFlag || activeWorkerId != workerId) {
            throw java.io.InterruptedIOException("Playback source was superseded")
        }
    }

    private fun startSourceAnalysis(workerId: Long, url: String, headers: Map<String, String>, adapter: HlsStreamAdapter?) {
        synchronized(this) {
            requireCurrentWorker(workerId)
            if (!sourceAnalysisPending) return
            sourceAnalysisPending = false
            val prefs = PlayerPreferences()
            // An isolated deck (the transition preview) never touches the playing track's AI verdict.
            if (!isolated && com.alananasss.kittytune.audio.ai.AiDetectionManager.isModelReady() && (prefs.aiShowBadge || prefs.aiAutoSkip)) {
                com.alananasss.kittytune.audio.ai.AiDetectionManager.analyzeTrackUpfront(url, headers, adapter)
            }
        }
    }

    private fun createGrabber(workerId: Long, targetUrl: String, headers: Map<String, String>, startPositionMs: Long = 0L): FFmpegFrameGrabber {
        val streamHeaders = YoutubeAudioResolver.requestHeaders(targetUrl).ifEmpty { headers }
        val isHls = targetUrl.contains(".m3u8")
        if (isHls) {
            val (cached, token) = synchronized(this) {
                requireCurrentWorker(workerId)
                progressiveStreamBacked = false
                progressiveTotalBytes = null
                hlsAdapter to licenseToken
            }
            var adapter = cached
            if (adapter == null || adapter.playlistUrl != targetUrl) {
                adapter?.retire()
                adapter = HlsStreamAdapter(targetUrl, streamHeaders, refreshPlaylistUrl = ::reResolveUrl).also {
                    it.licenseToken = token
                }
                val opened = adapter
                try {
                    synchronized(this) {
                        requireCurrentWorker(workerId)
                        hlsAdapter = opened
                    }
                } catch (e: Throwable) {
                    opened.releaseDrm()
                    throw e
                }
            }
            startSourceAnalysis(workerId, targetUrl, streamHeaders, adapter)
            // A maximum size of 0 reads the fragments in order and nothing else. javacv's default treats the stream as
            // seekable: it keeps every byte read in memory, and FFmpeg asking for the stream's size made it read to
            // the end first, so a track only started once all of it had been downloaded, the longer the slower
            // (issue #66).
            return grabberFromStream(adapter.getInputStream(startPositionMs), 0).apply {
                if (adapter.hasInitSegment) {
                    format = "mp4" // Fragments with #EXT-X-MAP are ISOBMFF (fMP4)
                } else if (targetUrl.substringBefore('?').contains(".mp3", ignoreCase = true)) {
                    format = "mp3"
                }
                setOption("probesize", "32768") // 32KB is enough for MOOV atom + some audio
                setOption("analyzeduration", "0")
                sampleRate = outputSampleRate
                audioChannels = outputChannels
                // Hand us the decoder's own float output. javacv's default (SHORT) would
                // resample straight to s16 and saturate every overshoot on the way.
                sampleMode = FrameGrabber.SampleMode.FLOAT
            }
        } else {
            synchronized(this) {
                requireCurrentWorker(workerId)
                progressiveStreamBacked = false
                progressiveTotalBytes = null
            }
            startSourceAnalysis(workerId, targetUrl, streamHeaders, null)
            if (startPositionMs == 0L && ProgressiveHeadCache.isEligible(targetUrl)) {
                val opened = ProgressiveHeadCache.open(targetUrl, streamHeaders)
                try {
                    synchronized(this) {
                        requireCurrentWorker(workerId)
                        progressiveStreamBacked = true
                        progressiveTotalBytes = opened.totalLengthBytes
                    }
                } catch (e: Throwable) {
                    runCatching { opened.stream.close() }
                    throw e
                }
                return grabberFromStream(opened.stream, 0).apply {
                    format = "mp3"
                    setOption("probesize", "8192")
                    setOption("analyzeduration", "0")
                    sampleRate = outputSampleRate
                    audioChannels = outputChannels
                    sampleMode = FrameGrabber.SampleMode.FLOAT
                }
            }
            return FFmpegFrameGrabber(targetUrl).apply {
                if (streamHeaders.isNotEmpty()) {
                    val headerBlob = streamHeaders.entries.joinToString("\r\n") { "${it.key}: ${it.value}" }
                    setOption("headers", headerBlob + "\r\n")
                }
                if (targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) {
                    val isMp3 = targetUrl.substringBefore('?').endsWith(".mp3", ignoreCase = true)
                    if (isMp3) format = "mp3"
                    setOption("probesize", if (isMp3) "8192" else "32768") // Bypass default 5MB probing
                    setOption("analyzeduration", "0") // Bypass duration analysis
                    setOption("http_seekable", "1")
                    setOption("reconnect", "1")
                    setOption("reconnect_streamed", "1")
                    setOption("reconnect_on_network_error", "1")
                    // Only codes worth waiting on. A 4xx from the CDN means the signed URL is
                    // dead, not busy: retrying it burnt ~10s of backoff before the error even
                    // reached us, and only a fresh URL can fix it.
                    setOption("reconnect_on_http_error", "429,5xx")
                    setOption("reconnect_delay_max", "2")
                    setOption("rw_timeout", "5000000") // 5s timeout for slow CDN edge bursts (#17)
                    setOption("tcp_nodelay", "1")
                }
                sampleRate = outputSampleRate
                audioChannels = outputChannels
                sampleMode = FrameGrabber.SampleMode.FLOAT
            }
        }
    }

    /**
     * Asks the owner for a freshly signed URL for whatever is loaded. Blocking on purpose: the
     * decode loop is a plain thread and has nothing to suspend into.
     */
    private fun reResolveUrl(failedUrl: String): String? {
        val reResolver = onReResolveUrl ?: return null
        var freshUrl: String? = null
        kotlinx.coroutines.runBlocking {
            try {
                freshUrl = reResolver.invoke(failedUrl)
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Re-throw: the previous `catch (e: Exception)` swallows CancellationException,
                // which means a cancelled runBlocking job (e.g. release() cancelling the scope)
                // is caught here, freshUrl stays null, and the decode loop continues spinning
                // instead of honouring the cancellation. Re-throwing lets the cancellation
                // propagate out of runBlocking so the decode thread can exit (audit issue).
                throw e
            } catch (e: Exception) {
                Logger.e("AudioEngine", "Re-resolve failed: ${e.message}")
            }
        }
        return freshUrl?.takeIf { it.isNotEmpty() }
    }

    private data class RecoveryResult(
        val grabber: FFmpegFrameGrabber?,
        val url: String?,
        val hlsTimestampOffsetMs: Long = 0L,
    )

    private fun recoverStream(
        workerId: Long,
        oldGrabber: FFmpegFrameGrabber?,
        url: String,
        headers: Map<String, String>,
        resumePosMs: Long,
        maxAttempts: Int = Int.MAX_VALUE,
        shouldRecover: () -> Boolean = { true },
    ): RecoveryResult {
        oldGrabber?.releaseUnlockedQuietly()

        var currentUrlToTry = url
        var attempt = 0

        while (!stopFlag && activeWorkerId == workerId && shouldRecover() && attempt < maxAttempts) {
            attempt++
            Logger.e("AudioEngine", "Network recovery attempt $attempt at $resumePosMs ms...")

            // Proactively re-resolve URL on network streams
            if (SignedUrl.isNetworkUrl(currentUrlToTry)) {
                reResolveUrl(currentUrlToTry)?.let { currentUrlToTry = it }
            }

            // Every attempt that does not hand its grabber back must release it: the contexts are
            // native, and during an outage this loop runs every couple of seconds for as long as
            // the network stays down.
            var newG: FFmpegFrameGrabber? = null
            try {
                newG = createGrabber(workerId, currentUrlToTry, headers, resumePosMs)
                newG.startUnlocked()
                val isHls = currentUrlToTry.contains(".m3u8")
                val originMs = if (isHls) {
                    hlsAdapter?.takeIf { it.playlistUrl == currentUrlToTry }?.segmentStartTimeMs(resumePosMs) ?: 0L
                } else 0L
                val resumeTargetTs = if (resumePosMs > 0) resumePosMs * 1000L else 0L
                if (!isHls && resumeTargetTs > 0) {
                    try {
                        newG.timestamp = resumeTargetTs
                    } catch (_: Exception) {}
                }
                var f = try { newG.grabSamples() } catch (_: Exception) { null }
                val offsetMs = if (f != null) resolveHlsTimestampOffsetMs(isHls, originMs, newG.timestamp) else 0L
                if (resumeTargetTs > 0 && f != null) {
                    var droppedCount = 0
                    var lastTs = Long.MIN_VALUE
                    while (f != null && !stopFlag && shouldRecover()) {
                        val ts = newG.timestamp + offsetMs * 1000L
                        if (ts >= resumeTargetTs - 25_000L || (lastTs != Long.MIN_VALUE && ts <= lastTs)) {
                            break
                        }
                        lastTs = ts
                        f = try { newG.grabSamples() } catch (_: Exception) { null }
                        droppedCount++
                        if (droppedCount > 1500) break
                    }
                }
                if (f != null && !stopFlag && shouldRecover()) {
                    val samples = f.samples
                    if (samples != null) {
                        pushFrame(samples, f.audioChannels)
                    }
                    Logger.e("AudioEngine", "Recovery succeeded on attempt $attempt!")
                    return RecoveryResult(newG, currentUrlToTry, offsetMs)
                }
            } catch (e: Exception) {
                Logger.e("AudioEngine", "Reopen attempt $attempt failed (${e.message}).")
            }
            newG?.releaseUnlockedQuietly()
            if (!shouldRecover()) break

            val backoffMs = (attempt * 400L).coerceAtMost(2000L)
            try {
                Thread.sleep(backoffMs)
            } catch (_: InterruptedException) {
                break
            }
        }

        return RecoveryResult(null, null)
    }

    private fun runDecodeLoop(workerId: Long, url: String, headers: Map<String, String>, endingWorker: Thread?) {
        var grabber: FFmpegFrameGrabber? = null
        var localOutput: BufferedAudioOutput? = null
        var activeUrl = url
        var hlsTimestampOffsetMs = 0L
        var awaitingFragmentBitrate: HlsStreamAdapter? = null

        fun publishOpenFormat(opened: FFmpegFrameGrabber) {
            val adapter = hlsAdapter?.takeIf { it.playlistUrl == activeUrl && it.hasInitSegment }
            val bitrate = adapter?.fragmentBitrateBps
            val format = SourceAudioFormat.of(opened, bitrate)
            awaitingFragmentBitrate = adapter?.takeIf { bitrate == 0L && format != null }
            publishSourceFormat(workerId, format)
        }

        try {
            // The URL may have been signed long before we got here — a queue prefetch that sat
            // through a whole track, a restored session — and SoundCloud's signature only lasts
            // minutes. Refresh it up front instead of paying for a 403 to find out.
            if (SignedUrl.isExpired(activeUrl)) {
                Logger.e("AudioEngine", "Stream URL expired before open; re-resolving")
                reResolveUrl(activeUrl)?.let { activeUrl = it }
            }

            var opening: FFmpegFrameGrabber? = null
            try {
                // Both halves can fail on a dead URL: an HLS playlist 403s while the grabber is
                // still being built, a progressive one only on start().
                opening = createGrabber(workerId, activeUrl, headers, positionMs)
                opening.startUnlocked()
                grabber = opening
            } catch (e: Exception) {
                // A file that does not open will not open a second later: only a stream is worth asking again.
                if (!SignedUrl.isNetworkUrl(activeUrl) && !activeUrl.contains(".m3u8")) {
                    opening?.releaseUnlockedQuietly()
                    throw e
                }
                // A dead URL that slipped past the check above (unsigned, or the CDN disagrees
                // about the deadline). Re-resolve and retry a couple of times before handing the
                // failure up: the owner's own error path is a full teardown and reload.
                Logger.e("AudioEngine", "Initial open failed (${e.message}); recovering")
                val recovered = recoverStream(workerId, opening, activeUrl, headers, positionMs, INITIAL_OPEN_ATTEMPTS)
                grabber = recovered.grabber ?: throw e
                recovered.url?.let { activeUrl = it }
                hlsTimestampOffsetMs = recovered.hlsTimestampOffsetMs
            }

            if (stopFlag || activeWorkerId != workerId) return

            publishOpenFormat(grabber)

            // Only trust the adapter's duration while it actually describes what we opened: a
            // re-resolve can hand back a progressive URL where the playlist used to be.
            val adapter = hlsAdapter
            val progTotalBytes = synchronized(this) { progressiveTotalBytes }
            durationMs = if (adapter != null && adapter.playlistUrl == activeUrl) {
                adapter.totalDurationMs
            } else {
                val reported = (grabber.lengthInTime / 1000L).coerceAtLeast(0L)
                if (reported > 0L) {
                    reported
                } else {
                    val bitrate = grabber.audioBitrate.toLong().takeIf { it > 0L }
                        ?: sourceFormat?.bitrateBps?.takeIf { it > 0L }
                        ?: 0L
                    if (progTotalBytes != null && progTotalBytes > 0L && bitrate > 0L) {
                        (progTotalBytes * 8000L) / bitrate
                    } else 0L
                }
            }

            // With the end of the last play still sounding, the line opens in the loop below, once the seek
            // back to the start is done: the network is paid for while the end plays, not in silence after it.
            if (endingWorker == null) {
                localOutput = openOutput()
                output = localOutput
            }

            if (stopFlag || activeWorkerId != workerId) return
            setState(State.READY)

            val outBuf = ShortArray(8192)
            var decodedAudio = false
            var localReadErrorMs = -1L
            // A JavaCV Frame is reusable. Keep the seek landing only until the next grab.
            val landing = SeekLandingFrame<Frame>()

            while (!stopFlag && activeWorkerId == workerId) {
                if (pendingDeviceSwap && localOutput != null) {
                    pendingDeviceSwap = false
                    closeOutput(localOutput, drain = !stopFlag)
                    localOutput = openOutput()
                    output = localOutput
                }

                val request = seekRequest.get()
                if (request != null) {
                    landing.clear()
                    var accepted: Frame? = null
                    val seek = request.positionMs
                    val targetTimestamp = seek * 1000L
                    fun isCurrentSeek() = !stopFlag && activeWorkerId == workerId && seekRequest.get() === request

                    Logger.e("AudioEngine", "Seeking to targetTimestamp=$targetTimestamp (ms=$seek)")

                    val isHls = activeUrl.contains(".m3u8")

                    // Seeking is a fresh range request, so an expired signature turns it into a
                    // guaranteed 403. Skip straight to the re-resolve — waiting for that 403 (and
                    // FFmpeg's retries on it) is the stall behind "seek back after a long listen
                    // and nothing plays for ten seconds".
                    // On HLS the adapter does the fetching and can re-sign itself mid-track, so
                    // ask what it is actually using rather than the URL we were handed.
                    val effectiveUrl = hlsAdapter?.takeIf { it.playlistUrl == activeUrl }?.liveUrl ?: activeUrl
                    val urlExpired = SignedUrl.isExpired(effectiveUrl)
                    if (urlExpired) {
                        Logger.e("AudioEngine", "Stream URL expired; re-resolving before seek to $seek ms")
                    }

                    var seekOk = false
                    var seekFrame: Frame? = null
                    var seekHlsOffsetMs = 0L
                    val previousGrabber = grabber
                    if (!urlExpired) try {
                        if (isHls) {
                            grabber?.releaseUnlockedQuietly()
                            grabber = null

                            grabber = createGrabber(workerId, activeUrl, headers, seek)
                            val originMs = hlsAdapter?.takeIf { it.playlistUrl == activeUrl }?.segmentStartTimeMs(seek) ?: 0L
                            grabber.startUnlocked()
                            seekFrame = try { grabber.grabSamples() } catch (_: Exception) { null }
                            seekOk = seekFrame != null
                            if (seekOk) {
                                seekHlsOffsetMs = resolveHlsTimestampOffsetMs(true, originMs, grabber.timestamp)
                            }
                        } else if (synchronized(this) { progressiveStreamBacked }) {
                            grabber?.releaseUnlockedQuietly()
                            grabber = null

                            val seekGrabber = createGrabber(workerId, activeUrl, headers, seek.coerceAtLeast(1L))
                            grabber = seekGrabber
                            seekGrabber.startUnlocked()
                            if (targetTimestamp > 0L) {
                                seekGrabber.timestamp = targetTimestamp
                            }
                            seekFrame = seekGrabber.grabSamples()
                            seekOk = seekFrame != null
                            seekHlsOffsetMs = 0L
                        } else {
                            grabber?.timestamp = targetTimestamp
                            seekFrame = grabber?.grabSamples()
                            seekOk = seekFrame != null
                            seekHlsOffsetMs = 0L
                        }
                    } catch (e: Exception) {
                        Logger.e("AudioEngine", "Seek error - ${e.message}")
                    }

                    if (!isCurrentSeek()) continue
                    var reachedEnd = !seekOk && durationMs > 0L && seek >= durationMs - 1500L

                    if (!seekOk && !reachedEnd) {
                        val recovered = recoverStream(
                            workerId,
                            grabber,
                            activeUrl,
                            headers,
                            seek,
                            maxAttempts = if (request.warmUp) WARM_UP_RECOVERY_ATTEMPTS else Int.MAX_VALUE,
                            shouldRecover = ::isCurrentSeek,
                        )
                        grabber = recovered.grabber
                        recovered.url?.let { activeUrl = it }
                        seekHlsOffsetMs = recovered.hlsTimestampOffsetMs
                        if (!isCurrentSeek()) continue
                        if (grabber != null) {
                            seekFrame = try { grabber.grabSamples() } catch (_: Exception) { null }
                            seekOk = seekFrame != null
                        } else {
                            reachedEnd = durationMs > 0L && seek >= durationMs - 3000L
                        }
                    }

                    if (reachedEnd) {
                        hlsTimestampOffsetMs = seekHlsOffsetMs
                        decodedPositionMs = durationMs
                        if (!seekRequest.compareAndSet(request, null)) continue
                        Logger.e("AudioEngine", "Seek reached end of stream at $seek ms (duration=$durationMs ms). Ending track.")
                        drainStretcher(outBuf, localOutput)
                        if (seekRequest.get() != null || stopFlag || activeWorkerId != workerId) continue
                        setStateAsync(State.ENDED, workerId)
                        break
                    }

                    if (seekOk && grabber != null) {
                        var f = seekFrame
                        var droppedCount = 0
                        var lastTs = Long.MIN_VALUE
                        while (f != null && isCurrentSeek()) {
                            val ts = grabber.timestamp + seekHlsOffsetMs * 1000L
                            // Accept frame if timestamp is within ~1 audio frame (25ms) of target or past it,
                            // or if timestamps stop advancing (e.g. malformed stream without PTS)
                            if (ts >= targetTimestamp - 25_000L || (lastTs != Long.MIN_VALUE && ts <= lastTs)) {
                                accepted = f
                                break
                            }
                            lastTs = ts
                            f = try {
                                grabber.grabSamples()
                            } catch (_: Exception) {
                                null
                            }
                            droppedCount++
                            // 1500 frames corresponds to ~35-40s of audio, ensuring we safely prune
                            // even large HLS segments while preventing infinite loop on broken streams
                            if (droppedCount > 1500) {
                                accepted = f
                                break
                            }
                        }
                    }

                    if (!isCurrentSeek()) continue
                    if (seekOk && grabber != null && grabber !== previousGrabber) publishOpenFormat(grabber)
                    hlsTimestampOffsetMs = seekHlsOffsetMs
                    decodedPositionMs = seek
                    aiDetection.notifySeek(seek)
                    seekVocalProcessors(seek)
                    if (stretcherState.isInitialized()) stretcher.flush()
                    if (limiterState.isInitialized()) limiter.flush()
                    initializedDsp.get()?.forEach { it.flush() }
                    liveBeat.onFlush(seek.toDouble())
                    localOutput?.flush()
                    outputGain.reset()
                    if (!landing.commit(accepted) { seekRequest.compareAndSet(request, null) }) continue

                    if (request.warmUp && paused) {
                        // The pause clock measures how long it has been since the stream was known
                        // good, which is what play() reads to decide whether to reconnect. A
                        // successful warm-up makes that "just now"; a failed one leaves it alone so
                        // resuming still reconnects.
                        if (seekOk) pausedTimestamp = System.currentTimeMillis()
                    }
                }

                if (localOutput == null && endingWorker != null) {
                    awaitTail(endingWorker, workerId)
                    if (stopFlag || activeWorkerId != workerId) break
                    localOutput = openOutput()
                    output = localOutput
                }

                if (paused) {
                    // A line left running with nothing written to it underruns, and on some Windows drivers
                    // an underrun replays the last bit of the buffer: a short fragment of the song every few
                    // seconds for as long as it stayed paused (issue #66). Stopped, it holds still, and the
                    // buffer is picked up where it stopped when playback resumes.
                    localOutput?.setPaused(true)
                    Thread.sleep(20)
                    continue
                }
                localOutput?.setPaused(false)

                var frame: Frame? = null
                var readError = false
                try {
                    frame = landing.next { grabber?.grabSamples() }
                } catch (e: Exception) {
                    Logger.e("AudioEngine", "Read error from grabber: ${e.message}")
                    readError = true
                    frame = null
                }
                if (seekRequest.get() != null) continue

                if (frame == null) {
                    if (!stopFlag && activeWorkerId == workerId) {
                        val isNearEnd = decodedAudio && (
                            (durationMs > 0L && positionMs >= durationMs - 3000L) ||
                                (!readError && durationMs <= 0L)
                            )
                        val isLocalFile = !SignedUrl.isNetworkUrl(activeUrl) && !activeUrl.contains(".m3u8")
                        // Opening a file again does not make it longer: what it holds is all there is, unlike a stream.
                        val fileEnded = isLocalFile && decodedAudio && !readError
                        if (fileEnded && !isNearEnd && com.alananasss.kittytune.data.AudioFileCheck
                                .endedTooEarly(positionMs, durationMs, expectedDurationMs)
                        ) {
                            throw java.io.IOException("The audio file stops at $positionMs ms of $durationMs ms")
                        }
                        if (isLocalFile && !decodedAudio && (durationMs <= 0L || positionMs < durationMs - 3000L)) {
                            throw java.io.IOException("The audio file holds nothing that can be played")
                        }
                        if (isLocalFile && readError) {
                            if (localReadErrorMs >= 0L && positionMs <= localReadErrorMs + 1_000L) {
                                throw java.io.IOException("The audio file cannot be read past $positionMs ms")
                            }
                            localReadErrorMs = positionMs
                        }
                        if (isNearEnd || fileEnded) {
                            drainStretcher(outBuf, localOutput)
                            setStateAsync(State.ENDED, workerId)
                            break
                        } else {
                            Logger.e(
                                "AudioEngine",
                                "Premature EOF/error at $positionMs ms (duration=$durationMs ms). Recovering stream..."
                            )
                            val recovered = recoverStream(
                                workerId,
                                grabber, activeUrl, headers, decodedPositionMs,
                                maxAttempts = INITIAL_OPEN_ATTEMPTS,
                                shouldRecover = { seekRequest.get() == null && activeWorkerId == workerId },
                            )
                            val opened = recovered.grabber
                            grabber = opened
                            recovered.url?.let { activeUrl = it }
                            hlsTimestampOffsetMs = recovered.hlsTimestampOffsetMs
                            if (seekRequest.get() != null || stopFlag || activeWorkerId != workerId) continue
                            if (opened == null) {
                                throw java.io.IOException("Audio stream ended before the track finished at $positionMs ms")
                            }
                            publishOpenFormat(opened)
                            decodedAudio = true
                            Logger.e("AudioEngine", "Stream recovery succeeded at $positionMs ms")
                            continue
                        }
                    } else {
                        break
                    }
                }

                val fragmentBitrate = awaitingFragmentBitrate?.fragmentBitrateBps ?: 0L
                if (fragmentBitrate > 0L) {
                    awaitingFragmentBitrate = null
                    grabber?.let { publishSourceFormat(workerId, SourceAudioFormat.of(it, fragmentBitrate)) }
                }

                val samples = frame.samples ?: continue
                decodedAudio = true
                pushFrame(samples, frame.audioChannels)
                drainStretcher(outBuf, localOutput)

                if (seekRequest.get() == null) {
                    val rawPos = ((grabber?.timestamp ?: 0L) / 1000L) + hlsTimestampOffsetMs
                    val framePosition = if (durationMs > 0L) rawPos.coerceIn(0L, durationMs) else rawPos.coerceAtLeast(0L)
                    // A decoder can land just before the seek target. Only an explicit seek resets the position.
                    decodedPositionMs = maxOf(decodedPositionMs, framePosition)
                }
            }
        } catch (t: Throwable) {
            if (!stopFlag && activeWorkerId == workerId) {
                setStateAsync(State.IDLE, workerId)
                scope.launch(Dispatchers.Main) {
                    if (!stopFlag && activeWorkerId == workerId) onError?.invoke(t)
                }
            }
        } finally {
            grabber?.releaseUnlockedQuietly()
            closeOutput(localOutput, drain = !stopFlag)
        }
    }

    private var interleaveBuffer = ShortArray(0)
    private var decodeBuffer = FloatArray(0)

    /**
     * Decodes one frame into the 16-bit effect chain: de-interleaves to float, limits the
     * peaks, then quantises. The limiter has to run while we are still in float — once the
     * samples are Shorts the overshoot has already been flat-topped.
     */
    private fun pushFrame(buffers: Array<java.nio.Buffer>, frameChannels: Int) {
        val n = decodeToFloat(buffers, frameChannels)
        if (n <= 0) return

        // Keep the ceiling and downstream effects on the same settings for the whole PCM block.
        val processors = configuredProcessors()
        limiter.process(decodeBuffer, n)

        if (interleaveBuffer.size < n) interleaveBuffer = ShortArray(n)
        for (i in 0 until n) {
            interleaveBuffer[i] = (decodeBuffer[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
        pushThroughDsp(interleaveBuffer, n, processors)
    }

    /**
     * Normalises whatever sample format the grabber handed us into interleaved floats in
     * [-1, 1] in [decodeBuffer]. Returns the number of samples written.
     */
    private fun decodeToFloat(buffers: Array<java.nio.Buffer>, frameChannels: Int): Int {
        if (buffers.isEmpty()) return 0
        val first = buffers[0]
        val planar = buffers.size == frameChannels && frameChannels > 1
        val len = first.remaining()
        val required = if (planar) len * frameChannels else len
        if (required <= 0) return 0
        if (decodeBuffer.size < required) decodeBuffer = FloatArray(required)

        if (!planar && first is java.nio.FloatBuffer) {
            // The case that actually happens: SampleMode.FLOAT hands back packed floats,
            // already in [-1, 1], so take the block wholesale and leave the grabber's
            // buffer position where we found it.
            val pos = first.position()
            first.get(decodeBuffer, 0, len)
            first.position(pos)
            return required
        }

        if (planar) {
            for (ch in 0 until frameChannels) {
                val b = buffers[ch]
                val bPos = b.position()
                for (i in 0 until len) {
                    decodeBuffer[i * frameChannels + ch] = sampleAt(b, bPos + i)
                }
            }
        } else {
            val pos = first.position()
            for (i in 0 until len) {
                decodeBuffer[i] = sampleAt(first, pos + i)
            }
        }
        return required
    }

    /** Reads one sample from [buffer] at [index], scaled to [-1, 1]. */
    private fun sampleAt(buffer: java.nio.Buffer, index: Int): Float = when (buffer) {
        is java.nio.FloatBuffer -> buffer.get(index)
        is ShortBuffer -> buffer.get(index) / 32768f
        is java.nio.IntBuffer -> buffer.get(index) / 2147483648f
        is java.nio.DoubleBuffer -> buffer.get(index).toFloat()
        // javacv only hands back a plain ByteBuffer for unsigned 8-bit samples.
        is ByteBuffer -> ((buffer.get(index).toInt() and 0xFF) - 128) / 128f
        else -> 0f
    }

    private var dspInputBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.LITTLE_ENDIAN)
    private var processedBuffer = ShortArray(0)

    private fun configuredProcessors(): List<AudioProcessor> {
        if (released) throw InterruptedException("Audio engine released")
        val processors = chain
        val settings = dspSettings.get()
        val previous = appliedDspSettings
        if (settings !== previous) {
            if (settings.effects !== previous?.effects) applyEffectsNow(settings.effects)
            if (settings.equalizer !== previous?.equalizer) settings.equalizer?.let(::applyEqualizerNow)
            if (settings.speed != previous?.speed || settings.pitch != previous?.pitch) {
                stretcher.setParameters(settings.speed, settings.pitch)
            }
            appliedDspSettings = settings
        }
        return processors
    }

    private fun pushThroughDsp(pcm: ShortArray, length: Int, processors: List<AudioProcessor>) {
        if (released) throw InterruptedException("Audio engine released")
        val requiredBytes = length * 2
        var buf = if (dspInputBuffer.capacity() < requiredBytes) {
            dspInputBuffer = ByteBuffer.allocateDirect(requiredBytes).order(ByteOrder.LITTLE_ENDIAN)
            dspInputBuffer
        } else {
            dspInputBuffer.clear()
            dspInputBuffer
        }
        buf.asShortBuffer().put(pcm, 0, length)
        buf.position(0)
        buf.limit(requiredBytes)

        for (p in processors) {
            p.queueInput(buf)
            buf = p.getOutput()
        }

        val requiredShorts = buf.remaining() / 2
        if (processedBuffer.size < requiredShorts) {
            processedBuffer = ShortArray(requiredShorts)
        }
        val sb = buf.asShortBuffer()
        val pos = sb.position()
        for (i in 0 until requiredShorts) {
            processedBuffer[i] = sb.get(pos + i)
        }
        stretcher.queue(processedBuffer, requiredShorts)
    }

    private fun drainStretcher(outBuf: ShortArray, localOutput: BufferedAudioOutput?) {
        if (!stretcherState.isInitialized()) return
        while (stretcher.available() >= outputChannels) {
            val n = stretcher.drain(outBuf, outBuf.size)
            if (n <= 0) break
            writeToOutput(outBuf, n, localOutput)
        }
    }

    /**
     * Decodes [url] from the start through the very chain [pushFrame] feeds while playing (limiter, every
     * effect, the equalizer, then the time stretcher for speed and pitch) and hands the result to [sink] as
     * interleaved 16-bit stereo at [outputRateHz], as fast as the CPU allows. Nothing reaches a speaker.
     *
     * Meant for an [isolated] engine of its own, configured with [applyEffects]/[applyEqualizer] first: the
     * playing one keeps its state. [onProgress] gets 0..1 of the source read. Throws
     * [kotlinx.coroutines.CancellationException] once [isCancelled] says so.
     */
    fun renderOffline(
        url: String,
        headers: Map<String, String>,
        trackId: Long?,
        sink: (samples: ShortArray, count: Int) -> Unit,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
        localStemSource: Boolean = false,
    ) {
        check(isolated) { "render on an isolated engine, never on the one that plays" }
        synchronized(effectStateLock) {
            vocalTrackId = trackId
            stemCacheKey = StemCacheKey.forSource(trackId, url, localStemSource)
            if (effectNodes.isInitialized()) {
                vocalRemover.setTrack(trackId)
                stemMixer.setStemKey(stemCacheKey)
                vocalBoost.setTrack(trackId)
            }
            seekVocalProcessors(0L)
        }
        val grabber = FFmpegFrameGrabber(url).apply {
            if (headers.isNotEmpty()) {
                setOption("headers", headers.entries.joinToString("\r\n") { "${it.key}: ${it.value}" } + "\r\n")
            }
            if (url.startsWith("http://") || url.startsWith("https://")) {
                setOption("reconnect", "1")
                setOption("reconnect_streamed", "1")
                setOption("reconnect_on_network_error", "1")
                setOption("rw_timeout", "15000000")
            }
            sampleRate = outputSampleRate
            audioChannels = outputChannels
            sampleMode = FrameGrabber.SampleMode.FLOAT
        }
        val out = ShortArray(16_384)
        val emit = {
            while (stretcher.available() >= outputChannels) {
                val n = stretcher.drain(out, out.size)
                if (n <= 0) break
                sink(out, n)
            }
        }
        try {
            grabber.startUnlocked()
            val total = grabber.lengthInTime.coerceAtLeast(0L)
            var lastReported = -1f
            while (true) {
                if (isCancelled()) throw kotlinx.coroutines.CancellationException("export cancelled")
                val frame = grabber.grabSamples() ?: break
                val samples = frame.samples ?: continue
                pushFrame(samples, frame.audioChannels)
                emit()
                if (total > 0) {
                    val fraction = (grabber.timestamp.toFloat() / total).coerceIn(0f, 1f)
                    if (fraction - lastReported >= 0.005f) {
                        lastReported = fraction
                        onProgress(fraction)
                    }
                }
            }
            if (stretcherState.isInitialized()) emit()
            onProgress(1f)
        } finally {
            grabber.releaseUnlockedQuietly()
        }
    }

    private fun writeToOutput(samples: ShortArray, count: Int, localOutput: BufferedAudioOutput?) {
        val out = localOutput ?: output ?: return
        out.write(samples, count) { stopFlag || seekRequest.get() != null }
    }

    private fun openOutput(): BufferedAudioOutput {
        val fmt = JavaAudioFormat(
            outputSampleRate.toFloat(), 16, outputChannels, true, false,
        )
        // Leave MASTER_GAIN untouched at its 0 dB default: OpenJDK's DirectAudioDevice.nWrite
        // corrupts audio for gains in (0.99, 1.01) \ {1.0} when GetByteArrayElements pins without
        // copying (GraalVM Native Image). Volume and track trim are applied in [outputGain] inside
        // [BufferedAudioOutput] right before the ~186 ms hardware buffer (flushed on mute/unmute so
        // those stay instant), while its ~400 ms pre-gain ring buffer is the CDN jitter cushion (#17).
        outputGain.reset()
        val line = openPlaybackLine(fmt, BufferedAudioOutput.HARDWARE_BUFFER_FRAMES * outputChannels * 2)
        val created = BufferedAudioOutput(
            line = line,
            channels = outputChannels,
            outputGain = outputGain,
            gainProvider = { OutputGainStage.linearGainFor(volume, trackGainDb) },
            ringFrames = outputSampleRate * BufferedAudioOutput.RING_MS / 1000,
        )
        if (paused) created.setPaused(true)
        return created
    }

    private fun closeOutput(localOutput: BufferedAudioOutput?, drain: Boolean = true) {
        if (localOutput == null) return
        try {
            localOutput.close(drain = drain)
        } catch (_: Exception) {
        }
        if (output === localOutput) {
            output = null
        }
    }

    /**
     * Stops a line at once and closes it off the calling thread. [stop] runs on the UI thread when a track is
     * tapped, and closing a Windows DirectSound line (`DirectAudioDevice.nClose`) can take a second or more: the
     * whole app froze for that long on every tap. Flushing and stopping is what silences it, and is quick; the
     * worker opens a fresh line for the next track, so nothing waits for the old one to close.
     */
    private fun silenceAndCloseLater(localOutput: BufferedAudioOutput?) {
        if (localOutput == null) return
        if (output === localOutput) output = null
        localOutput.silenceAndCloseAsync(lineCloser)
    }

    /** One thread, so lines close one after another rather than piling up threads on a burst of taps. */
    private val lineCloser = AudioLineCloser()

    @Synchronized
    private fun stopInternal() {
        warmUpJob?.cancel()
        warmUpJob = null
        stopFlag = true
        activeWorkerId++
        paused = true
        val currentWorker = worker
        if (currentWorker != null && Thread.currentThread() != currentWorker) {
            try {
                currentWorker.join(50)
            } catch (_: InterruptedException) {
            }
            // 50 ms is not long enough for a worker blocked in a network read, and dropping the
            // reference here is what let them pile up: each one keeps its FFmpeg grabber and every
            // buffer behind it alive, invisible and unwaitable. Remembered instead, so the next
            // decode loop can wait for its predecessors before opening another (issue #33).
            if (currentWorker.isAlive) windingDown.add(currentWorker)
        }
        worker = null
        reapFinishedWorkers()
        silenceAndCloseLater(output)
        outputGain.reset()
        if (stretcherState.isInitialized()) stretcher.flush()
        if (limiterState.isInitialized()) limiter.flush()
        initializedDsp.get()?.forEach { it.flush() }
        setPlaying(false)
    }

    private fun setState(s: State) {
        state = s
        onStateChanged?.invoke(s)
    }

    private fun setStateAsync(s: State, workerId: Long) {
        if (stopFlag || activeWorkerId != workerId) return
        state = s
        scope.launch(Dispatchers.Main) {
            if (stopFlag || activeWorkerId != workerId) return@launch
            onStateChanged?.invoke(s)
            if (s == State.ENDED) {
                onCompletion?.invoke()
            }
        }
    }

    private fun setPlaying(p: Boolean) {
        if (isPlaying != p) {
            isPlaying = p
            onPlayingChanged?.invoke(p)
        }
    }

    private fun shortsToBytes(shorts: ShortArray): ByteArray {
        val out = ByteArray(shorts.size * 2)
        var bi = 0
        for (s in shorts) {
            val v = s.toInt()
            out[bi++] = (v and 0xFF).toByte()
            out[bi++] = ((v shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun bytesToShorts(bytes: ByteArray): ShortArray {
        val out = ShortArray(bytes.size / 2)
        var bi = 0
        for (i in out.indices) {
            val lo = bytes[bi++].toInt() and 0xFF
            val hi = bytes[bi++].toInt()
            out[i] = ((hi shl 8) or lo).toShort()
        }
        return out
    }
}
