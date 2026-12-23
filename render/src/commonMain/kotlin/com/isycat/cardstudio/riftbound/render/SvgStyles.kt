package com.isycat.cardstudio.riftbound.render

/**
 * Moves an SVG's class styles (a `<style>` sheet of `.name { … }` rules, as design tools write them) onto the elements
 * that use them, as style attributes. Skia's SVG reader doesn't read style sheets, so without this such a picture (most
 * of the newer set symbols) draws all black.
 */
internal object SvgStyles {
    /** [svg] with each element's classes' declarations in its style attribute, before its own; as it was without a sheet. */
    fun inline(svg: String): String {
        val sheets = STYLE.findAll(svg).joinToString("\n") { it.groupValues[1] }
        if (sheets.isEmpty()) return svg
        val rules = rules(sheets)
        if (rules.isEmpty()) return svg
        return TAG.replace(svg) { tag -> styled(tag.value, rules) }
    }

    /** A rule of the sheet: the classes it styles and its declarations. */
    private class Rule(val classes: Set<String>, val declarations: String)

    // The sheet's rules whose selectors are plain classes (`.a, .b { … }`), in order, so later ones win as in CSS.
    private fun rules(css: String): List<Rule> {
        val clean = COMMENT.replace(css.replace("<![CDATA[", "").replace("]]>", ""), "")
        return RULE.findAll(clean).mapNotNull { rule ->
            val declarations = rule.groupValues[2].trim().trimEnd(';').trim()
            val classes = rule.groupValues[1].split(',').mapNotNull { CLASS_SELECTOR.matchEntire(it.trim())?.groupValues?.get(1) }.toSet()
            Rule(classes, declarations).takeIf { declarations.isNotEmpty() && classes.isNotEmpty() }
        }.toList()
    }

    // [tag] with its classes' declarations, then its own style, as its style attribute.
    private fun styled(tag: String, rules: List<Rule>): String {
        val classAttr = CLASS_ATTR.find(tag) ?: return tag
        val names = valueOf(classAttr).split(WHITESPACE).toSet()
        val declarations = rules.filter { rule -> rule.classes.any { it in names } }.map { it.declarations }
        if (declarations.isEmpty()) return tag
        val own = STYLE_ATTR.find(tag)
        val ownDeclarations = own?.let { valueOf(it).trim().trimEnd(';').trim() }?.takeIf { it.isNotEmpty() }
        val merged = (declarations + listOfNotNull(ownDeclarations)).joinToString(";")
        val quote = if ('"' in merged) '\'' else '"'
        val withoutStyle = own?.let { tag.removeRange(it.range) } ?: tag
        val classAgain = CLASS_ATTR.find(withoutStyle) ?: return tag
        return withoutStyle.replaceRange(classAgain.range, " style=$quote$merged$quote")
    }

    // An attribute's value, without its quotes.
    private fun valueOf(attribute: MatchResult): String = attribute.groupValues[1].let { it.substring(1, it.length - 1) }

    private val STYLE = Regex("""<style[^>]*>([\s\S]*?)</style>""", RegexOption.IGNORE_CASE)
    private val COMMENT = Regex("""/\*[\s\S]*?\*/""")
    private val RULE = Regex("""([^{}]+)\{([^{}]*)\}""")
    private val CLASS_SELECTOR = Regex("""\.([A-Za-z0-9_-]+)""")
    private val TAG = Regex("""<[A-Za-z][^<>]*>""")
    private val CLASS_ATTR = Regex("""\sclass\s*=\s*("[^"]*"|'[^']*')""")
    private val STYLE_ATTR = Regex("""\sstyle\s*=\s*("[^"]*"|'[^']*')""")
    private val WHITESPACE = Regex("\\s+")
}
