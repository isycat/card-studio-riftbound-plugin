package com.isycat.cardstudio.riftbound.render

import com.isycat.cardstudio.kit.platform.ConcurrentMap
import com.isycat.cardstudio.kit.platform.getOrPut
import com.isycat.cardstudio.riftbound.render.frame.StyleLibrary
import com.isycat.cardstudio.riftbound.render.frame.TokenDrawing
import org.jetbrains.skia.Image

/** A symbol or keyword badge drawn on its own: [image], and whether it's one colour that takes the text's ([tinted]). */
class TokenPicture(val image: Image, val tinted: Boolean)

/**
 * Symbols and keyword badges drawn as a card's rules text prints them, each on its own and cropped close, for an
 * editor's text fields and symbol menu. Each is drawn once and kept.
 */
class TokenPictures(private val icons: Icons = Icons(), private val styles: StyleLibrary = StyleLibrary.bundled) {
    private class Kept(val picture: TokenPicture?)

    private val kept = ConcurrentMap<String, Kept>()

    /** [token] as written (`[fury]`, `[Shield 2]`) drawn [height] pixels tall; null when it's plain text. */
    fun of(token: String, height: Int = DEFAULT_HEIGHT): TokenPicture? = kept.getOrPut("$height:$token") {
        Kept(TokenDrawing.draw(token, height, icons, styles)?.let { (image, tinted) -> TokenPicture(image, tinted) })
    }.picture

    companion object {
        const val DEFAULT_HEIGHT = 48
    }
}
