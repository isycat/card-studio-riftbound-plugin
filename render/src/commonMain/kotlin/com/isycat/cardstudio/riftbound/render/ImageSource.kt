package com.isycat.cardstudio.riftbound.render

import org.jetbrains.skia.Image

/**
 * Where a card's own pictures come from, by their source as the card stores it (a file path, a web address, or a
 * name for a picture so far only in memory). Null when there's no such picture (yet): the card is drawn without it.
 */
fun interface ImageSource {
    fun image(src: String): Image?
}
