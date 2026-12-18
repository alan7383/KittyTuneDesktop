package com.alananasss.kittytune.data.yearlyplayback

import com.alananasss.kittytune.audio.AudioEngine
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.StreamResolver
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.fetchTrackByIdMobile
import com.alananasss.kittytune.ui.game.TrackHighlights
import com.alananasss.kittytune.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Isolated background snippet player for SoundCloud Wrapped stories on desktop.
 *
 * Uses an isolated [AudioEngine] so snippets never overwrite the user's main queue,
 * AI-detection state, or karaoke stems.
 */
class YearlyPlaybackAudioPlayer(
    private val scope: CoroutineScope,
    private val enabled: Boolean = true,
) {
    private var engine: AudioEngine? = null
    private var playJob: Job? = null
    private var currentTrackUrn: String? = null
    private var currentStartMs: Long = 0L
    private var pausedForStory = false
    private var isStoryPaused = false
    private var isMuted = false

    private val _currentTrackStub = MutableStateFlow<ApiYearlyTrackStub?>(null)
    val currentTrackStub: StateFlow<ApiYearlyTrackStub?> = _currentTrackStub.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private fun ensureEngine(): AudioEngine {
        engine?.let { return it }
        return AudioEngine(isolated = true).also { created ->
            created.setVolume(if (isMuted) 0f else PlayerPreferences().getSavedVolume().coerceIn(0f, 1f))
            created.onStateChanged = { state ->
                _isBuffering.value = state == AudioEngine.State.BUFFERING
            }
            created.onCompletion = {
                if (!isStoryPaused) {
                    created.seekTo(currentStartMs)
                    created.play()
                }
            }
            created.onError = { err ->
                _isBuffering.value = false
                Logger.e(TAG, "Wrapped snippet engine error: ${err.message}")
            }
            engine = created
        }
    }

    private fun pauseMainPlayerIfNeeded() {
        runCatching {
            if (MusicManager.player.isPlaying) {
                pausedForStory = true
                MusicManager.player.pause()
            }
        }
    }

    fun playTrackSnippet(trackStub: ApiYearlyTrackStub?) {
        if (!enabled) {
            _currentTrackStub.value = trackStub
            return
        }
        if (trackStub == null) return
        val urn = trackStub.urn ?: return
        if (urn == currentTrackUrn && engine?.currentUrl != null) {
            if (!isStoryPaused) engine?.play()
            return
        }

        currentTrackUrn = urn
        _currentTrackStub.value = trackStub
        playJob?.cancel()
        playJob = scope.launch {
            try {
                _isBuffering.value = true
                val trackId = trackStub.numericId
                if (trackId <= 0L) {
                    if (currentTrackUrn == urn) _isBuffering.value = false
                    return@launch
                }

                val track = withContext(Dispatchers.IO) {
                    runCatching {
                        RetrofitClient.create().fetchTrackByIdMobile(trackId)
                    }.getOrNull() ?: trackStub.toDomainTrack()
                }
                ensureActive()

                val resolved = withContext(Dispatchers.IO) {
                    StreamResolver.resolveStreamWithDrm(track)
                }
                ensureActive()
                if (resolved == null) {
                    if (currentTrackUrn == urn) _isBuffering.value = false
                    return@launch
                }

                resolved.licenseAuthToken?.takeIf { it.isNotEmpty() }?.let { token ->
                    MusicManager.putDrmToken(track.id, token)
                }

                val startMs = withContext(Dispatchers.IO) {
                    runCatching { TrackHighlights.startMs(track) }.getOrDefault(0L)
                }
                ensureActive()
                if (currentTrackUrn != urn) return@launch
                currentStartMs = startMs

                pauseMainPlayerIfNeeded()
                val deck = ensureEngine()
                deck.setVolume(if (isMuted) 0f else PlayerPreferences().getSavedVolume().coerceIn(0f, 1f))
                deck.setMediaItem(
                    url = resolved.url,
                    startPositionMs = startMs,
                    trackId = track.id,
                )
                deck.prepare()
                if (!isStoryPaused) {
                    deck.play()
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                if (currentTrackUrn == urn) {
                    _isBuffering.value = false
                }
                Logger.e(TAG, "Failed to resolve snippet for $urn: ${t.message}")
            }
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        if (!enabled) return
        engine?.setVolume(if (muted) 0f else PlayerPreferences().getSavedVolume().coerceIn(0f, 1f))
    }

    fun pause() {
        isStoryPaused = true
        if (!enabled) return
        runCatching { engine?.pause() }
    }

    fun resume() {
        isStoryPaused = false
        if (!enabled) return
        if (currentTrackUrn != null) {
            pauseMainPlayerIfNeeded()
            runCatching { engine?.play() }
        }
    }

    fun stop(restoreMainIfPaused: Boolean = false) {
        playJob?.cancel()
        playJob = null
        currentTrackUrn = null
        _currentTrackStub.value = null
        _isBuffering.value = false
        runCatching { engine?.stop() }
        if (restoreMainIfPaused && pausedForStory) {
            pausedForStory = false
            runCatching { MusicManager.player.play() }
        }
    }

    fun release(restoreMainIfPaused: Boolean = false) {
        stop(restoreMainIfPaused = restoreMainIfPaused)
        runCatching { engine?.release() }
        engine = null
    }

    companion object {
        private const val TAG = "YearlyAudioPlayer"
    }
}
