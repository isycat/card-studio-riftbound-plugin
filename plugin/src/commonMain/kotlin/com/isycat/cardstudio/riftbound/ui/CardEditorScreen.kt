package com.isycat.cardstudio.riftbound.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.isycat.cardstudio.kit.ui.CardEditorScreen
import com.isycat.cardstudio.kit.ui.CardFrame
import com.isycat.cardstudio.kit.ui.FramesNotice
import com.isycat.cardstudio.kit.ui.rememberPart
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import com.isycat.compose.ditto.PanelSpec

/** The card editor: the kit's screen with the design and artwork at the left, and the card's words at the right. */
@Composable
fun CardEditorScreen(session: EditorSession, modifier: Modifier = Modifier) {
    val editor = session.editor
    LaunchedEffect(session) { session.scenes.follow({ editor.card }, { session.art.version }) }
    val card = editor.card
    val words = rememberPart(card.words())
    // The numbers on the card are in the Card panel only: a step of dragging one composes no other.
    val rest = rememberPart(words.copy(energy = "", might = "", power = 0))
    val other = rememberPart(card.copy(energy = "", might = "", power = 0))
    val prints = remember(card.design, card.info.rarity) { session.renderer.prints(card) }
    val pictures = remember(session) { ArtPanels(session) }
    CardEditorScreen(
        session,
        remember(session) { cardView(session) },
        listOf(PanelSpec(Sections.DESIGN, "Design") { DesignSection(session, rest) }) + pictures.of(card) +
            listOf(
                PanelSpec(Sections.CARD, "Card") { CardSection(session, words, prints) },
                PanelSpec(Sections.INFO, "Set and bottom line") { InfoSection(session, rest) },
                PanelSpec(Sections.MISC, "Misc") { MiscSection(session, other, prints) },
            ),
        modifier,
        notice = { FramesNotice(session.actions, session.scenes.scene?.frame ?: CardFrame.Own, it) },
    )
}

/** This card without its pictures and the numbers under Misc: all that the panels of its design and words show. */
private fun RbCard.words(): RbCard =
    copy(art = emptyList(), misc = misc.copy(rulesSizeOffset = 0.0, equipmentSizeOffset = 0.0, textStyles = emptyMap()))
