package com.isycat.cardstudio.riftbound.render

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.RbCard
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The native program draws a card to the same pixels as the JVM, where the plugins ran at first. Only checked on Linux:
 * other systems draw letters' edges their own way.
 */
class CardPixelsTest {
    @Test
    fun `cards are drawn to the same pixels as ever`() {
        if (!runsOnLinux) return
        useComposeGraphics()
        assertEquals(PIXELS, CARDS.mapValues { (_, card) -> hash(CardExport.draw(sceneOf(CardCodec.decode(card)), LONG_SIDE)) })
    }

    private fun sceneOf(card: RbCard): CardScene =
        CardRenderer().scene(card, { if (it == "art.png") picture else null }, YEAR)

    /** A picture with every colour and a soft edge, so the artwork's placing, colour and blur settings all show. */
    private val picture: Image = run {
        val pixels = ByteArray(SIDE * SIDE * BYTES)
        for (y in 0 until SIDE) {
            for (x in 0 until SIDE) {
                val at = (y * SIDE + x) * BYTES
                pixels[at] = x.toByte()
                pixels[at + 1] = y.toByte()
                pixels[at + 2] = (x xor y).toByte()
                pixels[at + 3] = minOf(x * 4, 255).toByte()
            }
        }
        Image.makeRaster(ImageInfo(SIDE, SIDE, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL), pixels, SIDE * BYTES)
    }

    // FNV-1a over the picture's pixels, as eight hex digits a card.
    private fun hash(image: ImageBitmap): String {
        val info = ImageInfo(image.width, image.height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        val pixels = checkNotNull(image.asSkiaBitmap().readPixels(info, image.width * BYTES, 0, 0))
        val hash = pixels.fold(FNV_OFFSET) { hash, byte -> (hash xor byte.toUByte().toUInt()) * FNV_PRIME }
        return hash.toString(HEX).padStart(HEX_DIGITS, '0')
    }

    private companion object {
        const val LONG_SIDE = 1400
        const val SIDE = 256
        const val BYTES = 4
        const val FNV_OFFSET = 2166136261u
        const val FNV_PRIME = 16777619u
        const val HEX = 16
        const val HEX_DIGITS = 8
        const val YEAR = 2026

        /** Each card's pixels, by [hash]. */
        val PIXELS = mapOf(
            "champion unit" to "5684fe9a",
            "signature gear" to "a0cb3435",
        )

        val CARDS = mapOf(
            "champion unit" to """
                version: 1
                design:
                  type: unit
                  domains:
                  - chaos
                  champion: true
                name: Tess
                subtitle: Tester
                energy: "5"
                power: 1
                might: "5"
                tags:
                - Testing
                rules: |-
                  When another friendly unit becomes exhausted, give me +1 [might] this turn.
                  Exhaust a friendly unit: Ready a unit. Use this ability only once each turn.
                flavor: She tests every card twice.
                info:
                  set: TST
                  number: 114a/167
                  rarity: showcase
                  artist: A Tester
                art:
                - source: art.png
                  x: 0.1
                  y: -0.05
                  scale: 0.8
                  rotation: 12.0
                """.trimIndent(),
            "signature gear" to """
                version: 1
                design:
                  type: gear
                  domains:
                  - calm
                  - chaos
                  signature: true
                  equipment: true
                name: Blade of Tests
                subtitle: Tess
                energy: "3"
                power: 1
                might: "3"
                rules: "[Equip] — [any] or exhaust a friendly unit (Pay the\ncost: Attach this to a unit you control.)"
                equipment: "[Ganking] (I can move from battlefield\nto battlefield.)"
                info:
                  set: TST
                  number: 150/167
                  rarity: epic
                  artist: A Tester
                  copyright: • ©[year]RGI
                misc:
                  equipmentSizeOffset: -3.0
                art:
                - source: art.png
                  hue: 40.0
                  saturation: 1.4
                  blur: 6.0
                """.trimIndent(),
        )
    }
}
