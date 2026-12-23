package com.isycat.cardstudio.riftbound.render.frame

import com.isycat.cardstudio.kit.text.MarkupText
import com.isycat.cardstudio.kit.text.MarkupToken
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.Keywords
import com.isycat.cardstudio.riftbound.model.Markup
import com.isycat.cardstudio.riftbound.model.Symbols
import com.isycat.cardstudio.riftbound.render.Fonts
import com.isycat.cardstudio.riftbound.render.Icons
import com.isycat.cardstudio.riftbound.render.TextRun
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect

/**
 * A card text (rules, flavour, an equipment's) set the way printed cards set it: paragraphs a line apart, keywords as
 * slanted badges in their colours (with an arrow when they lead an effect), symbols in the symbol font, and reminder
 * text in brackets in italics. It shrinks, everything together, until it fits the height it's given. A domain's power
 * symbol in the text is printed in its domain's colour ([domainColors], by slug).
 */
internal class RichText(
    private val nodes: List<List<Node>>,
    private val style: Style,
    private val symbolFont: Style,
    private val icons: Icons,
    private val domainColors: Map<String, Int> = emptyMap(),
) {
    /** A piece of a paragraph. */
    sealed interface Node {
        data class Text(val text: String, val italic: Boolean) : Node

        data class Glyph(val symbol: Symbols.Symbol, val italic: Boolean) : Node

        class Badge(val badge: Symbols.Badge, val children: MutableList<Node>, var arrow: Boolean = false) : Node

        /** Starts a list item: a bullet, with the item's lines hanging clear of it. */
        data object Bullet : Node

        /** Starts a line that carries on the one before (a break inside brackets), so no paragraph gap comes before it. */
        data object Continued : Node
    }

    private val fontSize = style.num("fontSize", DEFAULT_SIZE)
    private val lineHeight = style.num("lineHeight", 1f)
    private val gap = style.num("manualLineBreakGap", 0f)
    private val keywordSize = style.num("keywordFontSize", fontSize)
    private val keywordItalic = Fonts.style(style.str("keywordFontStyle")).first
    private val keywordBold = Fonts.style(style.str("keywordFontStyle")).second

    /** The text laid out [width] wide: its lines, its height, and the scale it shrank to. */
    class Laid internal constructor(val height: Float, val scale: Float, internal val lines: List<Line>, internal val owner: RichText) {
        /** Draws the text with its top left at ([x], [y]), in [color] (the design's when null). */
        fun draw(canvas: Canvas, x: Float, y: Float, color: Int, shadow: Shadow?, part: Part = Part.ALL) =
            owner.draw(this, canvas, x, y, color, shadow, part)

        val isEmpty: Boolean get() = lines.isEmpty()
    }

    /** Which pieces to draw: everything, the plain text alone, or the badges and symbols alone (for the white layer). */
    enum class Part { ALL, TEXT, MARKS }

    internal class Line(val top: Float, val height: Float, val items: List<Placed>, val width: Float)

    internal class Placed(val x: Float, val width: Float, val piece: Piece)

    // What a line is made of: a run of text, a symbol, a badge, or a space between them.
    internal sealed interface Piece {
        val width: Float

        class Run(val run: TextRun) : Piece {
            override val width get() = run.width
        }

        class Space(override val width: Float) : Piece

        class Sym(val node: Node.Glyph, override val width: Float, val draw: (Canvas, Float, Float, Int) -> Unit) : Piece

        class Badge(val node: Node.Badge, override val width: Float, val draw: (Canvas, Float, Float, Boolean) -> Unit) : Piece
    }

    /**
     * Lays the text out [width] wide, shrinking it (down to [MIN_SCALE]) until it's no taller than [maxHeight] when one
     * is given. [sizeOffset] makes the text that much bigger or smaller first.
     */
    fun layout(width: Float, maxHeight: Float? = null): Laid {
        val full = layoutAt(width, 1f)
        if (maxHeight == null || full.height <= maxHeight) return full
        var lo = MIN_SCALE
        var hi = 1f
        repeat(SHRINK_STEPS) {
            val mid = (lo + hi) / 2
            if (layoutAt(width, mid).height > maxHeight) hi = mid else lo = mid
        }
        return layoutAt(width, lo)
    }

    private fun layoutAt(width: Float, s: Float): Laid {
        val lineH = fontSize * lineHeight * s
        val lines = mutableListOf<Line>()
        var top = 0f
        nodes.forEachIndexed { p, paragraph ->
            val continued = paragraph.firstOrNull() == Node.Continued
            if (p > 0 && !continued) top += gap * s
            val bullet = paragraph.firstOrNull() == Node.Bullet
            val indent = if (bullet) fontSize * s * BULLET_TEXT_INDENT else 0f
            val words = words(if (bullet || continued) paragraph.drop(1) else paragraph, s)
            val paragraphLines = breakLines(words, width - indent).mapIndexed { i, items ->
                val hung = items.map { Placed(it.x + indent, it.width, it.piece) }
                if (bullet && i == 0) {
                    val mark = TextRun(BULLET, textFont(false, s))
                    listOf(Placed(fontSize * s * BULLET_INDENT, mark.width, Piece.Run(mark))) + hung
                } else {
                    hung
                }
            }
            if (paragraphLines.isEmpty()) {
                lines += Line(top, lineH, emptyList(), 0f)
                top += lineH
            } else {
                paragraphLines.forEach { items ->
                    val w = items.lastOrNull()?.let { it.x + it.width } ?: 0f
                    lines += Line(top, lineH, items, w)
                    top += lineH
                }
            }
        }
        if (nodes.isEmpty()) return Laid(0f, s, emptyList(), this)
        return Laid(top, s, lines, this)
    }

    // A word: pieces with no break between them, and whether a line may break before it.
    private class Word(val pieces: List<Piece>, val space: Float) {
        val width = pieces.sumOf { it.width.toDouble() }.toFloat()
    }

    private fun breakLines(words: List<Word>, width: Float): List<List<Placed>> {
        val out = mutableListOf<List<Placed>>()
        var line = mutableListOf<Placed>()
        var x = 0f
        for (word in words) {
            if (word.pieces.isEmpty()) continue
            val startX = if (line.isEmpty()) 0f else x + word.space
            if (line.isNotEmpty() && startX + word.width > width + FIT_SLACK) {
                out += line
                line = mutableListOf()
                x = 0f
            }
            var at = if (line.isEmpty()) 0f else x + word.space
            word.pieces.forEach { piece ->
                line += Placed(at, piece.width, piece)
                at += piece.width
            }
            x = at
        }
        if (line.isNotEmpty()) out += line
        return out
    }

    // The paragraph's words at scale [s]: runs of text and symbols between spaces, a badge a word of its own.
    private fun words(paragraph: List<Node>, s: Float): List<Word> {
        val words = mutableListOf<Word>()
        var current = mutableListOf<Piece>()
        var pendingSpace = 0f
        fun flush() {
            if (current.isNotEmpty()) words += Word(current, pendingSpace)
            current = mutableListOf()
            pendingSpace = 0f
        }
        paragraph.forEachIndexed { index, node ->
            when (node) {
                is Node.Text -> {
                    val font = textFont(node.italic, s)
                    val spaceWidth = TextRun(" ", font, style.num("letterSpacing") * s).width
                    val parts = node.text.split(' ')
                    parts.forEachIndexed { i, part ->
                        if (i > 0) {
                            flush()
                            pendingSpace += spaceWidth
                        }
                        if (part.isNotEmpty()) {
                            // Text straight after a badge starts a word of its own, unless it's punctuation.
                            val last = current.lastOrNull()
                            val afterBadge = words.lastOrNull()?.pieces?.lastOrNull() is Piece.Badge
                            if (i == 0 && current.isEmpty() && afterBadge && pendingSpace == 0f &&
                                part.first() !in PUNCTUATION
                            ) {
                                flush()
                            }
                            if (last is Piece.Badge && part.first() !in PUNCTUATION) flush()
                            current += Piece.Run(TextRun(part, font, style.num("letterSpacing") * s))
                        }
                    }
                }
                is Node.Glyph -> {
                    if (current.lastOrNull() is Piece.Badge) flush()
                    current += glyph(node, s, inBadge = false)
                }
                is Node.Badge -> {
                    flush()
                    current += badge(node, s, first = index == 0)
                }
                Node.Bullet, Node.Continued -> Unit
            }
        }
        flush()
        return words
    }

    private fun textFont(italic: Boolean, s: Float) = Fonts.font(style.str("fontFamily"), fontSize * s, italic = italic)

    // The symbol font's size for symbols in the text.
    private fun symbolSize(s: Float) = fontSize * symbolFont.num("fontSizeScale", 1f) * s

    private fun xHeight(s: Float): Float {
        val font = textFont(false, s)
        return font.metrics.xHeight.takeIf { it > 0f } ?: (fontSize * s * DEFAULT_X_HEIGHT)
    }

    // A symbol in the text (or in a badge, [inBadge], in its text's colour and size).
    private fun glyph(node: Node.Glyph, s: Float, inBadge: Boolean): Piece.Sym {
        val symbol = node.symbol
        val baseSize = if (inBadge) (keywordSize + BADGE_SYMBOL_GROWTH) * s else symbolSize(s)
        if (symbol.kind == Symbols.Kind.POWER && symbol.value == Domain.ANY) {
            // The rainbow rune is a picture; in a badge it's a silhouette in the badge's text colour. Its picture is
            // wider than the rune, so it's spaced by the rune's own width, as tightly as printed cards set two in a row.
            val imageSize = fontSize * symbolFont.num("imageSizeScale", 1f) * s
            val size = if (inBadge) imageSize * (baseSize / symbolSize(s)) else fontSize * ANY_TEXT_SIZE * s
            val runeWidth = size * ANY_RUNE_WIDTH
            val margin = if (inBadge) 0f else s
            val offset = if (inBadge) {
                (style.num("keywordSymbolOffsetY") + ANY_BADGE_OFFSET) * s
            } else {
                fontSize *
                    symbolFont.num("imageOffsetYScale") *
                    s
            }
            return Piece.Sym(node, runeWidth + margin * 2) { c, x, baseline, color ->
                val image = icons.anyRune ?: return@Sym
                val middle = if (inBadge) baseline - keywordSize * s * BADGE_MIDDLE else baseline - xHeight(s) / 2
                val top = middle - size / 2 + offset
                val paint = Paint().apply {
                    if (inBadge) colorFilter = ColorFilter.makeBlend(color, BlendMode.SRC_IN)
                }
                c.drawImageRect(image, Rect.makeXYWH(x + margin - (size - runeWidth) / 2, top, size, size), paint)
            }
        }
        val glyphs = glyphText(symbol)
        val size = baseSize + when {
            symbol.kind == Symbols.Kind.EXHAUST -> 1f * s
            // Printed cards set might well over the text's capitals.
            symbol.kind == Symbols.Kind.MIGHT && !inBadge -> fontSize * MIGHT_GROWTH * s
            symbol.kind == Symbols.Kind.MIGHT -> 2f * s
            else -> 0f
        }
        val font = Fonts.font(symbolFont.str("fontFamily") ?: Fonts.SYMBOLS, size)
        val spacing = if (inBadge) 0f else SYMBOL_SPACING * s
        val marginLeft = if (inBadge) 0f else SYMBOL_MARGIN * s
        val dy = if (inBadge) {
            style.num("keywordSymbolOffsetY") * s
        } else {
            when (symbol.kind) {
                Symbols.Kind.EXHAUST -> -1.5f * s
                Symbols.Kind.MIGHT -> 1f * s
                else -> 2f * s
            }
        }
        if (glyphs == null) {
            // Energy over 9 and X: a disc with the number cut out of it.
            val discW = size * ENERGY_DISC_W
            return Piece.Sym(node, discW + spacing + marginLeft) { c, x, baseline, color ->
                EnergyDisc.draw(
                    c,
                    symbol.value,
                    x + marginLeft,
                    baseline + dy + size * ENERGY_DISC_DROP - size * ENERGY_DISC_H,
                    size,
                    color,
                )
            }
        }
        val run = TextRun(glyphs, font, spacing)
        val own = if (inBadge || symbol.kind != Symbols.Kind.POWER) null else domainColors[symbol.value]
        return Piece.Sym(node, run.width + marginLeft) { c, x, baseline, color ->
            run.draw(
                c,
                x + marginLeft,
                baseline + dy,
                Paint().apply {
                    this.color = own ?: color
                    isAntiAlias = true
                },
            )
        }
    }

    // The symbol font's character for [symbol], or null when it's drawn instead.
    private fun glyphText(symbol: Symbols.Symbol): String? = when (symbol.kind) {
        Symbols.Kind.ENERGY -> symbol.value.takeIf { it.length == 1 && it[0].isDigit() }
        Symbols.Kind.POWER -> Domain.of(symbol.value)?.let { DOMAIN_GLYPHS.getValue(it) } ?: "P"
        Symbols.Kind.MIGHT -> "M"
        Symbols.Kind.EXHAUST -> "T"
        Symbols.Kind.TYPE -> TYPE_GLYPHS[symbol.value] ?: "U"
    }

    // A keyword's badge: its slanted background in its colour, its text (and any cost) on it, and the arrow after it.
    private fun badge(node: Node.Badge, s: Float, first: Boolean): Piece.Badge {
        val a = keywordSize * s
        val font = Fonts.font(style.str("keywordFontFamily") ?: Fonts.BEBAS, a, keywordItalic, keywordBold)
        val spacing = style.num("keywordLetterSpacing") * s
        val children = node.children.map { child ->
            when (child) {
                is Node.Text -> Piece.Run(
                    TextRun(
                        child.text,
                        Fonts.font(
                            style.str("keywordFontFamily") ?: Fonts.BEBAS,
                            a,
                            keywordItalic || child.italic,
                            keywordBold,
                        ),
                        spacing,
                    ),
                )
                is Node.Glyph -> glyph(child, s, inBadge = true)
                is Node.Badge, Node.Bullet, Node.Continued -> Piece.Space(0f)
            }
        }
        val contentWidth = children.sumOf { it.width.toDouble() }.toFloat()
        val lastItalic = (node.children.lastOrNull() as? Node.Text)?.italic == true
        val padRight = (
            BADGE_PAD * if (node.arrow) {
                2f
            } else if (lastItalic) {
                3.5f
            } else {
                3f
            }
            ) * s - BADGE_TEXT_SHIFT * s
        // Printed badges set their text further in, and one that starts a line hangs a little into the margin, the text
        // after it staying put.
        val padLeft = (BADGE_PAD_LEFT + BADGE_TEXT_SHIFT) * s
        val marginLeft = (if (first) 2f - BADGE_HANG else 6f) * s
        val marginRight = (4f + (if (node.arrow) ARROW_ROOM else 0f) + (if (first) BADGE_HANG else 0f)) * s
        val boxW = padLeft + contentWidth + padRight
        val boxH = a + BADGE_PAD * 2 * s
        val background = Textures.parse(node.badge.background).toColor()
        val foreground = Textures.parse(node.badge.foreground).toColor()
        val sample = TextRun("A", font, spacing)
        return Piece.Badge(node, marginLeft + boxW + marginRight) { c, x, baseline, marksOnly ->
            val left = x + marginLeft
            // Middle-aligned on the line, then nudged down as the designs nudge it.
            val top = baseline - xHeight(s) / 2 - boxH / 2 + (style.num("keywordOffsetY") - 2f) * s
            val paint = Paint().apply {
                color = background
                isAntiAlias = true
            }
            val slant = boxH * SLANT
            val bgTop = top + s
            val bgBottom = top + boxH + s
            c.drawPath(
                svgPath("M${left + slant} $bgTop L${left + boxW + slant} $bgTop L${left + boxW} $bgBottom L$left $bgBottom Z"),
                paint,
            )
            if (node.arrow) {
                val ax = left + boxW
                val sy = boxH / ARROW_VIEW_H
                val ay = top + s
                c.drawPath(
                    svgPath(
                        "M${ax - 1 * s} $ay L$ax $ay L${ax + ARROW_W * s} ${ay + 17 * sy} L$ax ${ay + ARROW_VIEW_H * sy} " +
                            "L${ax - 11 * s} ${ay + ARROW_VIEW_H * sy} Z",
                    ),
                    paint,
                )
            }
            if (marksOnly) return@Badge
            val textBaseline = sample.baselineIn(top + BADGE_PAD * s, a)
            var cx = left + padLeft
            val textPaint = Paint().apply {
                color = foreground
                isAntiAlias = true
            }
            children.forEach { piece ->
                when (piece) {
                    is Piece.Run -> piece.run.draw(c, cx, textBaseline, textPaint)
                    is Piece.Sym -> piece.draw(c, cx, textBaseline, foreground)
                    else -> Unit
                }
                cx += piece.width
            }
        }
    }

    private fun draw(laid: Laid, canvas: Canvas, x: Float, y: Float, color: Int, shadow: Shadow?, part: Part) {
        val s = laid.scale
        val font = textFont(false, s)
        val lineRun = TextRun("A", font)
        val align = style.str("alignText") ?: "left"
        val width = style.num("width", 0f)
        val paint = Paint().apply {
            this.color = color
            isAntiAlias = true
            shadow?.let { imageFilter = it.filter() }
        }
        laid.lines.forEach { line ->
            val baseline = lineRun.baselineIn(y + line.top, line.height)
            val dx = if (align == "center" && width > 0f) (width - line.width) / 2 else 0f
            line.items.forEach { placed ->
                val px = x + dx + placed.x
                when (val piece = placed.piece) {
                    is Piece.Run -> if (part != Part.MARKS) piece.run.draw(canvas, px, baseline, paint)
                    is Piece.Sym -> if (part != Part.TEXT) piece.draw(canvas, px, baseline, color)
                    is Piece.Badge -> if (part != Part.TEXT) piece.draw(canvas, px, baseline, false)
                    is Piece.Space -> Unit
                }
            }
        }
    }

    companion object {
        private const val DEFAULT_SIZE = 16f
        private const val MIN_SCALE = 0.3f
        private const val SHRINK_STEPS = 12
        private const val FIT_SLACK = 0.01f
        private const val DEFAULT_X_HEIGHT = 0.5f
        private const val SYMBOL_SPACING = 1.9f
        private const val SYMBOL_MARGIN = 2f
        private const val BADGE_SYMBOL_GROWTH = 4f
        private const val BADGE_MIDDLE = 0.35f
        private const val ANY_BADGE_OFFSET = 0.5f
        private const val BADGE_PAD = 5f
        private const val BADGE_PAD_LEFT = 4f
        private const val BADGE_TEXT_SHIFT = 7.5f
        private const val BADGE_HANG = 5f
        private const val ARROW_ROOM = 6f
        private const val MIGHT_GROWTH = 0.22f
        private const val ANY_TEXT_SIZE = 0.9f
        private const val ANY_RUNE_WIDTH = 0.775f
        private const val ARROW_W = 10f
        private const val ARROW_VIEW_H = 34f
        private const val ENERGY_DISC_W = 0.998f
        private const val ENERGY_DISC_H = 0.899f
        private const val ENERGY_DISC_DROP = 0.17f
        private const val PUNCTUATION = ".,;:!?)’”"

        // A list item's line starts with a bullet (or an asterisk, typed for one): the bullet sits a little in, the
        // item's text a little over a letter's height in, in ems.
        private val BULLET_MARKS = listOf("• ", "* ")
        private const val BULLET = "•"
        private const val BULLET_INDENT = 0.18f
        private const val BULLET_TEXT_INDENT = 1.05f

        /** How far a badge's sides lean: a quarter of its height, as the designs skew it. */
        private const val SLANT = 0.25f

        /** The symbol font's character for each domain's power. */
        val DOMAIN_GLYPHS =
            mapOf(
                Domain.FURY to "f",
                Domain.CALM to "c",
                Domain.MIND to "m",
                Domain.BODY to "p",
                Domain.CHAOS to "C",
                Domain.ORDER to "o",
            )

        /** The symbol font's character for each type icon. */
        val TYPE_GLYPHS =
            mapOf("battlefield" to "B", "unit" to "U", "champion" to "H", "legend" to "L", "gear" to "G", "spell" to "S")

        private val REMINDER = Regex("""\([^()\n]*\)""")

        // The reminder text in [text]: what's in brackets, and the ends of brackets opened or closed on another line.
        private fun reminderRanges(text: String, openAtStart: Boolean, openAtEnd: Boolean): List<IntRange> {
            val ranges = REMINDER.findAll(text).map { it.range }.toMutableList()
            if (openAtStart) {
                val close = text.indexOf(')')
                ranges += 0..(if (close < 0) text.lastIndex else close)
            }
            if (openAtEnd) {
                val start = text.lastIndexOf('(')
                if (start >= 0) ranges += start..text.lastIndex
            }
            return ranges
        }
        private val NUMBER_THEN_SPACE = Regex("""(^|[\s(+\-−])[+\-−]?(\d+|X)\+? $""")

        /**
         * [text] read into paragraphs of nodes: its symbols and keyword badges ([Symbols]), a keyword's cost drawn inside
         * its badge, arrows put on their badges, and reminder text in brackets in italics ([italicReminders]) or left out
         * ([hideReminders]). [allItalic] sets everything in italics.
         */
        fun parse(
            text: String,
            italicReminders: Boolean = true,
            hideReminders: Boolean = false,
            allItalic: Boolean = false,
        ): List<List<Node>> {
            val paragraphs = typeset(text).split('\n').map { line ->
                if (hideReminders) line.replace(Regex(""" ?\([^()\n]*\)"""), "").trimEnd() else line
            }
            if (paragraphs.all { it.isBlank() }) return emptyList()
            // A line break inside brackets only breaks the line: the reminder text carries on in italics, with no gap.
            var open = false
            return paragraphs.map { line ->
                val continued = open
                open = openAfter(line, open)
                val item = BULLET_MARKS.firstOrNull { line.startsWith(it) }
                when {
                    continued -> listOf(Node.Continued) + paragraph(line, italicReminders, allItalic, openAtStart = true, openAtEnd = open)
                    item == null -> paragraph(line, italicReminders, allItalic, openAtEnd = open)
                    else -> listOf(Node.Bullet) + paragraph(line.removePrefix(item), italicReminders, allItalic, openAtEnd = open)
                }
            }
        }

        // Whether brackets are still open at the end of [line], given whether they were at its start.
        private fun openAfter(line: String, openAtStart: Boolean): Boolean = line.fold(openAtStart) { open, ch ->
            when (ch) {
                '(' -> true
                ')' -> false
                else -> open
            }
        }

        private fun paragraph(
            text: String,
            italicReminders: Boolean,
            allItalic: Boolean,
            openAtStart: Boolean = false,
            openAtEnd: Boolean = false,
        ): List<Node> {
            val reminders = if (italicReminders) reminderRanges(text, openAtStart, openAtEnd) else emptyList()
            fun italicAt(i: Int) = allItalic || reminders.any { i in it }
            val out = mutableListOf<Node>()
            var openCost: Node.Badge? = null
            for (part in Markup.parse(text)) {
                when (part) {
                    is MarkupText -> {
                        // A badge that takes a cost keeps it inside, across one space before it.
                        val cost = openCost
                        if (cost != null && part.text == " " && cost.children.none { it is Node.Glyph }) {
                            cost.children += Node.Text(" ", false)
                            continue
                        }
                        openCost = null
                        var at = part.range.first
                        // Split where reminder text starts and ends, so each run is roman or italic.
                        val cuts = (reminders.flatMap { listOf(it.first, it.last + 1) } + listOf(part.range.first, part.range.last + 1))
                            .filter { it in part.range.first..part.range.last + 1 }.distinct().sorted()
                        val source = part.text
                        // Text parts hold escapes already resolved, so map by length when the two differ.
                        if (source.length != part.range.last - part.range.first + 1) {
                            out += Node.Text(source, italicAt(part.range.first))
                            continue
                        }
                        for (cut in cuts.drop(1)) {
                            if (cut > at) out += Node.Text(source.substring(at - part.range.first, cut - part.range.first), italicAt(at))
                            at = cut
                        }
                    }
                    is MarkupToken -> {
                        val italic = italicAt(part.range.first)
                        when (val r = Symbols.resolve(part)) {
                            is Symbols.Symbol -> {
                                val cost = openCost
                                if (cost != null) cost.children += Node.Glyph(r, false) else out += Node.Glyph(r, italic)
                            }
                            is Symbols.Badge -> {
                                val badge = Node.Badge(r, mutableListOf(Node.Text(r.text, false)))
                                out += badge
                                openCost = if (r.keyword?.name in Keywords.TAKES_COST) badge else null
                                continue
                            }
                            is Symbols.Arrow -> {
                                if (!r.join) (out.lastOrNull() as? Node.Badge)?.arrow = true
                                openCost = null
                                continue
                            }
                            null -> {
                                out += Node.Text(part.source, italic)
                                openCost = null
                            }
                        }
                    }
                }
            }
            // Might hugs the number it follows, as printed cards set `+1 [might]`.
            for (i in 1 until out.size) {
                val glyph = out[i] as? Node.Glyph ?: continue
                val before = out[i - 1] as? Node.Text ?: continue
                if (glyph.symbol.kind == Symbols.Kind.MIGHT && NUMBER_THEN_SPACE.containsMatchIn(before.text)) {
                    out[i - 1] = before.copy(text = before.text.dropLast(1))
                }
            }
            // A cost's trailing space belongs after the badge.
            out.filterIsInstance<Node.Badge>().forEach { badge ->
                val last = badge.children.lastOrNull()
                if (last is Node.Text && last.text == " ") {
                    badge.children.removeAt(badge.children.lastIndex)
                    val i = out.indexOf(badge)
                    out.add(i + 1, Node.Text(" ", false))
                }
            }
            return mergeText(out)
        }

        private fun mergeText(nodes: List<Node>): List<Node> {
            val out = mutableListOf<Node>()
            nodes.forEach { node ->
                val last = out.lastOrNull()
                if (node is Node.Text && last is Node.Text && last.italic == node.italic) {
                    out[out.lastIndex] = Node.Text(last.text + node.text, node.italic)
                } else {
                    out += node
                }
            }
            return out
        }

        /** [text] as it's printed: straight quotes curled and a spaced hyphen made a dash. */
        fun typeset(text: String): String = text.replace(" - ", " — ")
            .replace(" '", " ‘").replace(Regex("^'", RegexOption.MULTILINE), "‘").replace("'", "’")
            .replace(" \"", " “").replace("\" ", "” ").replace(Regex("\"$", RegexOption.MULTILINE), "”")
            .replace(".\"", ".”").replace("\")", "”)").replace(Regex("^\"", RegexOption.MULTILINE), "“")
            .replace("\n\"", "\n“").replace("\"", "“")
    }
}

/** A text shadow: offset, blur and colour, as the designs give them. */
internal class Shadow(val dx: Float, val dy: Float, val blur: Float, val color: Int) {
    fun filter(): org.jetbrains.skia.ImageFilter = org.jetbrains.skia.ImageFilter.makeDropShadow(dx, dy, blur / 2, blur / 2, color)
}

internal fun Textures.Rgba.toColor(): Int = Color.makeARGB((a * 255).toInt().coerceIn(0, 255), r, g, b)
