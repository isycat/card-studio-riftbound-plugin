package com.isycat.cardstudio.riftbound.editor

import com.isycat.cardstudio.kit.editor.CardDocument
import com.isycat.cardstudio.kit.editor.PluginPrefs
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.RbCard

/**
 * The card being edited, with its file, undo and redo, which part is picked, and its pictures ([art]): the kit's open
 * card, read and written as `.rbcard` files.
 */
class CardEditor(prefs: PluginPrefs, val art: ArtStore) : CardDocument<RbCard>(prefs, art, CardCodec) {
    override fun stepName(key: Any?): String = StepNames.of(key) ?: super.stepName(key)
}
