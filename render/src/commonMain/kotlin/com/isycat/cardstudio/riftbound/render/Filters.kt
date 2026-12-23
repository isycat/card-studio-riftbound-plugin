package com.isycat.cardstudio.riftbound.render

import com.isycat.cardstudio.riftbound.model.ArtLayer
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The adjustments a picture on the card can have, as Skia colour filters (the same as the other card plugins'). */
// The numbers are the CSS filter effects' matrices (hue-rotate, saturate, luminance) and the colorize lookup, as written
// there, so the two can be checked against each other.
@Suppress("MagicNumber")
object Filters {
    /** Every colour filter [art] asks for, in the order they apply. */
    fun of(art: ArtLayer): ColorFilter? {
        val list =
            buildList {
                if (art.grayscale) add(luminance(0.2126, 0.7152, 0.0722))
                if (art.colorize) add(colorize(art.hue, art.saturation))
                if (hasAdjustments(art)) add(adjustments(art.hue, art.saturation, art.brightness, art.contrast, art.colorize))
            }
        return list.reduceOrNull { inner, outer -> ColorFilter.makeComposed(outer, inner) }
    }

    private fun hasAdjustments(a: ArtLayer) =
        (!a.colorize && (a.hue != 0.0 || a.saturation != 1.0)) || a.brightness != 1.0 || a.contrast != 1.0

    /** Hue turn and saturation (unless colourised), brightness and contrast. */
    fun adjustments(hue: Double, saturation: Double, brightness: Double, contrast: Double, colorize: Boolean): ColorFilter {
        val identity = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
        val base =
            if (colorize) {
                identity
            } else {
                val t = hue * PI / 180
                val n = cos(t)
                val i = sin(t)
                val hueM =
                    doubleArrayOf(
                        0.213 + 0.787 * n - 0.213 * i, 0.715 - 0.715 * n - 0.715 * i, 0.072 - 0.072 * n + 0.928 * i,
                        0.213 - 0.213 * n + 0.143 * i, 0.715 + 0.285 * n + 0.14 * i, 0.072 - 0.072 * n - 0.283 * i,
                        0.213 - 0.213 * n - 0.787 * i, 0.715 - 0.715 * n + 0.715 * i, 0.072 + 0.928 * n + 0.072 * i,
                    )
                val s = saturation
                val satM =
                    doubleArrayOf(
                        0.213 + 0.787 * s, 0.715 - 0.715 * s, 0.072 - 0.072 * s,
                        0.213 - 0.213 * s, 0.715 + 0.285 * s, 0.072 - 0.072 * s,
                        0.213 - 0.213 * s, 0.715 - 0.715 * s, 0.072 + 0.928 * s,
                    )
                DoubleArray(9) { k ->
                    val r = k / 3
                    val a = k % 3
                    hueM[3 * r] * satM[a] + hueM[3 * r + 1] * satM[3 + a] + hueM[3 * r + 2] * satM[6 + a]
                }
            }
        val l = brightness * contrast
        return matrix(DoubleArray(9) { base[it] * l }, 0.5 - 0.5 * contrast)
    }

    /** Every pixel in one hue, its luminance kept (dark to the hue's colour to white). */
    fun colorize(hue: Double, saturation: Double): ColorFilter {
        val t = ((hue % 360) + 360) % 360
        val n = if (saturation <= 0) 0.0 else min(1.0, max(0.0, (log2(saturation) / 3.6 + 1) / 2))
        val a = t / 60
        val i = 1 - abs((a % 2) - 1)
        val rgb =
            listOf(
                doubleArrayOf(1.0, i, 0.0),
                doubleArrayOf(i, 1.0, 0.0),
                doubleArrayOf(0.0, 1.0, i),
                doubleArrayOf(0.0, i, 1.0),
                doubleArrayOf(i, 0.0, 1.0),
                doubleArrayOf(1.0, 0.0, i),
            )[min(5, floor(a).toInt())].map { 255 * (0.5 + n * (it - 0.5)) }
        val tables =
            rgb.map { c ->
                ByteArray(256) { lum ->
                    val e = lum.toDouble()
                    val v = if (e <= 127.5) e / 127.5 * c else c + (e - 127.5) / 127.5 * (255 - c)
                    v.toInt().coerceIn(0, 255).toByte()
                }
            }
        return ColorFilter.makeComposed(ColorFilter.makeTableARGB(null, tables[0], tables[1], tables[2]), luminance(0.213, 0.715, 0.072))
    }

    private fun luminance(r: Double, g: Double, b: Double) = matrix(doubleArrayOf(r, g, b, r, g, b, r, g, b), 0.0)

    /** A 3 × 3 colour matrix with [offset] (0–1) added to each channel; alpha is kept. */
    fun matrix(m: DoubleArray, offset: Double): ColorFilter {
        val o = offset.toFloat()
        val f = m.map { it.toFloat() }
        return ColorFilter.makeMatrix(
            ColorMatrix(
                f[0], f[1], f[2], 0f, o,
                f[3], f[4], f[5], 0f, o,
                f[6], f[7], f[8], 0f, o,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }
}
