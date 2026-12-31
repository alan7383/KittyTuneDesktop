package com.alananasss.kittytune.data.sync

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.NamedPrefs
import com.google.gson.Gson
import java.io.File
import java.util.UUID

/**
 * The device's own append-only log, on disk (issue #33).
 *
 * Each line can be recovered independently. Keep older lines so a newly paired device can still
 * receive them and a missing statistics table can be rebuilt from the journal.
 */
object SyncLog {

    private val gson = Gson()
    private val file: File by lazy { File(AppDirs.dataDir, "sync_log.jsonl") }
    private val prefs by lazy { NamedPrefs("sync_state") }

    private val sequenceFloor by lazy { SyncSequenceFloor(File(file.parentFile, file.name + ".sequence")) }
    private val journal by lazy { SyncJournal(file, gson) }
    private var receivedMarks = emptyMap<String, Long>()
    private var loaded = false

    /**
     * This install's identity, generated once.
     *
     * Not derived from the hostname or the MAC address: both change, and an identity that changes
     * makes every past event look like it came from a device we have never met.
     */
    @Volatile private var cachedDeviceId: String? = null

    @get:Synchronized
    val deviceId: String
        get() {
            cachedDeviceId?.let { return it }
            val resolved = sessionFile.read()?.deviceId ?: prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
                ?: UUID.randomUUID().toString().also { prefs.putString(KEY_DEVICE_ID, it) }
            cachedDeviceId = resolved
            return resolved
        }

    /** A name for the pairing screen, so two devices are told apart by something readable. */
    var deviceName: String
        get() = prefs.getString(KEY_DEVICE_NAME, null)?.takeIf { it.isNotBlank() }
            ?: defaultDeviceName()
        set(value) = prefs.putString(KEY_DEVICE_NAME, value.trim().take(64))

    @Volatile private var pauseRequested = false
    private val sessionFile by lazy { SyncSessionFile(File(file.parentFile, file.name + ".session")) }
    val sessionPaused: Boolean get() = pauseRequested || (sessionFile.read()?.paused ?: prefs.getBoolean("session_paused", false))

    /** Whether [endAccountSession] ran to its end since the app started, and so has nothing left to finish. */
    private var sessionEnded = false

    @Synchronized fun endAccountSession() {
        pauseRequested = true
        sessionEnded = false
        SyncLikes.discardPendingLikes()
        SyncScheduler.stop()
        SyncService.stop()
        SyncService.regeneratePairingSecret()
        sessionFile.write(SyncSessionState(deviceId, true))
        prefs.putBoolean("session_paused", true)
        SyncScheduler.stop()
        SyncService.stop()
        SyncPeers.forgetAll()
        archiveSyncJournal(file)
        // The archive remains available; reset only the live journal's in-memory index.
        journal.clear()
        java.nio.file.Files.deleteIfExists(File(file.parentFile, file.name + ".sequence").toPath())
        sequenceFloor.reset()
        receivedMarks = emptyMap()
        val nextDeviceId = UUID.randomUUID().toString()
        cachedDeviceId = nextDeviceId
        prefs.putString(KEY_DEVICE_ID, nextDeviceId)
        prefs.remove(KEY_MARKS)
        prefs.remove("cleared_local_seq")
        prefs.remove(KEY_SUSPENDED_ACCOUNT)
        prefs.all().keys
            .filter { it.startsWith(PEER_MARKS_PREFIX) || it.startsWith(PEER_RANGES_PREFIX) }
            .forEach { prefs.remove(it) }
        sessionFile.write(SyncSessionState(nextDeviceId, true))
        loaded = true
        sessionEnded = true
    }

    /**
     * The session of [account] ended by itself. Nothing is exchanged while nobody is signed in, but the devices, the
     * log and the pairing secret stay for [resumeAccountSession]: nobody asked to lose them (issue #223).
     */
    @Synchronized fun suspendAccountSession(account: Long) {
        if (account == 0L) return endAccountSession()
        if (sessionPaused) return
        pauseRequested = true
        sessionEnded = false
        SyncLikes.discardPendingLikes()
        prefs.putString(KEY_SUSPENDED_ACCOUNT, account.toString())
        prefs.putBoolean("session_paused", true)
        sessionFile.write(SyncSessionState(deviceId, true))
        SyncScheduler.stop()
        SyncService.stop()
    }

    /** [account] just signed in: its suspended session goes on, and another account's is ended for good. */
    @Synchronized fun resumeAccountSession(account: Long) {
        val suspended = prefs.getString(KEY_SUSPENDED_ACCOUNT, null)?.toLongOrNull() ?: return
        if (account == 0L) return
        if (account != suspended) return endAccountSession()
        prefs.remove(KEY_SUSPENDED_ACCOUNT)
        prefs.putBoolean("session_paused", false)
        sessionFile.write(SyncSessionState(deviceId, false))
        pauseRequested = false
        if (SyncPeers.isEmpty()) return
        SyncScheduler.start()
        if (SyncService.isListenerEnabled) SyncService.start()
    }

