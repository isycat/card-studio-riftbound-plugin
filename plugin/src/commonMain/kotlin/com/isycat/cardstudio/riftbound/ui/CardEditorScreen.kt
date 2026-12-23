package com.isycat.cardstudio.riftbound.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.isycat.cardstudio.kit.ui.CardEditorScreen
import com.isycat.cardstudio.kit.ui.EditorPanes
import com.isycat.cardstudio.riftbound.plugin.EditorSession

/** The card editor tab: the kit's screen with the design and artwork, the card, and its words. */
@Composable
fun CardEditorScreen(session: EditorSession) {
    val editor = session.editor
    LaunchedEffect(session) { session.scenes.follow({ editor.card }, { session.art.version }) }
    CardEditorScreen(editor, session.actions, session.fields, session.sections) { card ->
        EditorPanes(
            left = { DesignPanel(session, card, it) },
            preview = { CardPreview(session, it) },
            right = { TextPanel(session, card, it) },
        )
    }
}
