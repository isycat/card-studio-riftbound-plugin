package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.cards.Card
import com.isycat.cardstudio.kit.editor.DrawnLayer
import com.isycat.cardstudio.riftbound.model.CardElement
import com.isycat.cardstudio.riftbound.model.LayerTags
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.render.CardExport
import com.isycat.cardstudio.riftbound.render.CardScene
import kotlinx.coroutines.CoroutineDispatcher

/** A card as it's printed: one full-size picture per layer tag its parts are on. */
object CardLayers {
    /**
     * The tags [card]'s parts (and pictures with their own print layers) are on: White first, then Color, then any of the
     * card's own, as they first appear.
     */
    fun tags(card: RbCard): List<String> {
        val used = (CardElement.entries.flatMap { card.tagsOf(it) } + card.art.flatMap { it.layers.orEmpty() }).distinct()
        return used.sortedBy { BUILT_IN.indexOf(it).takeIf { i -> i >= 0 } ?: (BUILT_IN.size + used.indexOf(it)) }
    }

    /**
     * [scene] (laid out from [card]) as a printed card called [name], the White layer as the solid white the ink prints.
     * It's drawn on [thread], the scene thread.
     */
    fun printed(card: RbCard, scene: CardScene, name: String, thread: CoroutineDispatcher): Card {
        val (width, height) = CardExport.sizeOf(scene)
        return Card(
            name,
            tags(card).map { tag ->
                DrawnLayer(tag, width, height, thread) { CardExport.draw(scene, CardExport.HEIGHT, tag, asMask = tag == LayerTags.WHITE) }
            },
        )
    }

    private val BUILT_IN = listOf(LayerTags.WHITE, LayerTags.COLOR)
}
