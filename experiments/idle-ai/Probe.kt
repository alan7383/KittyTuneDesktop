import com.alananasss.kittytune.audio.*
import com.alananasss.kittytune.audio.ai.*
import com.alananasss.kittytune.data.local.*
import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory
import java.nio.ByteBuffer
import java.io.File

private val pcm = ByteArray(176400) { (it * 31 + 17).toByte() }
private data class Session(val processor: BaseAudioProcessor, val prefs: (PlayerPreferences) -> Unit, val restart: () -> Unit, val seek: (Long) -> Unit)
private data class Sampling(val requests: Int, val bytes: Long, val hashes: List<Int>)

private fun session(before: Boolean): Session = if (before) {
    val p = BeforeProcessor()
    Session(p, p::setPreferences, p::resetForNewTrack, p::notifySeek)
} else {
    val p = AiDetectionAudioProcessor()
    Session(p, p::setPreferences, p::resetForNewTrack, p::notifySeek)
}

private fun Session.feed(seconds: Int) {
    repeat(seconds) {
        val input = ByteBuffer.wrap(pcm)
        processor.queueInput(input)
        check(!input.hasRemaining())
        val output = processor.getOutput()
        check(output.mismatch(ByteBuffer.wrap(pcm)) == -1) { "PCM changed" }
    }
}

private fun track(before: Boolean, badge: Boolean, skip: Boolean, window: Int): Sampling {
    AiDetectionManager.clear()
    val prefs = PlayerPreferences().apply {
        aiShowBadge = badge; aiAutoSkip = skip; aiDetectionWindow = Window(window)
    }
    val s = session(before)
    s.processor.configure(AudioFormat(44100, 2))
    s.prefs(prefs); s.restart()
    s.feed(65)
    s.processor.reset()
    return Sampling(AiDetectionManager.requests, AiDetectionManager.bytes, AiDetectionManager.hashes.toList())
}

private var retained: Any? = null
private fun allocated(before: Boolean): Long {
    val bean = ManagementFactory.getThreadMXBean() as ThreadMXBean
    check(bean.isThreadAllocatedMemorySupported)
    bean.isThreadAllocatedMemoryEnabled = true
    val id = Thread.currentThread().threadId()
    val start = bean.getThreadAllocatedBytes(id)
    retained = Array(32) { if (before) BeforeProcessor() else AiDetectionAudioProcessor() }
    return (bean.getThreadAllocatedBytes(id) - start) / 32
}

fun main() {
    repeat(5) { allocated(true); allocated(false) }
    val rows = mutableListOf<String>()
    val afterRequests = mutableListOf<Int>()
    val afterAllocations = mutableListOf<Long>()
    repeat(8) { pair ->
        for (before in if (pair % 2 == 0) listOf(true, false) else listOf(false, true)) {
            val memory = allocated(before)
            val sampling = track(before, false, false, 4)
            rows += "{\"mode\":\"" + (if (before) "before" else "after") +
                "\",\"allocated_bytes_per_constructor\":" + memory +
                ",\"disabled_requests\":" + sampling.requests +
                ",\"disabled_snapshot_bytes\":" + sampling.bytes + "}"
            if (!before) { afterRequests += sampling.requests; afterAllocations += memory }
        }
    }
    for (window in listOf(1, 4)) {
        for ((badge, skip) in listOf(true to false, false to true)) {
            val old = track(true, badge, skip, window)
            val now = track(false, badge, skip, window)
            check(old == now && now.requests == 6) { "enabled checkpoints changed" }
        }
    }
    AiDetectionManager.clear()
    val s = session(false)
    val prefs = PlayerPreferences().apply { aiShowBadge = true }
    s.processor.configure(AudioFormat(44100, 2)); s.prefs(prefs); s.restart()
    s.feed(2)
    s.seek(25000); s.feed(4)
    check(AiDetectionManager.requests == 1) { "seek sampling failed" }
    prefs.aiShowBadge = false
    s.prefs(prefs); s.restart(); s.feed(8)
    val disabledRequests = AiDetectionManager.requests
    prefs.aiAutoSkip = true
    s.prefs(prefs); s.restart(); s.feed(4)
    check(AiDetectionManager.requests == disabledRequests + 1) { "re-enable failed" }
    s.processor.reset()
    AiDetectionManager.clear()
    AiDetectionManager.loaded = false
    val disabled = session(false)
    disabled.processor.configure(AudioFormat(44100, 2))
    disabled.prefs(PlayerPreferences()); disabled.restart(); disabled.feed(8)
    check(AiDetectionManager.requests == 0 && AiDetectionManager.warms == 0)
    AiDetectionManager.clear()
    AiDetectionManager.loaded = false
    val warm = session(false)
    warm.processor.configure(AudioFormat(44100, 2))
    warm.prefs(PlayerPreferences().apply { aiShowBadge = true })
    warm.restart(); warm.feed(8)
    check(AiDetectionManager.warms == 1 && AiDetectionManager.requests == 0)
    for (flag in listOf("final", "confirmed", "upfront")) {
        AiDetectionManager.clear()
        when (flag) {
            "final" -> AiDetectionManager.final = true
            "confirmed" -> AiDetectionManager.confirmed = true
            else -> AiDetectionManager.upfront = true
        }
        val stopped = session(false)
        stopped.processor.configure(AudioFormat(44100, 2))
        stopped.prefs(PlayerPreferences().apply { aiShowBadge = true })
        stopped.restart(); stopped.feed(8)
        check(AiDetectionManager.requests == 0) { "ignored $flag" }
    }
    val json = rows.joinToString(",\n", "[\n", "\n]\n")
    File("build/results.json").writeText(json)
    println(json)
    check(afterRequests.all { it == 0 }) { "disabled detector still submits inference work: $afterRequests" }
    check(afterAllocations.all { it < 4096 }) { "disabled constructor retains PCM buffer: $afterAllocations" }
    println("PASS: disabled/enabled detection, 1s/4s windows, auto-skip, seek, re-enable and PCM parity")
}
