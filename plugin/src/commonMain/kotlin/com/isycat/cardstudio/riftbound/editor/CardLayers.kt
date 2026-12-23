package com.isycat.cardstudio.riftbound.editor

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import com.isycat.cardstudio.generator.GeneratorCard
import com.isycat.cardstudio.generator.GeneratorLayer
import com.isycat.cardstudio.riftbound.model.CardElement
import com.isycat.cardstudio.riftbound.model.LayerTags
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.render.CardExport
import com.isycat.cardstudio.riftbound.render.CardScene
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ImageInfo

/** A card as cardSTUDIO takes it: one full-size image per layer tag its parts are printed on. */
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
     * [scene] (laid out from [card]) as a [GeneratorCard] called [name]: an image per tag at full print size, the
     * White layer as the solid white the ink prints. A battlefield, printed on its side, is turned upright so it takes a
     * card's slot on the sheet like any other card. Run it on the scene thread; [source] is shown as the layers' source.
     */
    fun generatorCard(card: RbCard, scene: CardScene, name: String, source: String?): GeneratorCard = GeneratorCard(
        name,
        tags(card).map { tag ->
            val image = CardExport.draw(scene, CardExport.HEIGHT, tag, asMask = tag == LayerTags.WHITE)
            GeneratorLayer(tag, if (image.width > image.height) upright(image) else image, source)
        },
    )

    /** [image] turned a quarter clockwise, so a card printed on its side stands upright: every pixel moved, none blended. */
    fun upright(image: ImageBitmap): ImageBitmap {
        val source = image.asSkiaBitmap()
        val width = source.width
        val height = source.height
        val info = source.imageInfo
        val pixels = checkNotNull(source.readPixels(info, width * BYTES, 0, 0)) { "The card's picture couldn't be read" }
        // The pixel at (x, y) goes to (height - 1 - y, x) of the turned picture, which is [height] pixels wide.
        val turned = ByteArray(pixels.size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val from = (y * width + x) * BYTES
                pixels.copyInto(turned, (x * height + (height - 1 - y)) * BYTES, from, from + BYTES)
            }
        }
        val bitmap = Bitmap()
        bitmap.allocPixels(ImageInfo(height, width, info.colorType, info.colorAlphaType, info.colorSpace))
        bitmap.installPixels(turned)
        return bitmap.asComposeImageBitmap()
    }

    private const val BYTES = 4

    private val BUILT_IN = listOf(LayerTags.WHITE, LayerTags.COLOR)
}
