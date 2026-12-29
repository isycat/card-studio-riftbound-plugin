package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.riftbound.model.Tags
import com.isycat.compose.ditto.CaretOffer
import com.isycat.compose.ditto.Suggestion

/**
 * The tags field's words: tags are written with commas between them (`Ahri, Ionia`), and the one being typed is offered
 * the tags printed cards use that start the same way, each put in with a comma after it, ready for the next.
 */
object TagSuggestions {
    fun at(text: String, caret: Int): List<CaretOffer> {
        val start = text.lastIndexOf(',', caret - 1) + 1
        val typed = text.substring(start, caret)
        val word = typed.trimStart()
        if (word.isEmpty()) return emptyList()
        val first = caret - word.length
        val end = text.indexOf(',', caret).let { if (it < 0) text.length else it }
        val others = split(text.removeRange(start, end)).map { it.lowercase() }.toSet()
        // A tag before others takes their comma with it, and puts it back.
        val replaces = if (end < text.length) first..end else first until end
        return Tags.KNOWN
            .filter { it.lowercase().startsWith(word.lowercase()) && it.lowercase() != word.lowercase() && it.lowercase() !in others }
            .take(MAX_OFFERED)
            .map { CaretOffer(Suggestion(it, if (it in Tags.REGIONS) "Region" else ""), replaces, "$it, ") }
    }

    /** The tags in [text], written with commas between them. */
    fun split(text: String): List<String> = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** [tags] written the field's way. */
    fun join(tags: List<String>): String = tags.joinToString(", ")

    private const val MAX_OFFERED = 8
}
