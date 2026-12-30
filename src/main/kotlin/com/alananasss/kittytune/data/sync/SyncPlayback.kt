package com.alananasss.kittytune.data.sync

import com.alananasss.kittytune.core.NamedPrefs
import com.alananasss.kittytune.domain.Track
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class ConnectAiVerdict(
    @SerializedName("score") val score: Float,
    @SerializedName("isAi") val isAi: Boolean,
)

/** The last playable queue and playhead, independent of the append-only listen history. */
data class PlaybackSnapshot(
    val deviceId: String,
    val updatedAtMs: Long,
    val queue: List<Track>,
    val currentIndex: Int,
    val positionMs: Long,
    val isPlaying: Boolean,
    val shuffleEnabled: Boolean,
    val repeatMode: String,
    val volume: Float? = null,
    val isLiked: Boolean? = null,
    val isYourMixActive: Boolean? = null,
    val speed: Float? = null,
    val sleepTimerRemainingMs: Long? = null,
    val sleepTimerEndOfTrack: Boolean? = null,
    val durationMs: Long? = null,
    val aiVerdict: ConnectAiVerdict? = null,
    val pitchEnabled: Boolean? = null,
    val fixedPitch: Float? = null,
) {
    val currentTrack: Track? get() = queue.getOrNull(currentIndex)
    val playbackDurationMs: Long? get() = durationMs?.takeIf { it > 0L }
        ?: currentTrack?.effectiveFullDurationMs?.takeIf { it > 0L }
    val playbackSpeed: Float get() = speed?.takeIf { it in 0.25f..3f } ?: 1f

    fun projectedPosition(nowMs: Long): Long = positionAfter(nowMs - updatedAtMs)

    internal fun positionAfter(elapsedMs: Long): Long {
        val advance = if (isPlaying) (elapsedMs.coerceAtLeast(0L) * playbackSpeed.toDouble()).toLong() else 0L
        val start = positionMs.coerceAtLeast(0L)
        val projected = start + advance.coerceAtMost(Long.MAX_VALUE - start)
        return playbackDurationMs?.let(projected::coerceAtMost) ?: projected
    }

    /** The same state as it is at [nowMs]. A paused one stands still and keeps its time, which decides who is newest. */
    internal fun projectedTo(nowMs: Long): PlaybackSnapshot {
        val elapsed = nowMs - updatedAtMs
        if (!isPlaying || elapsed <= 0L) return this
        return copy(
            updatedAtMs = nowMs,
            positionMs = positionAfter(elapsed),
            sleepTimerRemainingMs = sleepTimerRemainingMs?.let { (it - elapsed).coerceAtLeast(0L) },
        )
    }
}

/** A last-writer-wins register. Older peers ignore the optional exchange field. */
object SyncPlayback {
    private const val KEY = "playback_snapshot"
    private const val MAX_QUEUE = 500
    private val queueWindow = ConnectQueueWindow()
    private val prefs by lazy { NamedPrefs("sync_state") }
    private val _latest = MutableStateFlow(load())
    val latest: StateFlow<PlaybackSnapshot?> = _latest
    private var localOwner = _latest.value?.deviceId == null || _latest.value?.deviceId == SyncLog.deviceId
    private var lastTransferAtMs = 0L
    var enabled: Boolean
        get() = prefs.getBoolean("playback_sync_enabled", true)
        set(value) { prefs.putBoolean("playback_sync_enabled", value); ConnectManager.setEnabled(value) }

    @Volatile private var adopting = false

    /** A deliberate local playback action takes ownership back from a peer. */
    @Synchronized fun claimLocal() { if (!adopting) localOwner = true }

    /**
     * Runs [load], which puts a peer's register into the local player, without taking it over. Loading it
     * goes through the same calls as a deliberate play, and their [claimLocal] made this device publish the
     * peer's queue again as its own with a fresh time. A copy left over from the last sync (no register is
     * exchanged while a live link is up) then beat the peer's real, older-stamped state, and the peer jumped
     * back to that track the next time it was opened. Ownership returns with the next deliberate action.
     */
    fun <T> adopt(load: () -> T): T {
        synchronized(this) { adopting = true; localOwner = false }
        try { return load() } finally { synchronized(this) { localOwner = false; adopting = false } }
    }

