package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.kit.testing.putInto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RulesSuggestionsTest {
    private fun offered(text: String, caret: Int = text.length) = RulesSuggestions.at(text, caret).map { it.offer.text }

    private fun accepted(text: String, pick: String, caret: Int = text.length): String =
        RulesSuggestions.at(text, caret).first { it.offer.text == pick }.putInto(text)

    @Test
    fun `a token being typed is offered the keywords and symbols that start that way`() {
        assertEquals(setOf("[Shield 1]", "[Show Off]"), offered("Gets [sh").toSet())
        assertTrue("[might]" in offered("+2 [mi"))
        assertTrue("[Mighty]" in offered("+2 [mi"))
    }

    @Test
    fun `energy isn't offered, as a number is quicker typed`() {
        assertTrue(offered("Pay [1").isEmpty())
    }

    @Test
    fun `picking one replaces what was typed, and the rest of an open token`() {
        assertEquals("Gets [Shield 1] ", accepted("Gets [sh", "[Shield 1]"))
        assertEquals("[Tank] then", accepted("[ta] then", "[Tank]", caret = 3))
    }

    @Test
    fun `a finished token the caret is put into offers nothing`() {
        assertTrue(offered("+2 [might] here", caret = 6).isEmpty())
    }

    @Test
    fun `after a keyword's badge and a space, its reminder is offered with its number`() {
        assertEquals(listOf("(+3 [might] while I'm a defender.)"), offered("[Shield 3] "))
        assertEquals(listOf("(I must be assigned combat damage first.)"), offered("[Tank] "))
    }

    @Test
    fun `a keyword that takes a cost has it filled into the reminder`() {
        assertEquals(listOf("([1][fury]: Attach this to a unit you control.)"), offered("[Equip] [1][fury] "))
        // Without its cost there's nothing to fill in yet.
        assertTrue(offered("[Equip] ").isEmpty())
    }

    @Test
    fun `no reminder once there's one, or other words follow the badge`() {
        assertTrue(offered("[Tank] (I must be assigned combat damage first.)", caret = 7).isEmpty())
        assertTrue(offered("[Tank] and ").isEmpty())
    }
}
