package com.isycat.cardstudio.riftbound.render.frame

import androidx.compose.ui.geometry.Size
import com.isycat.cardstudio.kit.card.CardHitMap
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.ArtPlacement
import com.isycat.cardstudio.riftbound.model.CardElement
import com.isycat.cardstudio.riftbound.model.CardInfo
import com.isycat.cardstudio.riftbound.model.CardType
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.LayerTags
import com.isycat.cardstudio.riftbound.model.Rarity
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.TextStyle
import com.isycat.cardstudio.riftbound.model.TextStyles
import com.isycat.cardstudio.riftbound.model.TokenType
import com.isycat.cardstudio.riftbound.render.CardScene
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.Color
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathDirection
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** The parts of a card's scene as they're laid out, bottom first, each recorded as a picture. */
internal class SceneParts(val card: RbCard, val w: Float, val h: Float) {
    val full: Rect = Rect.makeWH(w, h)
    val parts = mutableListOf<CardScene.Part>()
    val missing = mutableListOf<String>()

    /** Where fields are laid out, drawn or not, so an empty one can be clicked where it would print ([CardScene.slots]). */
    val slots = mutableListOf<CardHitMap.Field>()

    /** Where the rows of the bottom line's editor are printed, by the part that prints them ([CardScene.rows]). */
    val rows = mutableMapOf<String, List<CardHitMap.Row>>()

    fun slot(key: String, element: CardElement, box: Rect, label: String = element.displayName) {
        slots += CardHitMap.Field(key, label, box.left, box.top, box.right, box.bottom)
    }

    // The layers each element's text goes on unless the card chooses, as [text] finds them.
    private val defaults = mutableMapOf<CardElement, MutableSet<String>>()

    fun layerDefaults(): Map<String, List<String>> = defaults.mapNotNull { (element, tags) ->
        val ordered = element.defaultTags.filter { it in tags }
        if (ordered == element.defaultTags) null else element.id to ordered
    }.toMap()

    fun add(
        element: CardElement,
        bounds: Rect?,
        key: String = element.id,
        label: String = element.displayName,
        tags: List<String> = card.tagsOf(element),
        draw: (Canvas) -> Unit,
    ) {
        val box = bounds?.intersect(full) ?: return
        if (box.isEmpty) return
        val recorder = PictureRecorder()
        draw(recorder.beginRecording(full))
        val picture = recorder.finishRecordingAsPicture()
        val composeBounds = androidx.compose.ui.geometry.Rect(box.left, box.top, box.right, box.bottom)
        parts += CardScene.Part.of(element, key, composeBounds, tags, picture, label)
    }

    /**
     * A text part, on the element's layers unless it's in black ink ([blackInk]): that needs no white under it, so
     * it goes on the rest alone, and its [symbols], which are coloured, get the white under them as a part of their
     * own. The card's own choice of the element's layers wins.
     */
    fun text(
        element: CardElement,
        bounds: Rect?,
        blackInk: Boolean,
        key: String = element.id,
        label: String = element.displayName,
        symbols: ((Canvas) -> Unit)? = null,
        draw: (Canvas) -> Unit,
    ) {
        val own = if (blackInk) element.defaultTags - LayerTags.WHITE else element.defaultTags
        defaults.getOrPut(element) { mutableSetOf() } += own
        if (own == element.defaultTags || element.id in card.layers) return add(element, bounds, key, label, draw = draw)
        add(element, bounds, key, label, own, draw)
        symbols?.let { add(element, bounds, key, "$label symbols", listOf(LayerTags.WHITE), draw = it) }
    }
}
