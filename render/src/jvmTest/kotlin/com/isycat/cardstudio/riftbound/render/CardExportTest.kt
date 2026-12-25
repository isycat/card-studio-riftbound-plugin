package com.isycat.cardstudio.riftbound.render

import com.isycat.cardstudio.kit.print.PrintSize
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.CardType
import com.isycat.cardstudio.riftbound.model.Design
import com.isycat.cardstudio.riftbound.model.RbCard
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import kotlin.math.abs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

/** cards must print 63 x 88 mm, not 64.4 x 89.9. A battlefield prints 88 x 63, on its side. */
class CardExportTest {
    @BeforeTest
    fun graphics() = useComposeGraphics()

    private val renderer = CardRenderer()

    private fun assertMm(expected: Double, px: Int, what: String) =
        assertTrue(abs(PrintSize.mm(px) - expected) <= HALF_PIXEL_MM, "$what is ${PrintSize.mm(px)} mm, not $expected")

    @Test
    fun `a card prints 63 by 88 mm and its layers fill it`() {
        val scene = renderer.scene(RbCard(), { null }, YEAR)
        val image = CardExport.draw(scene)
        assertMm(63.0, image.width, "the width")
        assertMm(88.0, image.height, "the height")
        val parts = CardExport.parts(scene)
        assertTrue(parts.all { it.left + it.width <= image.width && it.top + it.height <= image.height })
        assertTrue(
            parts.any {
                it.left == 0 && it.top == 0 && it.width == image.width && it.height == image.height
            },
            "a layer covers the whole card",
        )
    }

    @Test
    fun `a battlefield prints 88 by 63 mm`() {
        val scene = renderer.scene(RbCard(design = Design(type = CardType.BATTLEFIELD, domains = emptyList())), { null }, YEAR)
        val image = CardExport.draw(scene)
        assertMm(88.0, image.width, "the width")
        assertMm(63.0, image.height, "the height")
    }

    @Test
    fun `a hidden picture is left out of the card`() {
        val square = Bitmap().apply { allocN32Pixels(16, 16) }.let(Image::makeFromBitmap)
        val art = listOf(ArtLayer("shown.png"), ArtLayer("hidden.png", hidden = true))
        val keys = renderer.scene(RbCard(art = art), { square }, YEAR).parts.map { it.key }
        assertTrue("art:0" in keys && "art:1" !in keys)
    }

    private companion object {
        const val YEAR = 2026
        val HALF_PIXEL_MM = 0.5 / PrintSize.PX_PER_MM
    }
}
