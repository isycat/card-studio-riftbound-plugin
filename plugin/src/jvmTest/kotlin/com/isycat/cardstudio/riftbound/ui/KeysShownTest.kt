package com.isycat.cardstudio.riftbound.ui

import com.isycat.cardstudio.kit.testing.keysInWords
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KeysShownTest {
    @Test
    fun `no text writes a key, which a keycap shows`() {
        val sources = File("src/commonMain/kotlin")
        assertTrue(sources.isDirectory, "the sources are where the test reads them")
        assertEquals(emptyList(), keysInWords(sources))
    }
}
