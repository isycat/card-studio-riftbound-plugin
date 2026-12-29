package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.kit.testing.putInto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TagSuggestionsTest {
    private fun offered(text: String, caret: Int = text.length) = TagSuggestions.at(text, caret)

    @Test
    fun `the tag being typed is offered the tags printed cards use, regions marked`() {
        val shown = offered("Ionia, Sh")
        assertEquals("Shadow Isles, ", shown.first().text)
        assertEquals("Region", shown.first().offer.detail)
        assertTrue(shown.all { it.text.startsWith("Sh") })
    }

    @Test
    fun `a tag the card already has isn't offered again`() {
        assertTrue(offered("Ionia, Io").none { it.text == "Ionia, " })
    }

    @Test
    fun `picking one between others keeps one comma between each`() {
        val text = "Ahri, Io, Mage"
        val pick = offered(text, caret = 8).first { it.text == "Ionia, " }
        assertEquals("Ahri, Ionia, Mage", TagSuggestions.join(TagSuggestions.split(pick.putInto(text))))
        assertEquals("Ahri, Ionia, Mage", pick.putInto(text))
    }

    @Test
    fun `tags are split at commas and written back with a space after each`() {
        assertEquals(listOf("Ahri", "Ionia"), TagSuggestions.split(" Ahri ,Ionia,, "))
        assertEquals("Ahri, Ionia", TagSuggestions.join(listOf("Ahri", "Ionia")))
    }
}
