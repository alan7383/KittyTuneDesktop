package com.alananasss.kittytune.ui.upload

import com.alananasss.kittytune.data.upload.SavedTrack
import com.alananasss.kittytune.data.upload.TrackPrivacy
import com.alananasss.kittytune.data.upload.UploadMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UploadSeriesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun wait(what: String, until: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!until()) { check(System.currentTimeMillis() < end) { what }; Thread.sleep(20) }
    }

    @Test
    fun theNextFileKeepsWhatIsSharedAndTakesItsOwnTitle() {
        val files = listOf("one_song.mp3", "two_song.mp3", "three.mp3").map { folder.newFile(it) }
        val form = UploadViewModel()
        form.onFilesSelected(files)
        assertEquals("one song", form.title)
        assertEquals(files.drop(1), form.waiting)
        form.addWaiting(files)
        assertEquals("none twice, nor the one in the form", files.drop(1), form.waiting)
        form.genre = "Pop"; form.artist = "Alan"; form.tags = listOf("cat"); form.isrc = "FRXXX2600001"; form.privacy = TrackPrivacy.PRIVATE
        form.removeWaiting(files[2])
        form.next()
        wait("the second file in the form") { form.title == "two song" }
        assertEquals(listOf("Pop", "Alan", listOf("cat"), "", TrackPrivacy.PRIVATE), listOf(form.genre, form.artist, form.tags, form.isrc, form.privacy))
        assertEquals("two-song", form.permalink)
        assertEquals(files[1], form.selectedFile)
        assertTrue(form.waiting.isEmpty())
    }

    @Test
    fun aDeletedTrackFillsAnEmptyFormOnly() {
        val saved = SavedTrack(4, 1, UploadMetadata(title = "Midnight Kitty", permalink = "midnight-kitty", artist = "Alan", genre = "Pop"))
        val form = UploadViewModel()
        assertTrue(form.reuse(saved, null))
        assertEquals(listOf("Midnight Kitty", "midnight-kitty", "Pop"), listOf(form.title, form.permalink, form.genre))
        form.onFileSelected(folder.newFile("other name.mp3"))
        assertEquals("its title stays", "Midnight Kitty", form.title)
        assertFalse(form.reuse(saved, null))
    }
}
