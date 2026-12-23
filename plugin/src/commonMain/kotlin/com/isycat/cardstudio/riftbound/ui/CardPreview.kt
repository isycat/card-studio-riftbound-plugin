package com.isycat.cardstudio.riftbound.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.isycat.cardstudio.kit.card.CardHitMap
import com.isycat.cardstudio.kit.ui.CardPreviewPane
import com.isycat.cardstudio.kit.ui.OnCardEditing
import com.isycat.cardstudio.kit.ui.OverlaySurface
import com.isycat.cardstudio.kit.ui.PreviewPart
import com.isycat.cardstudio.kit.ui.PreviewScene
import com.isycat.cardstudio.kit.ui.ZoomBarRoom
import com.isycat.cardstudio.kit.ui.rect
import com.isycat.cardstudio.riftbound.editor.ArtLayers
import com.isycat.cardstudio.riftbound.editor.CardLayers
import com.isycat.cardstudio.riftbound.model.LayerTags
import com.isycat.cardstudio.riftbound.plugin.EditorSession
import com.isycat.cardstudio.riftbound.render.CardExport
import com.isycat.cardstudio.riftbound.render.CardRenderer
import com.isycat.cardstudio.riftbound.render.CardScene
import kotlin.math.min

/** The card preview: the kit's [CardPreviewPane], editing text fields where they're printed, with a hint when the design has no frame. */
@Composable
fun CardPreview(session: EditorSession, modifier: Modifier = Modifier) {
    val editor = session.editor
    val card = editor.card
    val onCard = remember(card) { card?.let { OnCardEditing(editor, session.fields, CardFieldEdits(session, it)) } }
    CardPreviewPane(
        document = editor,
        actions = session.actions,
        view = session.view,
        scenes = session.scenes,
        preview = { ScenePreview(it.scene) },
        pictures = ArtLayers,
        layers = editor.card?.let(CardLayers::tags).orEmpty(),
        menuItems = session.menuItems,
        opens = "Opens .rbcard files, and imports cards from the official Riftbound card gallery.",
        // A battlefield is exported as tall as a card is, across its long side.
        exportScale = CardExport::scale,
        onFocus = { session.previewFocused = it },
        onDeletePicked = session.actions::deletePicked,
        modifier = modifier,
        onCard = onCard,
    ) {
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 12.dp, end = ZoomBarRoom),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (session.scenes.scene?.designMissing == true) DesignHint()
        }
    }
}

/** A Riftbound [CardScene] as a [PreviewScene]. The White layer is drawn as a mask. */
private class ScenePreview(private val scene: CardScene) : PreviewScene {
    override val size: Size get() = scene.size

    // The corners are a share of the short side, which a battlefield has across its height.
    override val cornerShare: Float =
        if (scene.clip == null) 0f else CORNER_SHARE * min(scene.size.width, scene.size.height) / scene.size.width

    override fun partAt(at: Offset): PreviewPart? = scene.partAt(at)?.let { PreviewPart(it.key, it.bounds) }

    override val hits: CardHitMap get() = scene.hits

    override fun boundsOf(key: String): Rect? = scene.boundsOf(key)

    /** A text field's box as its hit map gives it; anything else, its parts' bounds. */
    override fun printedBox(key: String): Rect? = scene.hits.of(key)?.rect() ?: scene.boundsOf(key)

    override fun draw(scope: DrawScope, layer: String?) = scene.draw(scope, layer, asMask = layer == LayerTags.WHITE)

    override val drawings: List<String> = scene.parts.map { it.key }

    override fun drawPart(scope: DrawScope, index: Int) = scene.drawPart(scope, scene.parts[index])
}

/** Says, without getting in the way, that there's no frame for the card's design, so it's drawn without one. */
@Composable
private fun DesignHint(modifier: Modifier = Modifier) {
    OverlaySurface(modifier) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 320.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(
                "There's no frame for this design yet, so the card is drawn without one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

// The card's corners on its short side.
private const val CORNER_SHARE = CardRenderer.CORNER / CardRenderer.SHORT
