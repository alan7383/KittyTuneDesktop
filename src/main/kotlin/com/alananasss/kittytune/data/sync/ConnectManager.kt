package com.alananasss.kittytune.data.sync

import com.google.gson.Gson
import com.alananasss.kittytune.domain.Track
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import okhttp3.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ConnectPeerState(
    val deviceId: String, val name: String, val connected: Boolean = false,
    val transport: String = "", val snapshot: PlaybackSnapshot? = null,
    val queueVersion: String = "", val receivedAtNanos: Long = System.nanoTime(),
    val error: String = "",
) {
    val track: Track? get() = snapshot?.currentTrack
    val isPlaying: Boolean get() = connected && snapshot?.isPlaying == true

    fun offline(): ConnectPeerState = if (!connected) this else copy(connected = false,
        snapshot = snapshot?.copy(positionMs = position()), receivedAtNanos = System.nanoTime())
    fun position(): Long {
        val s = snapshot ?: return 0L
        val elapsed = if (connected) (System.nanoTime() - receivedAtNanos) / 1_000_000 else 0L
        return s.positionAfter(elapsed)
    }
}

/** One duplex socket per peer. No polling, wake locks, background service or audio forwarding. */
object ConnectManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS).pingInterval(60, TimeUnit.SECONDS).build()
    private val lanClient = client.newBuilder().connectTimeout(3, TimeUnit.SECONDS).proxy(java.net.Proxy.NO_PROXY).build()
    private val gson = Gson()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val sockets = ConcurrentHashMap<String, WebSocket>()
    private val links = ConcurrentHashMap<String, Link>()
    @Volatile private var connectionGeneration = 0L
    private val pending = ConnectPendingCommands<Link>()
    private val _peers = MutableStateFlow<Map<String, ConnectPeerState>>(emptyMap())
    val peers: StateFlow<Map<String, ConnectPeerState>> = _peers
    private val _feedback = MutableStateFlow("")
    val feedback: StateFlow<String> = _feedback
    private val _selectedDevice = MutableStateFlow<String?>(null)
    val selectedDevice: StateFlow<String?> = _selectedDevice
    private val _visible = MutableStateFlow(!ConnectPlatform.mobile)
    val visible: StateFlow<Boolean> = _visible
    private val selection = ConnectDeviceSelection()
    private val transferLock = kotlinx.coroutines.sync.Mutex()
    private val _transferring = MutableStateFlow(false)
    val transferring: StateFlow<Boolean> = _transferring
    private val _independent = MutableStateFlow(false)
    val independent: StateFlow<Boolean> = _independent
    private val _autoHeadphones = MutableStateFlow(ConnectPlatform.autoHeadphones)
    val autoHeadphones: StateFlow<Boolean> = _autoHeadphones
    private var headphonesConnected = false
    private var suppressAutomatic = false
    private var automaticJob: Job? = null
    @Volatile private var foreground = !ConnectPlatform.mobile
    @Volatile private var playing = false
    @Volatile private var enabled = true
    @Volatile private var local: PlaybackSnapshot? = null
    private var handler: (suspend (ConnectMessage) -> Unit)? = null
    private var snapshotProvider: (() -> PlaybackSnapshot?)? = null
    private val handlerReady = MutableStateFlow(false)
    private val handledCommands = LinkedHashMap<String, Boolean>()
    var relayUrl: String
        get() = ConnectPlatform.relayUrl
        set(value) {
            val url = value.trim().trimEnd('/').replaceFirst("https://", "wss://")
            require(url.isEmpty() || validRelayUrl(url)) { "Use a wss:// address (ws:// only for localhost)." }
            ConnectPlatform.relayUrl = url
            restart()
        }

    private fun validRelayUrl(url: String): Boolean = runCatching {
        val uri = java.net.URI(url)
        uri.userInfo == null && uri.query == null && uri.fragment == null && uri.host != null &&
            (uri.scheme == "wss" || uri.scheme == "ws" && uri.host in listOf("localhost", "127.0.0.1", "::1"))
    }.getOrDefault(false)

    private val _internetControl = MutableStateFlow(ConnectPlatform.internetControl == true)
    /** Connect away from home through public brokers ([ConnectCloud]). Off unless turned on. */
    val internetControl: StateFlow<Boolean> = _internetControl
    private fun internetControlOn() = _internetControl.value
    fun setInternetControl(value: Boolean) {
        ConnectPlatform.internetControl = value
        _internetControl.value = value
        if (!value) ConnectCloud.deactivate()
        restart()
    }
    /** A paired device turned it on: follow, unless this one was explicitly set either way. */
    fun importInternetControl(value: Boolean?) {
        if (value == true && ConnectPlatform.internetControl == null) setInternetControl(true)
    }
    private const val CLOUD_URL = "cloud://connect"
    /** How long one attempt waits for the peer to show up on the brokers; the wait is the retry delay. */
    private const val CLOUD_WAIT_MS = 45_000L

    fun importRelayUrl(url: String?) {
        if (!url.isNullOrBlank() && relayUrl.isBlank()) runCatching { relayUrl = url }
    }

    fun configure(provider: () -> PlaybackSnapshot?, execute: suspend (ConnectMessage) -> Unit) {
        snapshotProvider = provider
        handler = execute
        handlerReady.value = true
        local = provider()
        refresh()
    }

    private suspend fun ensureCommandHandler() {
        awaitCommandHandler(handlerReady) {
            if (!handlerReady.value) ConnectPlatform.ensureRenderer()
        }
    }

    fun setForeground(value: Boolean) {
        foreground = value; _visible.value = value; refresh()
        if (!value) { automaticJob?.cancel() } else if (headphonesConnected) scheduleHeadphoneTransfer()
    }
    @Synchronized fun networkChanged() { if (active()) restart() }
    @Synchronized fun selectDevice(id: String?) { selection.choose(id); _selectedDevice.value = selection.selectedDevice }
    /** A remote command addresses our renderer; it is not a manual choice to pin this UI locally. */
    @Synchronized fun activateLocalRenderer() { selection.activateLocalRenderer(); _selectedDevice.value = null }
    fun setEnabled(value: Boolean) {
        enabled = value; _independent.value = !value
        if (!value) { automaticJob?.cancel(); selectDevice(null); SyncPlayback.claimLocal() }
        refresh()
    }
    fun setIndependent(value: Boolean) {
        suppressAutomatic = true
        SyncPlayback.enabled = !value
        _independent.value = value
        refresh()
    }
    fun setAutoHeadphones(value: Boolean) {
        ConnectPlatform.autoHeadphones = value; _autoHeadphones.value = value
        automaticJob?.cancel(); suppressAutomatic = false; refresh()
        if (value && headphonesConnected) scheduleHeadphoneTransfer()
    }
    fun headphonesChanged(connected: Boolean) {
        if (headphonesConnected == connected) return
        headphonesConnected = connected
        automaticJob?.cancel()
        if (!connected) {
            suppressAutomatic = false
            // Only pause our renderer; never pause a PC selected by the user.
            if (ConnectPlatform.autoHeadphones && selectedDevice.value == null && playing) scope.launch {
                runCatching { executeLocal("pause") }
            }
        } else scheduleHeadphoneTransfer()
    }
    private fun scheduleHeadphoneTransfer() {
        if (!ConnectPlatform.mobile || !foreground || !enabled || !SyncPlayback.enabled ||
            !ConnectPlatform.autoHeadphones || !ConnectPlatform.canAutoTransfer() || suppressAutomatic || playing || automaticJob?.isActive == true) return
        automaticJob = scope.launch {
            val remote = withTimeoutOrNull(20_000) {
                peers.first { states -> states.values.any { it.connected && it.snapshot?.isPlaying == true && SyncPeers.find(it.deviceId)?.platform != "android" } }
            }?.values?.filter { it.connected && it.snapshot?.isPlaying == true && SyncPeers.find(it.deviceId)?.platform != "android" }
                ?.maxByOrNull { it.snapshot?.updatedAtMs ?: 0L } ?: return@launch
            if (headphonesConnected && foreground && !suppressAutomatic && !playing && SyncPlayback.enabled) {
                switchOutput(null, sourceOverride = remote.deviceId, automatic = true)
            }
        }
    }
    fun publish(snapshot: PlaybackSnapshot?) {
        local = snapshot
        val wasPlaying = playing
        playing = snapshot?.isPlaying == true
        if (wasPlaying != playing) refresh()
        links.values.forEach { it.sendState(snapshot) }
        if (!playing) followActivePeer()
    }
    /**
     * What this device plays, with the playhead where it is now. [local] is only refreshed every few seconds, and
     * sent as it was it put the controller up to five seconds back each time it asked for the state again.
     */
    fun localState(): PlaybackSnapshot? = local?.projectedTo(System.currentTimeMillis())
    /** Devices to ask for a sync as soon as they are linked. */
    private val syncAsks: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * Asks [peerId] to start a sync with this device: now when it is linked, else once it is.
     *
     * @return whether it was asked now. A version that does not know the message ignores it.
     */
    fun askToSync(peerId: String): Boolean {
        val link = links[peerId]
        if (link == null || _peers.value[peerId]?.connected != true) { askToSyncOnceLinked(peerId); return false }
        link.sendMessage("sync")
        return true
    }

    fun askToSyncOnceLinked(peerId: String) { syncAsks += peerId }

    fun hasLivePeer(): Boolean = _peers.value.values.any { it.connected }
    private fun active() = ConnectPolicy.shouldConnect(enabled, SyncPlayback.enabled, ConnectPlatform.mobile, foreground, playing)

    private const val PROBE_MS = 4_000L
    private const val REDIAL_GAP_MS = 5_000L
    private const val TAP_RECONNECT_WAIT_MS = 15_000L
    private val lastRedial = ConcurrentHashMap<String, Long>()
    private val _reconnecting = MutableStateFlow<Set<String>>(emptySet())
    /** Devices whose offline row was tapped and that are being dialed now. */
    val reconnecting: StateFlow<Set<String>> = _reconnecting

    /**
     * Dials now instead of waiting out the backoff (it doubles up to two minutes) or a dead socket's ping (sent
     * every 60 s, so up to two minutes before a link the other side dropped is noticed). Both delays made a
     * phone opened again take one to two minutes to come back. With [probe], a link that looks live is asked
     * for the peer's state first and replaced only when nothing answers; without it only offline peers are
     * dialed again, so it is cheap enough for every play/pause.
     */
    fun reconnectNow(peerId: String? = null, probe: Boolean = true) { scope.launch { reconnect(peerId, probe) } }

    private suspend fun reconnect(peerId: String?, probe: Boolean) {
        refresh()
        if (!active()) return
        val targets = SyncPeers.all().filter { it.secret.length >= 20 && (peerId == null || it.deviceId == peerId) }
        coroutineScope {
            for (peer in targets) launch {
                val link = links[peer.deviceId]
                if (link != null && _peers.value[peer.deviceId]?.connected == true) {
                    if (!probe || link.answers(PROBE_MS)) return@launch
                    ConnectPlatform.trace("${peer.label}: no answer from the link, dialing again")
                }
                redial(peer.deviceId)
            }
        }
    }

    @Synchronized private fun redial(peerId: String) {
        val now = System.currentTimeMillis()
        if (now - (lastRedial[peerId] ?: 0L) < REDIAL_GAP_MS && jobs[peerId]?.isActive == true) return
        lastRedial[peerId] = now
        jobs.remove(peerId)?.cancel(); sockets.remove(peerId)?.cancel()
        links[peerId]?.close?.invoke()
        refresh()
    }

    /** A tap on an offline device: dial it now, and move playback there if it answers in time. */
    fun connectOffline(peerId: String) {
        if (peerId in _reconnecting.value) return
        _reconnecting.value = _reconnecting.value + peerId
        _feedback.value = ""
        scope.launch {
            try {
                reconnect(peerId, probe = true)
                val online = withTimeoutOrNull(TAP_RECONNECT_WAIT_MS) {
                    peers.first { it[peerId]?.connected == true }
                } != null
                if (online) switchOutput(peerId) else _feedback.value = "Device is offline"
            } finally { _reconnecting.value = _reconnecting.value - peerId }
        }
    }

    @Synchronized fun refresh() {
        _independent.value = !SyncPlayback.enabled
        ConnectPlatform.observeHeadphones(enabled && SyncPlayback.enabled && handler != null && (foreground || playing))
        ConnectPlatform.setActive(!ConnectPlatform.mobile || foreground || playing)
        if (!active() || !ConnectPlatform.canConnect()) { closeConnections(); ConnectCloud.deactivate(); return }
        ConnectPlatform.startListener()
        if (internetControlOn()) ConnectCloud.activate() else ConnectCloud.deactivate()
        val devices = SyncPeers.all().filter { it.secret.length >= 20 }
        val ids = devices.map { it.deviceId }.toSet()
        jobs.keys.filter { it !in ids }.forEach { jobs.remove(it)?.cancel(); sockets.remove(it)?.cancel() }
        links.keys.filter { it !in ids }.forEach { links.remove(it)?.close?.invoke() }
        for (peer in devices) {
            // Both sides dial on the LAN (the phone dials the PC and the PC dials the phone), so a firewall
            // that drops one direction cannot keep them apart; the relay is the fallback when configured.
            if (ConnectPlatform.mobile && links[peer.deviceId]?.transport == "LAN") continue
            if (jobs[peer.deviceId]?.isActive == true) continue
            val generation = connectionGeneration
            jobs[peer.deviceId] = scope.launch { connectionLoop(peer.deviceId, generation) }
        }
    }

    @Synchronized private fun restart() { closeConnections(); refresh() }
    @Synchronized private fun closeConnections() {
        connectionGeneration++
        jobs.values.forEach { it.cancel() }; jobs.clear()
        sockets.values.forEach { it.cancel() }; sockets.clear()
        links.values.toList().forEach { it.close() }; links.clear()
        _peers.value = _peers.value.mapValues { (_, v) -> v.offline() }
    }

    fun credentials(peer: KnownDevice) = ConnectCredentials.derive(SyncLog.deviceId,
        SyncService.pairingSecret, peer.deviceId, peer.secret)

    private suspend fun connectionLoop(peerId: String, generation: Long) {
        var backoff = 2_000L
        try {
            while (currentCoroutineContext().isActive && active() && generation == connectionGeneration) {
                val peer = SyncPeers.find(peerId) ?: break
                val lanLinked = links[peerId]?.transport == "LAN"
                // Linked on the LAN: nothing to dial. The PC still keeps its relay socket on standby when
                // one is configured, so a phone leaving the house can come back over the Internet.
                if (lanLinked && (ConnectPlatform.mobile || (relayUrl.isBlank() && !internetControlOn()))) {
                    _peers.first { links[peerId]?.transport != "LAN" }
                    backoff = 2_000L
                    continue
                }
                var established = false
                // Phones never dial other phones (battery); everything else dials on the LAN.
                val dialsLan = !ConnectPlatform.mobile || peer.platform != "android"
                if (!lanLinked && dialsLan && ConnectPlatform.canUseLan() && peer.host.isNotBlank()) {
                    established = connect(peer, "ws://${peer.host}:${ConnectLanPort}/v1/connect", "LAN", generation)
                    if (!established) {
                        // One bounded discovery attempt per backoff, never a continuous LAN scan. Done even
                        // with a relay configured: the saved address goes stale whenever the router says so.
                        val found = runCatching { SyncDiscovery.locate(peerId).firstOrNull() }.getOrNull()
                        if (found != null && found.host != peer.host) {
                            NetLog.i("connect", "${peer.label} moved to ${found.host}")
                            SyncPeers.remember(peer.copy(host = found.host))
                            established = connect(peer.copy(host = found.host), "ws://${found.host}:${ConnectLanPort}/v1/connect", "LAN", generation)
                        }
                    }
                }
                if (!active()) break
                if (!established && relayUrl.isNotBlank()) {
                    established = connect(peer, ConnectPlatform.relayEndpoint() + "/v1/connect", "Internet", generation)
                }
                var waitedOnCloud = false
                if (!established && internetControlOn() && active()) {
                    // Away from home: wait on the brokers for the peer to show up; that wait is the backoff.
                    established = connect(peer, CLOUD_URL, "Internet", generation)
                    waitedOnCloud = true
                }
                if (established || waitedOnCloud) backoff = 2_000L
                delay(backoff + kotlin.random.Random.nextLong(0, 500))
                backoff = (backoff * 2).coerceAtMost(120_000L)
            }
        } finally { /* connect() owns its socket; an obsolete job must not cancel a replacement. */ }
    }

    private suspend fun connect(peer: KnownDevice, url: String, transport: String, generation: Long): Boolean {
        ConnectPlatform.trace("dial ${peer.label} over $transport" + if (transport == "LAN") " (${peer.host})" else "")
        val credentials = runCatching { credentials(peer) }.getOrNull() ?: return false
        val owner = currentCoroutineContext()[Job] ?: return false
        // Keep LAN's existing direct socket path; bind relay DNS/sockets to the new Internet route.
        val routeClient = if (transport == "LAN") lanClient else ConnectPlatform.routeClient(client) ?: return false
        var link: Link? = null
        fun current() = generation == connectionGeneration && owner.isActive && active()
        fun standby() = transport == "Internet" && ConnectTransportPolicy.relayStandby(
            ConnectPlatform.mobile, links[peer.deviceId]?.transport)
        fun attachSocket(webSocket: WebSocket): Link? = attach(peer, transport, webSocket::send, dialer = SyncLog.deviceId) {
            // Replacing an Internet renderer link with LAN leaves the PC relay socket on standby.
            if (!standby()) webSocket.close(1000, "idle")
        }
        lateinit var listener: ConnectSocketListener
        listener = ConnectSocketListener(opened = { webSocket ->
            synchronized(this) {
                if (!current()) { webSocket.cancel(); return@synchronized }
                webSocket.send(gson.toJson(mapOf("type" to "join", "room" to credentials.room,
                    "token" to credentials.token, "device" to SyncLog.deviceId)))
            }
            }, received = received@ { webSocket, text ->
            synchronized(this) {
                if (!current()) { webSocket.cancel(); return@synchronized }
                if (link != null && links[peer.deviceId] !== link) link = null
                if (text == "{\"type\":\"ready\"}") {
                    ConnectPlatform.trace("ready $transport")
                    if (standby()) {
                        listener.ready.complete(true)
                        return@synchronized
                    }
                    if (link == null) {
                        link = attachSocket(webSocket)
                        if (link == null) {
                            // The other side reached us first over the LAN; both keep that link.
                            webSocket.close(1000, "duplicate")
                            listener.ready.complete(true)
                            listener.finish("")
                            return@synchronized
                        }
                    } else { link?.sendMessage("hello"); link?.sendState(localState(), force = true) }
                    listener.ready.complete(true)
                } else if (text == "{\"type\":\"peer_left\"}") {
                    if (!standby()) link?.markOffline()
                } else {
                    // A paired phone announces its arrival on the new route with an encrypted hello.
                    // Relay presence alone is insufficient to replace a healthy LAN connection.
                    if (link == null && ConnectTransportPolicy.authenticatedArrival(ConnectWire.open(credentials, text), peer.deviceId))
                        link = attachSocket(webSocket)
                    link?.receive(text)
                }
            }
            }, departed = { error ->
            synchronized(this) {
                ConnectPlatform.trace("${peer.label} $transport ended" + if (error.isNotBlank()) ": $error" else "")
                link?.detach()
                // A phone that is simply not running is the normal case for the PC dialing it; errors are
                // only shown for routes someone is waiting on.
                if (current() && error.isNotBlank() && links[peer.deviceId] == null && (ConnectPlatform.mobile || transport != "LAN")) updatePeer(peer.deviceId) {
                    (it ?: ConnectPeerState(peer.deviceId, peer.label)).offline().copy(error = ConnectErrors.code(transport, error))
                }
            }
            })
        val socket = synchronized(this) {
            if (!current()) return false
            (if (url == CLOUD_URL) ConnectCloud.open(peer, credentials, listener)
            else routeClient.newWebSocket(Request.Builder().url(url).build(), listener)).also { sockets[peer.deviceId] = it }
        }
        return try {
            val connected = withTimeoutOrNull(when { transport == "LAN" -> 5_000L; url == CLOUD_URL -> CLOUD_WAIT_MS; else -> 15_000L }) { listener.ready.await() } == true
            if (!connected) return false
            listener.ended.await()
            true
        } finally {
            listener.finish("")
            socket.cancel(); sockets.remove(peer.deviceId, socket); link?.detach()
        }
    }

    /**
     * Makes [send] the live link to [peer], or returns null when a live LAN link dialed by the other side
     * already wins the tie-break (see [ConnectTransportPolicy.keepExistingLan]).
     */
    @Synchronized fun attach(peer: KnownDevice, transport: String, send: (String) -> Boolean,
        dialer: String = SyncLog.deviceId, close: () -> Unit): Link? {
        val old = links[peer.deviceId]
        if (ConnectTransportPolicy.keepExistingLan(old?.transport, old?.dialer, _peers.value[peer.deviceId]?.connected == true,
                transport, dialer, SyncLog.deviceId, peer.deviceId)) {
            ConnectPlatform.trace("${peer.label}: keeping the existing LAN link")
            // Unless it is dead on that side: a socket the peer dropped while asleep stays "live" here until a
            // ping fails, up to two minutes, and kept refusing the peer's new dial all that time.
            val existing = old
            if (existing != null) scope.launch {
                if (!existing.answers(PROBE_MS) && links[peer.deviceId] === existing) {
                    ConnectPlatform.trace("${peer.label}: the kept LAN link is silent, dropping it")
                    existing.close()
                }
            }
            return null
        }
        val link = Link(peer, transport, send, close, dialer)
        ConnectPlatform.trace("${peer.label} linked over $transport (" + (if (dialer == SyncLog.deviceId) "we dialed" else "they dialed") + ")")
        links[peer.deviceId] = link
        old?.close?.invoke()
        updatePeer(peer.deviceId) { (it ?: ConnectPeerState(peer.deviceId, peer.label)).offline().copy(transport = transport) }
        link.sendMessage("hello")
        link.sendState(localState(), force = true)
        return link
    }

    @Synchronized private fun updatePeer(id: String, update: (ConnectPeerState?) -> ConnectPeerState) {
        val peer = update(_peers.value[id])
        _peers.value = _peers.value + (id to peer)
        followActivePeer()
    }

    @Synchronized private fun followActivePeer() {
        val id = _peers.value.values.filter { it.connected && it.snapshot?.isPlaying == true }
            .maxByOrNull { it.snapshot?.updatedAtMs ?: 0L }?.deviceId
        selection.followActivePeer(id, local?.isPlaying == true)
        _selectedDevice.value = selection.selectedDevice
    }

    class Link internal constructor(val peer: KnownDevice, val transport: String,
        private val send: (String) -> Boolean, private val disconnect: () -> Unit, val dialer: String = SyncLog.deviceId) {
        private val sessionJob = SupervisorJob(scope.coroutineContext[Job])
        private val detached = java.util.concurrent.atomic.AtomicBoolean()
        private val sessionScope = CoroutineScope(scope.coroutineContext + sessionJob)
        val close: () -> Unit = { if (detach()) disconnect() }
        private val credentials = credentials(peer)
        private val session = UUID.randomUUID().toString()
        private val challenge = UUID.randomUUID().toString()
        @Volatile private var peerChallenge = ""
        @Volatile private var peerCompression = false
        private var sequence = 0L
        private val replay = ConnectReplayGuard()
        private val commands = ConnectCommandQueue(sessionScope, ::executeCommand, failed = { close() })
        private val publisher = ConnectStatePublisher()
        // Parts of a long queue go out back to back, so the channel holds many small frames.
        private val sender = ConnectFrameSender(sessionScope,
            encode = { message, compress -> ConnectWire.seal(credentials, message, compress) },
            send = send, failed = { close() }, capacity = 4096)
        /** Whether the peer takes queues of any length ([ConnectQueueParts]). Known from its hello. */
        @Volatile private var peerTakesParts = false
        private val partsOut = QueuePartsSender()
        private val partsIn = QueuePartsReceiver()
        private val legacyView = LegacyQueueView()
        @Synchronized fun sendMessage(kind: String, id: String = "", action: String = "", value: Long = 0, value2: Long = 0,
            state: PlaybackSnapshot? = null, trackId: Long? = null, queueVersion: String = "",
            ok: Boolean = false, error: String = "", queueRef: String = "",
            keys: List<String>? = null, tracks: List<Track>? = null) {
            val message = ConnectMessage(kind = kind, sender = SyncLog.deviceId, session = session,
                sequence = ++sequence, id = id, action = action, value = value, value2 = value2, state = state,
                challenge = challenge, replyTo = peerChallenge,
                trackId = trackId, queueVersion = queueVersion, ok = ok, error = error, compression = "gzip",
                features = if (kind == "hello" || kind == "welcome") ConnectQueueParts.FEATURE else "",
                queueRef = queueRef, keys = keys, tracks = tracks)
            if (!sender.enqueue(message, peerCompression)) scope.launch { close() }
        }
        /**
         * Sends a message whose [state] carries a queue: as parts ahead of it to a peer that takes
         * them, cut to the window it expects for an older one.
         */
        @Synchronized fun sendWithQueue(kind: String, state: PlaybackSnapshot, id: String = "", action: String = "",
            value: Long = 0, value2: Long = 0, trackId: Long? = null, queueVersion: String = "") {
            if (state.queue.isEmpty()) {
                sendMessage(kind, id, action, value, value2, state, trackId, queueVersion); return
            }
            if (!peerTakesParts) {
                val outgoing = if (kind == "command") legacyView.forCommand(state) else state
                sendMessage(kind, id, action, value, value2, outgoing, trackId, queueVersion); return
            }
            val version = ConnectWire.queueVersion(state)
            for (part in partsOut.parts(state.queue, version)) {
                sendMessage("queue_part", queueVersion = version, value = part.offset.toLong(),
                    value2 = part.total.toLong(), keys = part.keys, tracks = part.tracks)
            }
            sendMessage(kind, id, action, value, value2, state.copy(queue = emptyList()), trackId, queueVersion,
                queueRef = version)
        }
        @Synchronized fun sendState(state: PlaybackSnapshot?, force: Boolean = false) {
            if (peerChallenge.isEmpty()) return
            if (state == null) {
                if (publisher.reset() || force) sendMessage("idle")
                return
            }
            val outgoing = if (peerTakesParts) state else legacyView.of(state).first
            val frame = publisher.plan(outgoing, force) ?: return
            sendWithQueue("state", frame.state, queueVersion = frame.queueVersion)
        }
        private var lastResyncNanos = 0L
        /** Asks for the whole state again; at most every few seconds, so nothing can loop on it. */
        @Synchronized private fun requestResync() {
            val now = System.nanoTime()
            if (lastResyncNanos != 0L && now - lastResyncNanos < 3_000_000_000L) return
            lastResyncNanos = now
            sendMessage("resync")
        }
        @Volatile private var lastHeardAtMs = 0L
        /** Whether the peer still answers: asks for its state, unless it spoke a moment ago. */
        suspend fun answers(timeoutMs: Long): Boolean {
            val asked = System.currentTimeMillis()
            if (asked - lastHeardAtMs < 3_000L) return true
            requestResync()
            return withTimeoutOrNull(timeoutMs) { while (lastHeardAtMs < asked) delay(100); true } == true
        }
        /** The queue a message refers to by [ConnectMessage.queueRef], put back in its state. */
        private fun withReferencedQueue(message: ConnectMessage): ConnectMessage? {
            val state = message.state ?: return message
            if (message.queueRef.isBlank() || state.queue.isNotEmpty()) return message
            val queue = partsIn.queue(message.queueRef) ?: return null
            return message.copy(state = state.copy(queue = queue))
        }
        fun receive(text: String) {
            if (links[peer.deviceId] !== this || SyncPeers.find(peer.deviceId)?.secret != peer.secret) { close(); return }
            val message = ConnectWire.open(credentials, text) ?: return
            if (message.kind !in listOf("state", "ack")) ConnectPlatform.trace("received $transport ${message.kind}")
            if (message.kind != "hello" && message.replyTo != challenge) return
            if (message.sender != peer.deviceId || !replay.accept(message)) return
            lastHeardAtMs = System.currentTimeMillis()
            when (message.kind) {
                "hello", "welcome" -> {
                    if (message.challenge.length !in 16..64) return
                    peerChallenge = message.challenge
                    peerCompression = message.compression == "gzip"
                    // A new session over there: it holds none of the tracks this one sent.
                    peerTakesParts = ConnectQueueParts.supports(message.features)
                    partsOut.reset(); partsIn.reset(); publisher.reset()
                    if (message.kind == "hello") sendMessage("welcome")
                    updateLinkedPeer {
                        it.copy(connected = true, transport = transport, error = "", queueVersion = "",
                            snapshot = if (it.connected) it.snapshot else it.snapshot?.copy(isPlaying = false))
                    }
                    sendState(localState(), force = true)
                    if (syncAsks.remove(peer.deviceId)) sendMessage("sync")
                }
                "sync" -> SyncScheduler.triggerImmediateSync(SyncScheduler.ASKED_BY_PEER)
                "resync" -> { partsOut.reset(); sendState(localState(), force = true) }
                "idle" -> updateLinkedPeer {
                    it.copy(connected = true, snapshot = null, queueVersion = "", error = "")
                }
                "queue_part" -> if (!partsIn.accept(message.queueVersion, message.value.toInt(), message.value2.toInt(),
                        message.keys, message.tracks)) requestResync()
                "state" -> {
                    // Parts missing (a frame lost, a reconnect): ask for everything again.
                    val incoming = withReferencedQueue(message)?.state ?: run { requestResync(); return }
                    val old = _peers.value[peer.deviceId]?.snapshot
                    val queue = if (incoming.queue.isEmpty()) {
                        if (_peers.value[peer.deviceId]?.queueVersion != message.queueVersion) { sendMessage("resync"); return }
                        old?.queue ?: return
                    } else incoming.queue
                    if (incoming.deviceId != peer.deviceId || queue.size !in 1..ConnectQueueParts.MAX_TRACKS ||
                        incoming.currentIndex !in queue.indices || incoming.positionMs < 0 ||
                        incoming.repeatMode !in listOf("NONE", "ALL", "ONE") ||
                        incoming.volume?.let { !it.isFinite() || it !in 0f..1f } == true) return
                    val state = incoming.copy(queue = queue, updatedAtMs = System.currentTimeMillis())
                    if (ConnectWire.queueVersion(state) != message.queueVersion) return
                    ConnectPlatform.trace("accepted $transport tracks=${queue.size} index=${state.currentIndex} playing=${state.isPlaying}")
                    updateLinkedPeer { ConnectPeerState(peer.deviceId, peer.label, true, transport,
                        state, message.queueVersion) }
                }
                "ack" -> pending.acknowledge(this, message)
                "command" -> {
                    // Resolved now: parts of a later queue may replace these before it runs.
                    val resolved = withReferencedQueue(message)
                    if (resolved == null) {
                        sendMessage("ack", id = message.id, error = "Queue incomplete; try again")
                        requestResync()
                    } else if (!commands.enqueue(resolved)) {
                        sendMessage("ack", id = message.id, error = "Device is busy; try again")
                    }
                }
            }
        }

        private suspend fun executeCommand(message: ConnectMessage) {
            if (links[peer.deviceId] !== this) return
            val key = "${peer.deviceId}:${message.id}"
            val duplicate = synchronized(handledCommands) { handledCommands.containsKey(key) }
            if (duplicate || message.id.length !in 16..64) { sendMessage("ack", id = message.id, error = "Duplicate command"); return }
            synchronized(handledCommands) {
                handledCommands[key] = true
                while (handledCommands.size > 256) handledCommands.remove(handledCommands.keys.first())
            }
            val result = runCatching {
                ensureCommandHandler()
                withContext(Dispatchers.Main) {
                    val current = snapshotProvider?.invoke()
                    if (message.trackId != null) require(current?.queue?.getOrNull(current.currentIndex)?.id == message.trackId) { "Track changed; try again" }
                    // An older peer saw, and indexes into, the window of 500 it was sent.
                    val (seen, offset) = if (current == null || peerTakesParts) current to 0 else legacyView.of(current)
                    if (message.queueVersion.isNotBlank()) require(seen != null && ConnectWire.queueVersion(seen) == message.queueVersion) { "Queue changed; try again" }
                    requireNotNull(handler) { "Player is starting" }.invoke(message.withQueueOffset(offset))
                }
            }
            // Ordered websocket delivery makes the new queue visible before a transfer ACK.
            // Subsequent guarded seeks must address the prepared track, not the old one.
            withContext(Dispatchers.Main) { local = snapshotProvider?.invoke(); sendState(localState(), force = message.action == "transfer" && result.isSuccess) }
            sendMessage("ack", id = message.id, ok = result.isSuccess,
                error = result.exceptionOrNull()?.message?.take(100).orEmpty())
        }
        private fun updateLinkedPeer(update: (ConnectPeerState) -> ConnectPeerState) = synchronized(ConnectManager) {
            if (links[peer.deviceId] === this) updatePeer(peer.deviceId) {
                update(it ?: ConnectPeerState(peer.deviceId, peer.label))
            }
        }

        fun markOffline() = updateLinkedPeer { it.offline() }

        fun detach(): Boolean {
            if (!detached.compareAndSet(false, true)) return false
            sender.close()
            commands.close()
            sessionJob.cancel()
            pending.disconnect(this)
            synchronized(ConnectManager) {
                if (links[peer.deviceId] === this) {
                    markOffline()
                    links.remove(peer.deviceId, this)
                }
            }
            return true
        }
        fun registerCommand(id: String): CompletableDeferred<ConnectMessage> {
            check(!detached.get()) { "Device disconnected" }
            val completion = pending.register(this, id)
            // Teardown can race registration; either side must fail the completion immediately.
            if (detached.get()) pending.disconnect(this)
            return completion
        }
    }

    fun command(
        peerId: String,
        action: String,
        value: Long = 0,
        state: PlaybackSnapshot? = null,
        value2: Long = 0,
        remote: ConnectPeerState? = _peers.value[peerId],
    ) {
        scope.launch {
            _feedback.value = ""
            val result = runCatching { executeRemote(peerId, action, value, state, value2, remote) }
            _feedback.value = result.exceptionOrNull()?.message ?: "✓"
        }
    }
    private suspend fun executeRemote(
        peerId: String,
        action: String,
        value: Long = 0,
        state: PlaybackSnapshot? = null,
        value2: Long = 0,
        remote: ConnectPeerState? = _peers.value[peerId],
    ) {
        val link = links[peerId]?.takeIf { _peers.value[peerId]?.connected == true } ?: error("Device is offline")
        val queueVersion = if (action in listOf("queue", "remove", "move", "queue_next")) {
            remote?.queueVersion?.takeIf { it.isNotBlank() } ?: error("Queue is unavailable")
        } else ""
        val id = UUID.randomUUID().toString()
        val deferred = link.registerCommand(id)
        try {
            val trackId = remote?.snapshot?.queue?.getOrNull(remote.snapshot.currentIndex)?.id.takeIf { action == "seek" }
            if (state != null) link.sendWithQueue("command", state, id = id, action = action, value = value,
                value2 = value2, trackId = trackId, queueVersion = queueVersion)
            else link.sendMessage("command", id = id, action = action, value = value, value2 = value2,
                trackId = trackId, queueVersion = queueVersion)
            val ack = try {
                withTimeout(if (action == "transfer") 30_000L else 8_000L) { deferred.await() }
            } catch (timeout: TimeoutCancellationException) {
                reconnectNow(peerId, probe = true)
                throw timeout
            }
            check(ack.ok) { ack.error.ifBlank { "Command rejected" } }
        } finally { pending.discard(id, deferred) }
    }
    private suspend fun executeLocal(action: String, state: PlaybackSnapshot? = null, value: Long = 0) {
        ensureCommandHandler()
        withContext(Dispatchers.Main) {
            check(SyncPlayback.enabled) { "Independent playback is enabled" }
            requireNotNull(handler) { "Player is starting" }.invoke(ConnectMessage(kind = "command", sender = SyncLog.deviceId,
                session = UUID.randomUUID().toString(), sequence = 1, action = action, state = state, value = value))
            publish(snapshotProvider?.invoke())
        }
    }
    private suspend fun sourceState(id: String?): PlaybackSnapshot? = if (id == null) {
        withContext(Dispatchers.Main) { snapshotProvider?.invoke() }
    } else _peers.value[id]?.takeIf { it.connected }?.let { peer ->
        peer.snapshot?.copy(positionMs = peer.position(), updatedAtMs = System.currentTimeMillis())
    }
    /** A device click changes the output, including remote-to-remote transfers. */
    fun switchOutput(target: String?, sourceOverride: String? = null, automatic: Boolean = false) {
        if (!automatic) { suppressAutomatic = true; automaticJob?.cancel() }
        if (!transferLock.tryLock()) return
        _transferring.value = true; _feedback.value = ""
        val source = sourceOverride ?: selectedDevice.value
        scope.launch {
            try {
                check(SyncPlayback.enabled) { "Turn off independent playback first" }
                if (source != target) {
                    if (target != null) check(_peers.value[target]?.connected == true) { "Device is offline" }
                    val state = sourceState(source)
                    if (state != null) ConnectHandoff.move(source, target, state, { sourceState(source) }) { device, action, snapshot, value ->
                        check(SyncPlayback.enabled) { "Independent playback is enabled" }
                        if (automatic && (device == source && action == "pause" || device == target && action == "play")) {
                            check(headphonesConnected && foreground && !suppressAutomatic && ConnectPlatform.canAutoTransfer()) { "Automatic transfer cancelled" }
                        }
                        if (device == null) executeLocal(action, snapshot, value)
                        else executeRemote(device, action, value = value, state = snapshot)
                    }
                    selectDevice(target)
                }
            } catch (failure: Exception) {
                _feedback.value = failure.message ?: "Could not switch device"
                selectDevice(source)
            } finally { _transferring.value = false; transferLock.unlock() }
        }
    }
    fun transferHere(peerId: String) = switchOutput(null, sourceOverride = peerId)
    fun transferThere(peerId: String) = switchOutput(peerId)
}

const val ConnectLanPort = 47654

/** Indices an older peer took from its window of the queue, moved to where they are in the whole. */
internal fun ConnectMessage.withQueueOffset(offset: Int): ConnectMessage = when {
    offset == 0 -> this
    action in listOf("queue", "remove", "queue_next") -> copy(value = value + offset)
    action == "move" -> copy(value = value + offset, value2 = value2 + offset)
    else -> this
}

/**
 * Ensures the player command handler is registered before executing a Connect command, waking the
 * shared renderer on the main thread when a link connects ahead of UI startup.
 */
internal suspend fun awaitCommandHandler(
    ready: StateFlow<Boolean>,
    timeoutMs: Long = 5_000L,
    ensureRenderer: suspend () -> Unit,
): Boolean {
    if (ready.value) return true
    ensureRenderer()
    return ready.value || withTimeoutOrNull(timeoutMs) { ready.first { it } } == true
}
