package com.isycat.cardstudio.riftbound.render

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TokenPicturesTest {
    private val pictures = TokenPictures()

    @Test
    fun `symbols and badges are drawn as tall as asked`() {
        listOf("[3]", "[12]", "[X]", "[fury]", "[any]", "[might]", "[exhaust]", "[Shield 2]", "[unit-icon]").forEach { token ->
            val picture = assertNotNull(pictures.of(token, 40), token)
            assertEquals(40, picture.image.height, token)
        }
    }

    @Test
    fun `a badge is wider than it is tall`() {
        val badge = assertNotNull(pictures.of("[Accelerate]", 40))
        assertTrue(badge.image.width > 2 * badge.image.height)
    }

    @Test
    fun `symbols in the text's colour are tinted, coloured ones aren't`() {
        assertTrue(assertNotNull(pictures.of("[might]")).tinted)
        assertTrue(assertNotNull(pictures.of("[2]")).tinted)
        assertFalse(assertNotNull(pictures.of("[fury]")).tinted)
        assertFalse(assertNotNull(pictures.of("[any]")).tinted)
        assertFalse(assertNotNull(pictures.of("[Tank]")).tinted)
    }

    @Test
    fun `plain text is no picture`() {
        assertNull(pictures.of("[bla]"))
        assertNull(pictures.of("plain"))
        assertNull(pictures.of("[>]"))
    }
}
