import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.compositeOver
import com.alananasss.kittytune.data.theme.ThemePalettes
import com.alananasss.kittytune.ui.setup.*
import com.alananasss.kittytune.ui.theme.previewScheme
import com.materialkolor.PaletteStyle
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SetupColorsTest {
    private fun schemes(): Sequence<Pair<String, ColorScheme>> = sequence {
        for ((dark, black) in listOf(false to false, true to false, true to true)) {
            for (seed in listOf(0xFF1565C0, 0xFF2962FF, 0xFFD81B60, 0xFFFFB300, 0xFF2E7D32, 0xFF455A64, 0xFF8080FF)) for (style in PaletteStyle.entries) for (spec in listOf("SPEC_2021", "SPEC_2025"))
                yield("$style $spec ${seed.toString(16)} dark=$dark black=$black" to previewScheme(dark, black, seed.toInt(), style.name, null, emptyMap(), spec))
            for (palette in ThemePalettes.all) if (palette.has(dark)) yield("${palette.id} dark=$dark black=$black" to previewScheme(dark, black, 0, "TonalSpot", palette.id, emptyMap()))
        }
    }

    @Test fun `logos and words show on their card in every theme`() {
        var moved = 0
        val faults = schemes().flatMap { (name, cs) ->
            if (contrast(cs.primary, cs.primaryContainer) < SEEN) moved++
            sequence {
                for ((kind, stage) in listOf("primary" to cs.stage(), "secondary" to cs.secondaryStage())) {
                    val mark = contrast(stage.mark, stage.ground)
                    if (mark < SEEN) yield("$name: $kind mark at $mark")
                    val words = contrast(quieter(stage.ink, stage.ground).compositeOver(stage.ground), stage.ground)
                    if (words < SEEN) yield("$name: $kind words at $words")
                    val onMark = contrast(stage.onMark, stage.mark)
                    if (onMark < SEEN) yield("$name: $kind button label at $onMark")
                }
            }
        }.toList()
        println("SETUP COLORS: $moved themes of ${schemes().count()} take the secondary card")
        assertTrue(moved > 0, "The themes that made this necessary must be among the ones tried")
        assertEquals(emptyList(), faults.take(20), "${faults.size} faults")
    }
}
