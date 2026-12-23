package com.isycat.cardstudio.riftbound.render.frame

import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TexturesTest {
    // The three kinds of texture, each a hair off [size] so it's in no other test's cache.
    private fun textures(size: Double): List<Image> = listOf(
        Textures.textBox("#fff", "#e3d3bd", 300 + size, 200.0, scale = 2f),
        Textures.energy("#cfcfcf", radius = 30 + size, scale = 2f),
        Textures.bar(
            Textures.Bar("regular", "#d92027", "#7f1d14", null, null, null, null, null, null, null, null, null, 400 + size, 60.0),
            2f,
        ),
    )

    @Test
    fun `textures made in pieces have the same pixels as made whole`() {
        var pauses = 0
        val inPieces = runBlocking { Textures.inPieces({ pauses++ }) { textures(HAIR) } }
        assertTrue(pauses > inPieces.size * 2, "$pauses pauses")
        // Made whole from the same numbers: the cache keeps them by their key, so it's emptied by filling it.
        repeat(CACHED) { Textures.energy("#000", radius = 1 + it * HAIR, scale = 1f) }
        val whole = textures(HAIR)
        whole.zip(inPieces).forEach { (a, b) ->
            assertTrue(a !== b, "made again")
            assertContentEquals(pixels(a), pixels(b))
        }
    }

    @Test
    fun `nothing is drawn twice when every texture is made`() {
        val made = textures(HAIR * 3)
        var draws = 0
        val again = runBlocking {
            Textures.inPieces({ error("nothing to make") }) {
                draws++
                textures(HAIR * 3)
            }
        }
        assertEquals(1, draws)
        made.zip(again).forEach { (a, b) -> assertSame(a, b) }
    }

    private fun pixels(image: Image): ByteArray = checkNotNull(Bitmap.makeFromImage(image).readPixels())

    private companion object {
        const val HAIR = 0.001
        const val CACHED = 64
    }
}
