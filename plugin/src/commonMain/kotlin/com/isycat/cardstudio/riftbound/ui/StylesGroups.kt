package com.isycat.cardstudio.riftbound.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isycat.cardstudio.kit.ui.ChangedDot
import com.isycat.cardstudio.kit.ui.ColorField
import com.isycat.cardstudio.kit.ui.DesignOnOff
import com.isycat.cardstudio.kit.ui.GroupTitle
import com.isycat.cardstudio.kit.ui.Hint
import com.isycat.cardstudio.kit.ui.LocalLabelWidth
import com.isycat.cardstudio.kit.ui.PickOption
import com.isycat.cardstudio.kit.ui.Picker
import com.isycat.cardstudio.kit.ui.PrintLayerRow
import com.isycat.cardstudio.kit.ui.PrintLayersGroup
import com.isycat.cardstudio.kit.ui.Segmented
import com.isycat.cardstudio.kit.ui.SettingRow
import com.isycat.cardstudio.kit.ui.SmallTextButton
import com.isycat.cardstudio.kit.ui.SwitchRow
import com.isycat.cardstudio.kit.ui.selectsPart
import com.isycat.cardstudio.kit.ui.toggled
import com.isycat.cardstudio.riftbound.model.CardElement
import com.isycat.cardstudio.riftbound.model.LayerTags
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.TextStyle
import com.isycat.cardstudio.riftbound.model.TextStyles
import com.isycat.cardstudio.riftbound.plugin.EditorSession

/**
 * Text colours and shadows over the design's: a part is picked (every text, or one part of the card), then its colour
 * and shadow set. Parts already changed are marked with a dot.
 */
@Composable
internal fun TextStylesGroup(session: EditorSession, card: RbCard) {
    GroupTitle("Text colours")
    var part by remember { mutableStateOf(TextStyles.ALL) }
    val styles = card.misc.textStyles
    val options = listOf(TextStyles.ALL to "Every text") + TextStyles.PARTS.toList()
    SettingRow("Text") {
        Picker(
            options = options.map { (key, label) -> PickOption(key, label, icon = if (styles[key] == null) null else ({ ChangedDot() })) },
            selected = part,
            onSelect = { part = it },
            modifier = Modifier.weight(1f),
        )
    }
    val style = styles[part] ?: TextStyle()
    // The preview outlines the part being changed; for every text, the name stands in for them all.
    val shownPart = if (part == TextStyles.ALL) "name" else part
    fun change(property: String, change: (TextStyle) -> TextStyle) = session.editor.edit("style:$part:$property") { c ->
        val next = change(c.misc.textStyles[part] ?: TextStyle())
        val all = if (next.isEmpty) c.misc.textStyles - part else c.misc.textStyles + (part to next)
        c.copy(misc = c.misc.copy(textStyles = all))
    }

    SettingRow("Colour") {
        ColorField(style.color, { v -> change("color") { it.copy(color = v) } }, Modifier.weight(1f).selectsPart(shownPart))
    }
    SettingRow("Shadow") { DesignOnOff(style.shadow, Modifier.weight(1f)) { v -> change("shadow") { it.copy(shadow = v) } } }
    if (style.shadow == true) {
        SettingRow("") {
            ColorField(style.shadowColor, { v ->
                change("shadow-color") { it.copy(shadowColor = v) }
            }, Modifier.weight(1f), emptyLabel = "The design's shadow colour")
        }
    }
    if (!style.isEmpty) {
        Row(Modifier.padding(start = LocalLabelWidth.current)) {
            SmallTextButton("Back to the design's", Icons.Outlined.RestartAlt) { change("reset") { TextStyle() } }
        }
    }
}

/**
 * The kit's Print layers group for the parts this card has: which print layer each part goes on: White is printed under the colour, so what's on both stays bright
 * on clear or dark stock. Only the parts this card has are listed.
 */
@Composable
internal fun PrintLayersGroup(session: EditorSession, card: RbCard) {
    val scene = session.scenes.scene?.scene
    val drawn = scene?.parts?.map { it.element }?.toSet()
    val elements = CardElement.entries.filter { drawn == null || it in drawn || it.id in card.layers }
    // Black text's default keeps off the white layer, so the scene gives the default.
    val defaults = elements.associate { it.id to (scene?.layerDefaultsOf(it) ?: it.defaultTags) }
    val rows = elements.map { PrintLayerRow(it.id, it.displayName, card.layers[it.id] ?: defaults.getValue(it.id), it.id in card.layers) }
    PrintLayersGroup(
        rows,
        LAYER_TAGS,
        "White ink goes under the colour, so a part on both stays bright on clear or dark stock. Black text needs none.",
    ) {
            row,
            tag,
        ->
        val next = toggled(row.tags, tag, LAYER_TAGS)
        val default = defaults.getValue(row.part)
        session.editor.edit(name = "Change print layers") { c ->
            c.copy(layers = if (next == default) c.layers - row.part else c.layers + (row.part to next))
        }
    }
}

internal val LAYER_TAGS = listOf(LayerTags.WHITE, LayerTags.COLOR)
