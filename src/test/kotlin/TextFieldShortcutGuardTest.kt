import java.io.File
import org.junit.Test
import kotlin.test.assertTrue

/**
 * Every text field in the app has to opt out of the keyboard shortcuts, and this is what remembers (issue #33).
 *
 * ## The bug this exists for
 *
 * "Écrire sur le truc où on écrit sur le mix, ça prend les raccourcis."
 *
 * The window handles shortcuts in `onPreviewKeyEvent`, which runs *before* the focused component sees the key —
 * that is deliberate, because Escape and the media keys have to work whatever has focus. The guard against
 * stealing somebody's typing is `TextInputTracker`, and a field only appears in it if it was written with
 * `Modifier.trackTextInput()`.
 *
 * Which makes the guard opt-in, and opt-in guards are forgotten. When he reported it the mix's artist field was
 * missing it — along with **forty others**: the whole upload screen, the proxy settings, the sync settings,
 * playlist editing, the trim dialog, the Yandex token box. Typing a playlist name pressed L for like, S for
 * shuffle and space for pause.
 *
 * ## Why this is a test and not a comment
 *
 * Adding the modifier forty-one times fixes today. It does nothing about the forty-second field, which somebody
 * will write next month without knowing this paragraph exists — and the symptom is subtle enough to ship: the
 * text mostly arrives, and only some letters do something strange.
 *
 * So the invariant is checked instead of documented. A source scan is an unusual shape for a unit test, but it is
 * the only thing that can see this: the modifier is invisible at runtime without an instrumented UI harness, and
 * the rule is about source code rather than behaviour.
 */
class TextFieldShortcutGuardTest {

    private val textFieldCall = Regex("""\b(OutlinedTextField|BasicTextField|TextField)\s*\(""")

    @Test
    fun `every text field opts out of the keyboard shortcuts`() {
        val offenders = mutableListOf<String>()

        sourceFiles().forEach { file ->
            unguardedTextFieldLines(file.readText()).forEach { line ->
                offenders += "${file.name}:$line"
            }
        }

        assertTrue(
            offenders.isEmpty(),
            "these text fields will steal keystrokes as shortcuts — add Modifier.trackTextInput():\n" +
                offenders.joinToString("\n") { "  $it" },
        )
    }

    @Test
    fun `a guard after a long parameter list is still found`() {
        val source = "OutlinedTextField(\nplaceholder = {\n" +
            "Text(\"a long placeholder\")\n".repeat(80) +
            "},\nmodifier = Modifier.trackTextInput(),\n)"
        assertTrue(unguardedTextFieldLines(source).isEmpty())
    }

    @Test
    fun `a later guarded field cannot hide an unguarded field`() {
        val source = "TextField(value = query)\n" +
            "OutlinedTextField(modifier = Modifier.trackTextInput())"
        assertTrue(unguardedTextFieldLines(source) == listOf(1))
    }

    @Test
    fun `comments and string literals neither add fields nor supply guards`() {
        val source = "// TextField(\n" +
            "val example = \"BasicTextField(\"\n" +
            "TextField(value = \"Modifier.trackTextInput()\", /* trackTextInput() */)"
        assertTrue(unguardedTextFieldLines(source) == listOf(3))
    }

    @Test
    fun `parentheses in literals and nested comments do not truncate a call`() {
        val quotes = "\"\"\""
        val source = "OutlinedTextField(\n" +
            "placeholder = { Text(\"closing ) and escaped \\\" quote\") },\n" +
            "value = " + quotes + ") raw string (" + quotes + ",\n" +
            "/* outer ) /* nested ( */ still a comment ) */\n" +
            "modifier = Modifier.trackTextInput(),\n)"
        assertTrue(unguardedTextFieldLines(source).isEmpty())
    }

    private fun unguardedTextFieldLines(source: String): List<Int> {
        val code = codeOnly(source)
        return textFieldCall.findAll(code).mapNotNull { call ->
            var end = call.range.last + 1
            var depth = 1
            while (end < code.length && depth > 0) {
                when (code[end++]) {
                    '(' -> depth++
                    ')' -> depth--
                }
            }
            assertTrue(depth == 0, "unterminated text field call at offset ${call.range.first}")
            val body = code.substring(call.range.first, end)
            if (Regex("""\.\s*trackTextInput\s*\(""").containsMatchIn(body)) null
            else source.take(call.range.first).count { it == '\n' } + 1
        }.toList()
    }

    // Preserve offsets and newlines while masking literals and comments. Parentheses inside
    // them must not end a call, and a quoted/commented guard must not make a field pass.
    private fun codeOnly(source: String): String {
        val code = source.toCharArray()
        var index = 0
        while (index < source.length) {
            val start = index
            when {
                source.startsWith("//", index) -> {
                    index = source.indexOf('\n', index).let { if (it < 0) source.length else it }
                }
                source.startsWith("/*", index) -> {
                    index += 2
                    var depth = 1
                    while (index < source.length && depth > 0) {
                        when {
                            source.startsWith("/*", index) -> { depth++; index += 2 }
                            source.startsWith("*/", index) -> { depth--; index += 2 }
                            else -> index++
                        }
                    }
                }
                source.startsWith("\"\"\"", index) -> {
                    index = source.indexOf("\"\"\"", index + 3)
                        .let { if (it < 0) source.length else it + 3 }
                }
                source[index] == '"' || source[index] == '\'' -> {
                    val quote = source[index++]
                    while (index < source.length) {
                        val char = source[index++]
                        if (char == '\\' && index < source.length) index++
                        else if (char == quote) break
                    }
                }
                else -> { index++; continue }
            }
            for (position in start until index) {
                if (code[position] != '\n') code[position] = ' '
            }
        }
        return String(code)
    }

    private fun sourceFiles(): List<File> {
        val root = File("src/main/kotlin")
        assertTrue(root.isDirectory, "expected to run from the project root, got ${root.absolutePath}")
        return root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            // The modifier's own definition, which naturally mentions no field.
            .filterNot { it.name == "TextInputTracker.kt" }
            .toList()
    }
}
