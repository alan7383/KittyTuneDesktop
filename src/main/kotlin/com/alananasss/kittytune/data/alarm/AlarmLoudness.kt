package com.alananasss.kittytune.data.alarm

import com.alananasss.kittytune.utils.Logger
import com.sun.jna.Function
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Guid.CLSID
import com.sun.jna.platform.win32.Guid.IID
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.WTypes
import com.sun.jna.ptr.FloatByReference
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.util.concurrent.TimeUnit

/**
 * A phone has a volume for its alarms. A computer has one for everything, and it may well be muted since last night:
 * for as long as an alarm rings the output is audible, then it is put back as it was.
 */
internal class AlarmLoudness private constructor(private val before: Output, private val raised: Output) {
    /** The computer's own volume, 0 to 1. */
    data class Output(val volume: Float, val muted: Boolean)

    /** Puts the volume back, unless somebody has changed it since: theirs is the one to keep. */
    fun restore() {
        val now = read() ?: return
        if (kotlin.math.abs(now.volume - raised.volume) < 0.02f && now.muted == raised.muted) write(before)
    }

    companion object {
        const val AUDIBLE = 0.4f
        private val os = System.getProperty("os.name").lowercase()

        /** Null when it is loud enough already, or when the system does not say. Blocking. */
        fun ensure(): AlarmLoudness? {
            val before = read() ?: return null
            val raised = audible(before) ?: return null
            write(raised)
            return AlarmLoudness(before, raised)
        }

        internal fun audible(now: Output): Output? =
            Output(maxOf(now.volume, AUDIBLE), muted = false).takeIf { it != now }

        private fun read(): Output? = runCatching {
            when {
                os.contains("win") -> windows { it.read() }
                os.contains("mac") -> parseMac(run("osascript", "-e", "get volume settings"))
                else -> parsePactl(run("pactl", "get-sink-volume", "@DEFAULT_SINK@"), run("pactl", "get-sink-mute", "@DEFAULT_SINK@"))
                    ?: parseWpctl(run("wpctl", "get-volume", "@DEFAULT_AUDIO_SINK@"))
            }
        }.onFailure { Logger.w("AlarmLoudness", "Volume unknown: $it") }.getOrNull()

        private fun write(output: Output) {
            val percent = (output.volume * 100).toInt()
            runCatching {
                when {
                    os.contains("win") -> windows { it.write(output) }
                    os.contains("mac") -> run("osascript", "-e", "set volume output volume $percent output muted ${output.muted}")
                    else -> {
                        val mute = if (output.muted) "1" else "0"
                        if (run("pactl", "set-sink-volume", "@DEFAULT_SINK@", "$percent%") != null) {
                            run("pactl", "set-sink-mute", "@DEFAULT_SINK@", mute)
                        } else {
                            run("wpctl", "set-volume", "@DEFAULT_AUDIO_SINK@", "$percent%")
                            run("wpctl", "set-mute", "@DEFAULT_AUDIO_SINK@", mute)
                        }
                    }
                }
            }.onFailure { Logger.w("AlarmLoudness", "Volume not set: $it") }
        }

        internal fun parsePactl(volume: String?, mute: String?): Output? {
            // The loudest channel: a balance pushed to one side is still heard.
            val percent = Regex("""(\d+)%""").findAll(volume ?: return null).maxOfOrNull { it.groupValues[1].toInt() } ?: return null
            return Output(percent / 100f, muted = mute.orEmpty().trim().substringAfterLast(' ') == "yes")
        }

        internal fun parseWpctl(text: String?): Output? {
            val volume = Regex("""Volume: ([\d.]+)""").find(text ?: return null)?.groupValues?.get(1)?.toFloatOrNull() ?: return null
            return Output(volume, "[MUTED]" in text)
        }

        /** `output volume:50, input volume:75, alert volume:100, output muted:false`; "missing value" for an output without a volume. */
        internal fun parseMac(text: String?): Output? {
            val volume = Regex("""output volume:(\d+)""").find(text ?: return null)?.groupValues?.get(1)?.toInt() ?: return null
            return Output(volume / 100f, "output muted:true" in text)
        }

        private fun run(vararg command: String): String? = runCatching {
            // Words are looked for in the answer: it has to come in English.
            val process = ProcessBuilder(*command).apply { environment()["LC_ALL"] = "C" }
                .redirectError(ProcessBuilder.Redirect.DISCARD).start()
            val text = process.inputStream.bufferedReader().readText()
            if (process.waitFor(3, TimeUnit.SECONDS) && process.exitValue() == 0) text else null
        }.getOrNull()

        // --- Windows: IAudioEndpointVolume of the default output, called by its place in the table -------------

        private class Endpoint(private val pointer: Pointer) {
            fun read(): Output {
                val volume = FloatByReference()
                val muted = IntByReference()
                check(call(pointer, 9, volume) >= 0 && call(pointer, 15, muted) >= 0) { "no answer" }
                return Output(volume.value, muted.value != 0)
            }

            fun write(output: Output) {
                call(pointer, 7, output.volume, Pointer.NULL)
                call(pointer, 14, if (output.muted) 1 else 0, Pointer.NULL)
            }
        }

        private fun call(self: Pointer, index: Int, vararg arguments: Any?): Int {
            val table = self.getPointer(0)
            return Function.getFunction(table.getPointer(index.toLong() * com.sun.jna.Native.POINTER_SIZE), Function.ALT_CONVENTION)
                .invokeInt(arrayOf(self, *arguments))
        }

        private fun <T> windows(use: (Endpoint) -> T): T {
            val entered = Ole32.INSTANCE.CoInitializeEx(Pointer.NULL, Ole32.COINIT_MULTITHREADED).toInt() >= 0
            val open = mutableListOf<Pointer>()
            try {
                fun got(result: Int, to: PointerByReference): Pointer {
                    check(result >= 0) { "0x${Integer.toHexString(result)}" }
                    return to.value.also(open::add)
                }
                val enumerator = PointerByReference().let {
                    got(
                        Ole32.INSTANCE.CoCreateInstance(
                            CLSID("{BCDE0395-E52F-467C-8E3D-C4579291692E}"), null, WTypes.CLSCTX_ALL,
                            IID("{A95664D2-9614-4F35-A746-DE8DB63617E6}"), it,
                        ).toInt(), it,
                    )
                }
                val device = PointerByReference().let { got(call(enumerator, 4, 0, 1, it), it) }
                val id = IID("{5CDF2C82-841E-4546-9722-0CF74078229A}").apply { write() }
                val endpoint = PointerByReference().let { got(call(device, 3, id.pointer, WTypes.CLSCTX_ALL, Pointer.NULL, it), it) }
                return use(Endpoint(endpoint))
            } finally {
                open.asReversed().forEach { call(it, 2) }
                if (entered) Ole32.INSTANCE.CoUninitialize()
            }
        }
    }
}
