package com.isycat.cardstudio.riftbound.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.isycat.cardstudio.kit.ui.OnCardEdit
import com.isycat.cardstudio.kit.ui.OnCardFields
import com.isycat.cardstudio.kit.ui.PanelField
import com.isycat.cardstudio.kit.ui.PickOption
import com.isycat.cardstudio.kit.ui.Unlabelled
import com.isycat.cardstudio.riftbound.model.CardType
import com.isycat.cardstudio.riftbound.model.Rarity
import com.isycat.cardstudio.riftbound.plugin.EditorSession

/**
 * What each of a card's text fields opens when it's clicked where it's printed: the row the Text panel uses for it, its
 * label left out (the editor's header names the field). Fields are named as the renderer's hit map names them.
 */
internal class CardFieldEdits(private val session: EditorSession) : OnCardFields {
    override fun edits(field: String): Boolean = field in FIELDS

    /** The two ends of the bottom line are edited together. */
    override fun editorOf(field: String): String = if (field.startsWith(INFO)) "info" else field

    override fun partOf(field: String): String = if (field.startsWith(INFO)) field else field.substringBefore(':')

    override fun of(field: String, onClose: () -> Unit): OnCardEdit? {
        if (!edits(field)) return null
        val editor = session.editor
        val card = editor.card
        val design = card.design
        return when (field) {
            "name" -> text("Name", "name", card.name, symbols = false, placeholder = NAMES[design.type]) { v ->
                editor.edit("name") { it.copy(name = v) }
            }
            "subtitle" -> {
                val label = when {
                    design.type == CardType.LEGEND -> "Champion"
                    design.champion -> "Title"
                    else -> "Subtitle"
                }
                text(label, "subtitle", card.subtitle, symbols = false) { v -> editor.edit("subtitle") { it.copy(subtitle = v) } }
            }
            "energy" ->
                panel("Energy", SMALL) {
                    PanelField(card.energy, { v ->
                        editor.edit("energy") { it.copy(energy = v.trim().uppercase().take(ENERGY_MAX)) }
                    }, fills(), placeholder = "e.g. 3", onSubmit = onClose)
                }
            "might" ->
                panel("Might", SMALL) {
                    PanelField(card.might, { v ->
                        editor.edit("might") { it.copy(might = v.trim().removePrefix("+").take(MIGHT_MAX)) }
                    }, fills(), placeholder = "e.g. 4", onSubmit = onClose)
                }
            "tags" ->
                panel("Tags", 360.dp) {
                    Unlabelled { TagsField(card.tags, session.fieldIcons) { v -> editor.edit("tags") { it.copy(tags = v) } } }
                }
            "rules" -> text("Rules text", "rules", card.rules, singleLine = false) { v -> editor.edit("rules") { it.copy(rules = v) } }
            "equipment" ->
                text("Equipment", "equipment", card.equipment, singleLine = false) { v ->
                    editor.edit("equipment") { it.copy(equipment = v) }
                }
            "flavor" -> text("Flavour", "flavor", card.flavor, singleLine = false, symbols = false) { v ->
                editor.edit("flavor") { it.copy(flavor = v) }
            }
            "power" -> panel("Power", 380.dp, finishedBy = null) { Unlabelled { PowerRow(session, card) } }
            "type" -> panel("Type", 320.dp, finishedBy = null) { Unlabelled { TypeRow(session, design) } }
            "domains" ->
                panel("Domains", 320.dp, finishedBy = null) {
                    Unlabelled {
                        DomainsRow(session, design) { v -> editor.edit("design:domains") { it.copy(design = it.design.copy(domains = v)) } }
                    }
                }
            // The rarity mark is chosen on its own, as a menu at the mark: the rest of the bottom line has its own editor.
            "rarity" ->
                OnCardEdit.Menu(Rarity.entries.map { PickOption(it.name, it.displayName) }, card.info.rarity.name) { v ->
                    val rarity = Rarity.entries.firstOrNull { it.name == v } ?: return@Menu
                    editor.edit("rarity") { it.copy(info = it.info.copy(rarity = rarity)) }
                }
            "info:set", "info:artist" -> panel("Set and bottom line", 440.dp) { InfoSection(session, card) }
            else -> null
        }
    }

    // A card text field: the Text panel's row for it, on the card.
    private fun text(
        label: String,
        part: String,
        value: String,
        singleLine: Boolean = true,
        symbols: Boolean = true,
        placeholder: String? = null,
        onChange: (String) -> Unit,
    ) = panel(label, if (singleLine) 320.dp else 420.dp, if (singleLine) OnCardEdit.ENTER_FINISHES else OnCardEdit.ESCAPE_FINISHES) {
        Unlabelled {
            CardText(
                label,
                part,
                value,
                session.fieldIcons,
                singleLine = singleLine,
                symbols = symbols,
                placeholder = placeholder,
                onChange = onChange,
            )
        }
    }

    private companion object {
        val FIELDS =
            setOf(
                "name", "subtitle", "energy", "power", "might", "type", "tags", "rules", "equipment", "flavor", "rarity", "domains",
                "info:set", "info:artist",
            )

        /** What the bottom line's parts are named from: the set and number, and the artist. */
        const val INFO = "info:"
    }
}

private fun panel(label: String, width: Dp, finishedBy: String? = OnCardEdit.ENTER_FINISHES, content: @Composable ColumnScope.() -> Unit) =
    OnCardEdit.Panel(label, finishedBy, width, content)

private fun fills(): Modifier = Modifier.fillMaxWidth()

private val SMALL = 160.dp
