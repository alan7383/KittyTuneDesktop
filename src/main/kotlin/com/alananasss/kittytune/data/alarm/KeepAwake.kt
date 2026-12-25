package com.alananasss.kittytune.data.alarm

import com.sun.jna.Function
import kotlin.concurrent.thread

/**
 * Keeps the computer from sleeping just before an alarm and while it rings. One woken by a timer goes back to sleep within a
 * couple of minutes when nobody touches it, which is just what somebody still in bed does; a laptop whose lid is
 * closed, within seconds.
 */
internal class KeepAwake : AutoCloseable {
    private val os = System.getProperty("os.name").lowercase()
    private val pid = ProcessHandle.current().pid().toString()
    @Volatile private var closed = false
    private var process: Process? = null

    init {
        when {
            os.contains("win") -> thread(name = "KittyTune KeepAwake", isDaemon = true) {
                // The request belongs to the thread that makes it, so that thread has to stay.
                runCatching {
                    // By name, not through an interface: the shipped executable only knows those traced for it.
                    val stayAwake = Function.getFunction("kernel32", "SetThreadExecutionState")
                    while (!closed) {
                        stayAwake.invokeInt(arrayOf(SYSTEM_REQUIRED or DISPLAY_REQUIRED))
                        Thread.sleep(20_000)
                    }
                }
            }
            os.contains("mac") -> start("caffeinate", "-dis", "-w", pid)
            // tail ends with the app: a crash must not leave the computer unable to sleep.
            else -> start(
                "systemd-inhibit", "--what=idle:sleep:handle-lid-switch", "--who=KittyTune", "--why=Alarm", "--mode=block",
                "tail", "--pid=$pid", "-f", "/dev/null",
            )
        }
    }

    private fun start(vararg command: String) {
        process = runCatching {
            ProcessBuilder(*command)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }.getOrNull()
    }

    override fun close() {
        closed = true
        process?.let { running ->
            running.descendants().forEach { it.destroy() }
            running.destroy()
        }
    }

    private companion object {
        const val SYSTEM_REQUIRED = 0x1
        const val DISPLAY_REQUIRED = 0x2
    }
}
