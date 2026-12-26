package com.isycat.cardstudio.riftbound

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.isycat.cardstudio.kit.testing.EditorWindow
import com.isycat.cardstudio.riftbound.model.Misc
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The editor in a window. Each test saves how it looks into `build/screenshots`. */
@OptIn(ExperimentalTestApi::class)
class EditorTest {
    @Test
    fun `a card is shown as it's printed, and typing in a panel changes it`() = TestCards.unit.withArt().inEditor { session ->
        assertFalse(drawn().designMissing)
        screenshot("unit")
        onAllNodes(hasSetTextAction() and hasText("Ink Archivist")).onFirst().performTextReplacement("Ink Keeper")
        drawn()
        assertEquals("Ink Keeper", session.editor.card.subtitle)
        assertEquals("Ink Keeper", session.scenes.scene?.card?.subtitle)
        assertTrue(session.editor.dirty)
    }

    @Test
    fun `a new card is drawn blank`() = RbCard().inEditor {
        assertTrue(drawn().scene.parts.isNotEmpty())
        assertFalse(drawn().designMissing)
        screenshot("new")
    }

    @Test
    fun `a click on a printed field edits it there`() = TestCards.unit.inEditor { session ->
        opensEach(session, "name", "subtitle", "energy", "power", "type", "domains", "tags", "might", "rules", "flavor", "info", "rarity")
        clickOnCard("rules")
        screenshot("on-card-rules")
    }

    /** "We can't click on ... when they are currently empty". */
    @Test
    fun `an empty field is edited where it would print`() {
        val empty = TestCards.unit.copy(
            name = "", subtitle = "", energy = "", power = 0, might = "", tags = emptyList(), rules = "", flavor = "",
            info = TestCards.unit.info.copy(set = "", number = "", language = "", artist = "", copyright = ""),
        )
        empty.inEditor { opensEach(it, "name", "subtitle", "energy", "power", "might", "tags", "rules", "flavor", "info") }
    }

    @Test
    fun `equipment, legends and battlefields are edited where they're printed`() {
        TestCards.equipment.copy(equipment = "").inEditor {
            opensEach(it, "equipment")
            screenshot("equipment")
        }
        // A legend's title is in the type row, not a tag.
        TestCards.legend.copy(subtitle = "").inEditor { opensEach(it, "subtitle") }
        TestCards.battlefield.inEditor {
            opensEach(it, "name", "rules")
            screenshot("battlefield")
        }
    }

    @Test
    fun `the picture's panels show while it's picked`() = TestCards.spell.withArt().inEditor { session ->
        session.editor.pick("art:0")
        drawn()
        onNodeWithText("Placement").assertExists()
        onNodeWithText("Greyscale").assertExists()
        screenshot("picture")
    }

    @Test
    fun `misc unfolds`() = TestCards.unit.copy(misc = Misc(rulesSizeOffset = 4.0)).inEditor(height = 2200) {
        onNodeWithContentDescription("Open").performClick()
        screenshot("misc")
        onNodeWithText("Reset all overrides").performClick()
        assertEquals(Misc(), it.editor.card.misc)
    }

    private fun EditorWindow<*, *>.opensEach(
        session: EditorSession,
        vararg fields: String,
    ) = fields.forEach {
        clickOnCard(it)
        assertEquals(it, session.editor.onCard.field, "the field a click on $it opened")
        session.editor.onCard.close()
        waitForIdle()
    }
}
