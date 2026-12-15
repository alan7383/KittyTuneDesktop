package com.alananasss.kittytune.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A system notification, the same way on every system through Nucleus: a WinRT toast on Windows,
 * UNUserNotificationCenter on macOS (the native .app bundle), the freedesktop notification service on Linux.
 *
 * [icon] is a local file (a picture from the web is fetched into the cache first by the caller): toasts and the
 * freedesktop service read files, not URLs. [onActivated] runs when the notification is clicked.
 */
internal object DesktopNotifications {
    @Volatile
    private var ready = false

    suspend fun show(
        title: String,
        message: String,
        icon: java.io.File? = null,
        onActivated: (() -> Unit)? = null,
    ) = withContext(Dispatchers.IO) {
        runCatching {
            if (!ready) {
                dev.nucleusframework.notification.common.NotificationManager.initialize()
                ready = true
            }
            dev.nucleusframework.notification.common.notification(
                title = title,
                message = message,
                smallIcon = icon?.takeIf { it.isFile }?.toURI()?.toString(),
                onActivated = onActivated,
            ).send()
        }.onFailure { com.alananasss.kittytune.utils.Logger.w("DesktopNotifications", "Notification failed: $it") }
    }
}

/**
 * Somewhere to go, asked for from outside the window's composition (a notification that was clicked): the main
 * screen takes it and navigates, once the window is back. Same destination ids as PlayerViewModel's.
 */
object PendingNavigation {
    val target = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    fun go(destination: String) {
        target.value = destination
        MainWindowRaiser.raise()
    }
}
