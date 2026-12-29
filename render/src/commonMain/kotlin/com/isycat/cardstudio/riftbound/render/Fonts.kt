package com.isycat.cardstudio.riftbound.render

import com.isycat.cardstudio.kit.platform.ConcurrentMap
import com.isycat.cardstudio.kit.platform.getOrPut
import com.isycat.cardstudio.kit.platform.locked
import com.isycat.cardstudio.kit.platform.systemTypeface
import com.isycat.cardstudio.kit.text.codePointCount
import com.isycat.cardstudio.kit.text.codePointList
import com.isycat.cardstudio.kit.text.codePointString
import com.isycat.cardstudio.riftbound.model.RIFTBOUND_FILES
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Data
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontEdging
import org.jetbrains.skia.FontHinting
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Paint
import org.jetbrains.skia.TextBlob
import org.jetbrains.skia.Typeface
import org.jetbrains.skia.shaper.Shaper

/**
 * The card fonts, by the family names the designs use (`ArponaBold`, `LorimerNo2Medium`), bundled under
 * `riftbound/fonts/`: Arpona for names and numbers, Lorimer for rules text, Bebas for keywords, types and tags, Zurich
 * for flavour text, Bell Centennial for the bottom line, and the symbol font for energy, power and the rest.
 */
object Fonts {
    const val ARPONA_BOLD = "ArponaBold"
    const val ARPONA_SEMIBOLD_ITALIC = "ArponaSemiboldItalic"
    const val LORIMER = "LorimerNo2Medium"
    const val BEBAS = "BebasRegular"
    const val ZURICH = "ZurichLightCdnItalic"
    const val BELL = "BellCentennialAddress"
    const val SYMBOLS = "RiftboundOrigins"

    private val FILES =
        mapOf(
            ARPONA_BOLD to "arpona-bold.otf",
            ARPONA_SEMIBOLD_ITALIC to "arpona-semibold-italic.otf",
            LORIMER to "lorimer-no2-medium.otf",
            "$LORIMER:italic" to "lorimer-no2-medium-italic.otf",
            BEBAS to "bebas-regular.ttf",
            ZURICH to "zurich-light-condensed-italic.ttf",
            BELL to "bell-centennial-address.otf",
            SYMBOLS to "riftbound-origins.ttf",
        )

    /** How far a face with no italic of its own is slanted for one, as browsers slant it. */
    private const val FAUX_ITALIC_SKEW = -0.2f

    private class Loaded(val typeface: Typeface?)

    private val typefaces = ConcurrentMap<String, Loaded>()

    /** The bundled face [key] (a family, or `family:italic`), or null when there isn't one. */
    fun typeface(key: String): Typeface? = typefaces.getOrPut(key) {
        val file = FILES[key] ?: return@getOrPut Loaded(null)
        val bytes = RIFTBOUND_FILES.read("riftbound/fonts/$file")
        Loaded(bytes?.let { runCatching { FontMgr.default.makeFromData(Data.makeFromBytes(it)) }.getOrNull() })
    }.typeface

    /** A plain sans for a font that isn't there. */
    private val fallback: Typeface by lazy { systemTypeface("Arial", "Liberation Sans", "DejaVu Sans") }

    /**
     * [family] at [size] card units, in its own italic face when [italic] (slanted, when it has none), thickened when
     * [bold] as browsers thicken a face with no bold of its own.
     */
    fun font(family: String?, size: Float, italic: Boolean = false, bold: Boolean = false): Font {
        val name = family ?: LORIMER
        val italicFace = if (italic) typeface("$name:italic") else null
        val slanted = italic && italicFace == null && name != ZURICH && name != ARPONA_SEMIBOLD_ITALIC
        return Font(italicFace ?: typeface(name) ?: fallback, size).apply {
            skewX = if (slanted) FAUX_ITALIC_SKEW else 0f
            isEmboldened = bold
            edging = FontEdging.ANTI_ALIAS
            hinting = FontHinting.NONE
            isSubpixel = true
            isLinearMetrics = true
        }
    }

    private val fallbackFaces = ConcurrentMap<Int, Loaded>()

    /** [font] in a system face that has the character [codePoint], or [font] itself when none has. */
    internal fun fallback(font: Font, codePoint: Int): Font {
        val face = fallbackFaces.getOrPut(codePoint) {
            Loaded(FontMgr.default.matchFamilyStyleCharacter(null, FontStyle.NORMAL, null, codePoint))
        }.typeface ?: return font
        return Font(face, font.size).apply {
            skewX = font.skewX
            isEmboldened = font.isEmboldened
            edging = FontEdging.ANTI_ALIAS
            hinting = FontHinting.NONE
            isSubpixel = true
            isLinearMetrics = true
        }
    }

    /** A design's font style (`italic bold`) as italic and bold. */
    fun style(fontStyle: String?): Pair<Boolean, Boolean> =
        (fontStyle.orEmpty().contains("italic")) to (fontStyle.orEmpty().contains("bold"))
}

