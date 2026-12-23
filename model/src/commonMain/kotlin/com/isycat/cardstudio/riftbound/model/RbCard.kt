package com.isycat.cardstudio.riftbound.model

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A Riftbound card as the editor makes it, and as a `.rbcard` file stores it (YAML, see [CardCodec]). Only what differs
 * from these defaults is written, so a file reads like the card: its design, name, cost, might, rules text and the rest.
 *
 * Every text may hold symbol and keyword markup ([Markup]): `[2]` for two energy, `[fury]` for a Fury power, `[might]`,
 * and keywords as their badges, `[Shield 2]`. The frame is picked by [design]; the rare things real cards never vary are
 * null or default here and live under Misc in the editor.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RbCard(
    /** The file's shape; see [CardCodec]. */
    val version: Int = CURRENT_VERSION,
    /** Always written, so the heart of every card is spelled out whatever the defaults. */
    @EncodeDefault val design: Design = Design(),
    val name: String = "",
    /**
     * The line that goes with the name: a champion unit's title (`Confident` under `Ahri`), or a legend's champion
     * (`Evelynn`, printed in the type line).
     */
    val subtitle: String = "",
    /** The energy cost, printed in the circle at the top left: a number or `X`. Blank for none. */
    val energy: String = "",
    /** How many power the card costs, printed as runes under the energy. */
    val power: Int = 0,
    /**
     * Which power the cost is: a domain's slug, or [Domain.ANY] for the rainbow rune. Null for the card's own domain
     * (its first).
     */
    val powerDomain: String? = null,
    /** A unit's might (`4`), or the might a gear's equipment or a buff gives (`3` prints `+3`). Blank for none. */
    val might: String = "",
    /** The tags printed after the type: a champion's name, a region, `Equipment`. */
    val tags: List<String> = emptyList(),
    /** The rules text: one paragraph per line, with symbols and keyword badges. Reminder text in brackets is set in italics. */
    val rules: String = "",
    /** An equipment's text, printed in the band at its foot when the card has no flavour text. */
    val equipment: String = "",
    /** The flavour text, set in italics in the block under the rules. */
    val flavor: String = "",
    val info: CardInfo = CardInfo(),
    /** Pictures, bottom to top. The first is usually the artwork, which fills the whole card. */
    val art: List<ArtLayer> = emptyList(),
    /** The rare overrides real cards never need. */
    val misc: Misc = Misc(),
    /**
     * Which printed layers each element goes on, where it differs from the default ([CardElement.defaultTags]): an
     * element's id to its tags, e.g. `name: [Color]` to keep the name off the white layer.
     */
    val layers: Map<String, List<String>> = emptyMap(),
) {
    /** The tags [element] is printed on: this card's choice, or the element's default. */
    fun tagsOf(element: CardElement): List<String> = layers[element.id] ?: element.defaultTags

    /** The card's domains as the frame draws them: none for a battlefield or token, at least one for the rest. */
    val domains: List<Domain> get() = design.domains

    companion object {
        const val CURRENT_VERSION = 1
        const val EXTENSION = "rbcard"
    }
}

/**
 * Which frame the card is drawn on: its [type], whether it's a [champion] or [signature] card, an [equipment] gear, a
 * token's [tokenType], and the [domains] it's painted in. [look] draws the frame of another rarity than the card's
 * own (a rare frame on a common), null for the card's own.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Design(
    @EncodeDefault val type: CardType = CardType.UNIT,
    /** One or two domains: the frame's colours and the icons at the foot. Battlefields and tokens have none. */
    @EncodeDefault val domains: List<Domain> = listOf(Domain.FURY),
    /** A champion unit, with its champion's name in the type line. */
    val champion: Boolean = false,
    /** A signature card: two domains, an epic frame. */
    val signature: Boolean = false,
    /** A gear that's equipment: the band at its foot with the might it gives. */
    val equipment: Boolean = false,
    /** What a token is. */
    val tokenType: TokenType = TokenType.UNIT,
    /** Another rarity's frame: null for the card's own. */
    val look: Rarity? = null,
    /** The frame family, one so far: the frames printed since Origins. */
    @EncodeDefault val frame: String = FRAME_ORIGINS,
) {
    companion object {
        const val FRAME_ORIGINS = "origins"
    }
}

