package com.isycat.cardstudio.riftbound.plugin

import com.isycat.cardstudio.riftbound.TestCards
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.LayerTags
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.withArt
import kotlinx.coroutines.runBlocking
import toolkit.files.FilePath
import toolkit.files.systemFiles
import java.nio.file.Files
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Card files as the program prints them. */
class RiftboundCardsTest {
    private fun saved(name: String, text: String): FilePath =
        FilePath.of(Files.createTempDirectory("riftbound-cards").resolve(name).apply { writeText(text) }.toString())

    private fun cards(card: RbCard) = runBlocking { TestCards.game.cards(systemFiles, saved("Ink.rbcard", CardCodec.encode(card))) }

    @Test
    fun `a card prints on White then Color, then its own tags as they first appear`() {
        val card = TestCards.unit.withArt().let {
            it.copy(
                layers = mapOf("name" to listOf("Foil", "Color")),
                art = it.art.map { a ->
                    a.copy(layers = listOf("Spot", LayerTags.WHITE))
                },
            )
        }
        val printed = cards(card).single()
        assertEquals("Ink", printed.name)
        assertEquals(listOf(LayerTags.WHITE, LayerTags.COLOR, "Foil", "Spot"), printed.layers.map { it.tag })
    }

    @Test
    fun `every layer is the size a sheet takes, a battlefield's stood upright, and drawn the same each time`() {
        for (card in listOf(TestCards.spell, TestCards.battlefield)) {
            val color = cards(card).single().layers.single { it.tag == LayerTags.COLOR }
            assertEquals(2803 to 3915, color.widthPx to color.heightPx, card.name)
            val pixels = runBlocking { color.pixels() }
            assertEquals(2803 * 3915 * 4, pixels.size)
            assertContentEquals(pixels, runBlocking { color.pixels() })
        }
    }

    @Test
    fun `a card whose picture is gone still prints, and a file that isn't a card says why`() {
        assertTrue(cards(TestCards.unit.copy(art = listOf(ArtLayer("gone.png")))).single().layers.isNotEmpty())
        assertFailsWith<IllegalArgumentException> { runBlocking { TestCards.game.cards(systemFiles, saved("x.rbcard", "not a card")) } }
    }
}
