package com.isycat.cardstudio.riftbound.model.importers

import com.isycat.cardstudio.kit.text.codePointString
import com.isycat.cardstudio.riftbound.model.CardInfo
import com.isycat.cardstudio.riftbound.model.CardType
import com.isycat.cardstudio.riftbound.model.Design
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.Rarity
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.Tags
import com.isycat.cardstudio.riftbound.model.TokenType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Cards from the official Riftbound card gallery: one card's data (an object with a `publicCode`), or the gallery
 * page's data, whose first card is taken ([cards] has them all).
 *
 * The gallery writes rules text as HTML, with keywords in square brackets (`[Shield 2]`) and symbols as `:rb_might:`;
 * both become the editor's markup. Equipment text is the gallery's `effect`.
 */
object OfficialGalleryImporter : CardImporter {
    override val siteName = "the Riftbound card gallery"

    override fun accepts(text: String): Boolean = parseJson(text)?.let(::firstCard) != null

    override fun import(text: String): ImportedCard {
        val data = requireNotNull(parseJson(text)?.let(::firstCard)) { "Not a card from the Riftbound card gallery" }
        return ImportedCard(card(data, cards(text)), siteName)
    }

    /** Every card in [text], the gallery page's data or one card's, in the gallery's order. */
    fun cards(text: String): List<JsonObject> = parseJson(text)?.let { buildList { collect(it, this) } }.orEmpty()

    /** The code [data]'s card is printed with (`RAD-038/167`). */
    fun code(data: JsonObject): String = data.string("publicCode").orEmpty()

    /**
     * The card [data] describes. With the rest of its [gallery], an alternate art (`RAD-043a`) is drawn in its first
     * printing's frame, as it's printed: a rare's alternate art keeps the rare's frame, though the gallery calls it a
     * showcase. A card numbered past its set's size (`UNL-231/219`) is printed full-art, in the epic frame, whatever its
     * rarity.
     */
    fun card(data: JsonObject, gallery: List<JsonObject> = emptyList()): RbCard {
        val card = printed(data)
        if (overnumbered(code(data)) && card.design.type != CardType.BATTLEFIELD && card.info.rarity in BELOW_EPIC) {
            return card.copy(design = card.design.copy(look = Rarity.EPIC))
        }
        val base = ALTERNATE.matchEntire(code(data))?.let { m -> gallery.firstOrNull { code(it) == m.groupValues[1] + m.groupValues[2] } }
        val look = base?.let(::infoOf)?.rarity?.takeIf { it != card.info.rarity } ?: return card
        return card.copy(design = card.design.copy(look = look))
    }

    private fun overnumbered(code: String): Boolean {
        val m = NUMBER.find(code) ?: return false
        return m.groupValues[1].toInt() > m.groupValues[2].toInt()
    }

    private fun printed(data: JsonObject): RbCard {
        val effect = text(data, "effect")
        val design = designOf(data, effect)
        val name = data.string("name").orEmpty().replace(VARIANT, "")
        val (subtitle, tags) = subtitleAndTags(data, design, name)
        val rules = text(data, "text")
        val might = if (design.equipment) value(data, "mightBonus") ?: value(data, "might") else value(data, "might")
        return RbCard(
            design = design,
            name = name,
            subtitle = subtitle,
            energy = value(data, "energy").orEmpty(),
            power = value(data, "power")?.toIntOrNull() ?: 0,
            might = might.orEmpty(),
            tags = tags,
            rules = if (design.equipment ||
                effect.isEmpty()
            ) {
                rules
            } else {
                listOf(rules, effect).filter { it.isNotEmpty() }.joinToString("\n")
            },
            equipment = if (design.equipment) effect else "",
            info = infoOf(data),
        )
    }

    private fun designOf(data: JsonObject, effect: String): Design {
        val types = data.obj("cardType")?.objects("type")?.mapNotNull { it.string("id") }.orEmpty()
        val supers = data.obj("cardType")?.objects("superType")?.mapNotNull { it.string("id") }.orEmpty()
        val type = typeOf(types, supers, hasEffect = effect.isNotEmpty(), hasMight = value(data, "might") != null)
        val noDomains = type == CardType.BATTLEFIELD || type == CardType.TOKEN
        return Design(
            type = type,
            domains = if (noDomains) emptyList() else domainsOf(data).ifEmpty { listOf(Domain.FURY) },
            champion = "champion" in supers && type == CardType.UNIT,
            signature = "signature" in supers,
            equipment = (type == CardType.GEAR || type == CardType.TOKEN) &&
                ("Equipment" in tagsOf(data) || value(data, "mightBonus") != null || effect.isNotEmpty()),
            tokenType = when {
                type != CardType.TOKEN || "unit" in types -> TokenType.UNIT
                "gear" in types -> TokenType.GEAR
                data.string("name").orEmpty().contains("Tracker", ignoreCase = true) -> TokenType.TRACKER
                else -> TokenType.BUFF
            },
        )
    }

    // The champion's name and the tags as printed: a champion unit prints its own name in the type line, a legend and a
    // signature card their champion's, which the gallery gives as a tag. The frame prints an equipment's tag itself, cards
    // never print the gallery's Device tag, and a region comes before the other tags.
    private fun subtitleAndTags(data: JsonObject, design: Design, name: String): Pair<String, List<String>> {
        val printed = tagsOf(data).filterNot {
            (design.champion && it.equals(name, ignoreCase = true)) ||
                (design.equipment && it == "Equipment") ||
                it in Tags.UNPRINTED
        }
        val champion = design.type == CardType.LEGEND || design.signature
        val subtitle = data.string("subtitle").orEmpty().ifEmpty { if (champion) printed.firstOrNull().orEmpty() else "" }
        val tags = printed.filterNot { champion && it.equals(subtitle, ignoreCase = true) }.sortedBy { if (it in Tags.REGIONS) 0 else 1 }
        return subtitle to tags
    }

