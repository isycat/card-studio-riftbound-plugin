package com.isycat.cardstudio.riftbound

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.isycat.cardstudio.kit.desktop.GeneratorMicroApp
import com.isycat.cardstudio.kit.desktop.asGeneratorHost
import com.isycat.cardstudio.kit.dev.DevHost
import com.isycat.cardstudio.kit.dev.DevShell
import com.isycat.cardstudio.kit.dev.DevTheme
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import com.isycat.cardstudio.riftbound.plugin.RiftboundGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * New card, started the two ways the editor offers it, inside the stand-in for cardSTUDIO: the start prompt's "new" over
 * the blank card the editor opens on, and New card in the preview's file menu. Either way the editor is left on a blank
 * card, laid out and drawn in the preview.
 */
@OptIn(ExperimentalTestApi::class)
class NewCardTest {
    private val dir: File = Files.createTempDirectory("riftbound-new").toFile()
    private val host = DevHost(File(dir, "config"))
    private val session = EditorSession(host.asGeneratorHost(), scope = CoroutineScope(Dispatchers.Unconfined))
    private val editor = session.editor

    @Test
    fun `the start prompt's new starts on the blank card`() = inEditor {
        clickWord(onNodeWithText(PROMPT, substring = true), "new")
        awaitScene()
        onNodeWithText(PROMPT, substring = true).assertDoesNotExist()
        assertFalse(editor.fresh)
        assertEquals(session.actions.starter(), editor.card)
        assertDrawn()
    }

    @Test
    fun `the file menu's New card puts a blank card in place of the open one`() {
        val file = File(dir, "Ink Surge.rbcard")
        CardCodec.write(RbCard(name = "Ink Surge", energy = "3"), file)
        check(editor.open(file).isSuccess) { "Couldn't open $file" }
        inEditor {
            onNodeWithContentDescription("File").performClick()
            onNodeWithText("New card").performClick()
            awaitScene()
            assertEquals(session.actions.starter(), editor.card)
            assertNull(editor.file)
            assertFalse(editor.fresh)
            assertDrawn()
        }
    }

    // The editor in the stand-in, its first scene built, then [block].
    private fun inEditor(block: SkikoComposeUiTest.() -> Unit) =
        runSkikoComposeUiTest(Size(WIDTH * DENSITY, HEIGHT * DENSITY), Density(DENSITY)) {
            setContent { DevTheme { DevShell(GeneratorMicroApp(RiftboundGenerator { session }), host) } }
            awaitScene()
            block()
        }

    // Waits until the preview shows the card being edited.
    private fun SkikoComposeUiTest.awaitScene() {
        waitUntil(timeoutMillis = SCENE_TIMEOUT_MS) {
            val card = editor.card
            card != null && !session.scenes.busy && session.scenes.scene?.card == card
        }
        waitForIdle()
    }

    // The card being edited is laid out on its own design and drawn.
    private fun assertDrawn() {
        val built = assertNotNull(session.scenes.scene)
        assertEquals(editor.card, built.card)
        assertFalse(built.designMissing)
        assertTrue(built.scene.parts.isNotEmpty())
    }

    // Clicks [word] in [node]'s text where it's shown, as the pointer would.
    private fun clickWord(node: SemanticsNodeInteraction, word: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val layout = layouts.single()
        val start = layout.layoutInput.text.text.indexOf(word)
        check(start >= 0) { "No \"$word\" in the text" }
        val middle = layout.getBoundingBox(start + word.length / 2).center
        node.performMouseInput { click(middle) }
    }

    private companion object {
        const val PROMPT = "Drop, paste or"
        const val WIDTH = 1400
        const val HEIGHT = 900
        const val DENSITY = 1.25f
        const val SCENE_TIMEOUT_MS = 60_000L
    }
}
