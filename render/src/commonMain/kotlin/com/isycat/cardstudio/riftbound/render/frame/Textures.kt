package com.isycat.cardstudio.riftbound.render.frame

import com.isycat.cardstudio.kit.pictures.pictureOf
import com.isycat.cardstudio.kit.platform.RecentlyUsed
import com.isycat.cardstudio.kit.platform.locked
import com.isycat.cardstudio.kit.platform.set
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.jetbrains.skia.Image as SkiaImage

/**
 * The speckled, dissolving textures printed cards are made of: the name bar's colour that breaks up into specks at its
 * end, the parchment of a common's text box, the energy circle's grain. Each is made pixel by pixel from seeded noise,
 * so it's the same every time, at [scale] pixels per card unit, and kept for reuse.
 */
internal object Textures {
    /** A colour as red, green, blue (0 to 255) and alpha (0 to 1). */
    class Rgba(val r: Int, val g: Int, val b: Int, val a: Float) {
        companion object {
            val CLEAR = Rgba(0, 0, 0, 0f)
        }
    }

    /** `#rgb`, `#rgba`, `#rrggbb` or `#rrggbbaa` as a colour; black when it isn't one. */
    fun parse(hex: String): Rgba {
        var t = hex.trim().removePrefix("#")
        if (t.length == 3 || t.length == 4) t = t.map { "$it$it" }.joinToString("")
        val rgb = t.take(6).toIntOrNull(16) ?: 0
        val alpha = if (t.length == 8) (t.substring(6, 8).toIntOrNull(16) ?: 255) / 255f else 1f
        return Rgba(rgb shr 16 and 0xFF, rgb shr 8 and 0xFF, rgb and 0xFF, alpha)
    }

    /** [hex] darkened to [factor] of its brightness, as the bars' dark speckles are when the design gives none. */
    fun darken(hex: String, factor: Float = 0.5f): String {
        val c = parse(hex)
        fun ch(v: Int) = (v * factor).roundToInt().coerceIn(0, 255)
        val rgb = "#" + hex2(ch(c.r)) + hex2(ch(c.g)) + hex2(ch(c.b))
        return if (c.a >= 1f) rgb else rgb + hex2((c.a * 255).roundToInt())
    }

    // A seeded permutation and gradient table for the noise, made the same way every time.
    private class Gradients(val permutation: IntArray, val gx: FloatArray, val gy: FloatArray)

    private val gradients = HashMap<Int, Gradients>()

    private fun gradients(seed: Int): Gradients = locked(gradients) {
        gradients.getOrPut(seed) {
            var n = (1013904223L * seed + 1664525L) and MASK32
            fun next(): Double {
                n = (1664525L * n + 1013904223L) and MASK32
                return n / 4294967296.0
            }
            val p = IntArray(TABLE) { it }
            val gx = FloatArray(TABLE)
            val gy = FloatArray(TABLE)
            for (i in 0 until TABLE) {
                val angle = next() * PI * 2
                gx[i] = cos(angle).toFloat()
                gy[i] = sin(angle).toFloat()
            }
            for (i in TABLE - 1 downTo 1) {
                val j = floor(next() * (i + 1)).toInt()
                val t = p[i]
                p[i] = p[j]
                p[j] = t
            }
            Gradients(p, gx, gy)
        }
    }

    private fun smooth(t: Double) = t * t * (3 - 2 * t)

    /** [c] made [factor] as bright. */
    private fun shade(c: Rgba, factor: Double): Rgba {
        fun ch(v: Int) = (v * factor).roundToInt().coerceIn(0, 255)
        return Rgba(ch(c.r), ch(c.g), ch(c.b), c.a)
    }

    /** [a] moved [t] of the way to [b]. */
    private fun mix(a: Rgba, b: Rgba, t: Double): Rgba {
        fun ch(x: Int, y: Int) = (x + (y - x) * t).roundToInt().coerceIn(0, 255)
        return Rgba(ch(a.r, b.r), ch(a.g, b.g), ch(a.b, b.b), (a.a + (b.a - a.a) * t).toFloat())
    }