    private fun infoOf(data: JsonObject): CardInfo {
        val code = code(data)
        val set = data.obj("set")?.obj("value")?.string("id") ?: code.substringBefore('-', "")
        val rarity = data.obj("rarity")?.obj("value")?.string("id")
        return CardInfo(
            set = set,
            number = code.substringAfter('-', ""),
            rarity = Rarity.entries.firstOrNull { it.name.equals(rarity, ignoreCase = true) } ?: Rarity.COMMON,
            language = if (set in NO_LANGUAGE) "" else "EN",
            artist = data.obj("illustrator")?.objects("values")?.mapNotNull { it.string("label") }.orEmpty().joinToString(" & "),
            copyright = YEARS[set]?.let { "• ©${it}RGI" } ?: CardInfo.DEFAULT_COPYRIGHT,
        )
    }

    private fun domainsOf(data: JsonObject): List<Domain> =
        data.obj("domain")?.objects("values")?.mapNotNull { it.string("id")?.let(Domain::of) }.orEmpty()

    private fun tagsOf(data: JsonObject): List<String> = data.obj("tags")?.strings("tags").orEmpty()

    /**
     * The gallery's HTML rules text in the editor's markup: a line per paragraph or line break, `• ` before each item of
     * a list, symbols in square brackets.
     */
    fun text(html: String?): String {
        if (html.isNullOrBlank()) return ""
        val plain = html
            .replace(BREAK, "\n")
            .replace(PARAGRAPH_END, "\n")
            .replace(ITEM, "\n• ")
            .replace(TAG, "")
            .let(::unescape)
            .replace(SYMBOL) { "[rb_${it.groupValues[1]}]" }
        val lines = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.singleOrNull() == NO_TEXT) return ""
        return symbols(lines.joinToString("\n"))
    }

    private fun text(data: JsonObject, key: String): String = text(data.obj(key)?.obj("richText")?.string("body"))

    private fun value(data: JsonObject, key: String): String? = data.obj(key)?.obj("value")?.string("id")?.takeIf { it.isNotBlank() }

    private fun typeOf(types: List<String>, supers: List<String>, hasEffect: Boolean, hasMight: Boolean): CardType = when {
        "battlefield" in types -> CardType.BATTLEFIELD
        "token" in supers -> CardType.TOKEN
        "legend" in types -> CardType.LEGEND
        "rune" in types -> CardType.RUNE
        "unit" in types && "gear" in types -> CardType.UNIT_GEAR
        "unit" in types -> CardType.UNIT
        "spell" in types -> CardType.SPELL
        "gear" in types -> CardType.GEAR
        // A few cards are listed without a type: guess from what they have.
        hasEffect -> CardType.GEAR
        hasMight -> CardType.UNIT
        else -> CardType.SPELL
    }

    private fun firstCard(element: JsonElement): JsonObject? = buildList { collect(element, this, limit = 1) }.firstOrNull()

    private fun collect(element: JsonElement, into: MutableList<JsonObject>, limit: Int = Int.MAX_VALUE) {
        if (into.size >= limit) return
        when (element) {
            is JsonObject -> if (element.string("publicCode") != null && element.obj("cardType") != null) {
                into += element
            } else {
                element.values.forEach { collect(it, into, limit) }
            }
            is JsonArray -> element.forEach { collect(it, into, limit) }
            else -> Unit
        }
    }

    private fun unescape(text: String): String = ENTITY.replace(text) { m ->
        val name = m.groupValues[1]
        when {
            name.startsWith("#x") || name.startsWith("#X") -> name.drop(2).toIntOrNull(HEX_RADIX)?.let(::codePointString)
            name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePointString)
            else -> ENTITIES[name]
        } ?: m.value
    }

    private const val NO_TEXT = "[NO TEXT]"
    private const val HEX_RADIX = 16
    private val BREAK = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val PARAGRAPH_END = Regex("""</p>""", RegexOption.IGNORE_CASE)
    private val ITEM = Regex("""<li[^>]*>""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("""<[^>]+>""")
    private val ENTITY = Regex("""&(#?[A-Za-z0-9]+);""")
    private val SYMBOL = Regex(""":rb_([a-z0-9_]+):""")

    // Printed variants are told apart in the gallery's names: `Recruit (DE)`.
    private val VARIANT = Regex("""\s+\([A-Z]{2,3}\)$""")

    // An alternate art's code: its first printing's number, then a letter (`RAD-043a/167`).
    private val ALTERNATE = Regex("""([A-Z]+-\d+)[a-z](/.*)""")

    // A card's number and its set's size (`UNL-231s/219`).
    private val NUMBER = Regex("""-(\d+)\D*/(\d+)""")
    private val BELOW_EPIC = setOf(Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE)
    private val ENTITIES = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

    // The sets that print no language after the number, and the year each set's copyright line gives.
    private val NO_LANGUAGE = setOf("OGN", "OGS", "SFD", "UNL")
    private val YEARS = mapOf("OGN" to 2025, "OGS" to 2025, "SFD" to 2025, "UNL" to 2026, "VEN" to 2026, "RAD" to 2026)
}
