package com.alananasss.kittytune.data.sync

import com.alananasss.kittytune.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps paired devices in step without being asked (issue #33).
 *
 * Pairing happens once; after that there is nothing to press. The reason this is not simply a timer is
 * that a timer is wrong in both directions: fifteen minutes is far too long to wait to see a track you
 * just finished on your phone, and far too often to be sweeping for a device that has been out of the
 * house all day. So the work is driven by things that actually change the answer — a listen was recorded,
 * the app started, a button was pressed — with a slow heartbeat underneath as a backstop.
 *
 * Requests are debounced and coalesced: an album on shuffle records fifteen listens in forty minutes and
 * produces one exchange, not fifteen. Only one exchange runs at a time, so a heartbeat landing on top of
 * a manual sync waits rather than duplicating it.
 *
 * "Not on the same network" is the normal case, not an error — the phone is out most of the day — so it
 * is logged and forgotten rather than surfaced.
 */
object SyncScheduler {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var heartbeat: Job? = null
    private var pending: Job? = null

    /** When the current run of requests began, for the cap on how long a debounce can be pushed back. */
    private var burstStartedAtMs = 0L

    /** One exchange at a time, whoever asked for it. */
    private val gate = Mutex()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    /** When the last exchange with anything succeeded, for a screen that wants to say so. */
    private val _lastSyncAtMs = MutableStateFlow(0L)
    val lastSyncAtMs: StateFlow<Long> = _lastSyncAtMs

    /**
     * The backstop. Long, because it only has to catch what the triggers missed: a device that came back
     * onto the network without anything happening on this one.
     */
    private const val HEARTBEAT_MS = 10 * 60 * 1000L

    /**
     * A moment after launch rather than immediately: the network stack is often not up yet when the app
     * starts, and a failed first attempt would then wait a whole heartbeat.
     */
    private const val FIRST_RUN_DELAY_MS = 12_000L

    /**
     * How long a request waits for company.
     *
     * Long enough that a listen finishing mid-album does not produce its own exchange, short enough that
     * picking up the phone a minute later shows the track.
     */
    private const val DEBOUNCE_MS = 25_000L

    /**
     * How often the loop wakes to look around.
     *
     * Cheap: reading this machine's own addresses touches no network. The heartbeat is still ten minutes
     * apart; this is only how finely a change of network can be noticed.
     */
    private const val TICK_MS = 30_000L

    /** The longest a stream of requests may keep postponing the exchange it is asking for. */
    private const val MAX_DEBOUNCE_MS = 3 * 60 * 1000L

    @Synchronized
    fun start() {
        if (heartbeat != null) return
        heartbeat = scope.launch {
            if (SyncPeers.anyDialable()) {
                runCatching { syncAll("startup") }
            }
            delay(FIRST_RUN_DELAY_MS)
            var lastPassAtMs = System.currentTimeMillis()
            var lastAddress = ""
            while (isActive) {
                val address = runCatching { SyncService.localAddress() }.getOrDefault("")
                val now = System.currentTimeMillis()
                // A changed local address means this device has joined a different network, which is
                // exactly the moment the other one might be reachable again. Waiting out the rest of a
                // ten-minute heartbeat after walking in the front door is what made sync feel absent
                // rather than merely slow (issue #33).
                val movedNetwork = lastAddress.isNotEmpty() && address != lastAddress
                lastAddress = address

                if (movedNetwork || now - lastPassAtMs >= HEARTBEAT_MS) {
                    lastPassAtMs = now
                    // Skip the sync exchange while the window is hidden — the user isn't watching the
                    // library, and a 10-minute heartbeat landing while the app is in the tray wastes
                    // network probes and DB merges for nobody. A network change still triggers
                    // immediately (the user may have just walked in the door and will open the app
                    // right after) (audit Phase 4 CPU/network gain).
                    if (movedNetwork || com.alananasss.kittytune.AppBootstrap.windowVisible) {
                        runCatching { syncAll(if (movedNetwork) "network changed" else "heartbeat") }
                    }
                }
                delay(TICK_MS)
            }
        }
    }

    @Synchronized
    fun stop() {
        heartbeat?.cancel()
        heartbeat = null
        pending?.cancel()
        pending = null
    }

    /**
     * Asks for an exchange soon.
     *
     * Cheap to call from anywhere and on every listen: it collapses into one run. Does nothing at all
     * when there is no device we could call, so an install that has never paired pays nothing.
     */
    @Synchronized
    fun requestSync(reason: String) {
        if (!SyncPeers.anyDialable()) return

        val now = System.currentTimeMillis()
        // A debounce that resets on every request never fires while requests keep coming, and an album of
        // three-minute tracks produces one every three minutes for an hour. So the wait is capped: once the
        // first request of a burst is [MAX_DEBOUNCE_MS] old, later ones no longer push it back.
        val firstOfBurst = pending?.isActive != true
        if (firstOfBurst) burstStartedAtMs = now
        if (!firstOfBurst && now - burstStartedAtMs >= MAX_DEBOUNCE_MS) return

        pending?.cancel()
        pending = scope.launch {
            delay(DEBOUNCE_MS)
            runCatching { syncAll(reason) }
        }
    }

    /**
     * Immediately starts an exchange with all dialable devices without waiting for debounce.
     */
    fun triggerImmediateSync(reason: String = "immediate") {
        if (!SyncPeers.anyDialable()) return
        scope.launch {
            runCatching { syncAll(reason) }
        }
    }

    /**
     * One pass over every device we can call, now.
     *
     * @return how many exchanges succeeded, for a screen that wants to say something after a manual run.
     */
    suspend fun syncAll(reason: String = "manual"): Int = gate.withLock {
        val devices = SyncPeers.all().filter { it.canDial }
        // Signed out by SoundCloud: the devices wait for the account to be back.
        if (devices.isEmpty() || SyncLog.sessionPaused) return@withLock 0

        _isSyncing.value = true
        SyncPlaylists.capture(force = true)
        try {
            var succeeded = 0
            for (device in devices) {
                when (val result = drainOrBeCalled(device, reason)) {
                    is SyncClient.Result.Success -> {
                        succeeded++
                        _lastSyncAtMs.value = System.currentTimeMillis()
                        if (!result.calledBack) SyncHistory.add(
                            SyncRecord(
                                atMs = System.currentTimeMillis(),
                                deviceName = result.peerName,
                                isSuccess = true,
                                receivedListens = result.receivedListens,
                                receivedLikes = result.received - result.receivedListens - result.receivedPlaylists,
                                sentListens = result.sentListens,
                                sentLikes = result.sent - result.sentListens - result.sentPlaylists,
                                playlists = result.receivedPlaylists + result.sentPlaylists,
                            )
                        )
                        if (result.received > 0 || result.sent > 0) {
                            Logger.e(
                                "SyncScheduler",
                                "Synced with ${result.peerName} ($reason): " +
                                    "${result.received} in, ${result.sent} out"
                            )
                        }
                    }

                    SyncClient.Result.Unauthorized -> {
                        Logger.e("SyncScheduler", "${device.label} refused our code; it needs pairing again")
                        SyncHistory.add(SyncRecord(System.currentTimeMillis(), device.label, isSuccess = false, error = "unauthorized"))
                    }

                    is SyncClient.Result.Failed ->
                        SyncHistory.add(SyncRecord(System.currentTimeMillis(), device.label, isSuccess = false, error = result.reason))
                }
            }
            succeeded
        } finally {
            _isSyncing.value = false
            SyncPlaylists.publishSoon()
        }
    }

    /** [syncAll]'s reason when the other device asked for it, because it cannot call this one itself. */
    const val ASKED_BY_PEER = "asked by the other device"

    /**
     * [drain], and when nothing answers, asks the device over the live Connect link to call us instead: a firewall
     * that refuses our call lets that device's own out. Never in answer to such a request, or two devices that
     * cannot reach each other would keep asking.
     */
    private suspend fun drainOrBeCalled(device: KnownDevice, reason: String): SyncClient.Result {
        val before = SyncPeers.find(device.deviceId)?.lastSyncedAtMs ?: 0L
        val result = drain(device)
        if (result !is SyncClient.Result.Failed || !result.unreachable || reason == ASKED_BY_PEER) return result
        if (!ConnectManager.askToSync(device.deviceId)) return result
        SyncClient.awaitCall(device.deviceId, before, CALLED_WITHIN_MS)?.let { return it }
        // The link only looked live: ask again on the next one.
        ConnectManager.askToSyncOnceLinked(device.deviceId)
        return result
    }

    private const val CALLED_WITHIN_MS = 12_000L

    /**
     * Exchanges with one device until there is nothing left to exchange (issue #33).
     *
     * One exchange carries at most [SyncMerge.MAX_EVENTS_PER_EXCHANGE] events, which is what keeps a first
     * pairing from being a single multi-megabyte response that runs past a read timeout. But a cap without
     * a loop is worse than no cap: a year of listening would then need one exchange per heartbeat, so
     * pairing two devices with real histories would take hours to converge and look stuck the whole time.
     *
     * A full batch means "there is more", so the exchange repeats immediately. Bounded, because a peer that
     * keeps reporting a full batch without the marks advancing is misbehaving and must not spin here.
     *
     * @return the last exchange's result, with the totals accumulated across the rounds.
     */
    private suspend fun drain(device: KnownDevice): SyncClient.Result {
        var received = 0
        var sent = 0
        var receivedListens = 0
        var sentListens = 0
        var receivedPlaylists = 0
        var sentPlaylists = 0
        var last: SyncClient.Result = SyncClient.Result.Failed("not attempted")

        var rounds = 0
        while (rounds < MAX_ROUNDS && received + sent < MAX_TOTAL_EVENTS_PER_DRAIN) {
            rounds++
            // Re-read between rounds: the first one may have found the device at a new address and
            // corrected the entry, and starting the next round from the stale one would spend a connect
            // timeout rediscovering what is already known.
            val current = SyncPeers.find(device.deviceId) ?: device
            val result = SyncClient.exchangeWith(current)
            last = result
            if (result !is SyncClient.Result.Success) return result
            received += result.received
            sent += result.sent
            receivedListens += result.receivedListens
            sentListens += result.sentListens
            receivedPlaylists += result.receivedPlaylists
            sentPlaylists += result.sentPlaylists
            val more = result.receivedPageSize >= SyncMerge.MAX_EVENTS_PER_EXCHANGE ||
                result.sent >= SyncMerge.MAX_EVENTS_PER_EXCHANGE
            if (!more) {
                return SyncClient.Result.Success(result.peerName, received, sent, receivedListens, sentListens, receivedPlaylists, sentPlaylists)
            }
        }
        // Ran out of rounds or hit the event cap with the peer still reporting more. Report what was
        // actually moved rather than just the last round's share of it.
        return (last as? SyncClient.Result.Success)
            ?.let { SyncClient.Result.Success(it.peerName, received, sent, receivedListens, sentListens, receivedPlaylists, sentPlaylists) }
            ?: last
    }

    /**
     * Hard ceiling on how many events one [drain] may move in total (received + sent).
     *
     * Generous enough for even a very large first pairing to converge in a single drain instead of looking
     * stuck across several heartbeats; strict enough that a peer which keeps accepting or injecting full
     * batches costs a bounded amount rather than an evening.
     */
    private const val MAX_TOTAL_EVENTS_PER_DRAIN = 500_000

    /**
     * Hard ceiling on rounds, kept as a second, explicit guard alongside [MAX_TOTAL_EVENTS_PER_DRAIN].
     *
     * The event cap already bounds the round count — every "more" round moves at least
     * [SyncMerge.MAX_EVENTS_PER_EXCHANGE] events, so [MAX_TOTAL_EVENTS_PER_DRAIN] alone would do — but a
     * stated round limit is clearer about the intent and costs nothing.
     */
    private const val MAX_ROUNDS = 1_000
}
