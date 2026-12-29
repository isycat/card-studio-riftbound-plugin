package com.isycat.cardstudio.riftbound.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import com.isycat.cardstudio.kit.card.CardHitMap
import com.isycat.cardstudio.riftbound.model.CardElement
import com.isycat.cardstudio.riftbound.model.LayerTags
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.Path
import org.jetbrains.skia.Picture

/**
 * A card laid out and ready to draw, in card units ([size]; 745 × 1040, or 1040 × 745 for a battlefield). Each [Part]
 * is one element's drawing with the box it covers, bottom to top, so the preview can draw it at any zoom and pick what's
 * under the pointer, and the export can draw just the parts on one layer. Everything is cut to [clip], the card's
 * rounded corners.
 *
 * [missing] lists the pictures the design needs that the asset pack doesn't have, so the editor can say so.
 * [layerDefaults] holds the layers an element's text goes on when the card doesn't choose them, by element id, where
 * that isn't the element's [CardElement.defaultTags] (black text keeps off the white layer). [slots] are where the
 * layout puts fields, whether they're printed or empty, named as the [hits] name them. [rows] are where the rows of a field's
 * editor are printed, for a field that prints several.
 */
class CardScene(
    val size: Size,
    val parts: List<Part>,
    val clip: Path? = null,
    val missing: List<String> = emptyList(),
    val layerDefaults: Map<String, List<String>> = emptyMap(),
    val slots: List<CardHitMap.Field> = emptyList(),
    val rows: Map<String, List<CardHitMap.Row>> = emptyMap(),
) {
    /** The layers [element] goes on when the card doesn't choose them. */
    fun layerDefaultsOf(element: CardElement): List<String> = layerDefaults[element.id] ?: element.defaultTags

    /**
     * Where the card's fields are, for editing them on the card: one box per field, its slot in the layout taken together
     * with what's printed of it, cut to the card. An empty field has its slot alone. Fields are named as the panels name
     * them (`name`, `tags`, `rules`).
     */
    val hits: CardHitMap by lazy {
        val card = Rect(Offset.Zero, size)
        val printed = parts.groupBy { hitField(it.key) }.filterKeys { it in HIT_FIELDS }
        val laidOut = slots.filter { it.id in HIT_FIELDS }.groupBy { it.id }
        CardHitMap(
            (printed.keys + laidOut.keys).flatMap { id ->
                val pieces = printed[id].orEmpty().map { it.bounds }
                val slots = laidOut[id].orEmpty().map { Rect(it.left, it.top, it.right, it.bottom) }
                // Pieces apart from each other keep a box each, so nothing between them is covered.
                val boxes = if (id in APART) pieces + slots else listOf((pieces + slots).reduce(::merged))
                val label = printed[id]?.first()?.label ?: laidOut.getValue(id).first().label
                boxes.map { it.intersect(card) }.filter { it.width > 0f && it.height > 0f }
                    .map { CardHitMap.Field(id, label, it.left, it.top, it.right, it.bottom, rows = rows[id].orEmpty()) }
            },
        )
    }

    /**
     * One drawn piece: [element] says which part of the card it is, [key] which one when there are several (`art:0`),
     * and [tags] which layers it's printed on. [label] names it, as the preview and a layered export's layers do
     * (`Picture 1`, `Frame border`).
     */
    class Part(
        val element: CardElement,
        val key: String,
        val bounds: Rect,
        val tags: List<String>,
        val label: String = element.displayName,
        val draw: DrawScope.() -> Unit,
    ) {
        /** Whether it's printed in white ink and nothing else. */
        val whiteOnly: Boolean get() = tags == listOf(LayerTags.WHITE)

        companion object {
            /** A part drawn from a recorded picture, which any thread can draw. */
            fun of(
                element: CardElement,
                key: String,
                bounds: Rect,
                tags: List<String>,
                picture: Picture,
                label: String = element.displayName,
            ) = Part(element, key, bounds, tags, label) { drawIntoCanvas { it.skiaCanvas.drawPicture(picture, null, null) } }
        }
    }

    /**
     * Draws the card at the scope's own scale (one card unit per pixel: scale the scope first). [tag] draws only the
     * parts on that layer; [asMask] draws them as solid white where they're opaque, as a white-ink layer prints. With no
     * [tag] it draws the card as it looks, without the parts printed in white ink only, which sit under the colour.
     */
    fun draw(scope: DrawScope, tag: String? = null, asMask: Boolean = false) = clipped(scope) { canvas ->
        val shown = if (tag == null) parts.filterNot { it.whiteOnly } else parts.filter { tag in it.tags }
        val card = this@CardScene.size
        if (asMask) {
            // Drawn into a layer of their own, then everything drawn is painted white with its own coverage.
            canvas.saveLayer(Rect(Offset.Zero, card), Paint())
            shown.forEach { it.draw(this) }
            drawRect(Color.White, size = card, blendMode = BlendMode.SrcIn)
            canvas.restore()
        } else {
            shown.forEach { it.draw(this) }
        }
    }

    /**
     * Draws [part] alone at the scope's own scale, cut to the card's edges but not to its rounded corners:
     * [CardExport.parts] cuts those for all the parts together, as a layered file's layers.
     */
    fun drawPart(scope: DrawScope, part: Part) = clipped(scope, corners = false) { part.draw(this) }

    /** Draws the card's shape in white, cut as [draw] cuts the card: solid on the card, soft along its corners' curve. */
    fun drawShape(scope: DrawScope) = clipped(scope) { drawRect(Color.White, size = this@CardScene.size) }

    // Runs [block] with the canvas cut to the card, then cuts the card's rounded corners off what it drew, unless
    // [corners] is false. They're cut once, after everything is drawn: cut part by part, each part's soft edge would let
    // a little of the parts under it through, a light rim round a dark frame's corners.
    private fun clipped(scope: DrawScope, corners: Boolean = true, block: DrawScope.(androidx.compose.ui.graphics.Canvas) -> Unit) =
        with(scope) {
            val card = this@CardScene.size
            drawIntoCanvas { canvas ->
                val native = canvas.skiaCanvas
                val bounds = org.jetbrains.skia.Rect.makeWH(card.width, card.height)
                val n = native.save()
                native.clipRect(bounds)
                val cut = clip?.takeIf { corners }
                if (cut == null) {
                    block(canvas)
                } else {
                    native.saveLayer(bounds, null)
                    block(canvas)
                    native.clipPath(cut, ClipMode.DIFFERENCE, true)
                    native.drawPaint(org.jetbrains.skia.Paint().apply { blendMode = org.jetbrains.skia.BlendMode.CLEAR })
                }
                native.restoreToCount(n)
            }
        }

    /**
     * The part under [point] (in card units) to pick: the smallest box there, so the frame and full-card artwork, which
     * cover everything, are only picked where nothing else is.
     */
    fun partAt(point: Offset): Part? = parts.filter { it.bounds.contains(point) }.minByOrNull { it.bounds.width * it.bounds.height }

    /** Every part drawn for [key] (a part's key, or an element's id for all of its parts), merged into one box. */
    fun boundsOf(key: String): Rect? = parts.filter { it.key == key || it.element.id == key }.map { it.bounds }
        .reduceOrNull { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }

    private companion object {
        // The fields printed in pieces apart from each other: the type's tag and icon, the name and title in the bar and
        // in the type row, and a battlefield's rules, printed twice.
        val APART = setOf("type", "name", "subtitle", "rules")

        fun merged(a: Rect, b: Rect) = Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))

        // The fields edited on the card, and the pieces whose field has another name.
        val HIT_FIELDS =
            setOf(
                "name", "subtitle", "energy", "power", "might", "type", "tags", "rules", "equipment", "flavor", "rarity", "domains",
                "info:set", "info:artist",
            )

        // The field a part is edited with: the type line's tags with the tags, its tag and icon with the type, the name and
        // title it prints with the name and title, a battlefield's upside-down rules with the rules, the icons
        // with the rarity and domains.
        fun hitField(key: String): String = when {
            key == "type:tags" -> "tags"
            key == "type:tag" || key == "type:icon" -> "type"
            key == "type:name" -> "name"
            key == "type:subtitle" -> "subtitle"
            key == "rules:flipped" -> "rules"
            key == "icons:rarity" -> "rarity"
            key == "icons:domains" -> "domains"
            else -> key
        }
    }
}