/** A card's type, as the frame draws it. */
@Serializable
enum class CardType(val displayName: String) {
    @SerialName("unit")
    UNIT("Unit"),

    @SerialName("spell")
    SPELL("Spell"),

    @SerialName("gear")
    GEAR("Gear"),

    /** A gear that's a unit too, with the two type icons. */
    @SerialName("unit-gear")
    UNIT_GEAR("Unit Gear"),

    @SerialName("legend")
    LEGEND("Legend"),

    @SerialName("battlefield")
    BATTLEFIELD("Battlefield"),

    @SerialName("rune")
    RUNE("Rune"),

    @SerialName("token")
    TOKEN("Token"),
    ;

    /** Units, spells and gear: the cards with an energy and power cost. */
    val isMainDeck: Boolean get() = this == UNIT || this == SPELL || this == GEAR || this == UNIT_GEAR
}

/** What a token is. */
@Serializable
enum class TokenType(val displayName: String) {
    @SerialName("unit")
    UNIT("Unit"),

    @SerialName("gear")
    GEAR("Gear"),

    @SerialName("buff")
    BUFF("Buff"),

    @SerialName("tracker")
    TRACKER("Tracker"),
}

/** The six domains, by their slugs. */
@Serializable
enum class Domain(val slug: String, val displayName: String) {
    @SerialName("fury")
    FURY("fury", "Fury"),

    @SerialName("calm")
    CALM("calm", "Calm"),

    @SerialName("mind")
    MIND("mind", "Mind"),

    @SerialName("body")
    BODY("body", "Body"),

    @SerialName("chaos")
    CHAOS("chaos", "Chaos"),

    @SerialName("order")
    ORDER("order", "Order"),
    ;

    companion object {
        /** The rainbow rune's slug: power of any domain. */
        const val ANY = "any"

        fun of(slug: String): Domain? = entries.firstOrNull { it.slug.equals(slug.trim(), ignoreCase = true) }
    }
}

@Serializable
enum class Rarity(val displayName: String) {
    @SerialName("common")
    COMMON("Common"),

    @SerialName("uncommon")
    UNCOMMON("Uncommon"),

    @SerialName("rare")
    RARE("Rare"),

    @SerialName("epic")
    EPIC("Epic"),

    /** Alternate art and overnumbered printings: an epic frame with the showcase gem. */
    @SerialName("showcase")
    SHOWCASE("Showcase"),
}

/**
 * The small print along the bottom: the [set] code, the [number] as printed (`038/167`), the [language], and the
 * [artist] with the [copyright] after the brush.
 */
@Serializable
data class CardInfo(
    val set: String = "",
    val number: String = "",
    val rarity: Rarity = Rarity.COMMON,
    /** Printed after the number since Spiritforged; blank for none, as the first sets print. */
    val language: String = "EN",
    val artist: String = "",
    /** The line after the artist, with the bullet that parts them; [YEAR] stands for this year. Blank for none. */
    val copyright: String = DEFAULT_COPYRIGHT,
) {
    companion object {
        const val YEAR = "[year]"
        const val DEFAULT_COPYRIGHT = "• ©[year]RGI"
    }
}

/**
 * A picture on the card: an image file, placed over the card. [source] is the file's full path, or a web address.
 * Where it sits: [x] and [y] move its centre from the card's centre, as fractions of the card's width and height;
 * [scale] 1 covers the card.
 */
@Serializable
data class ArtLayer(
    val source: String,
    val placement: ArtPlacement = ArtPlacement.BEHIND_FRAME,
    val x: Double = 0.0,
    val y: Double = 0.0,
    val scale: Double = 1.0,
    val rotation: Double = 0.0,
    val mirrored: Boolean = false,
    val opacity: Double = 1.0,
    /** A hue turn, in degrees. */
    val hue: Double = 0.0,
    /** Multipliers: 1 leaves the picture as it is. */
    val saturation: Double = 1.0,
    val brightness: Double = 1.0,
    val contrast: Double = 1.0,
    /** A blur radius, in card pixels. */
    val blur: Double = 0.0,
    /** Paints the picture in one hue ([hue], [saturation]) keeping its light and dark. */
    val colorize: Boolean = false,
    /** Draws the picture in greys. */
    val grayscale: Boolean = false,
    /**
     * The print layers this picture goes on, `[White]` for one printed in white ink only; null for the artwork's
     * ([RbCard.layers] under `art`, Color unless changed).
     */
    val layers: List<String>? = null,
    /** Left out of the preview and every export. */
    val hidden: Boolean = false,
)