/**
 * A run of text in one font with extra space after each character ([spacing], card units), as the designs space their
 * capitals: measured and drawn the same way, so what's measured is what's drawn. Characters the font hasn't got (an
 * artist's name in Chinese) are set in a system font that has them.
 */
internal class TextRun(val text: String, val font: Font, val spacing: Float = 0f) {
    private class Segment(val font: Font, val glyphs: ShortArray, val advances: FloatArray)

    private val segments: List<Segment> = segments()

    /** The width, the last character's spacing included, as a browser measures it. */
    val width: Float = segments.sumOf { it.advances.sum().toDouble() }.toFloat() + spacing * text.codePointCount()

    /** The font's height above the baseline (positive). */
    val ascent: Float get() = -font.metrics.ascent

    /** The font's depth below the baseline. */
    val descent: Float get() = font.metrics.descent

    /**
     * Draws the text with its baseline at [baseline], starting at [x], stretched sideways by [scaleX] from its start, as
     * a too-long name is squeezed into its space.
     */
    fun draw(canvas: Canvas, x: Float, baseline: Float, paint: Paint, scaleX: Float = 1f) {
        if (segments.isEmpty()) return
        val n = canvas.save()
        canvas.translate(x, baseline)
        if (scaleX != 1f) canvas.scale(scaleX, 1f)
        var at = 0f
        segments.forEach { segment ->
            // One glyph per code point in these fonts; spacing follows each.
            val positions = FloatArray(segment.glyphs.size)
            for (i in segment.glyphs.indices) {
                positions[i] = at
                at += segment.advances[i] + spacing
            }
            TextBlob.makeFromPosH(segment.glyphs, positions, 0f, segment.font)?.let { canvas.drawTextBlob(it, 0f, 0f, paint) }
        }
        canvas.restoreToCount(n)
    }

    /**
     * The baseline of a line [lineHeight] tall whose top is [top], as a browser centres the font's height in its line.
     */
    fun baselineIn(top: Float, lineHeight: Float): Float = top + (lineHeight - (ascent + descent)) / 2 + ascent

    private fun segments(): List<Segment> {
        if (text.isEmpty()) return emptyList()
        val glyphs = font.getStringGlyphs(text)
        if (glyphs.none { it == MISSING }) return listOf(shaped(font, text) ?: Segment(font, glyphs, font.getWidths(glyphs)))
        // Split into runs by the font each character is found in.
        val out = mutableListOf<Segment>()
        val run = StringBuilder()
        var runFont = font
        fun flush() {
            if (run.isEmpty()) return
            val g = runFont.getStringGlyphs(run.toString())
            out += shaped(runFont, run.toString()) ?: Segment(runFont, g, runFont.getWidths(g))
            run.clear()
        }
        text.codePointList().forEach { cp ->
            val f = if (font.typeface?.getUTF32Glyph(cp) != MISSING) font else Fonts.fallback(font, cp)
            if (f !== runFont) {
                flush()
                runFont = f
            }
            run.append(codePointString(cp))
        }
        flush()
        return out
    }

    // [text] in [font] with its pairs kerned, as typesetting kerns them; null when it can't be shaped in one run.
    private fun shaped(font: Font, text: String): Segment? = locked(SHAPER) {
        val key = Shape(text, font.typeface?.uniqueId ?: 0, font.size, font.skewX, font.isEmboldened)
        SHAPES.getOrPut(key) {
            if (SHAPES.size >= MOST_SHAPES) SHAPES.clear()
            Shaped(shape(font, text))
        }.segment
    }

    private fun shape(font: Font, text: String): Segment? {
        shapes++
        val blob = SHAPER.shape(text, font, Float.MAX_VALUE) ?: return null
        val glyphs = blob.glyphs
        val positions = blob.positions
        if (glyphs.isEmpty() || positions.size != glyphs.size * 2) return null
        val end = positions[positions.size - 2] + font.getWidths(shortArrayOf(glyphs.last()))[0]
        val advances = FloatArray(glyphs.size) { i -> (if (i + 1 < glyphs.size) positions[(i + 1) * 2] else end) - positions[i * 2] }
        return Segment(font, glyphs, advances)
    }

    /** What [text]'s glyphs and their places depend on. */
    private data class Shape(val text: String, val face: Int, val size: Float, val skew: Float, val bold: Boolean)

    private class Shaped(val segment: Segment?)

    internal companion object {
        private const val MISSING: Short = 0
        private const val MOST_SHAPES = 4000
        private val SHAPER: Shaper by lazy { Shaper.makeShapeDontWrapOrReorder() }

        /** The texts shaped so far: that takes most of a card's layout, and an edit changes few of them. */
        private val SHAPES = HashMap<Shape, Shaped>()

        /** How often a text was shaped. */
        var shapes = 0
            private set
    }
}