    /**
     * Finishes an interrupted logout before a pairing code is shown. Doing it once the other device calls would
     * close the connection it waits on, and replace the secret and the device id its code was made of.
     */
    @Synchronized fun prepareForPairing() {
        if (sessionPaused && !sessionEnded) endAccountSession()
    }

    @Synchronized fun beginPairedSession() {
        if (!sessionPaused) return
        // Retry an interrupted logout before allowing explicit pairing to send anything.
        prepareForPairing()
        prefs.putBoolean("session_paused", false)
        sessionFile.write(SyncSessionState(deviceId, false))
        pauseRequested = false
    }

    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_SUSPENDED_ACCOUNT = "suspended_account"
    private const val KEY_DEVICE_NAME = "device_name"
    private const val KEY_MARKS = "marks"

    @Synchronized
    private fun ensureLoaded() {
        if (loaded) return
        val maxSeqByDevice = journal.maxSequences()
        // Ask the peer again for any acknowledged tail missing from the copy on disk.
        receivedMarks = readMarks(KEY_MARKS)
            .mapValues { (origin, mark) -> minOf(mark, maxSeqByDevice[origin] ?: 0L) }
            .filterValues { it > 0L }
        loaded = true
    }

    /** Everything the log holds, as a detached snapshot. */
    @Synchronized
    fun all(): List<SyncEvent> {
        ensureLoaded()
        return journal.all()
    }

    @Synchronized
    fun size(): Int {
        ensureLoaded()
        return journal.size()
    }

    @Synchronized
    fun ofKind(kind: String): List<SyncEvent> {
        ensureLoaded()
        return journal.ofKind(kind)
    }

    @Synchronized
    internal fun ofKindExcept(kind: String, known: Set<String>): List<SyncEvent> {
        ensureLoaded()
        return journal.ofKindExcept(kind, known)
    }

    @Synchronized
    internal fun likes(): List<Pair<String, LikeHeader>> {
        ensureLoaded()
        return journal.likes()
    }

    @Synchronized
    internal fun likesWithTrack(trackIds: Set<Long>): List<SyncEvent> {
        ensureLoaded()
        return journal.likesWithTrack(trackIds)
    }

    @Synchronized
    fun countKinds(kinds: Set<String>): Int {
        ensureLoaded()
        return journal.countKinds(kinds)
    }

    @Synchronized
    fun eventsToSend(marks: Map<String, Long>, peerDeviceId: String, ranges: Map<String, List<SyncSeqRange>> = emptyMap()): List<SyncEvent> {
        ensureLoaded()
        // Filter before paging: a page of held-back likes must not crowd out listening history.
        return journal.eventsToSend(marks, peerDeviceId, peerRanges = ranges,
            includeFavorites = com.alananasss.kittytune.data.local.PlayerPreferences().getSyncLikesEnabled(),
            includePlaylists = com.alananasss.kittytune.data.local.PlayerPreferences().getSyncPlaylistsEnabled())
    }

    /**
     * Records something that happened here.
     *
     * The sequence number comes from the RAM index, which is built from the file itself — so a log
     * restored from a backup still cannot hand out a number that is already in use, exactly as when
     * the whole log was resident.
     *
     * @return the event as written, with the sequence number it was given.
     */
    @Synchronized
    fun append(kind: String, payload: Any, timestampMs: Long = System.currentTimeMillis()): SyncEvent {
        check(!sessionPaused) { "Sync is paused until explicit pairing" }
        ensureLoaded()
        val event = SyncEvent(
            deviceId = deviceId,
            seq = nextSyncSequence(journal.maxSequence(deviceId), sequenceFloor.read()),
            timestampMs = timestampMs,
            kind = kind,
            payload = gson.toJson(payload),
        )
        write(listOf(event))
        return event
    }

    data class BatchItem(val kind: String, val payload: Any, val timestampMs: Long = System.currentTimeMillis())

    @Synchronized
    fun appendBatch(items: List<BatchItem>): List<SyncEvent> {
        // Removed while signed out by SoundCloud: said once the account is back, or the song would come back too.
        check(!sessionPaused || items.all { it.kind == SyncKinds.PLAYLIST } && prefs.getString(KEY_SUSPENDED_ACCOUNT, null) != null) { "Sync is paused until explicit pairing" }
        if (items.isEmpty()) return emptyList()
        ensureLoaded()
        var currentSeq = nextSyncSequence(journal.maxSequence(deviceId), sequenceFloor.read())
        val created = ArrayList<SyncEvent>(items.size)
        for (item in items) {
            created.add(
                SyncEvent(
                    deviceId = deviceId,
                    seq = currentSeq++,
                    timestampMs = item.timestampMs,
                    kind = item.kind,
                    payload = gson.toJson(item.payload),
                )
            )
        }
        write(created)
        return created
    }

