package com.isycat.cardstudio.riftbound.render

import androidx.compose.ui.ImageComposeScene

/**
 * For a test that makes pictures or paths with no window or scene: Compose has none before its first scene is made, which
 * in the app is the window.
 */
internal fun useComposeGraphics() = ImageComposeScene(1, 1).close()
