package com.isycat.cardstudio.riftbound.render.frame

import com.isycat.cardstudio.kit.pictures.alphaOf
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.Markup
import com.isycat.cardstudio.riftbound.model.Symbols
import com.isycat.cardstudio.riftbound.render.Icons
import org.jetbrains.skia.Color
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * One symbol or keyword badge drawn on its own, set exactly as a card's rules text sets it, then cropped to what it
 * covers. Symbols drawn in the text's colour come out white, for whoever shows them to tint.
 */
internal object TokenDrawing {
    /** [token] (as written, `[fury]`) drawn [height] pixels tall, and whether it takes the text's colour; null for text. */
    fun draw(token: String, height: Int, icons: Icons, styles: StyleLibrary): Pair<Image, Boolean>? {
        val resolved = Markup.tokens(token).singleOrNull()?.let(Symbols::resolve) ?: return null
        if (resolved is Symbols.Arrow) return null
        val design = styles.style(SAMPLE_DESIGN) ?: return null
        val textStyle = design["description"] ?: return null
        val rich = RichText(RichText.parse(token), textStyle, design["symbolFont"] ?: Style.EMPTY, icons, styles.domainColors)
        val laid = rich.layout(WIDE)
        val line = laid.lines.firstOrNull()?.takeIf { it.width > 0f } ?: return null
        val scale = height * OVERSAMPLE / line.height
        val pad = ceil(line.height * scale).toInt()
        val w = ceil(line.width * scale).toInt() + 2 * pad
        val h = ceil(line.height * scale).toInt() + 2 * pad
        val surface = Surface.makeRasterN32Premul(w, h)
        surface.canvas.apply {
            translate(pad.toFloat(), pad.toFloat())
            scale(scale, scale)
        }
        laid.draw(surface.canvas, 0f, 0f, Color.WHITE, null)
        val drawn = surface.makeImageSnapshot()
        val box = coveredBox(drawn) ?: return null
        val outW = (box.width * height / box.height).roundToInt().coerceAtLeast(1)
        val out = Surface.makeRasterN32Premul(outW, height)
        out.canvas.drawImageRect(
            drawn,
            box,
            Rect.makeWH(outW.toFloat(), height.toFloat()),
            FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR),
            null,
            true,
        )
        return out.makeImageSnapshot() to tinted(resolved)
    }

    /** Whether [resolved] is drawn in the text's colour: every symbol but a domain's power and the rainbow rune. */
    private fun tinted(resolved: Symbols.Resolved): Boolean = resolved is Symbols.Symbol &&
        !(resolved.kind == Symbols.Kind.POWER && (Domain.of(resolved.value) != null || resolved.value == Domain.ANY))

    // The box around every pixel of [image] that isn't clear.
    private fun coveredBox(image: Image): Rect? {
        val alpha = alphaOf(image, 0, 0, image.width, image.height) ?: return null
        var left = image.width
        var top = image.height
        var right = -1
        var bottom = -1
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                if (alpha[y * image.width + x].toInt() == 0) continue
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        if (right < 0) return null
        return Rect.makeLTRB(left.toFloat(), top.toFloat(), (right + 1).toFloat(), (bottom + 1).toFloat())
    }

    // Any design's rules text sets symbols the same way; a common Fury unit's stands in for them all.
    private const val SAMPLE_DESIGN = "Unit|Fury||Common"
    private const val WIDE = 10_000f

    // Drawn larger than wanted, then scaled down, so the edges are smooth.
    private const val OVERSAMPLE = 2f
}
