package com.isycat.cardstudio.riftbound.plugin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.KeyEvent
import com.isycat.cardstudio.generator.GeneratorHost
import com.isycat.cardstudio.generator.GeneratorMenuItem
import com.isycat.cardstudio.kit.editor.CardEditorSession
import com.isycat.cardstudio.kit.editor.PluginPrefs
import com.isycat.cardstudio.kit.editor.SceneBuilder
import com.isycat.cardstudio.kit.io.localFile
import com.isycat.cardstudio.kit.ui.PartFields
import com.isycat.cardstudio.kit.ui.PreviewView
import com.isycat.cardstudio.kit.ui.SectionStates
import com.isycat.cardstudio.riftbound.editor.ArtStore
import com.isycat.cardstudio.riftbound.editor.BuiltScene
import com.isycat.cardstudio.riftbound.editor.CardEditor
import com.isycat.cardstudio.riftbound.editor.EditorActions
import com.isycat.cardstudio.riftbound.editor.SceneRenderer
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.render.TokenPictures
import com.isycat.cardstudio.riftbound.ui.FieldIcons
import com.isycat.cardstudio.riftbound.ui.Parts
import com.isycat.cardstudio.riftbound.ui.Sections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.isycat.cardstudio.riftbound.render.Icons as CardIcons

/**
 * Everything the card editor tab keeps while cardSTUDIO runs, for one [host]: the card and its history, its pictures,
 * the preview's view and the panels' state. It lives as long as the tab, so switching tabs loses nothing.
 */
class EditorSession(override val host: GeneratorHost, scope: CoroutineScope? = null) : CardEditorSession<RbCard> {
    val scope: CoroutineScope = scope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /**
     * The design pictures: the ones the plugin carries, any of which a file under the same path in the plugin folder's
     * `assets` replaces.
     */
    val icons = CardIcons(listOfNotNull(host.configDir?.let { localFile(it, "assets") }))
    val prefs = PluginPrefs.of(host, RiftboundGenerator.ID, "cardSTUDIO Riftbound plugin preferences")
    val art = ArtStore()
    val editor = CardEditor(prefs, art)
    val renderer = SceneRenderer(icons, art)
    val scenes = SceneBuilder<RbCard, BuiltScene>("riftbound-cards", renderer::prepare, renderer::build)
    override val actions = EditorActions(editor, scenes, host, this.scope)
    val fieldIcons = FieldIcons(TokenPictures(icons))
    val view = PreviewView()
    val sections = SectionStates(startCollapsed = setOf(Sections.MISC))
    val fields = PartFields(editor, Parts)

    /** True while the preview has keyboard focus, so Delete removes the picked picture rather than text. */
    var previewFocused by mutableStateOf(false)

    init {
        editor.newCard(actions.starter(), blank = true)
    }

    /** The card's file commands, for the shell's menu and the preview's file menu: the kit's. */
    override val menuItems: List<GeneratorMenuItem> get() = actions.menuItems()

    /** The tab's shortcuts, for keys no field took (the kit's). */
    override fun onKeyEvent(event: KeyEvent): Boolean = actions.onKey(event, view, previewFocused)
}
