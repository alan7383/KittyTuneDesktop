package com.alananasss.kittytune.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import java.util.concurrent.atomic.AtomicInteger

/**
 * Whether something that moves at the display's full rate is on screen (synced lyrics, the full player). A collection
 * stops the app for some 60 ms: lost among decorations drawn at 30 frames a second, visible in the middle of these.
 */
internal object SmoothMotion {
    private val shown = AtomicInteger()

    val onScreen: Boolean get() = shown.get() > 0

    fun enter() { shown.incrementAndGet() }

    fun leave() { shown.decrementAndGet() }
}

/** Counts as smooth motion for as long as it stays in the composition. */
@Composable
internal fun MovesSmoothly() {
    DisposableEffect(Unit) {
        SmoothMotion.enter()
        onDispose { SmoothMotion.leave() }
    }
}
