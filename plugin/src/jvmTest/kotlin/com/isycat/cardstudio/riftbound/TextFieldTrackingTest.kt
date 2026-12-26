package com.isycat.cardstudio.riftbound

import com.isycat.cardstudio.kit.testing.TextFieldTracking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Every text field in the card maker (its model, renderer and editor) tells the kit's TextFieldFocus when it has focus
 * (Modifier.textFieldFocus), as the browser's paste listener needs: a field that doesn't has its pastes taken for the card.
 */
class TextFieldTrackingTest {
    @Test
    fun `every text field tracks its focus`() {
        // The tests run in the plugin module's folder: the card maker's modules are beside it.
        assertEquals(emptyList(), TextFieldTracking.untracked(TextFieldTracking.sources(File(".."))))
    }
}