    @Synchronized
    fun publish(queue: List<Track>, currentIndex: Int, positionMs: Long, isPlaying: Boolean,
                shuffleEnabled: Boolean, repeatMode: String, isLiked: Boolean? = null,
                isYourMixActive: Boolean? = null, speed: Float? = null,
                sleepTimerRemainingMs: Long? = null, sleepTimerEndOfTrack: Boolean? = null): PlaybackSnapshot? {
        if (!enabled || !localOwner || queue.isEmpty() || currentIndex !in queue.indices) return null
        val window = queueWindow.capture(queue, currentIndex) ?: return null
        val selectedQueue = window.queue
        val selectedIndex = window.index
        val now = System.currentTimeMillis()
        val old = _latest.value
        val changed = old == null || old.deviceId != SyncLog.deviceId || old.currentIndex != selectedIndex ||
            old.isPlaying != isPlaying || old.shuffleEnabled != shuffleEnabled ||
            old.repeatMode != repeatMode || old.isLiked != isLiked ||
            old.isYourMixActive != isYourMixActive || old.speed != speed ||
            old.sleepTimerEndOfTrack != sleepTimerEndOfTrack ||
            (old.sleepTimerRemainingMs == null) != (sleepTimerRemainingMs == null) ||
            !ConnectQueueWindow.sameTracks(old.queue, selectedQueue)
        val seeked = old != null && kotlin.math.abs(positionMs - old.projectedPosition(now)) > 2_000L
        if (shouldKeepExistingSnapshot(changed, seeked, isPlaying, !SyncPeers.isEmpty(), now, lastTransferAtMs)) {
            return old
        }
        val snapshot = PlaybackSnapshot(
            deviceId = SyncLog.deviceId,
            updatedAtMs = maxOf(now, (_latest.value?.updatedAtMs ?: 0L) + 1L),
            queue = selectedQueue,
            currentIndex = selectedIndex,
            positionMs = positionMs.coerceAtLeast(0L),
            isPlaying = isPlaying,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            isLiked = isLiked,
            isYourMixActive = isYourMixActive,
            speed = speed,
            sleepTimerRemainingMs = sleepTimerRemainingMs,
            sleepTimerEndOfTrack = sleepTimerEndOfTrack,
        )
        if (snapshot.currentIndex !in snapshot.queue.indices) return null
        save(snapshot)
        lastTransferAtMs = now
        if ((changed || seeked) && SyncPeers.anyDialable() && !ConnectManager.hasLivePeer()) {
            SyncScheduler.requestSync("playback")
        }
        return snapshot
    }

    @Synchronized
    fun accept(snapshot: PlaybackSnapshot?) {
        if (!enabled || !isValid(snapshot)) return
        snapshot ?: return
        val current = _latest.value
        if (current == null || snapshot.updatedAtMs > current.updatedAtMs ||
            (snapshot.updatedAtMs == current.updatedAtMs && snapshot.deviceId > current.deviceId)) {
            localOwner = snapshot.deviceId == SyncLog.deviceId
            save(snapshot)
        }
    }

    fun current(): PlaybackSnapshot? = _latest.value.takeIf { enabled }

    private fun save(snapshot: PlaybackSnapshot) {
        writeSnapshotFile(ConnectWire.serializeSnapshot(snapshot))
        _latest.value = snapshot
    }

    private fun load(): PlaybackSnapshot? = runCatching {
        readSnapshotFile()?.let(ConnectWire::deserializeSnapshot)
    }.getOrNull()?.takeIf(::isValid)

    /**
     * The snapshot (a whole queue, hundreds of KB of JSON) has a file of its own. In the shared `sync_state` store
     * it stayed in RAM as a string for the life of the process, next to the parsed copy in [_latest], and every
     * small change to that store (a peer's marks, a pairing) rewrote it.
     */
    private val snapshotFile by lazy { java.io.File(com.alananasss.kittytune.core.AppDirs.dataDir, "sync_playback.json") }

    private fun writeSnapshotFile(json: String) {
        runCatching {
            val tmp = java.io.File(snapshotFile.parentFile, "sync_playback.json.tmp")
            tmp.writeText(json)
            com.alananasss.kittytune.core.AtomicFiles.replace(tmp, snapshotFile)
        }
        if (prefs.contains(KEY)) prefs.remove(KEY)
    }

    private fun readSnapshotFile(): String? {
        prefs.getString(KEY, null)?.let { legacy ->
            writeSnapshotFile(legacy)
            return legacy
        }
        return runCatching { snapshotFile.takeIf { it.exists() }?.readText() }.getOrNull()
    }

    private fun isValid(snapshot: PlaybackSnapshot?): Boolean = runCatching {
        snapshot != null && snapshot.deviceId.isNotBlank() && snapshot.queue.isNotEmpty() &&
            snapshot.queue.size <= MAX_QUEUE && snapshot.currentIndex in snapshot.queue.indices &&
            snapshot.positionMs >= 0L && snapshot.updatedAtMs > 0L
    }.getOrDefault(false)
}

/**
 * Skips republishing when nothing changed and nothing paused needs a periodic position refresh;
 * otherwise an idle paused player stamps its stale queue with a fresh timestamp on launch or after 60 s.
 */
internal fun shouldKeepExistingSnapshot(
    changed: Boolean,
    seeked: Boolean,
    isPlaying: Boolean,
    hasPeers: Boolean,
    nowMs: Long,
    lastTransferAtMs: Long,
): Boolean = !changed && !seeked && (!isPlaying || !hasPeers || nowMs - lastTransferAtMs < 60_000L)
