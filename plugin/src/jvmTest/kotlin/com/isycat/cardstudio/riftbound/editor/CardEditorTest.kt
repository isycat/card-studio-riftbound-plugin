package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.kit.editor.PluginPrefs
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.RbCard
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CardEditorTest {
    private val dir: File = Files.createTempDirectory("riftbound-editor").toFile()
    private val editor = CardEditor(PluginPrefs(File(dir, PluginPrefs.FILE_NAME), "test preferences"), ArtStore())

    @Test
    fun `typing into one field is one step to undo, and redo brings it back`() {
        editor.newCard(RbCard())
        "Ahri".forEachIndexed { i, _ -> editor.edit("name") { it.copy(name = "Ahri".take(i + 1)) } }
        editor.edit("might") { it.copy(might = "3") }
        editor.undo()
        assertEquals("Ahri", editor.card?.name)
        assertEquals("", editor.card?.might)
        editor.undo()
        assertEquals("", editor.card?.name)
        editor.redo()
        assertEquals("Ahri", editor.card?.name)
    }

    @Test
    fun `a saved card is clean until it's changed, and is remembered`() {
        val file = File(dir, "Ink Archivist.rbcard")
        CardCodec.write(RbCard(name = "Ink Archivist"), file)
        assertTrue(editor.open(file).isSuccess)
        assertFalse(editor.dirty)
        editor.edit { it.copy(energy = "4") }
        assertTrue(editor.dirty)
        assertTrue(editor.save().isSuccess)
        assertFalse(editor.dirty)
        assertEquals("4", CardCodec.read(file).energy)
        assertEquals(listOf(file.absoluteFile), editor.prefs.recentCards.map { it.absoluteFile })
    }

    @Test
    fun `the blank card the editor starts on is fresh, with nothing to save, until it's edited`() {
        editor.newCard(RbCard(), blank = true)
        assertTrue(editor.fresh)
        assertFalse(editor.dirty)
        editor.edit("name") { it.copy(name = "Ink Surge") }
        assertFalse(editor.fresh)
        assertTrue(editor.dirty)
    }
}
