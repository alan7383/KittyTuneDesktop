package com.alananasss.kittytune.core

import java.awt.KeyboardFocusManager
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow

internal object StartupCache {
    const val ENABLED = "startup_cache_enabled"
    val status = MutableStateFlow(StartupCacheStage.OFF)
    private val runtime by lazy { StartupCacheRuntime.current() }
    val available: Boolean get() = runtime != null
    @Volatile private var playback: (() -> Boolean)? = null
    private var service: StartupCacheService? = null
    private val attached = AtomicBoolean(false)

    fun attach(isPlaying: () -> Boolean) {
        playback = isPlaying
        if (attached.compareAndSet(false, true)) {
            Runtime.getRuntime().addShutdownHook(Thread({ synchronized(this) { service?.close() } }, "startup-cache-close"))
            if (Prefs.getBoolean(ENABLED, false)) applyEnabled(true) else clearUnused()
        }
    }

    fun setEnabled(value: Boolean) {
        Prefs.putBoolean(ENABLED, value)
        Prefs.flush()
        applyEnabled(value)
    }

    @Synchronized private fun applyEnabled(value: Boolean) {
        try {
            if (!value) {
                if (service != null) service?.setEnabled(false)
                else if (!clearUnused()) { status.value = StartupCacheStage.FAILED; return }
                status.value = StartupCacheStage.OFF
                return
            }
            if (service == null) {
                val current = runtime ?: run { status.value = StartupCacheStage.UNAVAILABLE; return }
                val store = StartupCacheStore(current.archive.parent)
                val preparer = StartupCachePreparer(current, { startupCacheProcesses(current) })
                service = StartupCacheService(store, current.identity, preparer::prepare, {
                    playback?.invoke() != false || KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow != null
                }, status = status)
            }
            service?.setEnabled(true)
        } catch (error: Exception) {
            status.value = StartupCacheStage.FAILED
            System.err.println("Startup cache: ${error.message}")
        }
    }

    private fun clearUnused(): Boolean = managedStartupCachePath()?.let { archive ->
        if (Files.exists(archive)) runCatching { StartupCacheStore(archive.parent).clear() }
            .onFailure { status.value = StartupCacheStage.FAILED }.isSuccess else true
    } ?: true
}
