package com.alananasss.kittytune.core

import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Desktop replacement for android.widget.Toast: emits messages that MainScreen
 * shows through ToastNoticeHost, above the player bar.
 */
object Toaster {
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    fun show(message: String) {
        messages.tryEmit(message)
    }

    /** A message with one button, such as "Turn on" for an option the user needs. */
    data class ActionNotice(val message: String, val actionLabel: String, val onAction: () -> Unit)

    val actionNotices = MutableSharedFlow<ActionNotice>(extraBufferCapacity = 4)

    fun showAction(message: String, actionLabel: String, onAction: () -> Unit) {
        actionNotices.tryEmit(ActionNotice(message, actionLabel, onAction))
    }

    /** Short "it worked" notices such as "Link copied", shown as the same pill as the app's undo bars. */
    val confirmations = MutableSharedFlow<String>(extraBufferCapacity = 8)

    fun confirm(message: String) {
        confirmations.tryEmit(message)
    }
}
