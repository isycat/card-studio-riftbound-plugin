package com.isycat.cardstudio.riftbound.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isycat.cardstudio.kit.ui.ColorField
import com.isycat.cardstudio.kit.ui.GroupTitle
import com.isycat.cardstudio.kit.ui.Hint
import com.isycat.cardstudio.kit.ui.PickOption
import com.isycat.cardstudio.kit.ui.Picker
import com.isycat.cardstudio.kit.ui.SettingHint
import com.isycat.cardstudio.kit.ui.SettingRow
import com.isycat.cardstudio.kit.ui.SliderField
import com.isycat.cardstudio.kit.ui.SwitchSetting
import com.isycat.cardstudio.kit.ui.partField
import com.isycat.cardstudio.kit.ui.selectsPart
import com.isycat.cardstudio.riftbound.model.Misc
import com.isycat.cardstudio.riftbound.model.Rarity
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import com.isycat.cardstudio.riftbound.render.Prints

/**
 * What real cards rarely change, folded away at the end of the panel: the frame's rarity, leaving it out, corners and
 * background, the trash marker, how the text is set, text colours, and which print layer each part goes on. Each is
 * the card's own until it's set.
 */
@Composable
internal fun MiscSection(session: EditorSession, card: RbCard, prints: Set<String>) {
    Hint("Real cards rarely change these. Each one is the card's own until you set it.")
    FrameGroup(session, card, prints)
    TextGroup(session, card, prints)
    TextStylesGroup(session, card)
    PrintLayersGroup(session, card)
    if (hasOverrides(card)) {
        TextButton(onClick = {
            session.editor.edit(name = "Reset all overrides") { c ->
                c.copy(misc = Misc(), layers = emptyMap(), design = c.design.copy(look = null))
            }
        }) {
            Icon(Icons.Outlined.RestartAlt, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Put all of these back to the card's own")
        }
    }
}

/** Whether anything in Misc differs from the card's own: its own settings, its frame's rarity, or its print layers. */
private fun hasOverrides(card: RbCard): Boolean = !card.misc.isDefault || card.layers.isNotEmpty() || card.design.look != null

/** Applies [change] to the card's misc as one edit, merging quick changes to [property]. */
internal fun EditorSession.misc(property: String, change: (Misc) -> Misc) =
    editor.edit("misc:$property") { it.copy(misc = change(it.misc)) }

/**
 * The frame drawn as another rarity's (a rare frame on a common card), leaving the frame out, square corners, a colour
 * behind everything, the shade behind the rules and the trash marker.
 */
@Composable
private fun FrameGroup(session: EditorSession, card: RbCard, prints: Set<String>) {
    GroupTitle("Frame")
    val misc = card.misc
    SettingRow("Frame rarity") {
        Picker(
            options = listOf(PickOption<Rarity?>(null, "Card's own: ${card.info.rarity.displayName}")) +
                Rarity.entries.map { PickOption(it, it.displayName) },
            selected = card.design.look,
            onSelect = { v -> session.editor.edit("design:look") { it.copy(design = it.design.copy(look = v)) } },
            modifier = Modifier.weight(1f).selectsPart("frame"),
        )
    }
    SettingHint("The rarity's gem stays the card's own.")
    SwitchSetting("Leave out the frame", misc.hideFrame, hint = "For artwork that brings its own") { v ->
        session.misc("hide-frame") { it.copy(hideFrame = v) }
    }
    SwitchSetting("Square corners", misc.squareCorners, hint = "For printing with bleed") { v ->
        session.misc("square-corners") { it.copy(squareCorners = v) }
    }
    SettingRow("Background") {
        ColorField(misc.background, { v ->
            session.misc("background") { it.copy(background = v) }
        }, Modifier.weight(1f).partField("background"), emptyLabel = "White")
    }
    if (Prints.BACKDROP in prints) {
        SettingRow("Text shade") {
            ColorField(misc.backdrop, { v ->
                session.misc("backdrop") { it.copy(backdrop = v) }
            }, Modifier.weight(1f).selectsPart("backdrop"), emptyLabel = "The design's own")
        }
    }
    if (Prints.TRASH in prints) {
        SwitchSetting("Trash marker", misc.trashIndicator, hint = "Says the card goes to the trash when played") { v ->
            session.misc("trash") { it.copy(trashIndicator = v) }
        }
    }
}

/** How the rules text is set. */
@Composable
private fun TextGroup(session: EditorSession, card: RbCard, prints: Set<String>) {
    if (Prints.RULES !in prints) return
    val misc = card.misc
    GroupTitle("Text")
    SwitchSetting("Reminder text in italics", misc.italicReminders, hint = "The words in brackets, as printed") { v ->
        session.misc("italic-reminders") { it.copy(italicReminders = v) }
    }
    SwitchSetting("Leave out reminder text", misc.hideReminders) { v -> session.misc("hide-reminders") { it.copy(hideReminders = v) } }
    SettingRow("Rules size") {
        SliderField(misc.rulesSizeOffset, { v ->
            session.misc("rules-size") { it.copy(rulesSizeOffset = v) }
        }, -RULES_SIZE_RANGE..RULES_SIZE_RANGE, Modifier.selectsPart("rules"), unit = "px", default = 0.0)
    }
    if (Prints.EQUIPMENT in prints) {
        SettingRow("Band text size") {
            SliderField(misc.equipmentSizeOffset, { v ->
                session.misc("equipment-size") { it.copy(equipmentSizeOffset = v) }
            }, -RULES_SIZE_RANGE..RULES_SIZE_RANGE, Modifier.selectsPart("equipment"), unit = "px", default = 0.0)
        }
    }
    SettingHint("Long text still shrinks to fit its box.")
}

private const val RULES_SIZE_RANGE = 12.0