    private fun clamp01(v: Double) = if (v < 0) {
        0.0
    } else if (v > 1) {
        1.0
    } else {
        v
    }

    /** Gradient noise at ([x], [y]), 0 to 1 around 0.5. */
    fun noise(x: Double, y: Double, seed: Int): Double {
        val g = gradients(seed)
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        val fx = x - xi
        val fy = y - yi
        val x0 = xi and BYTE
        val y0 = yi and BYTE
        val x1 = (x0 + 1) and BYTE
        val y1 = (y0 + 1) and BYTE
        fun dot(a: Int, b: Int, dx: Double, dy: Double): Double {
            val d = g.permutation[(g.permutation[a] + b) and BYTE]
            return g.gx[d] * dx + g.gy[d] * dy
        }
        val s = dot(x0, y0, fx, fy)
        val t = dot(x1, y0, fx - 1, fy)
        val u = dot(x0, y1, fx, fy - 1)
        val v = dot(x1, y1, fx - 1, fy - 1)
        val sx = smooth(fx)
        val sy = smooth(fy)
        val top = s + sx * (t - s)
        return (top + sy * (u + sx * (v - u) - top)) * SQRT1_2 + 0.5
    }

    /**
     * Whether a pixel at strength [r] (0 to 1) is solid where a fade dissolves into specks: always at 1, never at 0,
     * and between them where the noise is above the fade.
     */
    private class Dissolve(val slope: Double = 1.35, val intercept: Double = -0.18, val spread: Double = 0.8) {
        fun solid(r: Double, x: Double, y: Double, seed: Int): Boolean =
            r > 0 && (r >= 1 || r >= slope * (0.5 + (noise(x, y, seed) - 0.5) * spread) + intercept)
    }

    /** An oval falloff: [peak] inside its middle, fading to nothing at its edge. */
    private fun falloff(
        xPct: Double,
        yPct: Double,
        widthPct: Double,
        heightPct: Double,
        dissolvePct: Double,
        peak: Double,
        spanX: Double,
        spanY: Double,
    ): (Double, Double) -> Double {
        val cx = xPct / 100 * spanX
        val cy = yPct / 100 * spanY
        val rx = max(0.01, widthPct / 100 * spanX / 2)
        val ry = max(0.01, heightPct / 100 * spanY / 2)
        val inner = clamp01(1 - dissolvePct / 100)
        return { x, y ->
            val sx = (x - cx) / rx
            val sy = (y - cy) / ry
            val d = sqrt(sx * sx + sy * sy)
            peak * (if (d <= inner) 1.0 else clamp01((1 - d) / (1 - inner)))
        }
    }

    private fun pixels(w: Double, scale: Float) = max(1, ceil(w * scale).toInt())

    private val cache = RecentlyUsed<String, SkiaImage>(CACHE_SIZE)

    /** A texture to make: [w] x [h] pixels, whose rows [fill] writes. */
    private class Texture(val key: String, val w: Int, val h: Int, val fill: (ByteArray, IntRange) -> Unit) {
        val info get() = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        val bytes by lazy { ByteArray(w * h * 4) }
    }

    // The textures asked for that aren't made yet, while [inPieces] finds them out; null otherwise.
    private var wanted: MutableMap<String, Texture>? = null

    // Stands for a texture that's wanted. The drawing it's in is never shown.
    private val blank by lazy { SkiaImage.makeRaster(ImageInfo.makeN32Premul(1, 1), ByteArray(4), 4) }

    private fun image(key: String, w: Int, h: Int, fill: (ByteArray, IntRange) -> Unit): SkiaImage {
        locked(cache) { cache[key]?.let { return it } }
        wanted?.let {
            if (key !in it) it[key] = Texture(key, w, h, fill)
            return blank
        }
        val texture = Texture(key, w, h, fill)
        fill(texture.bytes, 0 until h)
        val image = SkiaImage.makeRaster(texture.info, texture.bytes, w * 4)
        locked(cache) { cache[key] = image }
        return image
    }

