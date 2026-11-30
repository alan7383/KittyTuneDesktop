package com.alananasss.kittytune.core

import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged

object TextInputTracker {
    @Volatile
    var isTextInputFocused: Boolean = false

    /** Set by [trackTextInput] on the text fields, so shortcuts typed into them stay text. */
    fun isFocused(): Boolean = isTextInputFocused
}

fun Modifier.trackTextInput(): Modifier = this.onFocusChanged {
    if (it.isFocused || it.hasFocus) {
        TextInputTracker.isTextInputFocused = true
    } else {
        TextInputTracker.isTextInputFocused = false
    }
}
