package com.alananasss.kittytune.core

import androidx.compose.runtime.snapshots.Snapshot
import java.io.File
import java.io.PrintWriter

/**
 * Diagnostic: logs every Compose state change applied to the global snapshot, and the stack of whoever wrote it,
 * to find what keeps waking the window up while it should be idle. Off unless `KITTYTUNE_TRACE_STATE` names a file.
 */
object StateTrace {
    fun installIfRequested() {
        val path = System.getenv("KITTYTUNE_TRACE_STATE") ?: System.getProperty("kittytune.traceState") ?: return
        val out = PrintWriter(File(path).bufferedWriter(), true)
        val t0 = System.nanoTime()
        fun ts() = "%8.3f".format((System.nanoTime() - t0) / 1e9)
        val stacksSeen = HashMap<String, Int>()
        Snapshot.registerGlobalWriteObserver { obj ->
            val frames = Throwable().stackTrace
                .filter { !it.className.startsWith("androidx.compose.runtime") && !it.className.startsWith("kotlin.") }
                .take(14)
            val key = frames.take(6).joinToString("|")
            val n = (stacksSeen[key] ?: 0) + 1
            stacksSeen[key] = n
            synchronized(out) {
                out.println("${ts()} WRITE [${Thread.currentThread().name}] #$n ${obj.toString().take(140)}")
                if (n <= 3 || n % 50 == 0) frames.forEach { out.println("           at $it") }
            }
        }
        Snapshot.registerApplyObserver { changed, _ ->
            synchronized(out) {
                out.println("${ts()} APPLY [${Thread.currentThread().name}] ${changed.size}: " +
                    changed.take(6).joinToString(" ; ") { it.toString().take(100) })
            }
        }
    }
}
