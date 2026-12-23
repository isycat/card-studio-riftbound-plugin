package com.isycat.cardstudio.riftbound.model

/**
 * The parts of a card that are drawn, picked in the preview and printed on layers. Each goes on its [defaultTags]
 * unless the card says otherwise ([RbCard.layers]). The tags are cardSTUDIO's layer tags: every element with a tag
 * lands on that tag's image, so "White" is the white-ink layer and "Color" the colour print.
 *
 * The defaults put every text (the name, energy, might, type line, rules and flavour text and the bottom line) and the
 * icons on both layers, so they print bright over the white ink; the rest is colour only. Black text is the exception
 * the renderer makes: black ink needs no white under it, so it's on Color alone. A picture can go on its own layers
 * ([ArtLayer.layers]).
 */
enum class CardElement(val id: String, val displayName: String, val defaultTags: List<String>) {
    BACKGROUND("background", "Background", COLOR_ONLY),
    ART("art", "Artwork", COLOR_ONLY),
    FRAME("frame", "Frame", COLOR_ONLY),
    BAR("bar", "Name bar", COLOR_ONLY),
    TEXT_BOX("text-box", "Text box", COLOR_ONLY),
    NAME("name", "Name", WHITE_AND_COLOR),
    SUBTITLE("subtitle", "Subtitle", WHITE_AND_COLOR),
    ENERGY("energy", "Energy", WHITE_AND_COLOR),
    POWER("power", "Power", WHITE_AND_COLOR),
    MIGHT("might", "Might", WHITE_AND_COLOR),
    TYPE("type", "Type and tags", WHITE_AND_COLOR),
    RULES("rules", "Rules text", WHITE_AND_COLOR),
    EQUIPMENT("equipment", "Equipment text", WHITE_AND_COLOR),
    FLAVOR("flavor", "Flavour text", WHITE_AND_COLOR),
    ICONS("icons", "Rarity and domains", WHITE_AND_COLOR),
    INFO("info", "Bottom line", WHITE_AND_COLOR),
    ;

    companion object {
        fun of(id: String): CardElement? = entries.firstOrNull { it.id == id }
    }
}

/** cardSTUDIO's built-in layer tag names, as the sheet shows them. */
object LayerTags {
    const val COLOR = "Color"
    const val WHITE = "White"
}

private val COLOR_ONLY = listOf(LayerTags.COLOR)
private val WHITE_AND_COLOR = listOf(LayerTags.WHITE, LayerTags.COLOR)
