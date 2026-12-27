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
import com.isycat.cardstudio.kit.ui.PicturePanels
import com.isycat.cardstudio.kit.ui.SettingHint
import com.isycat.cardstudio.kit.ui.SettingRow
import com.isycat.cardstudio.kit.ui.SwitchSetting
import com.isycat.cardstudio.kit.ui.TagToggle
import com.isycat.cardstudio.riftbound.editor.ArtLayers
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.ArtPlacement
import com.isycat.cardstudio.riftbound.model.CardElement
import com.isycat.cardstudio.riftbound.model.LayerTags
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.plugin.EditorSession

/** The card's pictures: the kit's panels, with Riftbound's placement, print layers and greyscale. */
internal class ArtPanels(private val session: EditorSession) :
    PicturePanels<RbCard, ArtLayer>(session.editor, session.actions, session.art, session.scenes.dispatcher, ArtLayers) {
    override fun detail(card: RbCard, index: Int, layer: ArtLayer): String =
        listOfNotNull(printedOn(layer.layers), layer.placement.displayName).joinToString(" · ")

    @Composable
    override fun LayoutRows(card: RbCard, index: Int, layer: ArtLayer) = SettingRow("Placement") {
        Picker(
            options = ArtPlacement.entries.map { PickOption(it, it.displayName, detail = it.detail) },
            selected = layer.placement,
            onSelect = { p -> set(index, "placement") { it.copy(placement = p) } },
            modifier = Modifier.weight(1f),
        )
    }

    @Composable
    override fun PrintRows(card: RbCard, index: Int, layer: ArtLayer) =
        PrintsOnRow(card, layer) { v -> set(index, "layers") { it.copy(layers = v) } }

    @Composable
    override fun ColourRows(index: Int, layer: ArtLayer) =
        SwitchSetting("Greyscale", layer.grayscale, hint = "Draws the picture in greys") { v ->
            set(index, "grayscale") { it.copy(grayscale = v) }
        }

    override fun colourRowsChanged(layer: ArtLayer): Boolean = layer.grayscale

    override fun resetColourRows(layer: ArtLayer): ArtLayer = layer.copy(grayscale = false)
}

/** "White only" for a picture on just White, "White and Color" for one on both; null for one on the artwork's layers. */
private fun printedOn(layers: List<String>?): String? = when {
    layers == null -> null
    layers.isEmpty() -> "No print layer"
    layers.size == 1 -> "${layers.single()} only"
    else -> layers.joinToString(" and ")
}

/**
 * The print layers the picture goes on: the artwork's (Print layers, under Misc) until changed here, so a picture can be
 * white ink only, or on both. Stores null while it matches the artwork's, so the picture follows that setting.
 */
@Composable
private fun PrintsOnRow(card: RbCard, layer: ArtLayer, onChange: (List<String>?) -> Unit) {
    val artwork = card.tagsOf(CardElement.ART)
    val tags = layer.layers ?: artwork
    SettingRow("Print on") {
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