    /**
     * What [draw] draws, with any textures it needs that aren't made yet made first, a piece at a time with a [pause]
     * before each: in the browser, making them whole holds up the UI. [draw] is called again once they're made, and may
     * pause itself, through what it's given. Only for where the app has one thread.
     */
    suspend fun <T> inPieces(pause: suspend () -> Unit, draw: suspend (pause: suspend () -> Unit) -> T): T {
        val missing = LinkedHashMap<String, Texture>()
        wanted = missing
        val drawn = try {
            draw {
                // What else is drawn meanwhile gets its textures.
                wanted = null
                pause()
                wanted = missing
            }
        } finally {
            wanted = null
        }
        if (missing.isEmpty()) return drawn
        for (texture in missing.values) {
            val rows = max(1, PIXELS_AT_ONCE / texture.w)
            for (from in 0 until texture.h step rows) {
                pause()
                texture.fill(texture.bytes, from until min(texture.h, from + rows))
            }
            pause()
            val image = pictureOf(texture.info, texture.bytes)
            locked(cache) { cache[texture.key] = image }
        }
        pause()
        return draw(pause)
    }

    private fun ByteArray.put(i: Int, c: Rgba, alpha: Int = (c.a * 255).roundToInt()) {
        this[i] = c.r.toByte()
        this[i + 1] = c.g.toByte()
        this[i + 2] = c.b.toByte()
        this[i + 3] = alpha.coerceIn(0, 255).toByte()
    }

    /** A second colour laid over part of a text box, across a line at [rotation] degrees through ([x], [y]). */
    class Split(val color: String, val accentColor: String, val x: Double, val y: Double, val rotation: Double, val dissolve: Double)

    private val textBoxDissolve = Dissolve(spread = 0.9)

    /**
     * A text box's parchment: [color], dissolving into [accentColor] specks away from its top left, [width] x [height]
     * card units. [split] paints part of it in other colours.
     */
    fun textBox(
        color: String,
        accentColor: String,
        width: Double,
        height: Double,
        circleWidthPct: Double = 172.0,
        circleHeightPct: Double = 200.0,
        split: Split? = null,
        scale: Float,
        smooth: Boolean = false,
    ): SkiaImage {
        val w = pixels(width, scale)
        val h = pixels(height, scale)
        val splitKey = split?.let { "${it.color},${it.accentColor},${it.x},${it.y},${it.rotation},${it.dissolve}" }.orEmpty()
        return image(
            "textBox|$color|$accentColor|${width}x$height|$circleWidthPct|$circleHeightPct|$splitKey|$smooth|${w}x$h",
            w,
            h,
        ) { out, rows ->
            val glow = falloff(35.0, -7.0, circleWidthPct, circleHeightPct, 40.0, 1.1, width, height)
            val main = parse(color)
            val accent = parse(accentColor)
            val splitMain = split?.let { parse(it.color) } ?: main
            val splitAccent = split?.let { parse(it.accentColor) } ?: accent
            val angle = (split?.rotation ?: 0.0) * PI / 180
            val ca = cos(angle)
            val sa = sin(angle)
            val dissolve = (split?.dissolve ?: SPLIT_DISSOLVE) * (if (smooth) SMOOTH_SPREAD else 1.0)
            val sx = width / w
            val sy = height / h
            for (row in rows) {
                val y = (row + 0.5) * sy
                val ny = y / 2.2
                for (col in 0 until w) {
                    val x = (col + 0.5) * sx
                    val v = glow(x, y)
                    val grain = (noise(x / SPLIT_GRAIN, y / SPLIT_GRAIN, 3) - 0.5) * SPLIT_GRAIN_AMOUNT
                    // A smooth box (an equipment's band) glows softly; the others break up into specks, as printed.
                    val glowing = if (smooth) {
                        smooth(clamp01(v + grain))
                    } else if (v > 0 &&
                        textBoxDissolve.solid(v, x / 2.2, ny, 1)
                    ) {
                        1.0
                    } else {
                        0.0
                    }
                    // A band glows light where the others' specks are dark, as printed bands do.
                    val (inner, outer) = if (smooth) accent to main else main to accent
                    val c = mix(outer, inner, glowing)
                    // Two domains' text box fades smoothly from one colour to the other, with a fine grain.
                    val colour = if (split == null) {
                        c
                    } else {
                        val across = ((x - split.x) * ca + (y - split.y) * sa) / dissolve + 0.5
                        val (splitInner, splitOuter) = if (smooth) splitAccent to splitMain else splitMain to splitAccent
                        mix(c, mix(splitOuter, splitInner, glowing), smooth(clamp01(across + grain)))
                    }
                    // A smooth box keeps the print's fine grain.
                    val grained = if (smooth) {
                        shade(
                            colour,
                            1 + (noise(x * FINE_GRAIN, y * FINE_GRAIN, 7) - 0.5) * FINE_GRAIN_AMOUNT,
                        )
                    } else {
                        colour
                    }
                    out.put((row * w + col) * 4, grained, 255)
                }
            }
        }
    }

