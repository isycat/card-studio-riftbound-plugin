package com.isycat.cardstudio.riftbound.plugin

import com.isycat.cardstudio.kit.desktop.GeneratorMicroApp
import com.isycat.cardstudio.plugin.MicroApp
import com.isycat.cardstudio.plugin.Plugin

/** The Riftbound plugin, named in `META-INF/services/com.isycat.cardstudio.plugin.Plugin`: one tab, the card editor. */
class RiftboundPlugin : Plugin {
    override val name = "Riftbound cards"
    override val version = VERSION
    override val microApps: List<MicroApp> = listOf(GeneratorMicroApp(RiftboundGenerator()))

    companion object {
        const val VERSION = "0.1"
    }
}
