package com.isycat.cardstudio.riftbound.plugin

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.isycat.cardstudio.kit.editor.CardDocument
import com.isycat.cardstudio.kit.editor.CardPrefs
import com.isycat.cardstudio.kit.editor.CardSession
import com.isycat.cardstudio.kit.editor.CardStart
import com.isycat.cardstudio.kit.editor.SceneBuilder
import com.isycat.cardstudio.kit.ui.PanelOrder
import com.isycat.cardstudio.kit.ui.PartFields
import com.isycat.cardstudio.kit.ui.PicturePanelKeys
import com.isycat.cardstudio.riftbound.editor.ArtStore
import com.isycat.cardstudio.riftbound.editor.BuiltScene
import com.isycat.cardstudio.riftbound.editor.EditorActions
import com.isycat.cardstudio.riftbound.editor.SceneRenderer
import com.isycat.cardstudio.riftbound.editor.StepNames
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.ui.CardEditorScreen
import com.isycat.cardstudio.riftbound.ui.FieldIcons
import com.isycat.cardstudio.riftbound.ui.Parts
import com.isycat.cardstudio.riftbound.ui.Sections
import com.isycat.editormodule.extension.DocumentContext

/** Everything the editor of one open Riftbound card keeps: the card and its history, its pictures and how it's drawn. */
class EditorSession(context: DocumentContext, prefs: CardPrefs, start: CardStart<RbCard>, private val cards: RiftboundCards) :
    CardSession<RbCard>(context, prefs, PANELS) {
    val art = ArtStore(context.files, context.scope)

    override val editor = object : CardDocument<RbCard>(start, art, CardCodec) {
        override fun stepName(key: Any?): String = StepNames.of(key) ?: super.stepName(key)
    }

    /** Lays cards out and draws them. Made once the designs are loaded, when the editor shows. */
    val renderer by lazy { SceneRenderer(cards.icons, art) }
    val scenes = SceneBuilder<RbCard, BuiltScene>(cards.thread, { renderer.prepare(it) }) { renderer.build(it) }
    override val actions = EditorActions(this, cards)
    override val fields = PartFields(editor, Parts)
    val fieldIcons: FieldIcons get() = cards.fieldIcons

    @Composable
    override fun Screen(modifier: Modifier) = CardEditorScreen(this, modifier)

    private companion object {
        val PANELS = PanelOrder(
            left = listOf(Sections.DESIGN) + PicturePanelKeys.ALL,
            right = listOf(Sections.CARD, Sections.INFO, Sections.MISC),
            folded = setOf(Sections.MISC),
        )
    }
}
