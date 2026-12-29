package com.isycat.cardstudio.riftbound.render

import com.isycat.cardstudio.riftbound.model.RbCard
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Shaping text takes most of a card's layout, so an edit shapes only the text it changes. */
class ShapedTextTest {
    @BeforeTest
    fun graphics() = useComposeGraphics()

    private val renderer = CardRenderer()

    private val card =
        RbCard(
            name = "Shaped once",
            energy = "4",
            might = "5",
            tags = listOf("Ionia"),
            rules = "When you play me, draw 1.\nI cost 2 less.",
            flavor = "Nothing new.",
        )

    private fun shapes(card: RbCard): Int {
        val before = TextRun.shapes
        renderer.scene(card, { null }, 2026)
        return TextRun.shapes - before
    }

    @Test
    fun anEditShapesOnlyTheTextItChanges() {
        assertTrue(shapes(card) > 10)
        assertEquals(0, shapes(card))
        val number = shapes(card.copy(might = "7"))
        assertTrue(number <= 2, "A new number shaped $number texts")
    }
}
