package com.alananasss.kittytune.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class FolderCoversTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun writePng(name: String, width: Int = 8, height: Int = 8, colorRgb: Int = 0x336699): File {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) {
            for (x in 0 until width) {
                img.setRGB(x, y, (0xFF shl 24) or colorRgb)
            }
        }
        val out = temp.newFile(name)
        ImageIO.write(img, "png", out)
        return out
    }

    @Test
    fun importStoresValidImageAndReplacesPreviousCoverWithFreshPath() {
        val store = temp.newFolder("folder_covers")
        val firstSrc = writePng("first.png", colorRgb = 0xFF0000)
        val firstSaved = FolderCovers.import(42L, firstSrc, store)
        assertNotNull(firstSaved)
        val firstFile = File(firstSaved!!)
        assertTrue(firstFile.isFile)
        assertEquals(firstFile, FolderCovers.existingFile(firstSaved))

        Thread.sleep(5)
        val secondSrc = writePng("second.png", colorRgb = 0x00FF00)
        val secondSaved = FolderCovers.import(42L, secondSrc, store)
        assertNotNull(secondSaved)
        assertNotEquals(firstSaved, secondSaved)
        assertFalse(firstFile.exists())
        assertTrue(File(secondSaved!!).isFile)
        assertEquals(1, store.listFiles()?.size)
    }

    @Test
    fun importRejectsCorruptOrEmptyFileWithoutDeletingExistingCover() {
        val store = temp.newFolder("folder_covers")
        val valid = writePng("valid.png")
        val existing = FolderCovers.import(7L, valid, store)!!

        val bad = temp.newFile("bad.png").apply { writeText("not an image") }
        val empty = temp.newFile("empty.png")

        assertNull(FolderCovers.import(7L, bad, store))
        assertNull(FolderCovers.import(7L, empty, store))
        assertTrue(File(existing).isFile)
    }

    @Test
    fun clearRemovesOnlyTargetFolderCover() {
        val store = temp.newFolder("folder_covers")
        val one = FolderCovers.import(1L, writePng("one.png"), store)!!
        val twelve = FolderCovers.import(12L, writePng("twelve.png"), store)!!

        FolderCovers.clear(1L, store)
        assertNull(FolderCovers.existingFile(one))
        assertNotNull(FolderCovers.existingFile(twelve))
    }

    @Test
    fun saveImageEncodesCroppedSkiaImageAndReplacesPriorCover() {
        val store = temp.newFolder("folder_covers")
        val firstSrc = writePng("first_crop.png", width = 16, height = 16, colorRgb = 0xAA3311)
        val firstSaved = FolderCovers.import(25L, firstSrc, store)!!

        val cropped = FolderCovers.decodeForCrop(writePng("cropped_src.png", width = 24, height = 24, colorRgb = 0x11CC77))
        assertNotNull(cropped)

        Thread.sleep(5)
        val saved = FolderCovers.saveImage(25L, cropped!!, store)
        assertNotNull(saved)
        assertTrue(saved!!.endsWith(".jpg"))
        assertFalse(File(firstSaved).exists())
        assertNotNull(FolderCovers.decodeForCrop(File(saved)))
        assertEquals(1, store.listFiles()?.size)
    }
}
