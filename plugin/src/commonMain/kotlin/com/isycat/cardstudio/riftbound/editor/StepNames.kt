package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.kit.editor.StepNames as KitStepNames

/**
 * Names of this maker's undo steps, made from the keys its fields record edits under (`might`, `design:domains`,
 * `misc:backdrop`); null for a key the kit names ([KitStepNames]).
 */
internal object StepNames {
    private val fields = mapOf(
        "name" to "Change name",
        "subtitle" to "Change subtitle",
        "energy" to "Change energy cost",
        "power" to "Change power cost",
        "power-domain" to "Change power domain",
        "might" to "Change might",
        "tags" to "Change tags",
        "rules" to "Change rules text",
        "equipment" to "Change equipment text",
        "flavor" to "Change flavor text",
        "artist" to "Change artist",
        "copyright" to "Change copyright",
        "language" to "Change language",
        "number" to "Change collector number",
        "rarity" to "Change rarity",
        "set" to "Change set",
        "style" to "Change text style",
    )

    fun of(key: Any?): String? {
        val parts = key?.toString()?.split(':')?.filter { it.isNotBlank() && it.toIntOrNull() == null && it != "null" }.orEmpty()
        val first = parts.firstOrNull() ?: return null
        val rest = parts.drop(1).joinToString(" ") { KitStepNames.words(it) }
        return when (first) {
            "design", "misc" -> if (rest.isEmpty()) null else "Change $rest"
            else -> fields[first]
        }
    }
}
