package com.isycat.cardstudio.riftbound.ui

import com.isycat.cardstudio.kit.ui.PartMap

/** Where each part of the card is edited, as the kit's [com.isycat.cardstudio.kit.ui.PartFields] looks it up. */
object Parts : PartMap {
    /**
     * The field that edits [part] as the scene names it: a piece of a part (`rules:flipped`, `info:set`) is edited
     * with the part, the frame's pieces with the design, and a picture has a field of its own.
     */
    override fun fieldOf(part: String): String = when {
        part.startsWith("art:") -> part
        part.startsWith("frame:circle") -> "domains"
        else -> PIECES[part] ?: when (val whole = part.substringBefore(':')) {
            "frame", "bar", "text-box", "backdrop", "flavor-block", "icons" -> "type"
            else -> whole
        }
    }

    // The pieces whose field isn't their part's.
    private val PIECES =
        mapOf(
            "type:tags" to "tags",
            "type:icon" to "type",
            "type:tag" to "type",
            "frame:energy" to "energy",
            "frame:trash" to "trash",
            "icons:rarity" to "rarity",
            "icons:domains" to "domains",
            "info:set" to "set",
            "info:number" to "set",
            "info:language" to "set",
        )

    /** Whether picking [field] focuses it; a picture's box is only scrolled to and outlined. */
    override fun focusesOnPick(field: String): Boolean = !WHOLE_ITEM.matches(field)

    private val WHOLE_ITEM = Regex("art:\\d+")

    /** The panel section [field] is in. */
    override fun sectionOf(field: String): String = when {
        field.startsWith("art:") -> Sections.ART
        else ->
            when (field) {
                "type", "domains" -> Sections.DESIGN
                "name", "subtitle", "energy", "power", "might", "tags", "rules", "equipment", "flavor" -> Sections.CARD
                "set", "rarity", "info" -> Sections.INFO
                else -> Sections.MISC
            }
    }
}

/** The panels' sections, by id. */
object Sections {
    const val DESIGN = "design"
    const val ART = "art"
    const val CARD = "card"
    const val INFO = "info"
    const val MISC = "misc"
}
