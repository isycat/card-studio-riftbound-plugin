package com.isycat.cardstudio.riftbound.render.frame

import com.isycat.cardstudio.riftbound.render.Fonts
import com.isycat.cardstudio.riftbound.render.TextRun
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Font
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.Path
import org.jetbrains.skia.Point
import org.jetbrains.skia.Shader

/** A path from SVG path data (`M0 0L10 0…`), the way every shape here is built. */
internal fun svgPath(d: String): Path = Path.makeFromSVGString(d)

/**
 * A left-to-right or top-to-bottom fade, from ([x0], [y0]) to ([x1], [y1]) through [colors] (ARGB) at [stops], clamped at
 * the ends and blended in premultiplied colour, as Skia's gradient shaders did before they took a [Gradient].
 */
internal fun linearGradient(x0: Float, y0: Float, x1: Float, y1: Float, colors: IntArray, stops: FloatArray): Shader =
    Shader.makeLinearGradient(
        Point(x0, y0),
        Point(x1, y1),
        Gradient(
            Gradient.Colors(Array(colors.size) { Color4f(colors[it]) }, stops, FilterTileMode.CLAMP),
            Gradient.Interpolation(inPremul = Gradient.Interpolation.InPremul.YES),
        ),
    )

/**
 * Energy over 9, and X, which the symbol font has no circle for: a disc in the text's colour with the number cut out of
 * it, as the designs draw them.
 */
internal object EnergyDisc {
    private const val BOX_W = 99.8f
    private const val BOX_H = 89.9f
    private const val CX = 49.9f
    private const val CY = 44.95f
    private const val R = 44.9f
    private const val NUMBER_SIZE = 62f
    private const val NUMBER_STROKE = 2.5f
    private const val TWO_DIGIT_WIDTH = 48f

    // The disc is drawn in a box 100 units to the text size.
    private const val PERCENT = 100f

    /** Draws [value]'s disc with its top left at ([x], [top]), [size] the text's size, in [color]. */
    fun draw(canvas: Canvas, value: String, x: Float, top: Float, size: Float, color: Int) {
        val scale = size / PERCENT
        val n = canvas.saveLayer(null, null)
        canvas.translate(x, top)
        canvas.scale(scale, scale)
        canvas.drawCircle(
            CX,
            CY,
            R,
            Paint().apply {
                this.color = color
                isAntiAlias = true
            },
        )
        val font: Font = Fonts.font(Fonts.BEBAS, NUMBER_SIZE)
        val run = TextRun(value, font)
        val squeeze = if (value.length > 1) TWO_DIGIT_WIDTH / run.width else 1f
        val cut = Paint().apply {
            blendMode = BlendMode.DST_OUT
            isAntiAlias = true
        }
        val baseline = CY + (run.ascent - run.descent) / 2
        val left = CX - run.width * squeeze / 2
        run.draw(canvas, left, baseline, cut, squeeze)
        run.draw(
            canvas,
            left,
            baseline,
            Paint().apply {
                blendMode = BlendMode.DST_OUT
                mode = PaintMode.STROKE
                strokeWidth = NUMBER_STROKE
                isAntiAlias = true
            },
            squeeze,
        )
        canvas.restoreToCount(n)
    }

    /** The disc's width and height for text [size]. */
    fun width(size: Float) = size * BOX_W / PERCENT

    fun height(size: Float) = size * BOX_H / PERCENT
}
