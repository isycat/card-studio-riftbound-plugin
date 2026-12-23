package com.isycat.cardstudio.riftbound.model

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CardCodecTest {
    private val ahri =
        RbCard(
            design = Design(type = CardType.UNIT, domains = listOf(Domain.CALM), champion = true),
            name = "Ahri",
            subtitle = "Confident",
            energy = "4",
            power = 1,
            might = "4",
            tags = listOf("Ahri", "Ionia"),
            rules = "[Disarm] (When I attack, give an enemy unit here -1 [might] this turn.)\n" +
                "When you reduce the Might of an enemy unit here by 1 or more, give me +1 [might] this turn.",
            info = CardInfo(set = "RAD", number = "038/167", rarity = Rarity.RARE, artist = "Naifan Zhang"),
            layers = mapOf("name" to listOf("Color")),
        )

    @Test
    fun `a card survives a save and load`() {
        assertEquals(ahri, CardCodec.decode(CardCodec.encode(ahri)))
    }

    @Test
    fun `text YAML would misread is kept as written`() {
        val card =
            RbCard(
                name = "[exhaust] first: # not a comment",
                energy = "X",
                might = "+3",
                flavor = "Line one.\n\nLine two, 'quoted' and \"double\".",
                info = CardInfo(number = "005", language = "null", artist = "true"),
            )
        assertEquals(card, CardCodec.decode(CardCodec.encode(card)))
    }

    @Test
    fun `files are written with defaults left out and the design spelled out`() {
        val text = CardCodec.encode(ahri)
        assertTrue(text.startsWith("version: ${RbCard.CURRENT_VERSION}\n"), text)
        assertTrue("type: unit" in text && "frame: origins" in text && "- calm" in text, text)
        assertTrue("misc:" !in text && "flavor:" !in text && "art:" !in text, text)
        assertTrue("rarity: rare" in text, text)
    }

    @Test
    fun `a newer file says so`() {
        val e = assertFailsWith<IllegalArgumentException> { CardCodec.decode("version: 99\nname: X\n") }
        assertTrue("newer" in e.message.orEmpty())
    }

    @Test
    fun `something else isn't taken for a card`() {
        assertFailsWith<IllegalArgumentException> { CardCodec.decode("name: X\n") }
    }

    @Test
    fun `pictures are kept by their whole paths`() {
        val dir = File("build/tmp/codec").absoluteFile
        val card = RbCard(art = listOf(ArtLayer(source = "art/ahri.png"), ArtLayer(source = "https://example.com/a.png")))
        val whole = CardCodec.withWholePaths(card, dir)
        assertEquals(File(dir, "art/ahri.png").normalize().path, whole.art[0].source)
        assertEquals("https://example.com/a.png", whole.art[1].source)
    }
}
