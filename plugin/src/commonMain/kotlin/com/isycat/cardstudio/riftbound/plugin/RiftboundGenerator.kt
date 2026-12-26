package com.isycat.cardstudio.riftbound.plugin

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import com.isycat.cardstudio.generator.GeneratorHost
import com.isycat.cardstudio.kit.editor.SessionGenerator
import com.isycat.cardstudio.kit.platform.pause
import com.isycat.cardstudio.kit.ui.WhenRIFTBOUND_FILESReady
import com.isycat.cardstudio.riftbound.editor.EditorActions
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.RIFTBOUND_FILES
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.render.frame.StyleLibrary
import com.isycat.cardstudio.riftbound.ui.CardEditorScreen
import com.isycat.cardstudio.riftbound.ui.RiftIcon

/** The card editor: a tab of cardSTUDIO's, on the desktop through [RiftboundPlugin] and in the web app. */
class RiftboundGenerator(newSession: (GeneratorHost) -> EditorSession = { EditorSession(it) }) :
    SessionGenerator<RbCard, EditorSession>(newSession, CardCodec::decode) {
    override val id = ID
    override val title = "Riftbound Card"
    override val cardFiles = EditorActions.CARDS

    @Composable
    override fun Icon() = Icon(RiftIcon, null)

    override val tabIcon get() = RiftIcon

    // The designs and fonts the editor starts with are the platform's to have ready first.
    @Composable
    override fun WhenReady(content: @Composable () -> Unit) = WhenRIFTBOUND_FILESReady("riftbound/", ::parse, content)

    private suspend fun parse() {
        pause()
        StyleLibrary.load(::pause)
        pause()
    }

    @Composable
    override fun Screen(session: EditorSession) = CardEditorScreen(session)

    companion object {
        const val ID = "com.isycat.cardstudio.riftbound"
    }
}
