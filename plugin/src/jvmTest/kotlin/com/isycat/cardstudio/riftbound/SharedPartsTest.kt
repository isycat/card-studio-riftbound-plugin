package com.isycat.cardstudio.riftbound

import com.isycat.cardstudio.kit.testing.ownParts
import kotlin.test.Test
import kotlin.test.assertEquals

/** Panels, menus and popups are the shared toolkit's: a source that draws one itself fails here. */
class SharedPartsTest {
    @Test
    fun `no panel, heading, menu or popup of our own`() = assertEquals(emptyList(), ownParts())
}
