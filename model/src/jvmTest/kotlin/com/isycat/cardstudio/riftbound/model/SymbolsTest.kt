package com.isycat.cardstudio.riftbound.model

import com.isycat.cardstudio.riftbound.model.Symbols.Kind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SymbolsTest {
    @Test
    fun `symbols are read by name, alias and a unique start`() {
        assertEquals(Symbols.Symbol(Kind.ENERGY, "2"), Symbols.symbol("2"))
        assertEquals(Symbols.Symbol(Kind.ENERGY, "X"), Symbols.symbol("x"))
        assertEquals(Symbols.Symbol(Kind.ENERGY, "2"), Symbols.symbol("energy:2"))
        assertEquals(Symbols.Symbol(Kind.ENERGY, "12"), Symbols.symbol("rb_energy_12"))
        assertEquals(Symbols.Symbol(Kind.POWER, "fury"), Symbols.symbol("Fury"))
        assertEquals(Symbols.Symbol(Kind.POWER, "fury"), Symbols.symbol("power:fury"))
        assertEquals(Symbols.Symbol(Kind.POWER, "order"), Symbols.symbol("rb_rune_order"))
        assertEquals(Symbols.Symbol(Kind.POWER, "fury"), Symbols.symbol("fu"))
        assertEquals(Symbols.Symbol(Kind.POWER, "any"), Symbols.symbol("rb_rune_rainbow"))
        assertEquals(Symbols.Symbol(Kind.MIGHT), Symbols.symbol("rb_might"))
        assertEquals(Symbols.Symbol(Kind.EXHAUST), Symbols.symbol("exh"))
        assertEquals(Symbols.Symbol(Kind.TYPE, "unit"), Symbols.symbol("unit-icon"))
        // Mind and might start the same.
        assertNull(Symbols.symbol("mi"))
        assertNull(Symbols.symbol("21"))
    }

    @Test
    fun `keywords are badges in their colours, numbered or not`() {
        val shield = Symbols.resolve("shield 2") as Symbols.Badge
        assertEquals("Shield 2", shield.text)
        assertEquals(Keywords.Group.PINK.background, shield.background)
        val empowered = Symbols.resolve("Empowered") as Symbols.Badge
        assertEquals("#1E1314", empowered.foreground)
        assertEquals("Accelerate", (Symbols.resolve("Acc") as Symbols.Badge).text)
        assertEquals("Add", (Symbols.resolve("ADD") as Symbols.Badge).text)
    }

    @Test
    fun `a capitalised unknown word is a grey badge, a lowercase one plain text`() {
        val custom = Symbols.resolve("Overcharge") as Symbols.Badge
        assertEquals("Overcharge", custom.text)
        assertEquals(Keywords.Group.GREY.background, custom.background)
        assertNull(Symbols.resolve("bla"))
        val coloured = Symbols.resolve("Overcharge#123456") as Symbols.Badge
        assertEquals("#123456", coloured.background)
    }

    @Test
    fun `arrows attach to badges`() {
        assertEquals(Symbols.Arrow(join = false), Symbols.resolve(">"))
        assertEquals(Symbols.Arrow(join = true), Symbols.resolve(">>"))
    }

    @Test
    fun `text is written the editor's way`() {
        assertEquals("[2][fury] [Shield 2] [might] [bla]", Markup.canonical("{energy:2}{power:fury} [shield 2] [rb_might] [bla]"))
        assertTrue(Markup.tokens("[Name#21705B]").single().name == "Name#21705B")
    }
}
