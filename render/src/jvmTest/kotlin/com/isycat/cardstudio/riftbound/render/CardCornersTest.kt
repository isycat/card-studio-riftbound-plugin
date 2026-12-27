package com.isycat.cardstudio.riftbound.render

import androidx.compose.ui.graphics.asSkiaBitmap
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.Misc
import com.isycat.cardstudio.riftbound.model.RbCard
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

class CardCornersTest {
    @BeforeTest
    fun graphics() = useComposeGraphics()

    private val renderer = CardRenderer()

    // A white picture as big as the card.
    private val white = Surface.makeRasterN32Premul(SIDE, LENGTH).apply { canvas.clear(WHITE) }.makeImageSnapshot()

    /** A card drawn one card unit to the pixel, as straight RGBA. */
    private class Drawn(val width: Int, val height: Int, private val rgba: ByteArray) {
        fun channel(x: Int, y: Int, c: Int) = rgba[(y * width + x) * 4 + c].toInt() and 0xFF

        fun alpha(x: Int, y: Int) = channel(x, y, 3)

        fun brightest(x: Int, y: Int) = (0..2).maxOf { channel(x, y, it) }

        /** Channel [c] of pixel ([x], [y]) premultiplied by its alpha, 0 to 255 (alpha itself for c = 3). */
        fun premultiplied(x: Int, y: Int, c: Int): Float = if (c == 3) alpha(x, y).toFloat() else channel(x, y, c) * alpha(x, y) / 255f

        /** Each corner's pixel [i] across and [j] down from it. */
        fun corners(i: Int, j: Int) = listOf(i to j, width - 1 - i to j, width - 1 - i to height - 1 - j, i to height - 1 - j)
    }

    private fun scene(card: RbCard) = renderer.scene(card, { if (it == PICTURE) white else null }, YEAR)

    private fun drawn(scene: CardScene): Drawn {
        val bitmap = CardExport.draw(scene, LENGTH).asSkiaBitmap()
        val info = ImageInfo(bitmap.width, bitmap.height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        return Drawn(bitmap.width, bitmap.height, checkNotNull(bitmap.readPixels(info, bitmap.width * 4, 0, 0)))
    }

    private fun drawn(card: RbCard) = drawn(scene(card))

    // Every pixel within REACH of a corner.
    private fun Drawn.cornerPixels() = (0 until REACH).flatMap { j -> (0 until REACH).flatMap { i -> corners(i, j) } }

    @Test
    fun `nothing under a frame shows in its corners' soft edge`() {
        val card = drawn(RbCard(art = listOf(ArtLayer(PICTURE))))
        // The curve's partly see-through pixels are the black frame's, not the white picture's under it.
        val soft = card.cornerPixels().filter { (x, y) -> card.alpha(x, y) in SOFT }
        assertTrue(soft.isNotEmpty())
        val brightest = soft.maxOf { (x, y) -> card.brightest(x, y) }
        assertTrue(brightest < DARK, "A light rim at the corners: $brightest")
    }

    @Test
    fun `corners are cut as round as printed cards', with the frame or without`() {
        for (misc in listOf(Misc(), Misc(hideFrame = true))) {
            val card = drawn(RbCard(misc = misc, art = listOf(ArtLayer(PICTURE))))
            // 35.5 units round: along the diagonal, clear 9 units in and solid by 12.
            assertTrue(card.corners(OUTSIDE, OUTSIDE).all { (x, y) -> card.alpha(x, y) < CLEAR }, "Too square with $misc")
            assertTrue(card.corners(INSIDE, INSIDE).all { (x, y) -> card.alpha(x, y) > SOLID }, "Too round with $misc")
        }
    }

    @Test
    fun `a layered file's layers stack to the flat card at its corners`() {
        val scene = scene(RbCard(art = listOf(ArtLayer(PICTURE))))
        val flat = drawn(scene)
        val stacked = stacked(CardExport.parts(scene, LENGTH), flat.width, flat.height)
        val worst = flat.cornerPixels().maxOf { (x, y) ->
            (0..3).maxOf { c -> abs(stacked[(y * flat.width + x) * 4 + c] - flat.premultiplied(x, y, c)) }
        }
        println("Layers stacked against the flat card at the corners: at most ${worst.roundToInt()} apart (premultiplied, 0-255)")
        assertTrue(worst <= STACK_TOLERANCE, "The stacked layers differ from the flat card at the corners by $worst")
    }

    // [parts] as a layered file's layers, each over the ones before it as Photoshop stacks them (source over): premultiplied
    // RGBA, 0 to 255, [width] pixels a row.
    private fun stacked(parts: List<PartPicture>, width: Int, height: Int): FloatArray {
        val out = FloatArray(width * height * 4)
        parts.forEach { part ->
            for (i in 0 until part.width * part.height) {
                over(out, ((part.top + i / part.width) * width + part.left + i % part.width) * 4, part.rgba, i * 4)
            }
        }
        return out
    }

    // The straight RGBA pixel at [from] in [rgba] over the premultiplied one at [at] in [out].
    private fun over(out: FloatArray, at: Int, rgba: ByteArray, from: Int) {
        val a = (rgba[from + 3].toInt() and 0xFF) / 255f
        for (c in 0..2) out[at + c] = out[at + c] * (1 - a) + (rgba[from + c].toInt() and 0xFF) * a
        out[at + 3] = out[at + 3] * (1 - a) + 255 * a
    }

    private companion object {
        const val PICTURE = "picture"
        const val YEAR = 2026
        const val SIDE = 745
        const val LENGTH = 1040
        const val WHITE = 0xFFFFFFFF.toInt()
        const val REACH = 40
        val SOFT = 16..239
        const val DARK = 40
        const val OUTSIDE = 9
        const val INSIDE = 12
        const val CLEAR = 64
        const val SOLID = 230
        const val STACK_TOLERANCE = 2f
    }
}
