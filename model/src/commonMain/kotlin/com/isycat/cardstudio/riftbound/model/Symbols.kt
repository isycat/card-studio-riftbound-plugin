package com.isycat.cardstudio.riftbound.model

import com.isycat.cardstudio.kit.text.MarkupToken

/**
 * The symbols and keywords a card's text can hold, by the names [Markup] reads between brackets.
 *
 * Symbols are lowercase: `[2]` (energy, up to 20, or `[X]`), a domain's power `[fury]`, `[any]` for the rainbow rune,
 * `[power]`, `[might]`, `[exhaust]`, and the type icons (`[unit-icon]`). They're read whatever their case, from a unique
 * start of their name (`[fu]`, `[exh]`), and from the forms card databases write (`{energy:2}`, `{power:fury}`,
 * `:rb_rune_fury:` written as `[rb_rune_fury]`).
 *
 * Keywords are capitalised badges: `[Accelerate]`, `[Shield 2]`, `[Level 6]`, coloured as printed cards colour them
 * ([Keywords]). A capitalised name nothing knows is a badge too, grey, so new keywords can be written before the plugin
 * knows them; `[Name#RRGGBB]` picks its colour. `[>]` puts the arrow on the badge before it and `[>>]` joins two
 * arrowed badges. A lowercase name nothing knows is left as the text it is.
 */
object Symbols {
    /** What a token draws. */
    sealed interface Resolved

    /** A symbol glyph: [kind] and its [value] (the energy number, the domain's slug). */
    data class Symbol(val kind: Kind, val value: String = "") : Resolved {
        /** The name the editor writes it as. */
        val canonical: String get() = when (kind) {
            Kind.ENERGY -> value
            Kind.POWER -> value
            Kind.TYPE -> "$value-icon"
            else -> kind.slug
        }
    }

    /** A keyword's badge: its [text] as printed (`Shield 2`) and its colours. */
    data class Badge(val text: String, val keyword: Keyword?, val background: String, val foreground: String) : Resolved

    /** The arrow on the badge before it (`[>]`), or the joiner before a second arrowed badge (`[>>]`). */
    data class Arrow(val join: Boolean) : Resolved

    enum class Kind(val slug: String) {
        ENERGY("energy"),

        /** A domain's power ([Symbol.value] its slug), the rainbow rune ([Domain.ANY]), or plain power (`power`). */
        POWER("power"),
        MIGHT("might"),
        EXHAUST("exhaust"),

        /** A card type's icon ([Symbol.value] the type: unit, champion, legend, gear, spell, battlefield). */
        TYPE("type"),
    }

    /** The highest energy number written as a symbol. */
    const val MAX_ENERGY = 20

    /** The type icons, by the names they're written with (before `-icon`). */
    val TYPE_ICONS = listOf("unit", "champion", "legend", "gear", "spell", "battlefield")

    private const val GENERIC_POWER = "power"

    // The highest energy a printed card costs, the last the editor offers.
    private const val PRINTED_ENERGY = 12

    /** Every symbol, by its full name, in the order the editor offers them. */
    val ALL: List<Symbol> = buildList {
        for (n in 0..PRINTED_ENERGY) add(Symbol(Kind.ENERGY, "$n"))
        add(Symbol(Kind.ENERGY, "X"))
        Domain.entries.forEach { add(Symbol(Kind.POWER, it.slug)) }
        add(Symbol(Kind.POWER, Domain.ANY))
        add(Symbol(Kind.POWER, GENERIC_POWER))
        add(Symbol(Kind.MIGHT))
        add(Symbol(Kind.EXHAUST))
        TYPE_ICONS.forEach { add(Symbol(Kind.TYPE, it)) }
    }

    // Every symbol name, aliases too, lowercase.
    private val NAMES: Map<String, Symbol> = buildMap {
        ALL.forEach { put(it.canonical.lowercase(), it) }
        Domain.entries.forEach {
            val power = Symbol(Kind.POWER, it.slug)
            put("power:${it.slug}", power)
            put("rune:${it.slug}", power)
            put("rb_rune_${it.slug}", power)
        }
        val any = Symbol(Kind.POWER, Domain.ANY)
        listOf("rainbow", "power:any", "power:rainbow", "rune:rainbow", "rb_rune_rainbow").forEach { put(it, any) }
        put("rb_power", Symbol(Kind.POWER, GENERIC_POWER))
        listOf("rb_might").forEach { put(it, Symbol(Kind.MIGHT)) }
        listOf("tap", "t", "rb_exhaust", "exhausted").forEach { put(it, Symbol(Kind.EXHAUST)) }
        TYPE_ICONS.forEach { put("icon:$it", Symbol(Kind.TYPE, it)) }
    }

