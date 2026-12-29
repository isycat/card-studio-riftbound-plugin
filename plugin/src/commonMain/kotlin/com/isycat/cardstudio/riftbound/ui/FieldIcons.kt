package com.isycat.cardstudio.riftbound.ui

import androidx.compose.ui.graphics.toComposeImageBitmap
import com.isycat.cardstudio.kit.platform.ConcurrentMap
import com.isycat.cardstudio.kit.platform.getOrPut
import com.isycat.cardstudio.kit.text.MarkupToken
import com.isycat.cardstudio.kit.ui.FieldIcon
import com.isycat.cardstudio.kit.ui.SymbolPicker
import com.isycat.cardstudio.kit.ui.TokenIcons
import com.isycat.cardstudio.kit.ui.symbolPick
import com.isycat.cardstudio.riftbound.editor.RulesSuggestions
import com.isycat.cardstudio.riftbound.editor.label
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.Keyword
import com.isycat.cardstudio.riftbound.model.Keywords
import com.isycat.cardstudio.riftbound.model.Symbols
import com.isycat.cardstudio.riftbound.render.TokenPictures
import com.isycat.compose.ditto.Pick
import com.isycat.compose.ditto.PickGroup

/**
 * The pictures card text fields show in place of tokens: symbols and keyword badges drawn as the card prints them
 * ([TokenPictures]), each made once.
 */
class FieldIcons(private val pictures: TokenPictures) : TokenIcons {
    private class Kept(val icon: FieldIcon?)

    private val kept = ConcurrentMap<String, Kept>()

    override fun resolve(token: MarkupToken): FieldIcon? = icon(token.source)

    /** The icon for [token] as written (`[fury]`), or null when it's plain text. */
    fun icon(token: String): FieldIcon? = kept.getOrPut(token) {
        Kept(pictures.of(token)?.let { FieldIcon(it.image.toComposeImageBitmap(), it.tinted) })
    }.icon

    /** The symbols and keywords a card text field's button offers, inserting the one picked. */
    fun picker(): SymbolPicker = SymbolPicker("Symbols and keywords") {
        listOf(
            PickGroup("Energy", ENERGY.mapNotNull { pick(it, "$it energy") }),
            PickGroup(
                "Power",
                Domain.entries.mapNotNull { pick(it.slug, it.displayName) } +
                    listOfNotNull(pick(Domain.ANY, "Any domain"), pick("power", "Power")),
            ),
            PickGroup(
                "Symbols",
                listOfNotNull(pick("might", "Might"), pick("exhaust", "Exhaust")) +
                    Symbols.TYPE_ICONS.mapNotNull { pick("$it-icon", "${it.replaceFirstChar(Char::uppercase)} icon") },
            ),
        ) + Keywords.Group.entries.map { group ->
            PickGroup(group.label, Keywords.ALL.filter { it.group == group }.mapNotNull(::pick))
        }
    }

    // A symbol to insert, with what to type for it in its tooltip.
    private fun pick(name: String, label: String): Pick<String>? = icon("[$name]")?.let { symbolPick("[$name]", label, it) }

    // A keyword's badge to insert, with its reminder in the tooltip.
    private fun pick(keyword: Keyword): Pick<String>? {
        val token = "[${RulesSuggestions.badgeOf(keyword)}]"
        val icon = icon("[${keyword.name}]") ?: return null
        val reminder = keyword.reminder?.replace("{n}", "1")?.replace("{cost}", "…")
        return symbolPick(token, keyword.name, icon, if (reminder == null) token else "$token $reminder")
    }

    private companion object {
        val ENERGY = (0..12).map { "$it" } + "X"
    }
}
