package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.kit.editor.CardLinks
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.plugin.RiftboundGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CardLinkTest {
    private val card =
        CardCodec.decode(
            """
        version: 1
        design:
          type: unit
          domains:
          - fury
          champion: true
        name: Isycat
        subtitle: Ink Archivist
        energy: "4"
        power: 1
        might: "4"
        tags:
        - Ionia
        - Isycat
        rules: "[Shield 2] (+2 [might] while I'm a defender.) When I attack, draw a card. If it's a spell, give me +1 [might] this turn."
        flavor: '"Every page remembers the hand that turned it."'
        info:
          set: ISY
          number: 007/120
          rarity: rare
          artist: isycat
        art:
        - source: https://example.com/art/isycat.png
            """.trimIndent(),
        )

    /** Copy link, a short link that opens the same card. */
    @Test
    fun `a card goes into a link and comes back the same`() {
        val link = CardLinks.link("https://example.web.app/", RiftboundGenerator.ID, CardCodec.encode(card))
        val linked = assertNotNull(CardLinks.read(link.substringAfter('#')))
        assertEquals(RiftboundGenerator.ID, linked.generatorId)
        assertEquals(CardCodec.decode(CardCodec.encode(card)), CardCodec.decode(linked.card))
        println("A Riftbound card's link: ${link.length} characters, for ${CardCodec.encode(card).length} of card text")
        assertTrue(link.length < 1000, "${link.length} characters")
    }
}
