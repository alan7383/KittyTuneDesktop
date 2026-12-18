package com.alananasss.kittytune.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.data.together.TogetherLinks
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Buffered channel of Together invite codes arriving
 * either as startup CLI arguments, via [SingleInstance] loopback forwarding from a second launch
 * triggered by a browser's "Open KittyTune?" prompt, or via macOS AppleEvents (`setOpenURIHandler`).
 */
object TogetherUriRequests {
    private val channel = Channel<String>(Channel.UNLIMITED)

    val requests: Flow<String> = channel.receiveAsFlow()

    /**
     * Whether a Together invite reached this run (at launch or later). Someone who came to listen
     * should land in the room, so one-time announcements wait for a later launch.
     */
    var receivedThisRun by mutableStateOf(false)
        private set

    fun submitUri(rawUri: String?): Boolean {
        val code = TogetherLinks.extractCodeFromUri(rawUri) ?: return false
        receivedThisRun = true
        return channel.trySend(code).isSuccess
    }

    fun dispatchIncomingArgs(args: List<String>) {
        if (args.isEmpty()) return
        val filePaths = ArrayList<String>(args.size)
        for (arg in args) {
            val trimmed = arg.trim().removeSurrounding("\"")
            if (trimmed.isEmpty()) continue
            if (submitUri(trimmed) || TogetherLinks.isCustomSchemeUri(trimmed)) {
                continue
            }
            // SoundCloud links handed to the app ("Open with", a shortcut, the command line) open in it,
            // short on.soundcloud.com links included.
            if (com.alananasss.kittytune.data.sharing.ShareLinks.isSoundCloudLink(trimmed)) {
                SoundCloudLinkRequests.submit(trimmed)
                continue
            }
            filePaths.add(trimmed)
        }
        if (filePaths.isNotEmpty()) {
            OpenFileRequests.submit(filePaths)
        }
    }
}

/** SoundCloud links to open, from the command line or forwarded by a second launch. */
object SoundCloudLinkRequests {
    private val channel = Channel<String>(Channel.UNLIMITED)

    val requests: Flow<String> = channel.receiveAsFlow()

    fun submit(url: String): Boolean = channel.trySend(url).isSuccess
}