    /** What [token] draws, or null when it's plain text (a lowercase name nothing knows). */
    fun resolve(token: MarkupToken): Resolved? = resolve(token.name)

    /** What a token's [name] (what's between its brackets) draws, or null for plain text. */
    fun resolve(name: String): Resolved? = when (val text = name.trim()) {
        "" -> null
        ">" -> Arrow(join = false)
        ">>" -> Arrow(join = true)
        else -> symbol(text) ?: badge(text)
    }

    /** The symbol [name] names, by its name, an alias or a unique start of one. */
    fun symbol(name: String): Symbol? {
        val key = name.trim().lowercase().removePrefix("rb_").let { if (it.startsWith("energy_")) it.removePrefix("energy_") else it }
            .let { if (it.startsWith("rune_")) "rune:${it.removePrefix("rune_")}" else it }
        // Else a unique start of a full name: [fu] for fury, [exh] for exhaust.
        return energy(key) ?: NAMES[key] ?: NAMES["rb_$key"]
            ?: ALL.filter {
                key.length >= MIN_ABBREVIATION && it.kind != Kind.ENERGY && it.canonical.lowercase().startsWith(key)
            }.singleOrNull()
    }

    private fun energy(key: String): Symbol? {
        val value = key.removePrefix("energy:").removePrefix("energy").trim()
        if (value == "x") return Symbol(Kind.ENERGY, "X")
        val n = value.toIntOrNull() ?: return null
        return if (n in 0..MAX_ENERGY && value == "$n") Symbol(Kind.ENERGY, "$n") else null
    }

    /** The badge [text] makes: a keyword, or a capitalised word's custom badge. Null when it's neither. */
    fun badge(text: String): Badge? {
        val hash = text.indexOf('#')
        val label = (if (hash >= 0) text.substring(0, hash) else text).trim()
        val color = if (hash >= 0) text.substring(hash + 1).split('#').map { it.trim() } else emptyList()
        if (label.isEmpty()) return null
        val (word, number) = splitNumber(label)
        val keyword = Keywords.of(word)
        if (keyword == null && !label.first().isUpperCase()) return null
        val printed = if (keyword != null) listOfNotNull(keyword.name, number).joinToString(" ") else label
        val background = color.getOrNull(0)?.let(::hex) ?: keyword?.group?.background ?: Keywords.Group.GREY.background
        val foreground = color.getOrNull(1)?.let(::hex) ?: if (color.isEmpty()) keyword?.group?.foreground ?: WHITE else WHITE
        return Badge(printed, keyword, background, foreground)
    }

    /** A keyword's name and its number: `Shield 2` is `Shield` and `2`. */
    private fun splitNumber(label: String): Pair<String, String?> {
        val match = NUMBERED.matchEntire(label) ?: return label to null
        return match.groupValues[1].trim() to match.groupValues[2]
    }

    private fun hex(value: String): String? = value.removePrefix("#").takeIf { HEX.matches(it) }?.let { "#$it" }

    /**
     * [token] written the editor's way: square brackets and full names (`{power:fury}` and `[fu]` both become `[fury]`,
     * `{energy:2}` becomes `[2]`, `[shield 2]` becomes `[Shield 2]`). A token that's neither a symbol nor a keyword is
     * left as it was written.
     */
    fun canonical(token: MarkupToken): String = when (val resolved = resolve(token)) {
        is Symbol -> "[${resolved.canonical}]"
        is Badge -> if (resolved.keyword != null && '#' !in token.name) "[${resolved.text}]" else "[${token.name}]"
        is Arrow -> if (resolved.join) "[>>]" else "[>]"
        null -> token.source
    }

    private const val MIN_ABBREVIATION = 2
    private const val WHITE = "#FFFFFF"
    private val NUMBERED = Regex("""^(.*?)\s+(\d+|X)$""")
    private val HEX = Regex("""[0-9A-Fa-f]{3}|[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8}""")
}

/**
 * A keyword and how printed cards draw its badge: its [group]'s colours, and its [reminder] text, which the editor
 * offers after it (`{n}` stands for the keyword's number, `{cost}` for what follows it).
 */
data class Keyword(val name: String, val group: Keywords.Group, val reminder: String? = null, val numbered: Boolean = false)

/** The keywords cards print, by their badge colours. */
object Keywords {
    /** A badge colour, with the text colour it takes. */
    enum class Group(val background: String, val foreground: String) {
        /** Timing: when a card can be played. */
        GREEN("#21705B", "#FFFFFF"),

        /** Combat. */
        PINK("#CE356B", "#FFFFFF"),

        /** Actions and abilities. */
        GREY("#6D6E6B", "#FFFFFF"),

