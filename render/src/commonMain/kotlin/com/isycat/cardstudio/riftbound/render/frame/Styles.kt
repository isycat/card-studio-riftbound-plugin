package com.isycat.cardstudio.riftbound.render.frame

import com.isycat.cardstudio.kit.platform.locked
import com.isycat.cardstudio.riftbound.model.CardType
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.RIFTBOUND_FILES
import com.isycat.cardstudio.riftbound.model.Rarity
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.TokenType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.concurrent.Volatile

/**
 * One piece of a frame's style: where a part of the card sits and how it's drawn (`name`: its position, font, size and
 * colour). Read from the design data, so a missing value is the default the reader gives.
 */
class Style(val json: JsonObject) {
    operator fun get(key: String): Style? = (json[key] as? JsonObject)?.let(::Style)

    fun has(key: String): Boolean = json[key] != null && json[key] !is JsonNull

    fun num(key: String, default: Float = 0f): Float = (json[key] as? JsonPrimitive)?.floatOrNull ?: default

    fun numOrNull(key: String): Float? = (json[key] as? JsonPrimitive)?.floatOrNull

    fun str(key: String): String? = (json[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    fun bool(key: String): Boolean = (json[key] as? JsonPrimitive)?.booleanOrNull == true

    /** Whether the part is drawn: present and not switched off. */
    val visible: Boolean get() = (json["isVisible"] as? JsonPrimitive)?.booleanOrNull != false

    /** A colour value, which the data may give as a gradient's stops (`[0, "#fff", 1, "#000"]`): its first colour then. */
    fun color(key: String, default: String): String = when (val v = json[key]) {
        is JsonPrimitive -> if (v.isString) v.content else default
        is JsonArray -> v.getOrNull(1)?.jsonPrimitive?.content ?: default
        else -> default
    }

    /** This style with [changes] laid over it. */
    fun with(vararg changes: Pair<String, JsonElement?>): Style =
        Style(JsonObject(json + changes.mapNotNull { (k, v) -> v?.let { k to it } }))

    companion object {
        val EMPTY = Style(JsonObject(emptyMap()))
    }
}

/**
 * The frame designs: every card type, domain pair and rarity's style, from `riftbound/styles.json`. A card's style is
 * found by its type, its domains and its rarity ([forCard]), with the closest design standing in where there's none
 * for exactly that card (a common two-domain unit borrows the epic's colours).
 */
class StyleLibrary private constructor(
    private val values: List<JsonElement>,
    private val sets: Map<String, Map<String, Int>>,
    val constants: Style,
) {
    private val resolved = HashMap<String, Style?>()

    /** Each domain's colour by its slug, which its power symbols in the text are printed in. */
    val domainColors: Map<String, Int> by lazy {
        constants["domainColors"]?.json?.mapNotNull { (name, value) ->
            val color = (value as? JsonPrimitive)?.content?.let { Layout.parseColor(it) } ?: return@mapNotNull null
            name.lowercase() to color
        }?.toMap().orEmpty()
    }

    private fun set(key: String): Style? = locked(resolved) {
        resolved.getOrPut(key) {
            sets[key]?.let { props -> printed(key, Style(JsonObject(props.mapValues { (_, i) -> values[i] }))) }
        }
    }

    // The design stored under [key] with the parts printed cards place differently laid over it, as measured on scans.
    private fun printed(key: String, style: Style): Style {
        val parts = key.split('|')
        val type = parts.first()
        val rarity = parts.last()
        val changes = mutableListOf<Pair<String, JsonElement?>>()
        val bar = style["domainBar"]
        // A rare's name bar starts below the type tag's baseline and runs a pixel further down than the design has it.
        if (rarity == "Rare" && type != "Legend" && bar != null) {
            changes += "domainBar" to bar.with("y" to JsonPrimitive(RARE_BAR_TOP), "height" to JsonPrimitive(RARE_BAR_HEIGHT)).json
        }
        // A name on the bar starts a little further in.
        val name = style["name"]
        if (name != null && type != "Battlefield" && !type.startsWith("Token") && name.str("align") != "center" && name.has("x")) {
            changes += "name" to name.with("x" to JsonPrimitive(name.num("x") + NAME_SHIFT)).json
        }
        // The type tag's word sits as far in as the epic frames' does, on the common, uncommon, rare, rune and battlefield
        // tags.
        val typeText = style["typeText"]
        val tagged = type != "Legend" && !type.startsWith("Token")
        if (tagged && typeText != null && typeText.has("backgroundColor") && typeText.num("x") < TYPE_TEXT_X) {
            changes += "typeText" to typeText.with("x" to JsonPrimitive(TYPE_TEXT_X)).json
        }
        // A common rune's frame lines are printed white, not grey.
        val template = style["template"]
        if (type == "Rune" && rarity != "Epic" && template != null) {
            changes += "template" to template.with("rarityColor" to JsonPrimitive("#fff")).json
        }
        return if (changes.isEmpty()) style else style.with(*changes.toTypedArray())
    }

    /** The design stored under [key] (`Unit|Fury||Common`), as it's stored. */
    internal fun style(key: String): Style? = set(key)

    /** The style [card] is drawn with, or null when there's no design for its type. */
    fun forCard(card: RbCard): Style? = Key.of(card).let { forKey(it) ?: forKey(it.nearest()) }

    /** The rarity whose design [card] is drawn with because there's none for its own, or null when it has its own. */
    fun borrowed(card: RbCard): String? = Key.of(card).let { key -> key.nearest().rarity.takeIf { forKey(key) == null } }

    private fun forKey(key: Key): Style? = if (key.type == "SignatureChampionUnit") signatureChampion(key) else lookup(key)

    // A signature champion unit: a signature unit's frame with a champion's name, title and icon.
    private fun signatureChampion(key: Key): Style? {
        val signature = lookup(key.copy(type = "SignatureUnit"))
        val champion = lookup(key.copy(type = "ChampionUnit", domains = key.domains.take(1)))
        if (signature == null || champion == null) return signature ?: champion
        return signature.with(
            "name" to champion.json["name"],
            "nameTag" to champion.json["nameTag"],
            "subname" to champion.json["subname"],
            "typeIcon" to champion.json["typeIcon"],
        )
    }

    private fun lookup(key: Key): Style? {
        val (first, second) = key.domains.getOrNull(0) to key.domains.getOrNull(1)
        for (candidate in key.candidates()) {
            val style = set(candidate) ?: continue
            val parts = candidate.split('|')
            // Found under the other order: the design's first and second domains swap.
            val swapped = second != null && second != first && parts[1] == second && parts[2] == first
            return if (swapped) swap(style) else style
        }
        return null
    }

    /** What a card is looked up by: its design type, domains (display names) and rarity. */
    internal data class Key(val type: String, val domains: List<String>, val rarity: String) {
        /** The key whose design is nearest where there's none for this one: a showcase card is drawn as an epic one. */
        fun nearest(): Key = copy(rarity = "Epic")

        fun candidates(): List<String> = when {
            type.startsWith("Token") -> listOf("$type|Neutral||${tokenRarity()}")
            type == "Battlefield" -> listOf("Battlefield|Neutral||$rarity")
            type == "Rune" -> listOf("Rune|${domains.firstOrNull() ?: "Fury"}||${if (rarity == "Epic") "Epic" else "Uncommon"}")
            else -> {
                val design = when (type) {
                    "SignatureUnit", "SignatureChampionUnit" -> "Unit"
                    "SignatureSpell" -> "Spell"
                    "SignatureGear" -> "Gear"
                    else -> type
                }
                val a = domains.firstOrNull() ?: "Fury"
                val c = domains.getOrNull(1)
                val r = if (type == "UnitGear" && rarity !in COMMON_UNCOMMON) "Uncommon" else rarity
                buildList {
                    if (c != null && c != a) {
                        add("$design|$a|$c|$r")
                        add("$design|$c|$a|$r")
                    } else {
                        add("$design|$a|$a|$r")
                    }
                    add("$design|$a||$r")
                }
            }
        }

        private fun tokenRarity() = if (rarity == "Common") "Uncommon" else "Epic"

        companion object {
            private val COMMON_UNCOMMON = setOf("Common", "Uncommon")

            fun of(card: RbCard): Key {
                val d = card.design
                val type = when (d.type) {
                    CardType.UNIT -> when {
                        d.champion && d.signature -> "SignatureChampionUnit"
                        d.champion -> "ChampionUnit"
                        d.signature -> "SignatureUnit"
                        else -> "Unit"
                    }
                    CardType.SPELL -> if (d.signature) "SignatureSpell" else "Spell"
                    CardType.GEAR -> when {
                        d.equipment -> "GearEquipment"
                        d.signature -> "SignatureGear"
                        else -> "Gear"
                    }
                    CardType.UNIT_GEAR -> "UnitGear"
                    CardType.LEGEND -> "Legend"
                    CardType.BATTLEFIELD -> "Battlefield"
                    CardType.RUNE -> "Rune"
                    CardType.TOKEN ->
                        "Token" + d.tokenType.displayName +
                            if (d.tokenType == TokenType.GEAR && d.equipment) "Equipment" else ""
                }
                val domains = domainsOf(card).map { it.displayName }
                return Key(type, domains, rarityOf(card).displayName)
            }

            /** The rarity [card]'s frame is drawn as: its look or its own, made one its type is printed in. */
            fun rarityOf(card: RbCard): Rarity {
                val d = card.design
                val r = d.look ?: card.info.rarity
                val signature = d.signature && (d.type == CardType.UNIT || d.type == CardType.SPELL || d.type == CardType.GEAR)
                return when {
                    signature -> if (r == Rarity.SHOWCASE) Rarity.SHOWCASE else Rarity.EPIC
                    d.type == CardType.UNIT_GEAR && r !in setOf(Rarity.COMMON, Rarity.UNCOMMON) -> Rarity.UNCOMMON
                    d.type == CardType.TOKEN && r !in setOf(Rarity.COMMON, Rarity.UNCOMMON) -> Rarity.COMMON
                    d.type == CardType.BATTLEFIELD && r == Rarity.RARE -> Rarity.UNCOMMON
                    d.type == CardType.RUNE -> if (r == Rarity.EPIC || r == Rarity.SHOWCASE) Rarity.EPIC else Rarity.COMMON
                    r == Rarity.SHOWCASE -> Rarity.EPIC
                    else -> r
                }
            }

            /** The domains [card]'s frame is painted in: none for battlefields and tokens, one or two for the rest. */
            fun domainsOf(card: RbCard): List<Domain> {
                val d = card.design
                if (d.type == CardType.BATTLEFIELD || d.type == CardType.TOKEN) return emptyList()
                val own = d.domains.distinct().ifEmpty { listOf(Domain.FURY) }
                val two = d.type == CardType.LEGEND || d.signature
                return if (two) own.take(2) else own.take(1)
            }
        }
    }

    // The style with its first and second domains' colours, icons and marks swapped.
    private fun swap(style: Style): Style {
        fun JsonObject.swapped(vararg pairs: Pair<String, String>): JsonObject {
            val map = toMutableMap()
            for ((a, b) in pairs) {
                val va = this[a]
                val vb = this[b]
                if (vb != null) map[a] = vb else map.remove(a)
                if (va != null) map[b] = va else map.remove(b)
            }
            return JsonObject(map)
        }
        val json = style.json.toMutableMap()
        (json["domainBar"] as? JsonObject)?.let { bar ->
            val background = bar["background"] as? JsonObject
            if (background != null) {
                val swapped = background.swapped("color" to "color2", "colorDark" to "colorDark2").toMutableMap()
                val marks = background["marks"] as? JsonObject
                val marksStart = background["marksStart"] as? JsonObject
                if (marks != null) swapped["marks"] = JsonObject(marks + ("color" to (marksStart?.get("color") ?: marks["color"]!!)))
                if (marksStart != null) {
                    swapped["marksStart"] = JsonObject(marksStart + ("color" to (marks?.get("color") ?: marksStart["color"]!!)))
                }
                json["domainBar"] = JsonObject(bar + ("background" to JsonObject(swapped)))
            }
        }
        (json["domainCircles"] as? JsonObject)?.let {
            json["domainCircles"] = it.swapped(
                "color" to "color2",
                "colorDark" to "colorDark2",
                "icon" to "icon2",
                "mark" to "mark2",
                "size" to "size2",
                "offsetX" to "offsetX2",
                "offsetY" to "offsetY2",
            )
        }
        (json["domainIcons"] as? JsonObject)?.let {
            json["domainIcons"] = it.swapped(
                "icon1" to "icon2",
                "color" to "color2",
                "backgroundColor" to "backgroundColor2",
                "size" to "size2",
                "iconOffsetX" to "iconOffsetX2",
                "iconOffsetY" to "iconOffsetY2",
            )
        }
        (json["domainColors"] as? JsonObject)?.let { colors ->
            val primary = colors["primary"]
            val secondary = colors["secondary"]
            json["domainColors"] =
                JsonObject(colors + listOfNotNull(secondary?.let { "primary" to it }, primary?.let { "secondary" to it }))
        }
        return Style(JsonObject(json))
    }

    companion object {
        private const val RARE_BAR_TOP = 580
        private const val RARE_BAR_HEIGHT = 83
        private const val NAME_SHIFT = 2f
        private const val TYPE_TEXT_X = 78f

        /** The bundled designs, read once, with the domains' marks from the plugin's basics (the kit's Basics). */
        val bundled: StyleLibrary by lazy { parse(designs ?: text(DESIGNS), text(MARKS)) }

        // The text of [DESIGNS], when [load] has read it.
        @Volatile
        private var designs: String? = null

        /** Reads the [bundled] designs in steps, with a [pause] between them, so their first use has none of it to do. */
        suspend fun load(pause: suspend () -> Unit) {
            designs = text(DESIGNS)
            pause()
            bundled
            designs = null
        }

        private const val DESIGNS = "riftbound/styles.json"
        private const val MARKS = "riftbound/icons/domain-marks.json"

        private fun text(path: String): String = checkNotNull(RIFTBOUND_FILES.read(path)) { "The plugin has no $path" }.decodeToString()

        /** The designs in [text], with the domains' [marks]: each one's outline as an SVG path, by the domain's name. */
        fun parse(text: String, marks: String = "{}"): StyleLibrary {
            val root = Json.parseToJsonElement(text).jsonObject
            val values = (root["values"] as JsonArray).toList()
            val sets = root["sets"]!!.jsonObject.mapValues { (_, v) -> v.jsonObject.mapValues { (_, i) -> i.jsonPrimitive.int } }
            val constants = root["constants"]!!.jsonObject + ("domainMarkPaths" to Json.parseToJsonElement(marks))
            return StyleLibrary(values, sets, Style(JsonObject(constants)))
        }
    }
}
