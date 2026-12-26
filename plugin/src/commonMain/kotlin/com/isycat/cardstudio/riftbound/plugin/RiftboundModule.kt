package com.isycat.cardstudio.riftbound.plugin

import com.isycat.editormodule.extension.EditorExtension
import com.isycat.editormodule.extension.EditorExtensionHost
import com.isycat.editormodule.extension.EditorModuleApi

/** Riftbound's card maker, for a program to add to its modules: it opens `.rbcard` files ([cards]) in tabs. */
class RiftboundModule : EditorExtension {
    /** The card files, for the program to print as well. */
    val cards = RiftboundCards()

    override val id = RiftboundCards.ID
    override val name = "Riftbound cards"
    override val apiVersion = EditorModuleApi.VERSION

    override fun install(host: EditorExtensionHost) = host.files(cards)
}
