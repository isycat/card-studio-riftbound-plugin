package com.isycat.cardstudio.riftbound.plugin

import com.isycat.cardstudio.cards.Card
import com.isycat.cardstudio.kit.editor.CardEditorType
import com.isycat.cardstudio.kit.editor.CardPrefs
import com.isycat.cardstudio.kit.editor.CardSession
import com.isycat.cardstudio.kit.editor.CardStart
import com.isycat.cardstudio.kit.io.settingsFolder
import com.isycat.cardstudio.kit.platform.pause
import com.isycat.cardstudio.kit.platform.singleThread
import com.isycat.cardstudio.riftbound.editor.ArtStore
import com.isycat.cardstudio.riftbound.editor.CardLayers
import com.isycat.cardstudio.riftbound.editor.SceneRenderer
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.RIFTBOUND_FILES
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.importers.CardImporters
import com.isycat.cardstudio.riftbound.render.Icons
import com.isycat.cardstudio.riftbound.render.TokenPictures
import com.isycat.cardstudio.riftbound.render.frame.StyleLibrary
import com.isycat.cardstudio.riftbound.ui.FieldIcons
import com.isycat.cardstudio.riftbound.ui.RiftIcon
import com.isycat.editormodule.extension.DocumentContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import toolkit.files.FileStore

/** Riftbound card files: `.rbcard`, and cards from the official card gallery as JSON. */
class RiftboundCards : CardEditorType<RbCard>() {
    override val id = ID
    override val name = "Riftbound card"
    override val icon = RiftIcon
    override val extensions = listOf(RbCard.EXTENSION)
    override val imports = listOf("json")
    override val importedName = "Riftbound card gallery cards"
    override val codec = CardCodec

    /** The thread every Riftbound card is laid out and drawn on. */
    internal val thread: CoroutineDispatcher by lazy { singleThread("riftbound-cards") }

    /**
     * The design pictures: the ones the plugin carries, any of which a file under the same path in the settings folder's
     * `plugins/<id>/assets` replaces.
     */
    internal val icons by lazy { Icons(listOfNotNull(settingsFolder?.resolve("plugins/$ID/assets"))) }
    internal val fieldIcons by lazy { FieldIcons(TokenPictures(icons)) }

    private var designs = false
    override val loaded: Boolean get() = designs && RIFTBOUND_FILES.here

    override suspend fun load() {
        RIFTBOUND_FILES.load()
        withContext(thread) { StyleLibrary.load(::pause) }
        designs = true
    }

    /** A new card: a blank Fury unit. */
    override fun starter(): RbCard = RbCard()

    override fun canImport(text: String): Boolean = CardImporters.canImport(text)

    override fun imported(text: String): CardStart<RbCard> = CardImporters.import(text).let { importedStart(it.card, it.images) }

    override fun session(context: DocumentContext, start: CardStart<RbCard>): CardSession<RbCard> =
        EditorSession(context, CardPrefs(context.preferences, "riftbound"), start, this)

    override suspend fun drawn(card: RbCard, name: String, files: FileStore): List<Card> {
        val art = coroutineScope { ArtStore(files, this).also { it.load(card) } }
        val scene = withContext(thread) { SceneRenderer(icons, art).build(card).scene }
        return listOf(CardLayers.printed(card, scene, name, thread))
    }

    companion object {
        const val ID = "com.isycat.cardstudio.riftbound"
    }
}
