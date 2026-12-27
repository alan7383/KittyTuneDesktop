package com.alananasss.kittytune.core

import com.alananasss.kittytune.utils.Logger
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import sun.misc.Signal
import sun.misc.SignalHandler

/**
 * Quits on SIGTERM, SIGINT and SIGHUP the way the tray menu does, on Linux.
 *
 * Left to the runtime, a signal ends the process from the signal's own thread: the graphics libraries are torn down
 * while the main thread is still drawing with them, and about one quit in ten crashed. [quit] closes the windows
 * first, then main() returns.
 *
 * [forceQuit] is the runtime's own way out, for an interface that does not answer: after [timeoutMs], or at once when
 * a second signal comes. It gets the exit code a signal gives (128 + its number).
 */
internal class TerminationSignals(
    private val quit: () -> Unit,
    private val forceQuit: (exitCode: Int) -> Unit = { kotlin.system.exitProcess(it) },
    private val timeoutMs: Long = 5_000L,
) {
    private val asked = AtomicBoolean()

    fun install(names: List<String> = listOf("TERM", "INT", "HUP")) {
        for (name in names) {
            try {
                val signal = Signal(name)
                val previous = Signal.handle(signal) { onSignal(it.number) }
                // Started with the signal ignored (nohup): it stays ignored.
                if (previous == SignalHandler.SIG_IGN) Signal.handle(signal, previous)
            } catch (e: IllegalArgumentException) {
                Logger.w("TerminationSignals", "SIG$name keeps its default action: ${e.message}")
            }
        }
    }

    internal fun onSignal(number: Int) {
        val exitCode = 128 + number
        if (!asked.compareAndSet(false, true)) {
            forceQuit(exitCode)
            return
        }
        thread(name = "quit-deadline", isDaemon = true) {
            Thread.sleep(timeoutMs)
            forceQuit(exitCode)
        }
        quit()
    }
}
