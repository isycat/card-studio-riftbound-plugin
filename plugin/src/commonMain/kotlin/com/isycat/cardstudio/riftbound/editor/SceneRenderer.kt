package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.kit.platform.oneThread
import com.isycat.cardstudio.kit.platform.pauseWhenDue
import com.isycat.cardstudio.kit.ui.CardFrame
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.render.CardRenderer
import com.isycat.cardstudio.riftbound.render.CardScene
import com.isycat.cardstudio.riftbound.render.Icons

/**
 * A rendered card: the [card], its [scene], what its design prints ([prints], see [CardRenderer.prints]), and what
 * [frame] it is drawn with.
 */
class BuiltScene(val card: RbCard, val scene: CardScene, val prints: Set<String>, val frame: CardFrame)

/** Renders cards for the preview and exports. [build] must run on the scene thread (the kit's SceneBuilder). */
class SceneRenderer(icons: Icons, private val art: ArtStore) {
    private val renderer = CardRenderer(icons)

    // The card [prepare] laid out last and its scene, until [build] takes it.
    private var prepared: Pair<RbCard, CardScene>? = null

    /** Lays [card] out for [build], which comes next, pausing on the way. For the browser's one thread; nothing elsewhere. */
    suspend fun prepare(card: RbCard) {
        if (oneThread) prepared = card to renderer.sceneInPieces(card, art, pauseWhenDue())
    }

    /** [card] laid out and drawn. */
    fun build(card: RbCard): BuiltScene {
        val scene = prepared?.takeIf { it.first === card }?.second ?: renderer.scene(card, art)
        prepared = null
        val frame = renderer.borrowed(card)?.let { CardFrame.Borrowed("${it.lowercase()} frame") } ?: CardFrame.Own
        return BuiltScene(card, scene, renderer.prints(card), frame)
    }

    /** What [card]'s design prints, as [CardRenderer.prints] says. Cheap enough for the UI thread. */
    fun prints(card: RbCard): Set<String> = renderer.prints(card)
}
