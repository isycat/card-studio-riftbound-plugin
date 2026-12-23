package com.isycat.cardstudio.riftbound.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.isycat.cardstudio.kit.print.PrintSize
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.ImageInfo
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import org.jetbrains.skia.Image as SkiaImage

/**
 * Cards drawn to pictures for export: the whole card, or one layer of it, at a given size. Sizes are the card's long
 * side, so a battlefield, printed on its side, comes out as big as the other cards and prints at the same size. The
 * short side is 63/88 of it, a real card's shape, so at [HEIGHT] a card prints 63 × 88 mm on cardSTUDIO's sheet; the
 * card's design is a hair off that shape, so it's drawn a fraction of a percent wider or taller to fill it.
 */
object CardExport {
    /** cardSTUDIO's full-resolution card length, in pixels: a card's height, a battlefield's width; 88 mm on its sheet. */
    val HEIGHT: Int = PrintSize.CARD_HEIGHT_PX

    /**
     * [scene] drawn with its long side [length] pixels, transparent where nothing is drawn. [tag] draws one layer's parts;
     * [asMask] draws them solid white, as the white-ink layer prints.
     */
    fun draw(scene: CardScene, length: Int = HEIGHT, tag: String? = null, asMask: Boolean = false): ImageBitmap {
        val (width, height) = sizeOf(scene, length)
        val scale = scaleOf(scene, length)
        val image = ImageBitmap(width, height)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(width.toFloat(), height.toFloat())) {
            scale(scale.x, scale.y, pivot = androidx.compose.ui.geometry.Offset.Zero) { scene.draw(this, tag, asMask) }
        }
        return image
    }

    /** The size [scene] is drawn at with its long side [length] pixels: its width, then its height. */
    fun sizeOf(scene: CardScene, length: Int = HEIGHT): Pair<Int, Int> {
        val short = (length * PrintSize.CARD_WIDTH_MM / PrintSize.CARD_HEIGHT_MM).roundToInt()
        return if (scene.size.width > scene.size.height) length to short else short to length
    }

    /** Export pixels per card unit, drawn at [HEIGHT], for a card [size] units: along its long side. */
    fun scale(size: Size): Float = HEIGHT / max(size.width, size.height)

    // Pixels per card unit across and down, with the long side [length] pixels.
    private fun scaleOf(scene: CardScene, length: Int): Offset {
        val (width, height) = sizeOf(scene, length)
        return Offset(width / scene.size.width, height / scene.size.height)
    }

    /**
     * Each part of [scene] drawn on its own with the card's long side [length] pixels, cropped to the pixels it covers,
     * bottom part first: the layers of a layered file. Parts that cover nothing are left out. Stacked, they come out as
     * the flat card at its rounded corners too ([LayerCorners]).
     */
    fun parts(scene: CardScene, length: Int = HEIGHT): List<PartPicture> {
        val scale = scaleOf(scene, length)
        val (width, height) = sizeOf(scene, length)
        val pictures = drawnParts(scene, scale, width, height)
        if (scene.clip != null) LayerCorners.cut(pictures, cornerBoxes(scene, scale, width, height))
        return pictures
    }

    // The card's coverage at its four corners as [CardScene.drawShape] cuts it, drawn as the parts are.
    private fun cornerBoxes(scene: CardScene, scale: Offset, width: Int, height: Int): List<LayerCorners.Box> {
        val size = minOf(ceil(CardRenderer.CORNER * max(scale.x, scale.y)).toInt() + CORNER_MARGIN, width, height)
        return listOf(0 to 0, width - size to 0, width - size to height - size, 0 to height - size).map { (left, top) ->
            val image = ImageBitmap(size, size)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(size.toFloat(), size.toFloat())) {
                translate(-left.toFloat(), -top.toFloat()) {
                    scale(scale.x, scale.y, pivot = androidx.compose.ui.geometry.Offset.Zero) { scene.drawShape(this) }
                }
            }
            val straight = ImageInfo(size, size, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
            val rgba = checkNotNull(image.asSkiaBitmap().readPixels(straight, size * RGBA, 0, 0)) { "The card's shape couldn't be read" }
            LayerCorners.Box(left, top, size, IntArray(size * size) { rgba[it * RGBA + ALPHA].toInt() and BYTE })
        }
    }

    // Each part drawn on its own, its corners not cut, cropped to the pixels it covers.
    private fun drawnParts(scene: CardScene, scale: Offset, width: Int, height: Int): List<PartPicture> = scene.parts.mapNotNull { part ->
        val left = floor(part.bounds.left * scale.x).toInt().coerceIn(0, width)
        val top = floor(part.bounds.top * scale.y).toInt().coerceIn(0, height)
        val right = ceil(part.bounds.right * scale.x).toInt().coerceIn(0, width)
        val bottom = ceil(part.bounds.bottom * scale.y).toInt().coerceIn(0, height)
        if (right <= left || bottom <= top) return@mapNotNull null
        val w = right - left
        val h = bottom - top
        val image = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat())) {
            translate(-left.toFloat(), -top.toFloat()) {
                scale(scale.x, scale.y, pivot = androidx.compose.ui.geometry.Offset.Zero) { scene.drawPart(this, part) }
            }
        }
        val straight = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        val rgba = checkNotNull(image.asSkiaBitmap().readPixels(straight, w * RGBA, 0, 0)) { "The picture couldn't be read" }
        PartPicture(part, left, top, w, h, rgba)
    }

    private const val RGBA = 4
    private const val ALPHA = 3
    private const val BYTE = 0xFF

    // How far past the curve the corner boxes reach, in pixels, for its soft edge.
    private const val CORNER_MARGIN = 2

    /** [image] as PNG bytes. */
    fun png(image: ImageBitmap): ByteArray {
        val encoded = SkiaImage.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)
        return checkNotNull(encoded) { "The picture couldn't be encoded" }.bytes
    }
}

/**
 * One part of a card drawn on its own: [width] x [height] pixels of straight (not premultiplied) RGBA, rows top to
 * bottom, its top left corner at ([left], [top]) on the card.
 */
class PartPicture(val part: CardScene.Part, val left: Int, val top: Int, val width: Int, val height: Int, val rgba: ByteArray)
