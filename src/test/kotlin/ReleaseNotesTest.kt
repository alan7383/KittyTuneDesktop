import com.alananasss.kittytune.ui.main.ReleaseNotePart.Image
import com.alananasss.kittytune.ui.main.ReleaseNotePart.Line
import com.alananasss.kittytune.ui.main.releaseNoteParts
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReleaseNotesTest {
    @Test
    fun `images are drawn and HTML is dropped`() {
        val notes = """
            <p align="center">
              <a href="https://x.y/z"><img src="https://x.y/banner.png" width="760"/></a>
            </p>
            ## KittyTune 2.1 is here![](https://x.y/new.png)
            - **Less** than 3 < 4 and [a link](https://x.y)
        """.trimIndent()
        assertEquals(
            listOf(Image("https://x.y/banner.png"), Line("## KittyTune 2.1 is here!"), Image("https://x.y/new.png"),
                Line("- **Less** than 3 < 4 and [a link](https://x.y)")),
            releaseNoteParts(notes),
        )
    }

    /** 2.0.0 and older show every line as text, with links as [label](url): nothing else may be in there. */
    @Test
    fun `the notes of 2_1 read well in the versions that update to it`() {
        val shown = File(".github/release-notes/v2.1.0.md").readText().replace(Regex("""\[(.*?)]\((https?://[^\s)]+)\)"""), "$1")
        assertTrue(shown.startsWith("## KittyTune 2.1 is here!\n"), shown.take(80))
        assertFalse(Regex("""</?[a-z]|]\(|!\[""").containsMatchIn(shown), "markup would show as text")
    }
}
