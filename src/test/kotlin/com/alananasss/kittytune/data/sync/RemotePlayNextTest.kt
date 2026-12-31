package com.alananasss.kittytune.data.sync

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.main.QueueList
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

/** The queue of a phone, shown on the computer: "Play next" from its rows, over the real link. */
class RemotePlayNextTest {
    private val peer = KnownDevice("test-phone-${UUID.randomUUID()}", "Test phone",
        secret = "test-remote-device-pairing-secret", platform = "android")

    /** The phone's side of the link: it plays [index] of [queue] and moves what it is asked to. */
    private inner class Phone(titles: List<String>) {
        val queue = titles.mapIndexed { i, t ->
            Track(i + 1L, t, "https://i1.sndcdn.com/artworks-$i-large.jpg", 180_000L, User(9L, "Artist", null))
        }.toMutableList()
        val credentials = ConnectManager.credentials(peer)
        val session = UUID.randomUUID().toString()
        val challenge = UUID.randomUUID().toString()
        val parts = QueuePartsSender()
        val refused = mutableListOf<String>()
        var sequence = 0L
        var theirChallenge = ""
        lateinit var link: ConnectManager.Link

        private fun send(kind: String, build: ConnectMessage.() -> ConnectMessage = { this }) = link.receive(ConnectWire.seal(credentials,
            ConnectMessage(kind = kind, sender = peer.deviceId, session = session, sequence = ++sequence, challenge = challenge,
                replyTo = theirChallenge, features = ConnectQueueParts.FEATURE).build()))

        fun snapshot() = PlaybackSnapshot(peer.deviceId, System.currentTimeMillis(), queue.toList(), 0, 0L, true, false, "NONE")

        fun sendState() {
            val state = snapshot()
            val version = ConnectWire.queueVersion(state)
            for (p in parts.parts(state.queue, version)) send("queue_part") {
                copy(queueVersion = version, value = p.offset.toLong(), value2 = p.total.toLong(), keys = p.keys, tracks = p.tracks)
            }
            send("state") { copy(state = state.copy(queue = emptyList()), queueVersion = version, queueRef = version) }
        }

        @Synchronized fun receive(text: String): Boolean {
            val message = ConnectWire.open(credentials, text) ?: return true
            when (message.kind) {
                "hello" -> { theirChallenge = message.challenge; send("hello"); sendState() }
                "resync" -> { parts.reset(); sendState() }
                "command" -> {
                    val ok = message.action == "queue_next" && message.queueVersion == ConnectWire.queueVersion(snapshot())
                    if (ok) { queue.add(1, queue.removeAt(message.value.toInt())); sendState() } else refused += message.action
                    send("ack") { copy(id = message.id, ok = ok) }
                }
            }
            return true
        }
    }

    @Test(timeout = 60_000) fun playNextKeepsWorkingAfterTheQueueIsSentAgain() {
        val previousPeers = SyncPeers.all()
        SyncPeers.forgetAll(); SyncPeers.remember(peer)
        SyncPlayback.enabled = true
        ConnectManager.setEnabled(true)
        val store = ViewModelStore()
        val player = ViewModelProvider.create(store, viewModelFactory { initializer { PlayerViewModel(Application()) } })[PlayerViewModel::class]
        // Everything on screen happens on the main thread, as in the app: drawn from another one, it could read a
        // state the player was only just creating.
        fun <T> onMain(block: () -> T): T = kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.Main) { block() }
        val scene = onMain { ImageComposeScene(420, 700, Density(1f)) {
            SoundTuneTheme(themeMode = AppThemeMode.DARK, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                Box(Modifier.fillMaxSize()) { QueueList(player) }
            }
        } }
        try {
            val phone = Phone(listOf("Playing", "B", "C", "D", "E", "F"))
            // The link says hello while it is being attached, before there is a phone to answer with.
            val early = mutableListOf<String>()
            var ready = false
            phone.link = ConnectManager.attach(peer, "LAN", { text ->
                synchronized(early) { if (!ready) { early += text; true } else false } || phone.receive(text)
            }) {}!!
            synchronized(early) { ready = true; early.toList() }.forEach(phone::receive)
            // Not left to be chosen on its own: a queue restored from another test would keep the sound here.
            ConnectManager.selectDevice(peer.deviceId)

            var frame = 0L
            fun settle(ms: Long = 400) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { onMain { scene.render(frame++ * 16_000_000L).close() }; Thread.sleep(8) } }
            fun find(n: SemanticsNode, title: String): SemanticsNode? =
                n.takeIf { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == title } == true } ?: n.children.firstNotNullOfOrNull { find(it, title) }
            fun playNext(title: String) {
                fun row() = onMain { scene.semanticsOwners.firstNotNullOfOrNull { find(it.unmergedRootSemanticsNode, title) } }
                val shownBy = System.currentTimeMillis() + 15_000
                while (row() == null && System.currentTimeMillis() < shownBy) settle(100)
                val node = checkNotNull(row()) { "$title is not on screen: selected=${ConnectManager.selectedDevice.value} queue=${player.uiQueueState.map { it.title }}" }
                onMain {
                    val at = node.positionInRoot + Offset(4f, 4f)
                    scene.sendPointerEvent(PointerEventType.Move, at)
                    scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Secondary)
                    scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Secondary)
                }
                settle(100)
                assertEquals("the menu is for the row clicked", title, player.trackForMenu?.title)
                onMain { player.playMenuTrackNext() }
                settle()
            }
            fun order() = phone.queue.map { it.title }

            settle(800)
            playNext("D")
            println("PLAYNEXT 1 -> ${order()}")
            assertEquals(listOf("Playing", "D", "B", "C", "E", "F"), order())
            // The window gets the focus back: the computer asks for everything again.
            phone.receive(ConnectWire.seal(phone.credentials, ConnectMessage(kind = "resync", sender = "pc", session = "s".repeat(16), sequence = 1)))
            settle()
            playNext("F")
            println("PLAYNEXT 2 -> ${order()} refused=${phone.refused}")
            assertEquals(listOf("Playing", "F", "D", "B", "C", "E"), order())
            playNext("E")
            assertEquals(listOf("Playing", "E", "F", "D", "B", "C"), order())
        } finally {
            onMain { scene.close(); store.clear() }
            ConnectManager.selectDevice(null); ConnectManager.setEnabled(false)
            SyncPeers.forgetAll(); previousPeers.forEach(SyncPeers::remember)
        }
    }
}
