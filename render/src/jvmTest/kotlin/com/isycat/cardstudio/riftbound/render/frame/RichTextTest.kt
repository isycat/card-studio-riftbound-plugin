package com.isycat.cardstudio.riftbound.render.frame

import com.isycat.cardstudio.riftbound.render.Icons
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RichTextTest {
    private fun rules(design: String): Style = checkNotNull(StyleLibrary.bundled.style(design)?.get("description"))

    private fun laid(text: String, design: String = "Unit|Fury||Common", width: Float? = null): RichText.Laid {
        val style = rules(design)
        val symbols = StyleLibrary.bundled.style(design)?.get("symbolFont") ?: Style.EMPTY
        return RichText(RichText.parse(text), style, symbols, Icons()).layout(width ?: style.num("width"))
    }

    @Test
    fun `text keeps the space before a symbol and its last character`() {
        val laid = laid("This ability costs [3] less.")
        val items = laid.lines.single().items
        val costs = items.first { (it.piece as? RichText.Piece.Run)?.run?.text == "costs" }
        val symbol = items.first { it.piece is RichText.Piece.Sym }
        assertTrue(symbol.x - (costs.x + costs.width) > 5f, "a space before the symbol")
        assertEquals("less.", (items.last().piece as RichText.Piece.Run).run.text)
    }

    @Test
    fun `might hugs the number before it`() {
        val laid = laid("Play a 1 [might] Bird.")
        val items = laid.lines.single().items
        val one = items.first { (it.piece as? RichText.Piece.Run)?.run?.text == "1" }
        val might = items.first { it.piece is RichText.Piece.Sym }
        assertTrue(might.x - (one.x + one.width) < 3f, "no space between the number and might")
    }

    @Test
    fun `list items hang clear of their bullets`() {
        val laid =
            laid("Choose one —\n• Move a friendly gear with [Deploy] to a battlefield, then look at the top 5 cards of your Main Deck.")
        val bullet = laid.lines[1].items.first()
        val text = laid.lines[1].items[1]
        assertEquals("•", (bullet.piece as RichText.Piece.Run).run.text)
        assertTrue(text.x > bullet.x + bullet.width)
        assertEquals(text.x, laid.lines[2].items.first().x, "a wrapped line starts under the item's text")
    }
}
