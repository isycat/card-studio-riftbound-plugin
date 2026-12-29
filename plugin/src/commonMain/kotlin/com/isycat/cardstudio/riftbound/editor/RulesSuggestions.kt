package com.isycat.cardstudio.riftbound.editor

import androidx.compose.ui.graphics.painter.Painter
import com.isycat.cardstudio.riftbound.model.Keyword
import com.isycat.cardstudio.riftbound.model.Keywords
import com.isycat.cardstudio.riftbound.model.Markup
import com.isycat.cardstudio.riftbound.model.Symbols
import com.isycat.compose.ditto.CaretOffer
import com.isycat.compose.ditto.Suggestion

/**
 * What a card text field offers as it's typed: while a token is being typed (`[sh`), the keywords and symbols whose
 * names start that way; and after a keyword's badge (and its cost, for one that takes a cost) and a space, its
 * reminder text, as printed cards give it.
 */
object RulesSuggestions {
    /** What to offer at [caret] in [text]; [picture] gives the picture a token (`[shield 1]`) prints as. */
    fun at(text: String, caret: Int, picture: (token: String) -> Painter? = { null }): List<CaretOffer> =
        typing(text, caret, picture) ?: reminder(text, caret)

    // The token being typed: an open bracket before the caret, and only a token's characters between.
    private fun typing(text: String, caret: Int, picture: (String) -> Painter?): List<CaretOffer>? {
        val open = text.lastIndexOf('[', caret - 1).takeIf { it >= 0 } ?: return null
        val typed = text.substring(open + 1, caret)
        if (typed.isBlank() || typed.any { it == ']' || it == '\n' }) return null
        val close = text.indexOf(']', caret).takeIf { it >= 0 && text.substring(caret, it).none { c -> c == '[' || c == '\n' } }
        // A finished token the caret has only been put into already says what it means.
        if (close != null && Symbols.resolve(text.substring(open + 1, close)) != null) return null
        val replaces = open..(close ?: (caret - 1))
        val key = typed.trim().lowercase()
        fun token(token: String, detail: String) = CaretOffer(Suggestion(token, detail, picture = picture(token)), replaces, "$token ")
        val keywords = Keywords.ALL.filter { it.name.lowercase().startsWith(key) }.map { keyword ->
            token("[${badgeOf(keyword)}]", keyword.group.label)
        }
        val symbols = Symbols.ALL.filter { it.canonical.lowercase().startsWith(key) && it.kind != Symbols.Kind.ENERGY }.map { symbol ->
            token("[${symbol.canonical}]", describe(symbol))
        }
        return (keywords + symbols).take(MAX_OFFERED).takeIf { it.isNotEmpty() }
    }

    // A keyword's reminder, offered after its badge and a space: `[Shield 2] ` offers `(+2 [might] while I'm a defender.)`.
    private fun reminder(text: String, caret: Int): List<CaretOffer> {
        val ready = caret > 0 && text[caret - 1] == ' ' && !text.substring(caret).trimStart().startsWith("(")
        val line = text.substring(text.lastIndexOf('\n', caret - 1) + 1, caret)
        return listOfNotNull(
            if (ready) {
                reminderAfter(line)?.let {
                    CaretOffer(Suggestion(it, "Reminder"), caret until caret, "$it ")
                }
            } else {
                null
            },
        )
    }

    // The reminder of the last keyword badge on [line], its number and cost filled in. What may come after the badge
    // is its cost, for a keyword that takes one, and nothing otherwise.
    private fun reminderAfter(line: String): String? {
        val badge = Markup.tokens(line).lastOrNull { Symbols.resolve(it) is Symbols.Badge } ?: return null
        val keyword = Keywords.of(KEYWORD_NAME.find(badge.name)?.groupValues?.get(1) ?: badge.name)
        val reminder = keyword?.reminder ?: return null
        val after = line.substring(badge.range.last + 1).trim()
        val cost = after.takeIf { keyword.name in Keywords.TAKES_COST }.orEmpty()
        val number = NUMBER.find(badge.name)?.groupValues?.get(1) ?: "1"
        val fits = after == cost && ("{cost}" !in reminder || cost.isNotEmpty())
        return if (fits) reminder.replace("{n}", number).replace("{cost}", cost) else null
    }

    /** The badge [keyword] is written as when it's picked: a numbered keyword with a 1 to change. */
    fun badgeOf(keyword: Keyword): String = if (keyword.numbered) "${keyword.name} 1" else keyword.name

    private fun describe(symbol: Symbols.Symbol): String = when (symbol.kind) {
        Symbols.Kind.POWER -> "Power"
        Symbols.Kind.TYPE -> "Type icon"
        else -> "Symbol"
    }

    private const val MAX_OFFERED = 8
    private val NUMBER = Regex("""\s(\d+|X)$""")
    private val KEYWORD_NAME = Regex("""^(.*?)\s+(\d+|X)$""")
}

/** What a keyword group is called where the editor lists keywords. */
val Keywords.Group.label: String
    get() = when (this) {
        Keywords.Group.GREEN -> "Timing"
        Keywords.Group.PINK -> "Combat"
        Keywords.Group.GREY -> "Actions"
        Keywords.Group.YELLOW -> "Conditions"
    }
