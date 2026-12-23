package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.kit.editor.PictureStore
import com.isycat.cardstudio.kit.io.path
import com.isycat.cardstudio.kit.io.readBytes
import com.isycat.cardstudio.kit.platform.ConcurrentMap
import com.isycat.cardstudio.kit.platform.getOrPut
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.render.ImageSource
import org.jetbrains.skia.Image as SkiaImage

/**
 * Every picture a card draws, by its [com.isycat.cardstudio.riftbound.model.ArtLayer.source], as the renderer asks for
 * them ([ImageSource]): the kit's store of files, web addresses and pictures only in memory until the card is saved.
 *
 * A file is read once and kept: it's only read again when asked ([reload]), so a file changing on its own never changes
 * the card.
 */
class ArtStore :
    PictureStore<RbCard>(CardCodec, USER_AGENT),
    ImageSource {
    private val files = ConcurrentMap<String, Decoded>()

    /** A decoded file, or null when it couldn't be read, kept either way so it's read once. */
    private class Decoded(val image: SkiaImage?)

    override fun image(src: String): SkiaImage? = picture(src)

    override fun stored(src: String): SkiaImage? {
        val file = paths.fileFor(src, cardDir) ?: return null
        return files.getOrPut(file.path) { Decoded(runCatching { SkiaImage.makeFromEncoded(file.readBytes()) }.getOrNull()) }.image
    }

    override fun forgetStored(source: String) {
        paths.fileFor(source, cardDir)?.let { files.remove(it.path) }
    }

    override fun sources(card: RbCard): List<String> = card.art.map { it.source }

    override fun without(card: RbCard, sources: Set<String>): RbCard = card.copy(art = card.art.filterNot { it.source in sources })

    override fun rename(card: RbCard, renames: Map<String, String>): RbCard =
        card.copy(art = card.art.map { layer -> renames[layer.source]?.let { layer.copy(source = it) } ?: layer })

    private companion object {
        const val USER_AGENT = "cardSTUDIO-riftbound-plugin"
    }
}
