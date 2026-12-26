package com.isycat.cardstudio.riftbound.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.isycat.cardstudio.kit.ui.CardEditorScreen
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import com.isycat.compose.ditto.NoticeBar
import com.isycat.compose.ditto.PanelSpec
import com.isycat.compose.ditto.Tone

/** The card editor: the kit's screen with the design and artwork at the left, and the card's words at the right. */
@Composable
fun CardEditorScreen(session: EditorSession, modifier: Modifier = Modifier) {
    val editor = session.editor
    LaunchedEffect(session) { session.scenes.follow({ editor.card }, { session.art.version }) }
    val card = editor.card
    val prints = remember(card.design, card.info.rarity) { session.renderer.prints(card) }
    val pictures = remember(session) { ArtPanels(session) }
    CardEditorScreen(
        session,
        remember(session) { cardView(session) },
        listOf(PanelSpec(Sections.DESIGN, "Design") { DesignSection(session, card) }) + pictures.of(card) +
            listOf(
                PanelSpec(Sections.CARD, "Card") { CardSection(session, card, prints) },
                PanelSpec(Sections.INFO, "Set and bottom line") { InfoSection(session, card) },
                PanelSpec(Sections.MISC, "Misc") { MiscSection(session, card, prints) },
            ),
        modifier,
        notice = {
            if (session.scenes.scene?.designMissing == true) {
                NoticeBar("There's no frame for this design yet, so the card is drawn without one.", it, tone = Tone.Warning)
            }
        },
    )
}
