package com.alananasss.kittytune.ui.player.lyrics

import org.junit.Test
import java.io.File
import kotlin.test.assertTrue

/** Skia's font collection is shared by all the text of the app and crashes it when two threads use it at once. */
class TextLayoutThreadTest {
    @Test
    fun text_is_only_measured_on_the_ui_thread() {
        val measuring = File("src/main/kotlin").walk().filter { it.extension == "kt" }
            .map { it to it.readText() }
            .filter { (_, text) -> "TextMeasurer" in text }
            .toList()
        assertTrue(measuring.any { it.first.name == "KaraokeLyricsView.kt" })
        val offenders = measuring.filter { (_, text) -> "Dispatchers.Default" in text || "Dispatchers.IO" in text }.map { it.first.name }
        // ReliefFullPlayer loads covers on other threads, and measures in the composition.
        assertTrue((offenders - ALLOWED).isEmpty(), "These measure text and use other threads: $offenders")
    }

    private companion object {
        val ALLOWED = setOf("ReliefFullPlayer.kt")
    }
}
