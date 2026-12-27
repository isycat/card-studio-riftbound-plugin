package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.kit.editor.PictureStore
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.render.ImageSource
import kotlinx.coroutines.CoroutineScope
import toolkit.files.FileStore
import org.jetbrains.skia.Image as SkiaImage

/** The pictures a card's artwork names, as the renderer asks for them ([ImageSource]). */
class ArtStore(files: FileStore, scope: CoroutineScope) :
    PictureStore<RbCard>(CardCodec, files, scope),
    ImageSource {
    override fun image(src: String): SkiaImage? = picture(src)

    override fun sources(card: RbCard): List<String> = card.art.map { it.source }

    override fun rename(card: RbCard, renames: Map<String, String>): RbCard =
        card.copy(art = card.art.map { layer -> renames[layer.source]?.let { layer.copy(source = it) } ?: layer })
}
