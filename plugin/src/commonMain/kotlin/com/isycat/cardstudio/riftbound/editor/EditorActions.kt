package com.isycat.cardstudio.riftbound.editor

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import com.isycat.cardstudio.generator.GeneratorCard
import com.isycat.cardstudio.generator.GeneratorHost
import com.isycat.cardstudio.kit.editor.CardActions
import com.isycat.cardstudio.kit.editor.ExportedCard
import com.isycat.cardstudio.kit.editor.LayeredPicture
import com.isycat.cardstudio.kit.editor.SceneBuilder
import com.isycat.cardstudio.kit.io.LocalFile
import com.isycat.cardstudio.kit.io.hasWholePath
import com.isycat.cardstudio.kit.io.name
import com.isycat.cardstudio.kit.io.parentFile
import com.isycat.cardstudio.kit.io.path
import com.isycat.cardstudio.kit.io.writeBytes
import com.isycat.cardstudio.kit.platform.FileDialogs
import com.isycat.cardstudio.kit.platform.LayeredPart
import com.isycat.cardstudio.kit.platform.ioDispatcher
import com.isycat.cardstudio.kit.platform.openExported
import com.isycat.cardstudio.kit.platform.writeLayered
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.Markup
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.importers.CardImporters
import com.isycat.cardstudio.riftbound.plugin.RiftboundGenerator
import com.isycat.cardstudio.riftbound.render.CardExport
import com.isycat.cardstudio.riftbound.render.CardScene
import com.isycat.compose.ui.FileTypeFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the editor's menu items, buttons and shortcuts do: the kit's new, open, save, import, paste and drop for
 * `.rbcard` files and cards from the official card gallery, and what's Riftbound's own: the artwork list, exports, and
 * sending the card to cardSTUDIO.
 */
@Suppress("TooManyFunctions") // One entry point per menu item, button and shortcut.
class EditorActions(
    val editor: CardEditor,
    private val scenes: SceneBuilder<RbCard, BuiltScene>,
    host: GeneratorHost,
    scope: CoroutineScope,
) : CardActions<RbCard>(editor, host, scope) {
    override val cardFiles = CARDS
    override val importedFiles = WEB_CARDS

    /** A new card: a blank Fury unit. */
    override fun starter(): RbCard = RbCard()

    override val generatorId = RiftboundGenerator.ID

    override fun canImport(text: String): Boolean = CardImporters.canImport(text)

    override fun importText(text: String, fileName: String?) {
        runCatching { CardImporters.import(text) }
            .onSuccess { imported ->
                editor.openImported(imported.card, imported.images)
                host.showStatus("Imported from ${imported.siteName}")
            }.onFailure { report(fileName?.let { "Couldn't import $it" } ?: "Couldn't import the card", it) }
    }

    override fun suggestedName(): String = nameFor(editor.card)

    /** A file name from [card]'s name: its words, no symbols, no characters files can't have. */
    private fun nameFor(card: RbCard?): String = fileNameFor(Markup.plainText(card?.name.orEmpty()))

    // Pictures and exports.

    override val pictureLayers = ArtLayers

    override fun exported(): ExportedCard? = editor.card?.let(::Exported)

    override fun sheetCardsOf(card: RbCard): List<ExportedCard> = listOf(Exported(card))

    /** [card] as the exports draw it. */
    private inner class Exported(private val card: RbCard) : ExportedCard {
        override suspend fun png(): ByteArray = scenes.withScene(card) { CardExport.png(CardExport.draw(it.scene)) }

        override suspend fun layers(): LayeredPicture = scenes.withScene(card) { layersOf(it.scene) }

        override suspend fun sheetCard(source: String?): GeneratorCard =
            scenes.withScene(card) { CardLayers.generatorCard(card, it.scene, nameFor(card), source) }
    }

    // The card's parts as named layers, bottom first, on the scene thread.
    private fun layersOf(scene: CardScene): LayeredPicture {
        val (width, height) = CardExport.sizeOf(scene)
        val parts = CardExport.parts(scene)
        // Each layer named as the preview names its part (Frame, Picture 1, Name), as the other card plugins do, and a
        // part printed in white ink only says so.
        return LayeredPicture(
            width,
            height,
            parts.map {
                val name = if (it.part.whiteOnly) "${it.part.label} (white ink)" else it.part.label
                LayeredPart(name, it.width, it.height, it.rgba, it.left, it.top)
            },
        )
    }

    companion object {
        val CARDS = FileTypeFilter("Riftbound cards", RbCard.EXTENSION)
        val WEB_CARDS = FileTypeFilter("Riftbound card gallery cards", "json")
    }
}
