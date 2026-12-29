package com.isycat.cardstudio.riftbound.render

import androidx.compose.ui.geometry.Size
import com.isycat.cardstudio.kit.pictures.drawPart
import com.isycat.cardstudio.kit.pictures.pictureName
import com.isycat.cardstudio.kit.platform.currentYear
import com.isycat.cardstudio.kit.platform.inOneGo
import com.isycat.cardstudio.kit.platform.toRadians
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
import com.isycat.cardstudio.riftbound.render.frame.Layout
import com.isycat.cardstudio.riftbound.render.frame.Layout.Companion.parseColor
import com.isycat.cardstudio.riftbound.render.frame.LayoutContext
import com.isycat.cardstudio.riftbound.render.frame.SceneParts
import com.isycat.cardstudio.riftbound.render.frame.StyleLibrary
import com.isycat.cardstudio.riftbound.render.frame.Textures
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
import org.jetbrains.skia.PathBuilder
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

/**
 * Lays a card out on its frame and records each element as a part of a [CardScene]: the artwork, the backdrop and name
 * bar, the frame, the type line, the name, the costs and might, the rules and flavour text and the bottom line, each
 * placed and drawn as the design for its type, domains and rarity says ([StyleLibrary]).
 */
class CardRenderer(
    private val icons: Icons = Icons(),
    private val styles: StyleLibrary = StyleLibrary.bundled,
    /** How many pixels the speckled textures have per card unit: enough for a full-size print. */
    private val textureScale: Float = DEFAULT_TEXTURE_SCALE,
) {
    private val context = LayoutContext(icons, styles, textureScale, styles.domainColors, ::art)

    /** The rarity whose frame [card] is drawn with because its own has none, or null when it has its own. */
    fun borrowed(card: RbCard): String? = styles.borrowed(card)

    /** [card] laid out, with its pictures from [images] and the copyright's year [year]. */
    fun scene(card: RbCard, images: ImageSource, year: Int = currentYear()): CardScene =
        inOneGo { pause -> laidOut(card, images, year, pause) }

    private suspend fun laidOut(card: RbCard, images: ImageSource, year: Int, pause: suspend () -> Unit): CardScene {
        val landscape = card.design.type == CardType.BATTLEFIELD
        val w = if (landscape) LONG else SHORT
        val h = if (landscape) SHORT else LONG
        val style = styles.forCard(card)
        val scene = SceneParts(card, w, h)
        val background = card.misc.background?.let(::parseColor) ?: Color.WHITE
        scene.add(CardElement.BACKGROUND, scene.full) { it.drawRect(scene.full, Paint().apply { color = background }) }
        art(scene, images, ArtPlacement.BEHIND_FRAME)
        if (style != null) Layout(scene, style, images, year, context).draw(pause) else scene.missing += "design"
        art(scene, images, ArtPlacement.ABOVE_TEXT)
        val corners = RRect.makeXYWH(0f, 0f, w, h, CORNER)
        val clip = if (card.misc.squareCorners) null else PathBuilder().addRRect(corners, PathDirection.CLOCKWISE, 0).detach()
        return CardScene(Size(w, h), scene.parts, clip, scene.missing.distinct(), scene.layerDefaults(), scene.slots, scene.rows)
    }

    /** [scene], a piece at a time with a [pause] after each, the frame's textures too ([Textures.inPieces]). */
    suspend fun sceneInPieces(card: RbCard, images: ImageSource, pause: suspend () -> Unit): CardScene =
        Textures.inPieces(pause) { between -> laidOut(card, images, currentYear(), between) }

    /**
     * What [card]'s design prints, by the names [Prints] gives them, so an editor offers only the fields that show:
     * a spell has no might, a battlefield no cost.
     */
    fun prints(card: RbCard): Set<String> {
        val style = styles.forCard(card) ?: return emptySet()
        return Prints.BY_STYLE.filter { (_, keys) -> keys.any(style::has) }.keys
    }

    private fun art(scene: SceneParts, images: ImageSource, placement: ArtPlacement) = scene.card.art.forEachIndexed { i, a ->
        if (a.placement != placement || a.hidden) return@forEachIndexed
        val image = images.image(a.source) ?: return@forEachIndexed
        val placed = ArtPlacer(a, image.width.toFloat(), image.height.toFloat(), scene.w, scene.h)
        val tags = a.layers ?: scene.card.tagsOf(CardElement.ART)
        val bounds = placed.bounds.intersect(scene.full) ?: return@forEachIndexed
        scene.add(CardElement.ART, bounds, key = "art:$i", label = pictureName(i, scene.card.art.size), tags = tags) { c ->
            placed.draw(c, image)
        }
    }

    companion object {
        /** The card's short and long sides, in card units: the designs' own size. */
        const val SHORT = 745f
        const val LONG = 1040f

        /**
         * How round the card's corners are, in card units: 3 mm on a card 63 mm across, as printed cards are cut (measured
         * on the official gallery's scans, every frame and set alike).
         */
        const val CORNER = 35.5f
        const val DEFAULT_TEXTURE_SCALE = 4f
    }
}