    private val energyDissolve = Dissolve(spread = 0.4)

    /**
     * The grainy disc behind a cost: [color] with [accentColor] specks, [radius] card units, a circle or a diamond
     * ([diamond]) with a soft edge.
     */
    fun energy(
        color: String,
        accentColor: String = "#CFCFCF",
        accentOpacity: Double = 1.0,
        radius: Double,
        diamond: Boolean = false,
        scale: Float,
    ): SkiaImage {
        val size = pixels(radius * 2, scale)
        return image("energy|$color|$accentColor|$accentOpacity|$radius|$diamond|$size", size, size) { out, rows ->
            val span = radius * 2
            val glow = falloff(0.0, 0.0, 300.0, 300.0, 80.0, 1.0, span, span)
            val main = parse(color)
            val accent = parse(accentColor)
            val step = span / size
            val edge = size / 2.0
            for (row in rows) {
                val y = (row + 0.5) * step
                val dy = (y - radius) / radius
                for (col in 0 until size) {
                    val x = (col + 0.5) * step
                    val dx = (x - radius) / radius
                    val d = if (diamond) abs(dx) + abs(dy) else sqrt(dx * dx + dy * dy)
                    val coverage = clamp01((1 - d) * edge)
                    if (coverage <= 0) continue
                    val v = glow(x, y)
                    val solid = v > 0 && energyDissolve.solid(v, x / 1.4, y / 1.4, 4)
                    val c = if (solid) main else accent
                    out.put((row * size + col) * 4, c, (255 * coverage * (if (solid) 1.0 else accentOpacity)).roundToInt())
                }
            }
        }
    }

    /** How a name bar breaks up: how much of it is solid, its angle, and its dark end. */
    private class BarShape(
        val barsPct: Double,
        val rotation: Double,
        val darkPct: Double,
        val darkStartPct: Double = 0.0,
        val darkEnds: String? = null,
        val underlayPct: Double? = null,
        val dissolvePct: Double? = null,
    )

    private val BAR_SHAPES =
        mapOf(
            "regular" to BarShape(barsPct = 100.0, rotation = 0.0, darkPct = 45.0),
            "epic" to BarShape(barsPct = 70.0, rotation = 45.0, darkPct = 0.0),
            "battlefield" to BarShape(
                barsPct = 100.0,
                rotation = 0.0,
                darkPct = 40.0,
                darkStartPct = -7.0,
                darkEnds = "start",
                underlayPct = 15.0,
                dissolvePct = 30.0,
            ),
        )

    private val barDissolve = Dissolve(spread = 0.8)

