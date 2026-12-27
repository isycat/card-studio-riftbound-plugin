package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.riftbound.TestCards
import com.isycat.cardstudio.riftbound.session
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every undo step this maker makes has a name of its own, as the app's Undo shows it ("Undo Change name"), never the
 * kit's "Edit card". Read from the maker's sources: each key its fields record edits under, and each edit without one.
 */
class StepNamesTest {
    private val sources = File("src/commonMain/kotlin").walk().filter { it.extension == "kt" }.toList()

    // An edit call and what follows it up to its block: `.edit(...) {` or `.edit {`.
    private val call = Regex("""\.edit(\([^{]*\))?\s*\{""")
    private val literal = Regex("""\b(edit|info|misc|labels)\(\s*(key = )?"([^"]*)"""")

    // A key that is a variable (`edit(property)`, `edit(Parts.ADVENTURE + property)`): its callers' literals are checked.
    private val variableKey = Regex("""\(\s*[a-zA-Z.]+( \+ [a-zA-Z]+)?\s*[,)]""")

    private fun named(args: String) = args.contains("name =") || args.contains('"') || variableKey.containsMatchIn(args)

    @Test
    fun `every edit without a key names its step`() {
        val unnamed = sources.flatMap { file ->
            call.findAll(file.readText())
                .filter { match -> !named(match.groupValues[1]) }
                .map { "${file.name}: ${it.value}" }
                .toList()
        }
        assertEquals(emptyList(), unnamed, "edits that would show as \"Edit card\"")
    }

    @Test
    fun `every key an edit is recorded under has a name`() {
        val keys = sources.flatMap { file ->
            literal.findAll(file.readText()).map { match ->
                val key = match.groupValues[3].replace(Regex("""\$\{[^}]*}|\$[a-zA-Z]+"""), "0")
                when (match.groupValues[1]) {
                    "misc" -> "misc:$key"
                    "labels" -> "misc:labels:$key"
                    else -> key
                }
            }.toList()
        }.distinct()
        assertTrue(keys.size > 10, "the scan found the fields' keys: $keys")
        assertEquals("Change might", TestCards.unit.session().editor.stepName("might"), "the editor names its steps")
        val unnamed = keys.filter { key -> StepNames.of(key).let { it == null || it == "Edit card" } && !generic(key) }
        assertEquals(emptyList(), unnamed, "keys with no step name of this maker's")
    }

    // A key with only a placeholder after its prefix (`misc:$property`): the calls that fill it in are checked instead.
    private fun generic(key: String): Boolean = key.split(':').drop(1).all { it == "0" } && key.contains(':')
}
