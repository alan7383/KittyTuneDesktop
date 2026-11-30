import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.local.FloatingBarLook
import kotlinx.coroutines.*
import java.io.File

private class EmptyApplier : AbstractApplier<Unit>(Unit) {
    override fun insertTopDown(index: Int, instance: Unit) {}
    override fun insertBottomUp(index: Int, instance: Unit) {}
    override fun remove(index: Int, count: Int) {}
    override fun move(from: Int, to: Int, count: Int) {}
    override fun onClear() {}
}

private var frame = 0L
private var sequence = 0
private data class Result(val mode: String, val unrelated: Int, val relevant: Int)

private suspend fun CoroutineScope.measure(mode: String): Result {
    val clock = BroadcastFrameClock()
    val recomposer = Recomposer(coroutineContext + clock)
    val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
    val composition = Composition(EmptyApplier(), recomposer)
    var renders = 0
    var observed: FloatingBarLook? = null
    suspend fun settle() {
        repeat(3) {
            yield()
            Snapshot.sendApplyNotifications()
            yield()
            clock.sendFrame(++frame * 16_666_667L)
            yield()
        }
    }
    try {
        composition.setContent {
            observed = if (mode == "before") rememberBaselineLook() else rememberCurrentLook()
            SideEffect { renders++ }
        }
        settle()
        check(observed == PlayerPreferences().getFloatingBarLook())
        val start = renders
        sequence++
        repeat(200) {
            Prefs.putInt("probe_unrelated_volume", sequence * 1000 + it)
            settle()
        }
        val unrelated = renders - start
        val beforeRelevant = renders
        for ((key, value) in listOf("floating_bar_corner" to 17, "floating_bar_width" to 83, "floating_bar_margin" to 29)) {
            Prefs.putInt(key, value + sequence)
            settle()
            check(observed == PlayerPreferences().getFloatingBarLook()) { "missed $key" }
        }
        Prefs.putBoolean("floating_bar_translucent", !Prefs.getBoolean("floating_bar_translucent", true))
        settle()
        check(observed == PlayerPreferences().getFloatingBarLook())
        val relevant = renders - beforeRelevant
        check(relevant == 4) { "$mode missed setting updates: $relevant" }
        return Result(mode, unrelated, relevant)
    } finally {
        composition.dispose()
        recomposer.close()
        runner.cancelAndJoin()
    }
}

fun main() = runBlocking {
    measure("before")
    measure("after")
    val results = mutableListOf<Result>()
    repeat(8) { pair ->
        for (mode in if (pair % 2 == 0) listOf("before", "after") else listOf("after", "before")) {
            results += measure(mode)
        }
    }
    val json = results.joinToString(",\n", "[\n", "\n]\n") {
        "{\"mode\":\"" + it.mode + "\",\"unrelated_recompositions\":" + it.unrelated +
            ",\"relevant_recompositions\":" + it.relevant + "}"
    }
    File("build/results.json").writeText(json)
    println(json)
    check(results.filter { it.mode == "before" }.all { it.unrelated == 200 })
    check(results.filter { it.mode == "after" }.all { it.unrelated == 0 })
}