    /** The settings of a name bar's colour, from its design. */
    class Bar(
        val shape: String,
        val color1: String?,
        val color2: String?,
        val darkColor1: String?,
        val darkColor2: String?,
        val barsPct: Double?,
        val dissolvePct: Double?,
        val darkPct: Double?,
        val darkEndPct: Double?,
        val darkEnds: String?,
        val darkPeak: Double?,
        val seamInset: Double?,
        val width: Double,
        val height: Double,
    ) {
        val key: String get() =
            listOf(
                shape, color1, color2, darkColor1, darkColor2, barsPct, dissolvePct, darkPct, darkEndPct, darkEnds, darkPeak, seamInset,
                width, height,
            )
                .joinToString("|")
    }

    /**
     * A name bar's colour: [Bar.color1] at its start breaking up into [Bar.color2] (the second domain's, or the same),
     * darker specks gathering at its start, and on an epic, the whole bar dissolving at its end.
     */
    fun bar(bar: Bar, scale: Float): SkiaImage {
        val w = pixels(bar.width, scale)
        val h = pixels(bar.height, scale)
        return image("bar|${bar.key}|${w}x$h", w, h) { out, rows ->
            val shape = BAR_SHAPES[bar.shape] ?: BAR_SHAPES.getValue("regular")
            val c = bar.width
            val u = bar.height
            val darkEnds = bar.darkEnds ?: shape.darkEnds
            val darkPeak = bar.darkPeak ?: DARK_PEAK
            val darkPct = bar.darkPct ?: shape.darkPct
            val darkEndPct = bar.darkEndPct ?: darkPct
            val barsPct = bar.barsPct ?: shape.barsPct
            val dissolvePct = bar.dissolvePct ?: shape.dissolvePct ?: DEFAULT_BAR_DISSOLVE
            val rot = shape.rotation * PI / 180
            val ci = cos(rot)
            val si = sin(rot)
            val along = c * ci + u * abs(si)
            val shift = min(0.0, u * si)
            val fade = dissolvePct / 100 * along
            val half = barsPct / 100 / 2
            val seam = if (bar.seamInset == null) half * c * ci + u / 2 * si else (c - bar.seamInset) * ci + u / 2 * si
            val seamStart = seam - fade / 2
            val end = 2 * half * c * ci + u / 2 * si - fade / 2
            val dissolvesAtEnd = barsPct < 100
            val has1 = !bar.color1.isNullOrEmpty()
            val has2 = !bar.color2.isNullOrEmpty()
            val darkAtStartOnly = darkEnds == "start"
            val drawsDark = (darkPct > 0 || darkEndPct > 0) && has1 && (darkAtStartOnly || has2)
            val darkEndWidth = darkEndPct / 100 * c
            val darkStart = shape.darkStartPct / 100 * c
            val darkSpan = darkPct / 100 * c - darkStart
            val darkEndSpan = darkEndWidth - darkStart
            val underlay = shape.underlayPct?.let { seam + it / 100 * c * ci - fade / 2 }
            val underlayFade = if (underlay == null) fade else max(fade / 4, c * ci + u / 2 * abs(si) - underlay)
            val first = if (has1) parse(bar.color1) else Rgba.CLEAR
            val second = if (has2) parse(bar.color2) else Rgba.CLEAR
            val dark1 = parse(bar.darkColor1?.takeIf { it.isNotEmpty() } ?: bar.color1?.let { darken(it) } ?: "#000")
            val dark2 = if (has2) parse(bar.darkColor2?.takeIf { it.isNotEmpty() } ?: darken(bar.color2)) else Rgba.CLEAR
            val sx = c / w
            val sy = u / h
            for (row in rows) {
                val y = (row + 0.5) * sy
                val ny = y / 1.6
                for (col in 0 until w) {
                    val x = (col + 0.5) * sx
                    val nx = x / 1.6
                    val i = (row * w + col) * 4
                    val along1 = x * ci + y * si - shift
                    val t = clamp01((along1 - seamStart) / fade)
                    var color = first
                    var on = false
                    if (has1 && has2) {
                        color = if (barDissolve.solid(t, nx, ny, 11)) second else first
                        on = true
                    } else if (has2) {
                        on = barDissolve.solid(t, nx, ny, 11)
                        color = second
                    } else if (has1) {
                        on = !barDissolve.solid(t, nx, ny, 11)
                        color = first
                    }
                    if (on && dissolvesAtEnd) on = barDissolve.solid(1 - clamp01((along1 - end) / fade), nx, ny, 15)
                    if (!on && underlay != null && !barDissolve.solid(clamp01((along1 - underlay) / underlayFade), nx, ny, 25)) {
                        color = dark1
                        on = true
                    }
                    if (on) out.put(i, color)
                    if (drawsDark) {
                        val atStart = darkPeak * (1 - clamp01((x - darkStart) / darkSpan))
                        val atEnd = if (darkAtStartOnly ||
                            darkEndWidth == 0.0
                        ) {
                            0.0
                        } else {
                            darkPeak * clamp01((x - (c - darkEndWidth)) / darkEndSpan)
                        }
                        val dark = if (atStart >= atEnd) {
                            if (barDissolve.solid(atStart, nx, ny, 23)) dark1 else null
                        } else {
                            if (barDissolve.solid(atEnd, nx, ny, 23)) dark2 else null
                        }
                        if (dark != null) out.put(i, dark)
                    }
                }
            }
        }
    }

