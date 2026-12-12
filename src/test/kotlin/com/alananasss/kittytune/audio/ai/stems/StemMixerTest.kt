package com.alananasss.kittytune.audio.ai.stems

import com.alananasss.kittytune.audio.AudioFormat
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.assertEquals

class StemMixerTest {

    @Test
    fun `separation starts where the listener is, goes on, then fills in what came before`() {
        assertEquals(listOf(3, 4, 5, 2, 1, 0), StemSeparator.unitOrder(6, 3))
        assertEquals(listOf(0, 1, 2), StemSeparator.unitOrder(3, 0))
        assertEquals(listOf(2, 1, 0), StemSeparator.unitOrder(3, 9))
        assertEquals(emptyList(), StemSeparator.unitOrder(0, 0))
    }

    @Test
    fun `the quick mixes follow the model's stem order`() {
        assertEquals(listOf(Stem.DRUMS, Stem.BASS, Stem.OTHER, Stem.VOCALS), Stem.entries.toList())
        assertEquals(0f, StemMixer.Preset.KARAOKE.values[Stem.VOCALS.ordinal])
        assertEquals(1f, StemMixer.Preset.ACAPELLA.values[Stem.VOCALS.ordinal])
        assertEquals(0f, StemMixer.Preset.ACAPELLA.values[Stem.DRUMS.ordinal])
        assertEquals(0f, StemMixer.Preset.NO_BASS.values[Stem.BASS.ordinal])
        assertEquals(0f, StemMixer.Preset.NO_DRUMS.values[Stem.DRUMS.ordinal])
    }

    @Test
    fun `with the mixer off the song passes through untouched`() {
        StemMixer.enabled = false
        val p = StemMixerAudioProcessor()
        p.configure(AudioFormat(44100, 2))
        p.setTrack(1L)
        val input = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder())
        input.putShort(1000).putShort(-1000).putShort(42).putShort(7).flip()
        p.queueInput(input)
        val out = p.getOutput()
        assertEquals(listOf<Short>(1000, -1000, 42, 7), List(4) { out.getShort() })
    }

    @Test
    fun `a stretch not separated yet plays as it is`() {
        StemMixer.enabled = true
        StemMixer.setAll(StemMixer.Preset.KARAOKE.values)
        try {
            val p = StemMixerAudioProcessor()
            p.configure(AudioFormat(44100, 2))
            p.setTrack(987_654_321L) // nothing separated for this id
            val input = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder())
            input.putShort(500).putShort(600).putShort(700).putShort(800).flip()
            p.queueInput(input)
            val out = p.getOutput()
            assertEquals(listOf<Short>(500, 600, 700, 800), List(4) { out.getShort() })
        } finally {
            StemMixer.enabled = false
            StemMixer.setAll(StemMixer.Preset.ALL.values)
        }
    }
}
