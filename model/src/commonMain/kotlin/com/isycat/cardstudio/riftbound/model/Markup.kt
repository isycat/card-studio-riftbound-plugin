package com.isycat.cardstudio.riftbound.model

import com.isycat.cardstudio.kit.text.IconMarkup
import com.isycat.cardstudio.kit.text.MarkupToken

/**
 * The inline markup every card text uses, the same as the other card plugins: a symbol's or keyword's name between
 * square brackets, `[2]` for two energy, `[fury]` for a Fury power, `[might]`, `[exhaust]`, and keywords as their
 * badges, `[Accelerate]`, `[Shield 2]`, `[Level 6]`. Curly brackets work the same way, so text copied from card
 * databases (`{energy:1}{power:fury}`) draws as it is. `\[` and `\{` are literal brackets. Which names exist is up to
 * [Symbols], so a lowercase token nothing knows (`[bla]`) is shown as the text it is.
 *
 * A token's name is one line of letters, digits and [TOKEN_PUNCTUATION]: slashes, spaces, signs, apostrophes, a badge's
 * colour (`[Name#21705B]`) and the arrows keyword badges end in (`[>]`, `[>>]`). The colon is part of the name
 * (`energy:1`), which [Symbols] reads.
 */
object Markup : IconMarkup(TOKEN_PUNCTUATION) {
    /**
     * [text] with every symbol and keyword token written the editor's way: square brackets and full names (`{power:fury}`
     * and `[fur]` both become `[fury]`, `{energy:2}` becomes `[2]`, `[accelerate]` becomes `[Accelerate]`). Tokens that
     * are neither, and everything else, are left as they are.
     */
    fun canonical(text: String): String {
        val parts = parse(text)
        if (parts.none { it is MarkupToken }) return text
        val out = StringBuilder()
        var at = 0
        parts.filterIsInstance<MarkupToken>().forEach { token ->
            out.append(text, at, token.range.first)
            out.append(Symbols.canonical(token))
            at = token.range.last + 1
        }
        out.append(text, at, text.length)
        return out.toString()
    }
}

private const val TOKEN_PUNCTUATION = "/+-−_.:'’!>?# "
