import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Opening a page that was never declared closes the whole app, and nothing says so before the button is pressed. */
class NavigationRoutesTest {
    @Test
    fun `every page the app opens by name exists`() {
        val source = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }
        fun names(pattern: String) =
            Regex(pattern).findAll(source).map { it.groupValues[1].substringBefore('/').substringBefore('?') }.toSet()

        val declared = names("""\bcomposable\(\s*(?:route\s*=\s*)?"([^"]+)"""")
        val opened = names("""\bnavController\.navigate\(\s*"([^"$]+)""")
        assertTrue(declared.size > 20 && opened.size > 10, "The pages could not be read: $declared, $opened")
        assertEquals(emptySet(), opened - declared)
    }
}
