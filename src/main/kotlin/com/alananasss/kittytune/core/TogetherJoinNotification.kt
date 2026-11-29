package com.alananasss.kittytune.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Someone joined your Together session", as a system notification.
 *
 * Through Nucleus on every system: a WinRT toast on Windows, UNUserNotificationCenter on macOS (it needs the
 * app bundle, which the native .app is), the freedesktop notification service on Linux. No AWT tray balloon,
 * no osascript, no D-Bus proxy of our own.
 */
internal object TogetherJoinNotification {
    private const val TITLE = "KittyTune Together"

    @Volatile
    private var ready = false

    @Suppress("UNUSED_PARAMETER")
    suspend fun show(osName: String, message: String) = withContext(Dispatchers.IO) {
        runCatching {
            if (!ready) {
                dev.nucleusframework.notification.common.NotificationManager.initialize()
                ready = true
            }
            dev.nucleusframework.notification.common.notification(title = TITLE, message = message).send()
        }.onFailure { com.alananasss.kittytune.utils.Logger.w("TogetherJoinNotification", "Notification failed: $it") }
    }
}
