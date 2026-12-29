package com.isycat.cardstudio.riftbound.module

import com.isycat.cardstudio.modules.entry.openModule
import com.isycat.cardstudio.riftbound.plugin.RiftboundModule

/** What a page runs as it loads the module's script. */
fun main() = openModule { RiftboundModule() }