        /** Conditions and triggers. */
        YELLOW("#94B42A", "#1E1314"),
    }

    val ALL: List<Keyword> =
        listOf(
            Keyword("Accelerate", Group.GREEN, "(You may pay [1]{power} as an additional cost to have me enter ready.)"),
            Keyword("Action", Group.GREEN, "(Play on your turn or in showdowns.)"),
            Keyword("Ambush", Group.GREEN, "(You may play me as a [Reaction] to a battlefield where you have units.)"),
            Keyword("Deploy", Group.GREEN, "(Play this only to a battlefield. When an opponent holds here, kill this.)"),
            Keyword("Flow", Group.GREEN, "(You may play this from your trash for its Flow cost. Then banish it.)"),
            Keyword("Hidden", Group.GREEN, "(Hide now for [any] to react with later for [0].)"),
            Keyword("Legion", Group.GREEN, "(Get the effect if you've played another card this turn.)"),
            Keyword("Quick-Draw", Group.GREEN, "(This has [Reaction]. When you play it, attach it to a unit you control.)"),
            Keyword("Reaction", Group.GREEN, "(Play any time, even before spells and abilities resolve.)"),
            Keyword("Repeat", Group.GREEN, "(You may pay the additional cost to repeat this spell's effect.)"),
            Keyword("Show Off", Group.GREEN, "(As you play this, you may reveal a unit from your hand or pick a friendly unit.)"),
            Keyword("Assault", Group.PINK, "(+{n} [might] while I'm an attacker.)", numbered = true),
            Keyword("Backline", Group.PINK, "(I must be assigned combat damage last.)"),
            Keyword("Disarm", Group.PINK, "(When I attack, give an enemy unit here -{n} [might] this turn.)", numbered = true),
            Keyword("Shield", Group.PINK, "(+{n} [might] while I'm a defender.)", numbered = true),
            Keyword("Tank", Group.PINK, "(I must be assigned combat damage first.)"),
            Keyword("Add", Group.GREY, "(Abilities that add resources can't be reacted to.)"),
            Keyword("Buff", Group.GREY, "(Give it a +1 [might] buff if it doesn't have one.)"),
            Keyword("Burn", Group.GREY, "(Put the top {n} cards of your Main Deck into your trash.)", numbered = true),
            Keyword("Empower", Group.GREY, "({cost}: Empower me. Use only if not Empowered.)"),
            Keyword("Equip", Group.GREY, "({cost}: Attach this to a unit you control.)"),
            Keyword("Mighty", Group.GREY, "(A unit is Mighty while it has 5+ [might].)"),
            Keyword("Predict", Group.GREY, "(Look at the top card of your Main Deck. You may recycle it.)", numbered = true),
            Keyword("Stun", Group.GREY, "(It doesn't deal combat damage this turn.)"),
            Keyword("Unique", Group.GREY, "(Your deck can only have 1 card with this name.)"),
            Keyword("Vision", Group.GREY, "(When you play me, look at the top card of your Main Deck. You may recycle it.)"),
            Keyword(
                "Weaponmaster",
                Group.GREY,
                "(When you play me, you may [Equip] one of your Equipment to me for [any] less, even if it's already attached.)",
            ),
            Keyword("Deathknell", Group.YELLOW, "(When I die, get the effect.)"),
            Keyword("Deflect", Group.YELLOW, "(Opponents must pay [any] to choose me with a spell or ability.)", numbered = true),
            Keyword("Empowered", Group.YELLOW),
            Keyword("Ganking", Group.YELLOW, "(I can move from battlefield to battlefield.)"),
            Keyword("Hunt", Group.YELLOW, "(When I conquer or hold, gain {n} XP.)", numbered = true),
            Keyword("Level", Group.YELLOW, "(While you have {n}+ XP, get the effect.)", numbered = true),
            Keyword("Temporary", Group.YELLOW, "(Kill this at the start of its controller's Beginning Phase, before scoring.)"),
        )

    /** Keywords that take the cost written after them inside their badge, as printed cards draw it: `[Equip] [order]`. */
    val TAKES_COST = setOf("Empower", "Equip", "Repeat", "Accelerate")

    /** The keyword [name] names, whatever its case, or from a unique start of at least three letters (`[Acc]`). */
    fun of(name: String): Keyword? {
        val key = name.trim().lowercase()
        if (key.isEmpty()) return null
        return ALL.firstOrNull { it.name.lowercase() == key }
            ?: ALL.filter { key.length >= MIN_ABBREVIATION && it.name.lowercase().startsWith(key) }.singleOrNull()
    }

    private const val MIN_ABBREVIATION = 3
}
