package com.alananasss.kittytune.data.messages

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageDraftsTest {
    @Test
    fun aDraftBelongsToOneAccountAndOnePerson() {
        MessageDrafts.keep(901L, "5", "salut ")
        MessageDrafts.keep(902L, "5", "autre")
        assertEquals("salut ", MessageDrafts.read(901L, "5"))
        assertEquals("", MessageDrafts.read(901L, "6"))
        MessageDrafts.keep(901L, "5", "")
        assertEquals("", MessageDrafts.read(901L, "5"))
        MessageDrafts.forget(902L)
        assertEquals("", MessageDrafts.read(902L, "5"))
    }
}
