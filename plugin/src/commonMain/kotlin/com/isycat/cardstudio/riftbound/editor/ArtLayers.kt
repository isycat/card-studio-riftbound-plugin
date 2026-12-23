package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.kit.editor.PictureStack
import com.isycat.cardstudio.kit.ui.PictureColour
import com.isycat.cardstudio.kit.ui.PicturePlace
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.RbCard

/** The card's artwork as the kit's picture stack. */
object ArtLayers : PictureStack<RbCard, ArtLayer>() {
    override fun layers(card: RbCard): List<ArtLayer> = card.art

    override fun withLayers(card: RbCard, layers: List<ArtLayer>): RbCard = card.copy(art = layers)

    override fun new(source: String): ArtLayer = ArtLayer(source)

    override fun sourceOf(layer: ArtLayer): String = layer.source

    override fun withSource(layer: ArtLayer, source: String): ArtLayer = layer.copy(source = source)

    override fun placeOf(layer: ArtLayer): PicturePlace =
        PicturePlace(layer.scale, layer.x, layer.y, layer.rotation, layer.opacity, layer.mirrored)

    override fun placed(layer: ArtLayer, place: PicturePlace): ArtLayer = layer.copy(
        scale = place.scale,
        x = place.x,
        y = place.y,
        rotation = place.rotation,
        opacity = place.opacity,
        mirrored = place.mirrored,
    )

    override fun colourOf(layer: ArtLayer): PictureColour =
        PictureColour(layer.hue, layer.saturation, layer.brightness, layer.contrast, layer.blur, layer.colorize)

    override fun coloured(layer: ArtLayer, colour: PictureColour): ArtLayer = layer.copy(
        hue = colour.hue,
        saturation = colour.saturation,
        brightness = colour.brightness,
        contrast = colour.contrast,
        blur = colour.blur,
        colorize = colour.colorize,
    )

    override val canHide: Boolean get() = true

    override fun hiddenOf(layer: ArtLayer): Boolean = layer.hidden

    override fun withHidden(layer: ArtLayer, hidden: Boolean): ArtLayer = layer.copy(hidden = hidden)
}