    /**
     * Records events that came from a peer. Already-known ones are skipped, so calling this twice
     * with the same batch is not the same as playing it twice.
     *
     * @return exactly the events that were new, for whoever has to apply them.
     */
    @Synchronized
    fun merge(incoming: List<SyncEvent>): List<SyncEvent> {
        ensureLoaded()
        val candidates = SyncMerge.selectNew(incoming, receivedMarks, deviceId)
        val fresh = candidates.filterNot { journal.contains(it.id) }
        if (fresh.isNotEmpty()) write(fresh)
        val next = SyncMerge.advance(receivedMarks, candidates)
        if (next != receivedMarks) {
            prefs.putString(KEY_MARKS, gson.toJson(next))
            receivedMarks = next
        }
        return fresh
    }

    private fun write(batch: List<SyncEvent>) {
        try {
            journal.append(batch)
        } catch (failure: Exception) {
            // If rollback failed, re-read the durable journal before assigning another sequence.
            loaded = false
            throw failure
        }
    }

    /** How far we have got with each device we have heard from. */
    @Synchronized
    fun marks(): Map<String, Long> {
        ensureLoaded()
        return receivedMarks
    }

    /**
     * What a peer last told us it holds, so the next exchange sends only what is new.
     *
     * Empty for a device we have never talked to, which means "send everything" — correct, because
     * the peer drops what it already has. It only costs bandwidth on the very first exchange.
     */
    @Synchronized
    fun peerMarks(peerDeviceId: String): Map<String, Long> = readMarks(keyPeerMarks(peerDeviceId))

    private fun readMarks(key: String): Map<String, Long> {
        val raw = prefs.getString(key, null) ?: return emptyMap()
        return runCatching {
            @Suppress("UNCHECKED_CAST")
            (gson.fromJson(raw, Map::class.java) as Map<String, Double>)
                .mapValues { it.value.toLong() }
        }.getOrDefault(emptyMap())
    }

    @Synchronized
    fun setPeerMarks(peerDeviceId: String, marks: Map<String, Long>) {
        if (peerDeviceId.isBlank()) return
        prefs.putString(keyPeerMarks(peerDeviceId), gson.toJson(marks))
    }

    @Synchronized fun ranges(): Map<String, List<SyncSeqRange>> { ensureLoaded(); return journal.ranges() }

    @Synchronized
    fun peerRanges(id: String): Map<String, List<SyncSeqRange>> {
        val raw = prefs.getString("$PEER_RANGES_PREFIX$id", null) ?: return emptyMap()
        val type = object : com.google.gson.reflect.TypeToken<Map<String, List<SyncSeqRange>>>() {}.type
        return runCatching { gson.fromJson<Map<String, List<SyncSeqRange>>>(raw, type) }.getOrNull().orEmpty()
    }

    @Synchronized
    fun setPeerRanges(id: String, ranges: Map<String, List<SyncSeqRange>>?) {
        if (id.isBlank()) return
        prefs.putString("$PEER_RANGES_PREFIX$id", gson.toJson(ranges.orEmpty()))
    }

    private fun keyPeerMarks(peerDeviceId: String) = "$PEER_MARKS_PREFIX$peerDeviceId"

    private const val PEER_MARKS_PREFIX = "peer_marks_"
    private const val PEER_RANGES_PREFIX = "peer_ranges_"

    @Synchronized
    internal fun clearListens() {
        ensureLoaded()
        journal.clearListens(deviceId)
    }

    /**
     * Wipes the log and everything remembered about how far each device has got. Used by "clear my
     * statistics".
     *
     * Both kinds of mark go, ours and the peers'. Clearing only ours left every peer believing we still
     * held its history, so it sent nothing on the next exchange and the cleared statistics stayed
     * cleared — while the peer's own copy was untouched and would reappear piecemeal. Zeroing both makes
     * the next exchange a fresh first one (issue #33).
     *
     * This device's own id and name survive on purpose. An id that changed here would make every event
     * recorded afterwards look like it came from a stranger, and the peers would then count the same
     * listens twice under two identities.
     */
    @Synchronized
    fun clear() {
        ensureLoaded()
        val floor = maxOf(journal.maxSequence(deviceId), sequenceFloor.read())
        sequenceFloor.save(floor)
        journal.clear()
        receivedMarks = emptyMap()
        loaded = true
        prefs.remove(KEY_MARKS)
        prefs.all().keys
            .filter { it.startsWith(PEER_MARKS_PREFIX) || it.startsWith(PEER_RANGES_PREFIX) }
            .forEach { prefs.remove(it) }
    }

    private fun defaultDeviceName(): String {
        val host = runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()
        return host?.takeIf { it.isNotBlank() } ?: "Desktop"
    }
}
