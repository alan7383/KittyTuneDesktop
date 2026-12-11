import com.alananasss.kittytune.audio.*
import com.alananasss.kittytune.audio.automix.TransitionEffectsAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Thirty effects sit in the chain and hardly any is ever on: one that is off must not hold its delay lines. */
class EffectBufferMemoryTest {
    private fun held(processor: Any): Int = processor.javaClass.declaredFields.sumOf { field ->
        field.isAccessible = true
        fun samples(value: Any?): Int = when (value) {
            is FloatArray -> value.size
            is ShortArray -> value.size
            is Array<*> -> value.sumOf(::samples)
            else -> 0
        }
        samples(field.get(processor))
    }

    private fun AudioProcessor.play(): Pair<ByteArray, ByteArray> {
        val input = ByteBuffer.allocateDirect(4096).order(ByteOrder.LITTLE_ENDIAN)
        repeat(2048) { input.putShort((Math.sin(it * 0.05) * 9000).toInt().toShort()) }
        input.flip()
        val before = ByteArray(input.remaining()).also { input.duplicate().get(it) }
        queueInput(input)
        val output = getOutput()
        return before to ByteArray(output.remaining()).also { output.get(it) }
    }

    @Test
    fun `an effect holds its buffers only while it is on`() {
        val effects: List<Pair<AudioProcessor, (Boolean) -> Unit>> = listOf(
            ReverseEchoAudioProcessor().let { it to it::setEnabled }, StadiumAudioProcessor().let { it to it::setEnabled },
            PingPongDelayAudioProcessor().let { it to it::setEnabled }, EmptyMallAudioProcessor().let { it to it::setEnabled },
            ShimmerReverbAudioProcessor().let { it to it::setEnabled }, PartyNextDoorAudioProcessor().let { it to it::setEnabled },
            FlangerAudioProcessor().let { it to it::setEnabled }, ReverbAudioProcessor().let { it to it::setEnabled },
        )
        for ((effect, enable) in effects) {
            val name = effect.javaClass.simpleName
            effect.configure(AudioFormat(44_100, 2))
            effect.play().let { (input, output) -> assertTrue(input.contentEquals(output), "$name must copy while off") }
            assertTrue(held(effect) < 1_000, "$name holds ${held(effect)} samples before it was ever on")
            enable(true)
            effect.flush()
            effect.play()
            assertTrue(held(effect) > 1_000, "$name has no buffers while on")
            enable(false)
            effect.flush()
            effect.play().let { (input, output) -> assertTrue(input.contentEquals(output), "$name must copy once off again") }
            assertTrue(held(effect) < 1_000, "$name kept ${held(effect)} samples after it was turned off")
        }
    }

    @Test
    fun `the transition tail is made by the first transition that needs it`() {
        val tail = TransitionEffectsAudioProcessor()
        tail.configure(AudioFormat(44_100, 2))
        tail.play()
        assertTrue(held(tail) < 1_000)
        tail.setTail(0.8f, 300f, 0.5f)
        tail.play()
        assertEquals(66_150 * 2, held(tail) - 2)
    }
}
