package com.isycat.cardstudio.riftbound.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isycat.cardstudio.kit.ui.FieldIconImage
import com.isycat.cardstudio.kit.ui.FieldNote
import com.isycat.cardstudio.kit.ui.NumberField
import com.isycat.cardstudio.kit.ui.PanelField
import com.isycat.cardstudio.kit.ui.PickOption
import com.isycat.cardstudio.kit.ui.Picker
import com.isycat.cardstudio.kit.ui.SettingHint
import com.isycat.cardstudio.kit.ui.SettingRow
import com.isycat.cardstudio.kit.ui.partField
import com.isycat.cardstudio.kit.ui.selectsPart
import com.isycat.cardstudio.riftbound.model.CardInfo
import com.isycat.cardstudio.riftbound.model.CardType
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.Rarity
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.TokenType
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import com.isycat.cardstudio.riftbound.render.Prints

/** The name and the line with it, the cost and might, the tags, and the rules, equipment and flavour text. */
@Composable
internal fun CardSection(session: EditorSession, card: RbCard, prints: Set<String>) {
    val editor = session.editor
    val icons = session.fieldIcons
    val design = card.design
    CardText("Name", "name", card.name, icons, symbols = false, placeholder = NAMES[design.type]) { v ->
        editor.edit("name") { it.copy(name = v) }
    }
    if (Prints.SUBTITLE in prints) {
        val (label, example) = when {
            design.type == CardType.LEGEND -> "Champion" to "e.g. Kai'Sa"
            design.champion -> "Title" to "e.g. Nine-Tailed Fox"
            else -> "Subtitle" to null
        }
        CardText(label, "subtitle", card.subtitle, icons, symbols = false, placeholder = example) { v ->
            editor.edit("subtitle") { it.copy(subtitle = v) }
        }
    }
    if (Prints.ENERGY in prints) {
        SettingRow("Energy") {
            PanelField(card.energy, { v ->
                editor.edit("energy") { it.copy(energy = v.trim().uppercase().take(ENERGY_MAX)) }
            }, Modifier.width(SMALL_WIDTH).partField("energy"), placeholder = "e.g. 3")
            Spacer(Modifier.width(12.dp))
            FieldNote("A number, or X")
        }
    }
    if (Prints.POWER in prints) PowerRow(session, card)
    if (Prints.MIGHT in prints) {
        val bonus =
            design.equipment || (design.type == CardType.TOKEN && design.tokenType != TokenType.UNIT)
        SettingRow("Might") {
            PanelField(card.might, { v ->
                editor.edit("might") { it.copy(might = v.trim().removePrefix("+").take(MIGHT_MAX)) }
            }, Modifier.width(SMALL_WIDTH).partField("might"), placeholder = "e.g. 4")
            Spacer(Modifier.width(12.dp))
            FieldNote(if (bonus) "The might it gives" else "Blank for none")
        }
    }
    if (Prints.TAGS in prints) TagsField(card.tags, icons) { v -> editor.edit("tags") { it.copy(tags = v) } }
    if (Prints.RULES in prints) {
        CardText("Rules text", "rules", card.rules, icons, singleLine = false, placeholder = "e.g. [Shield 2]") { v ->
            editor.edit("rules") { it.copy(rules = v) }
        }
        SettingHint(
            "Symbols and keywords go in square brackets, like [2], [fury], [might] or [Shield 2]. Reminder text in (brackets) " +
                "is set in italics, and a line starting with • is a list item.",
        )
    }
    if (Prints.EQUIPMENT in prints && design.equipment) {
        CardText("Equipment", "equipment", card.equipment, icons, singleLine = false, placeholder = "e.g. [Equip] [1]") { v ->
            editor.edit("equipment") { it.copy(equipment = v) }
        }
        SettingHint("Printed in the band at the foot, when the card has no flavour text.")
    }
    if (Prints.FLAVOR in prints) {
        CardText("Flavour", "flavor", card.flavor, icons, singleLine = false, symbols = false) { v ->
            editor.edit("flavor") { it.copy(flavor = v) }
        }
    }
}

/**
 * How many power the card costs, and which: its own domain's (the first), another domain's, or the rainbow rune's, any
 * domain's.
 */
