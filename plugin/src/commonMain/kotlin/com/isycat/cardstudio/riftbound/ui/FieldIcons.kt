package com.isycat.cardstudio.riftbound.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.isycat.cardstudio.kit.platform.ConcurrentMap
import com.isycat.cardstudio.kit.platform.getOrPut
import com.isycat.cardstudio.kit.text.MarkupToken
import com.isycat.cardstudio.kit.ui.FieldIcon
import com.isycat.cardstudio.kit.ui.Hover
import com.isycat.cardstudio.kit.ui.MenuGroup
import com.isycat.cardstudio.kit.ui.MenuIcon
import com.isycat.cardstudio.kit.ui.SymbolMenu
import com.isycat.cardstudio.kit.ui.SymbolPicker
import com.isycat.cardstudio.kit.ui.TokenIcons
import com.isycat.cardstudio.riftbound.editor.RulesSuggestions
import com.isycat.cardstudio.riftbound.editor.label
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.Keyword
import com.isycat.cardstudio.riftbound.model.Keywords
import com.isycat.cardstudio.riftbound.model.Symbols
import com.isycat.cardstudio.riftbound.render.TokenPictures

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

    /** The menu of symbols and keywords a card text field's button offers, inserting the one picked. */
    fun picker(): SymbolPicker = SymbolPicker("Symbols and keywords", Icons.Outlined.AddCircleOutline) { onPick ->
        SymbolMenu(MENU_WIDTH) {
            MenuGroup("Energy") { ENERGY.forEach { item(it, "$it energy", onPick) } }
            MenuGroup("Power") {
                Domain.entries.forEach { item(it.slug, "${it.displayName} power", onPick) }
                item(Domain.ANY, "Power of any domain", onPick)
                item("power", "Power", onPick)
            }
            MenuGroup("Symbols") {
                item("might", "Might", onPick)
                item("exhaust", "Exhaust", onPick)
                Symbols.TYPE_ICONS.forEach { item("$it-icon", "${it.replaceFirstChar(Char::uppercase)} icon", onPick) }
            }
            Keywords.Group.entries.forEach { group ->
                MenuGroup(group.label) {
                    Keywords.ALL.filter { it.group == group }.forEach { keyword -> KeywordChip(keyword, onPick) }
                }
            }
        }
    }

    // A symbol to insert, named in its tooltip with what to type for it.
    @Composable
    private fun item(name: String, label: String, onPick: (String) -> Unit) {
        val icon = icon("[$name]") ?: return
        MenuIcon("$label: [$name]", icon) { onPick("[$name]") }
    }

    // A keyword's badge at its own width, to insert; its reminder in the tooltip.
    @Composable
    private fun KeywordChip(keyword: Keyword, onPick: (String) -> Unit) {
        val token = "[${RulesSuggestions.badgeOf(keyword)}]"
        val icon = icon("[${keyword.name}]") ?: return
        val tint = MaterialTheme.colorScheme.onSurface
        Hover(keyword.reminder?.let { "$token ${it.replace("{n}", "1").replace("{cost}", "…")}" } ?: token) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onPick(token) }
                    .pointerHoverIcon(PointerIcon.Hand)
                    .padding(3.dp),
            ) {
                Canvas(Modifier.size(width = (BADGE_HEIGHT.value * icon.aspect).dp, height = BADGE_HEIGHT)) {
                    icon.draw(this, Rect(Offset.Zero, Size(size.width, size.height)), tint)
                }
            }
        }
    }

    private companion object {
        val MENU_WIDTH = 340.dp
        val BADGE_HEIGHT = 18.dp
        val ENERGY = (0..12).map { "$it" } + "X"
    }
}