/**
 * A turn of [deg] degrees (clockwise), as `Matrix33.makeRotate` makes it. skiko 0.150.2's makeRotate converts degrees to
 * radians the wrong way round (by 180/π, not π/180), so it turns by the wrong angle.
 */
internal fun turnOf(deg: Float): Matrix33 {
    val rad = toRadians(deg.toDouble())
    // makeRotate's own snapping: a sine or cosine this close to 0 is 0, so a quarter turn is exact.
    val s = sin(rad).takeIf { abs(it) > ROTATION_SNAP } ?: 0.0
    val c = cos(rad).takeIf { abs(it) > ROTATION_SNAP } ?: 0.0
    return Matrix33(c.toFloat(), (-s).toFloat(), 0f, s.toFloat(), c.toFloat(), 0f, 0f, 0f, 1f)
}

private const val ROTATION_SNAP = 1.0 / 4096

/**
 * Where a picture sits on the card: centred on the card, scaled to cover it ([ArtLayer.scale] times that), moved by
 * [ArtLayer.x] and [ArtLayer.y] (fractions of the card's size), turned and mirrored.
 */
class ArtPlacer(
    private val art: ArtLayer,
    private val width: Float,
    private val height: Float,
    private val cardW: Float,
    private val cardH: Float,
) {
    private val cover = max(cardW / width, cardH / height) * art.scale.toFloat()
    private val cx = cardW / 2 + art.x.toFloat() * cardW
    private val cy = cardH / 2 + art.y.toFloat() * cardH

    private val matrix: Matrix33
        get() =
            Matrix33.makeTranslate(cx, cy)
                .makeConcat(turnOf(art.rotation.toFloat()))
                .makeConcat(Matrix33.makeScale(cover * if (art.mirrored) -1f else 1f, cover))

    /** The box the picture covers, turned and all. */
    val bounds: Rect
        get() {
            val corners = floatArrayOf(-width / 2, -height / 2, width / 2, -height / 2, width / 2, height / 2, -width / 2, height / 2)
            val m = matrix.mat
            val xs = (0 until 4).map { i -> m[0] * corners[2 * i] + m[1] * corners[2 * i + 1] + m[2] }
            val ys = (0 until 4).map { i -> m[3] * corners[2 * i] + m[4] * corners[2 * i + 1] + m[5] }
            return Rect(xs.min(), ys.min(), xs.max(), ys.max())
        }

    fun draw(c: Canvas, image: org.jetbrains.skia.Image) {
        val n = c.save()
        c.concat(matrix)
        val paint =
            Paint().apply {
                alpha = (art.opacity.coerceIn(0.0, 1.0) * 255).toInt()
                colorFilter = Filters.of(art)
                if (art.blur >
                    0
                ) {
                    imageFilter = ImageFilter.makeBlur((art.blur / cover).toFloat(), (art.blur / cover).toFloat(), FilterTileMode.DECAL)
                }
            }
        c.drawPart(
            image,
            Rect.makeWH(width, height),
            Rect.makeXYWH(-width / 2, -height / 2, width, height),
            org.jetbrains.skia.FilterMipmap(org.jetbrains.skia.FilterMode.LINEAR, org.jetbrains.skia.MipmapMode.LINEAR),
            paint,
        )
        c.restoreToCount(n)
    }
}

/** The parts a design may print, as [CardRenderer.prints] names them. */
object Prints {
    const val ENERGY = "energy"
    const val POWER = "power"
    const val MIGHT = "might"
    const val SUBTITLE = "subtitle"
    const val TAGS = "tags"
    const val RULES = "rules"
    const val EQUIPMENT = "equipment"
    const val FLAVOR = "flavor"
    const val TRASH = "trash"
    const val FLAIR = "flair"
    const val BACKDROP = "backdrop"

    /** Each part, by the design data's names for it. */
    internal val BY_STYLE: Map<String, List<String>> =
        linkedMapOf(
            ENERGY to listOf("energy"),
            POWER to listOf("power"),
            MIGHT to listOf("might", "might2"),
            SUBTITLE to listOf("subname"),
            TAGS to listOf("tags"),
            RULES to listOf("description"),
            EQUIPMENT to listOf("description2"),
            FLAVOR to listOf("flavorText"),
            TRASH to listOf("trashIndicator"),
            FLAIR to listOf("rarityIconFlair"),
            BACKDROP to listOf("backdrop"),
        )
}
