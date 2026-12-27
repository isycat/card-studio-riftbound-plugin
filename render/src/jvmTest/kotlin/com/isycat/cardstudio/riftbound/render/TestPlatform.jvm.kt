package com.isycat.cardstudio.riftbound.render

import androidx.compose.ui.ImageComposeScene

internal actual fun useComposeGraphics() = ImageComposeScene(1, 1).close()

internal actual val runsOnLinux: Boolean = System.getProperty("os.name") == "Linux"
