package com.alananasss.kittytune.audio.ai
import com.alananasss.kittytune.data.local.PlayerPreferences
object AiDetectionManager {
    const val TARGET_SR = 44100
    data class Result(val isAi: Boolean = false)
    class ResultHolder { var value: Result? = null }
    val result = ResultHolder()
    var loaded = true
    var ready = true
    var final = false
    var confirmed = false
    var upfront = false
    var requests = 0
    var bytes = 0L
    var warms = 0
    var seeks = 0
    var hashes = mutableListOf<Int>()
    fun isDetectionWanted(prefs: PlayerPreferences) = prefs.aiShowBadge || prefs.aiAutoSkip
    fun isModelLoaded() = loaded
    fun isModelReady() = ready
    fun isAiConfirmed() = confirmed
    fun isVerdictFinal() = final
    fun isAnalyzingUpfront() = upfront
    fun initAsync() { warms++ }
    fun notifySeek(seconds: Double) { seeks++ }
    fun analyzeAsync(pcmBytes: ByteArray, sampleRate: Int, channelCount: Int) {
        check(sampleRate == 44100 && channelCount == 2)
        requests++; bytes += pcmBytes.size; hashes += pcmBytes.contentHashCode()
    }
    fun clear() {
        loaded = true; ready = true; final = false; confirmed = false; upfront = false
        requests = 0; bytes = 0; warms = 0; seeks = 0; hashes.clear(); result.value = null
    }
}
