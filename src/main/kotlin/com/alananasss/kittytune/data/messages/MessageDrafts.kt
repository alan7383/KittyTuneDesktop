package com.alananasss.kittytune.data.messages

import com.alananasss.kittytune.core.NamedPrefs

/**
 * What was being written in a conversation, found again on coming back to it. One text per person and per account;
 * it goes once sent, and with the account when signing out.
 */
object MessageDrafts {
    private val prefs by lazy { NamedPrefs("message_drafts") }

    private fun key(accountId: Long, with: String) = "$accountId:$with"

    fun read(accountId: Long, with: String): String = prefs.getString(key(accountId, with), null).orEmpty()

    fun keep(accountId: Long, with: String, text: String) {
        if (text == read(accountId, with)) return
        if (text.isBlank()) prefs.remove(key(accountId, with)) else prefs.putString(key(accountId, with), text)
    }

    fun forget(accountId: Long) = prefs.all().keys.filter { it.startsWith("$accountId:") }.forEach(prefs::remove)
}
