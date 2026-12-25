package com.isycat.cardstudio.riftbound.editor

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import com.isycat.cardstudio.kit.dev.useComposeGraphics
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.LayerTags
import com.isycat.cardstudio.riftbound.model.RbCard
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class CardLayersTest {
    @BeforeTest
    fun graphics() = useComposeGraphics()

    @Test
    fun `a card printed on its side is turned a quarter clockwise to stand upright`() {
        val wide = ImageBitmap(4, 2)
        // The top left pixel of a card on its side is its top right once it stands up.
        Canvas(wide).drawRect(Rect(0f, 0f, 1f, 1f), Paint().apply { color = Color.Red })
        val upright = CardLayers.upright(wide)
        assertEquals(2, upright.width)
        assertEquals(4, upright.height)
        val pixels = IntArray(2 * 4).also { upright.readPixels(it) }
        assertEquals(Color.Red.toArgb(), pixels[1], "the top right")
        assertEquals(1, pixels.count { it != 0 }, "and nothing else")
    }

    @Test
    fun `the layers are White then Color, then the card's own tags as they first appear`() {
        val card = RbCard(
            layers = mapOf("name" to listOf("Foil", "Color")),
            art = listOf(ArtLayer("a.png", layers = listOf("Spot", LayerTags.WHITE))),
        )
        assertEquals(listOf(LayerTags.WHITE, LayerTags.COLOR, "Foil", "Spot"), CardLayers.tags(card))
    }
}
