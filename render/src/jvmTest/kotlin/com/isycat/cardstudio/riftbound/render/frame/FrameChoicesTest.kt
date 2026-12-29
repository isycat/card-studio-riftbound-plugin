package com.isycat.cardstudio.riftbound.render.frame

import com.isycat.cardstudio.riftbound.model.CardInfo
import com.isycat.cardstudio.riftbound.model.CardType
import com.isycat.cardstudio.riftbound.model.Design
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.Rarity
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.TokenType
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every card the pickers can ask for has a design to be drawn with. Nothing is drawn. */
class FrameChoicesTest {
    private val domains = Domain.entries.flatMap { a -> listOf(listOf(a)) + Domain.entries.filter { it != a }.map { listOf(a, it) } }

    private val designs = CardType.entries.flatMap { type ->
        TokenType.entries.flatMap { token ->
            domains.flatMap { pair ->
                SWITCHES.map { (champion, signature, equipment) ->
                    Design(
                        type = type,
                        tokenType = token,
                        domains = pair,
                        champion = champion,
                        signature = signature,
                        equipment = equipment,
                    )
                }
            }
        }
    }

    @Test
    fun `every choice of the pickers has a design`() {
        val cards = designs.flatMap { design ->
            Rarity.entries.flatMap { rarity ->
                listOf(RbCard(design = design, info = CardInfo(rarity = rarity)), RbCard(design = design.copy(look = rarity)))
            }
        }
        val styles = StyleLibrary.bundled
        assertEquals(emptyList(), cards.filter { styles.forCard(it) == null }.map { StyleLibrary.Key.of(it) }.distinct())
        val borrowed = cards.filter { styles.borrowed(it) != null }
        assertEquals(emptyList(), borrowed.filterNot { it.design.signature }, "only signature cards lack a design of their own")
        assertEquals(setOf("Showcase"), borrowed.map { StyleLibrary.Key.of(it).rarity }.toSet(), "they are drawn as epic ones")
    }

    private companion object {
        val SWITCHES = listOf(false, true).flatMap { a ->
            listOf(false, true).flatMap { b -> listOf(false, true).map { c -> Triple(a, b, c) } }
        }
    }
}
