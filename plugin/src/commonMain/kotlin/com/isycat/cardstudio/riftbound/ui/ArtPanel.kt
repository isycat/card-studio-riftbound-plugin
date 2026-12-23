package com.isycat.cardstudio.riftbound.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isycat.cardstudio.kit.ui.ChangedDot
import com.isycat.cardstudio.kit.ui.ControlHeight
import com.isycat.cardstudio.kit.ui.PickOption
import com.isycat.cardstudio.kit.ui.Picker
import com.isycat.cardstudio.kit.ui.PictureLayersSection
import com.isycat.cardstudio.kit.ui.PictureSettings
import com.isycat.cardstudio.kit.ui.SettingHint
import com.isycat.cardstudio.kit.ui.SettingRow
import com.isycat.cardstudio.kit.ui.SwitchSetting
import com.isycat.cardstudio.kit.ui.TagToggle
import com.isycat.cardstudio.kit.ui.partArea
import com.isycat.cardstudio.kit.ui.setPicture
import com.isycat.cardstudio.riftbound.editor.ArtLayers
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.ArtPlacement
import com.isycat.cardstudio.riftbound.model.CardElement
import com.isycat.cardstudio.riftbound.model.LayerTags
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.plugin.EditorSession

/** The card's pictures: the kit's picture list, with Riftbound's placement, print layers and greyscale. */
@Composable
internal fun ArtSection(session: EditorSession, card: RbCard) {
    PictureLayersSection(
        document = session.editor,
        actions = session.actions,
        store = session.art,
        reading = session.scenes.dispatcher,
        stack = ArtLayers,
        card = card,
        detail = { _, layer -> listOfNotNull(printedOn(layer.layers), layer.placement.displayName).joinToString(" · ") },
        rowModifier = { Modifier.partArea("art:$it") },
    ) { index, layer -> ArtSettings(session, card, index, layer) }
}

/** "White only" for a picture on just White, "White and Color" for one on both; null for one on the artwork's layers. */
private fun printedOn(layers: List<String>?): String? = when {
    layers == null -> null
    layers.isEmpty() -> "No print layer"
    layers.size == 1 -> "${layers.single()} only"
    else -> layers.joinToString(" and ")
}

/** The picked picture's settings, with its placement, the print layers it goes on, and greyscale. */
@Composable
private fun ArtSettings(session: EditorSession, card: RbCard, index: Int, layer: ArtLayer) {
    fun set(property: String, change: (ArtLayer) -> ArtLayer) = session.editor.setPicture(ArtLayers, index, property, change)
    PictureSettings(
        session.editor,
        ArtLayers,
        index,
        layer,
        layout = {
            SettingRow("Placement") {
                Picker(
                    options = ArtPlacement.entries.map { PickOption(it, it.displayName, detail = it.detail) },
                    selected = layer.placement,
                    onSelect = { p -> set("placement") { it.copy(placement = p) } },
                    modifier = Modifier.weight(1f),
                )
            }
        },
        printing = { PrintsOnRow(card, layer) { v -> set("layers") { it.copy(layers = v) } } },
        colourExtraChanged = layer.grayscale,
        resetColourExtra = { it.copy(grayscale = false) },
    ) {
        SwitchSetting("Greyscale", layer.grayscale, hint = "Draws the picture in greys") { v ->
            set("grayscale") { it.copy(grayscale = v) }
        }
    }
}

/**
 * The print layers the picture goes on: the artwork's (Print layers, under Misc) until changed here, so a picture can be
 * white ink only, or on both. Stores null while it matches the artwork's, so the picture follows that setting.
 */
@Composable
private fun PrintsOnRow(card: RbCard, layer: ArtLayer, onChange: (List<String>?) -> Unit) {
    val artwork = card.tagsOf(CardElement.ART)
    val tags = layer.layers ?: artwork
    SettingRow("Prints on") {
        Row(Modifier.weight(1f).height(ControlHeight), verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LAYER_TAGS.forEach { tag ->
                    TagToggle(tag, tag in tags) {
                        val next = LAYER_TAGS.filter { (it == tag) != (it in tags) }
                        onChange(next.takeIf { it != artwork })
                    }
                }
            }
            if (layer.layers != null) {
                Spacer(Modifier.width(8.dp))
                ChangedDot()
            }
        }
    }
    if (tags == listOf(LayerTags.WHITE)) SettingHint("White ink sits under the colour, so it shows on the White layer, not on the card.")
}
