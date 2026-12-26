package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.cards.Card
import com.isycat.cardstudio.kit.editor.CardActions
import com.isycat.cardstudio.kit.editor.ExportedCard
import com.isycat.cardstudio.kit.editor.LayeredPicture
import com.isycat.cardstudio.layered.PixelLayer
import com.isycat.cardstudio.riftbound.model.Markup
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import com.isycat.cardstudio.riftbound.plugin.RiftboundCards
import com.isycat.cardstudio.riftbound.render.CardExport
import com.isycat.cardstudio.riftbound.render.CardScene

/** What the editor's menu items, buttons and shortcuts do: the kit's, for Riftbound's artwork and drawing. */
class EditorActions(session: EditorSession, cards: RiftboundCards) :
    CardActions<RbCard>(session.editor, session.context, cards, session.prefs) {
    private val editor = session.editor
    private val scenes = session.scenes

    override val pictureLayers = ArtLayers

    /** A file name from the card's name: its words, no symbols, no characters files can't have. */
    override fun suggestedName(): String = fileNameFor(Markup.plainText(editor.card.name))

    override fun exported(): ExportedCard = Exported(editor.card, suggestedName())

    /** [card] as the exports draw it. */
    private inner class Exported(private val card: RbCard, private val name: String) : ExportedCard {
        override suspend fun png(): ByteArray = scenes.withScene(card) { CardExport.png(CardExport.draw(it.scene)) }

        override suspend fun layers(): LayeredPicture = scenes.withScene(card) { layersOf(it.scene) }

        override suspend fun printed(): Card = scenes.withScene(card) { CardLayers.printed(card, it.scene, name, scenes.dispatcher) }
    }

    // The card's parts as named layers, bottom first, on the scene thread.
    private fun layersOf(scene: CardScene): LayeredPicture {
        val (width, height) = CardExport.sizeOf(scene)
        // Each layer named as the preview names its part (Frame, Picture 1, Name), as the other card plugins do, and a
        // part printed in white ink only says so.
        val parts = CardExport.parts(scene).map {
            val name = if (it.part.whiteOnly) "${it.part.label} (white ink)" else it.part.label
            PixelLayer(name, it.width, it.height, it.rgba, it.left, it.top)
        }
        return LayeredPicture(width, height, parts)
    }
}