/** Where a picture sits in the card's stack, bottom to top. */
@Serializable
enum class ArtPlacement(val displayName: String, val detail: String) {
    @SerialName("behind-frame")
    BEHIND_FRAME("Under the frame", "Seen through the frame, as on every card"),

    @SerialName("above-frame")
    ABOVE_FRAME("Over the frame", "Over the frame and the bars, under the text"),

    @SerialName("above-text")
    ABOVE_TEXT("Over everything", "Over the text as well"),
}

/**
 * What real cards never change, kept out of the way. Every value is null (or its default) for the design's own, which
 * is right for nearly every card.
 */
@Serializable
data class Misc(
    /** The marker at the left of the text box that says the card goes to the trash when played. */
    val trashIndicator: Boolean = false,
    /** The flair around the rarity gem: a [RarityFlair] slug, or null for none. */
    val rarityFlair: String? = null,
    /** Sets reminder text (in brackets) in italics, as printed cards do. */
    val italicReminders: Boolean = true,
    /** Leaves reminder text (in brackets) out. */
    val hideReminders: Boolean = false,
    /** Makes the rules text bigger or smaller than the design's, in card pixels; it still shrinks to fit its box. */
    val rulesSizeOffset: Double = 0.0,
    /** Makes an equipment's band text bigger or smaller than the design's, in card pixels, as some printed cards set it. */
    val equipmentSizeOffset: Double = 0.0,
    /** Leaves the frame out, for artwork that brings its own. */
    val hideFrame: Boolean = false,
    /** Squares the card's corners instead of rounding them, for printing with bleed. */
    val squareCorners: Boolean = false,
    /** A colour behind everything, `#RRGGBB` or `#RRGGBBAA`; white when null, as the frames expect. */
    val background: String? = null,
    /** The shade behind a rare's or epic's rules text, `#RRGGBBAA`; the design's own when null. */
    val backdrop: String? = null,
    /** Text colours by part ([TextStyles.PARTS]), and `all` for every text. */
    val textStyles: Map<String, TextStyle> = emptyMap(),
) {
    val isDefault: Boolean get() = this == Misc()
}

/** The flairs printed around the rarity gem of promotional cards. */
object RarityFlair {
    const val PROMO = "promo"
    const val ORGANIZED_PLAY = "organized-play"
    const val REGIONAL_QUALIFIER = "regional-qualifier"
    const val REGIONAL_CHAMPIONSHIP = "regional-championship"

    /** The slugs with the names the editor shows, in its order. */
    val ALL: Map<String, String> =
        linkedMapOf(
            PROMO to "Promo",
            ORGANIZED_PLAY to "Organized Play",
            REGIONAL_QUALIFIER to "Regional Qualifier",
            REGIONAL_CHAMPIONSHIP to "Regional Championship",
        )
}

/** A text's colour and shadow, overriding the design's. Each null keeps the design's own. */
@Serializable
data class TextStyle(
    /** `#RRGGBB` or `#RRGGBBAA`. */
    val color: String? = null,
    /** True draws a shadow, false removes the design's. */
    val shadow: Boolean? = null,
    val shadowColor: String? = null,
) {
    val isEmpty: Boolean get() = this == TextStyle()
}

/** The parts of a card whose text styles can be changed, by the keys [Misc.textStyles] uses. */
object TextStyles {
    const val ALL = "all"

    /** Every part of the card, with the name the editor shows. */
    val PARTS: Map<String, String> =
        linkedMapOf(
            "name" to "Name",
            "subtitle" to "Subtitle",
            "energy" to "Energy",
            "might" to "Might",
            "type" to "Type and tags",
            "rules" to "Rules text",
            "flavor" to "Flavour text",
            "info" to "Bottom line",
        )
}
