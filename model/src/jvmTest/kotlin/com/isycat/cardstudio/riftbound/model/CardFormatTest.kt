package com.isycat.cardstudio.riftbound.model

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * Files leave defaults out, so a format version's defaults are part of the format and must never change. This pins
 * every default of the current format. If it fails, a default (or a field) changed: put it back, or bump
 * [RbCard.CURRENT_VERSION], add a migration in [CardCodec], and add a snapshot for the new version.
 */
class CardFormatTest {
    private fun snapshot(version: Int) = javaClass.getResource("/format/v$version-defaults.yaml")?.readText()

    @Test
    fun `the current format's defaults are the ones pinned for it`() {
        val actual = CardCodec.encodeWithDefaults(RbCard()) +
            "\n# A picture and a text style at their defaults:\n" +
            CardCodec.encodeWithDefaults(
                RbCard(art = listOf(ArtLayer(source = "a.png")), misc = Misc(textStyles = mapOf("name" to TextStyle()))),
            )
        val expected = snapshot(RbCard.CURRENT_VERSION)
        if (expected == null) {
            val out = File("build/format/v${RbCard.CURRENT_VERSION}-defaults.yaml")
            out.parentFile.mkdirs()
            out.writeText(actual)
            fail("No snapshot for format ${RbCard.CURRENT_VERSION}; wrote one to ${out.absolutePath} to review and add")
        }
        assertEquals(expected, actual, "A default changed: see CardFormatTest's documentation")
    }

    @Test
    fun `a sparse format 1 file reads as the card it describes`() {
        val card =
            CardCodec.decode(
                """
                version: 1
                design:
                  type: unit
                  domains: [calm]
                  frame: origins
                name: Ahri
                energy: 4
                might: 4
                """.trimIndent(),
            )
        assertEquals(RbCard(design = Design(domains = listOf(Domain.CALM)), name = "Ahri", energy = "4", might = "4"), card)
        assertEquals(Misc(), card.misc)
        assertEquals(Rarity.COMMON, card.info.rarity)
    }
}
