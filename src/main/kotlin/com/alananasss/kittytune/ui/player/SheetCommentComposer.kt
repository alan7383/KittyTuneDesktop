package com.alananasss.kittytune.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alananasss.kittytune.domain.Comment

internal class SheetCommentComposer {
    private var topLevel by mutableStateOf("")
    private var draft by mutableStateOf("")
    var reply by mutableStateOf<Comment?>(null)
        private set

    var text: String
        get() = if (reply == null) topLevel else draft
        set(value) {
            if (reply == null) topLevel = value else draft = value
        }

    fun start(comment: Comment) {
        if (reply?.id == comment.id) return
        reply = comment
        draft = comment.user?.username?.takeIf { it.isNotBlank() }?.let { "@$it " }.orEmpty()
    }

    fun cancel() {
        reply = null
        draft = ""
    }

    fun sent(target: Comment?) {
        if (target == null) topLevel = ""
        else if (reply?.id == target.id) cancel()
    }
}
