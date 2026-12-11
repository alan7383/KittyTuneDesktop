package com.alananasss.kittytune.audio

import org.jaudiotagger.tag.flac.FlacTag
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CoverArtworkTest {
    @Test
    fun aFlacCoverGetsItsSizeWithoutAwt() {
        val png = Surface.makeRasterN32Premul(40, 30).makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
        val cover = CoverArtwork().apply { binaryData = png; mimeType = "image/png"; pictureType = 3 }
        val tag = FlacTag()
        tag.setField(cover)
        assertEquals(40, tag.images.single().width)
        assertEquals(30, tag.images.single().height)
        assertFalse(CoverArtwork().apply { binaryData = byteArrayOf(1, 2, 3) }.setImageFromData())
    }
}