    /** One domain mark in a name bar: its top left corner and size, in the bar's units. */
    class Mark(val x: Double, val y: Double, val size: Double)

    /**
     * Where a name bar's domain marks go: [columns] x [rows] marks of [size], from its end ([fromStart] from its start),
     * every other row shifted half a mark.
     */
    fun marks(
        columns: Int,
        rows: Int,
        size: Double?,
        inset: Double,
        gap: Double,
        rowOverlap: Double,
        offsetY: Double,
        flushFirstRow: Boolean,
        bothEnds: Boolean,
        fromStart: Boolean,
        barWidth: Double,
        barHeight: Double,
    ): List<Mark> {
        val v = size ?: barHeight
        val step = v + gap
        val rowStep = v * (1 - rowOverlap / 100)
        val top = (barHeight - (v + (rows - 1) * rowStep)) / 2 + offsetY
        val out = mutableListOf<Mark>()
        for (j in 0 until rows) {
            val order = if (flushFirstRow) j else rows - 1 - j
            val shift = (order % 2) * (step / 2)
            val y = top + j * rowStep
            for (a in 0 until columns) {
                val e = inset + shift + v + (columns - 1 - a) * step
                if (!fromStart) out += Mark(barWidth - e, y, v)
                if (fromStart || bothEnds) out += Mark(e - v - MARK_START_SHIFT, y, v)
            }
        }
        return out
    }

    private const val MASK32 = 0xFFFFFFFFL
    private const val TABLE = 256
    private const val BYTE = 255
    private const val SQRT1_2 = 0.7071067811865476
    private const val CACHE_SIZE = 64

    // How many pixels [inPieces] makes at once.
    private const val PIXELS_AT_ONCE = 100_000
    private const val SPLIT_DISSOLVE = 60.0
    private const val SPLIT_GRAIN = 1.5
    private const val SPLIT_GRAIN_AMOUNT = 0.15
    private const val FINE_GRAIN = 4.0
    private const val SMOOTH_SPREAD = 2.0
    private const val FINE_GRAIN_AMOUNT = 0.3
    private const val DARK_PEAK = 0.95
    private const val DEFAULT_BAR_DISSOLVE = 30.0
    private const val MARK_START_SHIFT = 40.0
}

/** [value] (0 to 255) as two lower-case hex digits, as `%02x` writes it. */
private fun hex2(value: Int): String = value.toString(HEX).padStart(2, '0')

private const val HEX = 16
