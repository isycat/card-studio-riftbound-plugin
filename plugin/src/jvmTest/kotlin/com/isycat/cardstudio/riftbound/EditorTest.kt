package com.isycat.cardstudio.riftbound

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import com.isycat.cardstudio.kit.testing.EditorWindow
import com.isycat.cardstudio.kit.ui.CardFrame
import com.isycat.cardstudio.kit.ui.PREVIEW_TAG
import com.isycat.cardstudio.riftbound.model.Misc
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import com.isycat.cardstudio.riftbound.ui.Sections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The editor in a window. Each test saves how it looks into `build/screenshots`. */
@OptIn(ExperimentalTestApi::class)
class EditorTest {
    @Test
    fun `Tab hides the panels after a click on the card, and F6 goes round them`() = TestCards.unit.inEditor { checkPanelKeys() }

    @Test
    fun `panels hidden for want of room come back with a wider window, and a button shows hidden ones`() =
        TestCards.unit.inEditor(opensAt = 800) {
            checkPanelRoom()
        }

    @Test
    fun `Tab after a field edited on the card goes to the next one, and hiding the panels doesn't move the card`() =
        TestCards.unit.inEditor { checkTabAfterField("name") }

    @Test
    fun `Tab goes round the fields of the panels`() = TestCards.unit.inEditor { checkTabInPanels("Name") }

    @Test
    fun `Escape puts back what the name said`() = TestCards.unit.inEditor { checkEscape("Name") }

    @Test
    fun `the edge of a floating panel leaves the columns as wide as they are`() = TestCards.unit.inEditor {
        checkFloatingEdge(Sections.CARD)
    }

    @Test
    fun `a double click on a printed field gives its editor the keyboard`() = TestCards.unit.inEditor { checkDoubleClick("name") }

    @Test
    fun `no field is too narrow for its value in the narrowest columns`() = TestCards.unit.inEditor(height = 2400) {
        assertEquals(emptyList(), crampedFields())
        screenshot("narrowest-panels")
    }

    @Test
    fun `the symbols open beside their panel`() = TestCards.unit.inEditor {
        checkSymbolPicker("Symbols and keywords")
        screenshot("symbols")
    }

    @Test
    fun `a card is shown as it's printed, and typing in a panel changes it`() = TestCards.unit.withArt().inEditor { session ->
        assertEquals(CardFrame.Own, drawn().frame)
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
        assertEquals(CardFrame.Own, drawn().frame)
        screenshot("new")
    }

    @Test
    fun `a click on a printed field edits it there`() = TestCards.unit.inEditor { session ->
        opensEach("name", "subtitle", "energy", "power", "type", "domains", "tags", "might", "rules", "flavor", "rarity")
        opensEach("info:set", "info:artist")
        clickOnCard("rules")
        screenshot("on-card-rules")
    }

    @Test
    fun `the bottom line is two areas, and a click puts the caret in what was clicked`() {
        val card = TestCards.unit.copy(info = TestCards.unit.info.copy(language = "EN", copyright = "Inkwell"))
        card.inEditor { session ->
            val hits = drawn().scene.hits
            val (set, artist) = listOf("info:set", "info:artist").map { checkNotNull(hits.of(it)) }
            assertTrue(set.right < artist.left, "nothing between them is an area")
            val texts = mapOf(
                "set" to "ISY",
                "info:number" to "007/120",
                "info:language" to "EN",
                "info" to "isycat",
                "info:copyright" to "Inkwell",
            )
            assertEquals(texts.keys.toList(), (set.rows + artist.rows).map { it.id })
            for (field in listOf(set, artist)) {
                for (row in field.rows) {
                    clickAt(row.box.run { Offset((left + right) / 2, (top + bottom) / 2) })
                    assertEquals(field.id to texts[row.id], session.editor.onCard.field to typing(), row.id)
                    if (row.id == "info") screenshot("on-card-artist")
                    session.editor.onCard.close()
                    waitForIdle()
                }
            }
        }
    }

    @Test
    fun `an empty field is edited where it would print`() {
        val empty = TestCards.unit.copy(
            name = "", subtitle = "", energy = "", power = 0, might = "", tags = emptyList(), rules = "", flavor = "",
            info = TestCards.unit.info.copy(set = "", number = "", language = "", artist = "", copyright = ""),
        )
        empty.inEditor { opensEach("name", "subtitle", "energy", "power", "might", "tags", "rules", "flavor", "info:set", "info:artist") }
    }

    @Test
    fun `a right press opens the menu of what it is on`() = TestCards.unit.withArt().inEditor { session ->
        fun offers(name: String, vararg entries: String) {
            waitForIdle()
            screenshot(name)
            entries.forEach { onAllNodes(hasText(it) and !hasSetTextAction()).onLast().assertIsDisplayed() }
            onAllNodes(isRoot()).onLast().performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
        }
        rightClickOnCard("name")
        offers("menu-field", "Edit name", "Paste", "Add picture…", "Send to sheet", "Fit the card")
        onNodeWithTag(PREVIEW_TAG).performMouseInput { rightClick(Offset(center.x, height * 0.3f)) }
        offers("menu-picture", "Replace picture…", "Hide picture", "Bring to front", "Send to back", "Paste", "Remove")
        assertEquals("art:0", session.editor.picked)
        onNodeWithText("study.png").performMouseInput { rightClick() }
        offers("menu-row", "Replace picture…", "Hide picture", "Remove")
        onAllNodes(hasSetTextAction() and hasText("Ink Archivist")).onFirst().performMouseInput { rightClick() }
        offers("menu-text", "Cut", "Copy", "Paste", "Select all")
    }

    @Test
    fun `the panels beside the card are made wider by their edge, and the card keeps clear of them`() =
        TestCards.unit.withArt().inEditor { session ->
            fun drag(from: Offset, by: Float) = onNodeWithTag(PREVIEW_TAG).performMouseInput {
                moveTo(from)
                press()
                repeat(4) { moveBy(Offset(by / 4, 0f)) }
                release()
            }
            val before = session.view.room
            drag(Offset(333f, 100f), 80f)
            waitForIdle()
            assertEquals(before.left + 80f, session.view.room.left)
            drag(Offset(WINDOW - 373f, 100f), -60f)
            waitForIdle()
            assertEquals(before.right - 60f, session.view.room.right)
            screenshot("wider-panels")
        }

    @Test
    fun `equipment, legends and battlefields are edited where they're printed`() {
        TestCards.equipment.copy(equipment = "").inEditor {
            opensEach("equipment")
            screenshot("equipment")
        }
        // A legend's title is in the type row, not a tag.
        TestCards.legend.copy(subtitle = "").inEditor { opensEach("subtitle") }
        TestCards.battlefield.inEditor {
            opensEach("name", "rules")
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
    fun `misc unfolds`() = TestCards.unit.copy(misc = Misc(rulesSizeOffset = 4.0)).inEditor(height = 2300) {
        onNodeWithContentDescription("Misc").performClick()
        screenshot("misc")
        onNodeWithText("Reset all overrides").performClick()
        assertEquals(Misc(), it.editor.card.misc)
    }

    private companion object {
        const val WINDOW = 1440f
    }
}
