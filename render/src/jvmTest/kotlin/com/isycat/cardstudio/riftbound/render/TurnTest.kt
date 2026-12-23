package com.isycat.cardstudio.riftbound.render

import com.isycat.cardstudio.riftbound.model.ArtLayer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class TurnTest {
    /** Where [turnOf]'s matrix takes the point ([x], [y]). */
    private fun turned(deg: Float, x: Float, y: Float): Pair<Float, Float> {
        val m = turnOf(deg).mat
        return (m[0] * x + m[1] * y + m[2]) to (m[3] * x + m[4] * y + m[5])
    }

    @Test
    fun `a quarter turn is exact and clockwise`() {
        assertContentEquals(floatArrayOf(0f, -1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f), turnOf(90f).mat)
        assertEquals(0f to 1f, turned(90f, 1f, 0f))
    }

    @Test
    fun `any other angle turns by that many degrees`() {
        val (x, y) = turned(30f, 1f, 0f)
        assertEquals(0.8660254f, x, 1e-6f)
        assertEquals(0.5f, y, 1e-6f)
    }

    @Test
    fun `a picture turned a quarter lies across the card's middle`() {
        val w = CardRenderer.SHORT
        val h = CardRenderer.LONG
        // The card's own shape, so it covers the card at scale 1; turned, it's as wide as the card is long.
        val box = ArtPlacer(ArtLayer("art.png", rotation = 90.0), w, h, w, h).bounds
        assertEquals(w / 2 - h / 2, box.left, 1e-3f)
        assertEquals(h / 2 - w / 2, box.top, 1e-3f)
        assertEquals(w / 2 + h / 2, box.right, 1e-3f)
        assertEquals(h / 2 + w / 2, box.bottom, 1e-3f)
    }
}