@Composable
internal fun PowerRow(session: EditorSession, card: RbCard) {
    val editor = session.editor
    val own = card.design.domains.firstOrNull() ?: Domain.FURY
    SettingRow("Power") {
        NumberField(card.power.toDouble(), { v ->
            editor.edit("power") { it.copy(power = v.toInt().coerceIn(0, POWER_MAX)) }
        }, Modifier.width(SMALL_WIDTH).partField("power"), range = 0.0..POWER_MAX.toDouble())
        Spacer(Modifier.width(12.dp))
        val options =
            listOf(
                PickOption<String?>(null, own.displayName, detail = "The card's domain", icon = powerIcon(session, own.slug)),
            ) +
                Domain.entries.map { PickOption<String?>(it.slug, it.displayName, icon = powerIcon(session, it.slug)) } +
                PickOption<String?>(Domain.ANY, "Any domain", icon = powerIcon(session, Domain.ANY))
        Picker(
            options = options,
            selected = card.powerDomain,
            onSelect = { v -> editor.edit("power-domain") { it.copy(powerDomain = v) } },
            modifier = Modifier.weight(1f).selectsPart("power"),
        )
    }
}

private fun powerIcon(session: EditorSession, slug: String): (@Composable () -> Unit)? {
    val icon = session.fieldIcons.icon("[$slug]") ?: return null
    return { FieldIconImage(icon, 18.dp) }
}

/** The set code and number, the rarity (the frame's finish and the gem), the language, the artist and the copyright. */
@Composable
internal fun InfoSection(session: EditorSession, card: RbCard) {
    fun info(property: String, change: (CardInfo) -> CardInfo) = session.editor.edit(property) { it.copy(info = change(it.info)) }
    val info = card.info
    SettingRow("Set") {
        PanelField(info.set, { v ->
            info("set") { it.copy(set = v.trim().uppercase()) }
        }, Modifier.width(SET_WIDTH).partField("info:set", "set"), placeholder = "e.g. RAD")
        Spacer(Modifier.width(12.dp))
        Picker(
            options = Rarity.entries.map { PickOption(it, it.displayName) },
            selected = info.rarity,
            onSelect = { v -> info("rarity") { it.copy(rarity = v) } },
            modifier = Modifier.weight(1f).partField("icons:rarity", "rarity"),
        )
    }
    SettingRow("Number") {
        PanelField(info.number, { v ->
            info("number") { it.copy(number = v) }
        }, Modifier.weight(1f).selectsPart("info:set"), placeholder = "e.g. 038/167")
        Spacer(Modifier.width(12.dp))
        FieldNote("Language")
        Spacer(Modifier.width(8.dp))
        PanelField(info.language, { v ->
            info("language") { it.copy(language = v.trim().uppercase().take(LANGUAGE_MAX)) }
        }, Modifier.width(LANGUAGE_WIDTH).selectsPart("info:set"), placeholder = "None")
    }
    SettingRow("Artist") {
        PanelField(info.artist, { v ->
            info("artist") { it.copy(artist = v) }
        }, Modifier.weight(1f).partField("info"))
    }
    SettingRow("Copyright") {
        PanelField(info.copyright, { v ->
            info("copyright") { it.copy(copyright = v) }
        }, Modifier.weight(1f).selectsPart("info"), placeholder = "None")
    }
    SettingHint(
        "The rarity picks the frame's finish and the gem. ${CardInfo.YEAR} in the copyright stands for this year; the " +
            "first sets print no language.",
    )
}

private val SET_WIDTH = 96.dp
private val SMALL_WIDTH = 84.dp
private val LANGUAGE_WIDTH = 64.dp
private const val LANGUAGE_MAX = 3
internal const val ENERGY_MAX = 2
internal const val MIGHT_MAX = 3
private const val POWER_MAX = 4

/** An example name for each type, in the name field while it's empty. */
internal val NAMES =
    mapOf(
        CardType.UNIT to "e.g. Ahri",
        CardType.SPELL to "e.g. Charm",
        CardType.GEAR to "e.g. Doran's Blade",
        CardType.UNIT_GEAR to "e.g. Training Dummy",
        CardType.LEGEND to "e.g. Daughter of the Void",
        CardType.BATTLEFIELD to "e.g. The Grand Plaza",
        CardType.RUNE to "e.g. Fury Rune",
        CardType.TOKEN to "e.g. Recruit",
    )
