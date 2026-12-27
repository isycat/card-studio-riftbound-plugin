package com.isycat.cardstudio.riftbound.render

import androidx.compose.ui.graphics.asSkiaBitmap
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.CardCodec
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.importers.CardImporters
import com.isycat.cardstudio.riftbound.model.importers.OfficialGalleryImporter
import kotlinx.serialization.json.JsonObject
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.junit.jupiter.api.Tag
import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * Draws sample cards to PNGs in `riftbound.samplesOut`, for checking renders by eye and against scans. Skipped when
 * there's nothing to draw.
 *
 * Every card under `riftbound.samplesDir` is drawn: a `.rbcard` file, or a card from the official gallery (`.json`). A
 * picture beside it named `<name>-art.jpg` (or `.png`) stands in for a web picture the card names, and a scan beside it
 * (`<name>-scan.jpg` or `.png`) gets a side-by-side `<name>-compare.png` as well.
 *
 * With `riftbound.gallery` (the gallery page's data), `riftbound.scans` (a folder of its card pictures, named by code:
 * `RAD-038_167.png`) and `riftbound.codes` (`RAD-038,VEN-150`, or `all`), each of those cards is drawn from the
 * gallery's data, and set beside its scan twice: once on its own, and once drawn over the scan, which shows at a glance
 * where text or frame sit apart from the printed card's.
 */
@Tag("samples")
class SampleRenders {
    @BeforeTest
    fun graphics() = useComposeGraphics()

    private val renderer = CardRenderer()

    @Test
    fun renderSamples() {
        val out = System.getProperty("riftbound.samplesOut")?.let(::File) ?: return
        val dir = System.getProperty("riftbound.samplesDir")?.let(::File)?.takeIf { it.isDirectory } ?: return
        out.mkdirs()
        dir.walk().filter { it.isFile && (it.extension == RbCard.EXTENSION || it.extension == "json") }.sortedBy { it.path }.forEach { f ->
            val card = runCatching { cardOf(f) }.getOrElse {
                println("${f.name}: couldn't read it: ${it.message}")
                return@forEach
            }
            val image = draw(f.nameWithoutExtension, card, out)
            beside(f, "scan")?.let {
                compare(listOf(Image.makeFromEncoded(it.readBytes()), image), File(out, "${f.nameWithoutExtension}-compare.png"))
            }
        }
    }

    @Test
    fun renderGallery() {
        val out = System.getProperty("riftbound.samplesOut")?.let(::File) ?: return
        val gallery = System.getProperty("riftbound.gallery")?.let(::File)?.takeIf { it.isFile } ?: return
        val scans = System.getProperty("riftbound.scans")?.let(::File)
        val codes = System.getProperty("riftbound.codes")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: return
        File(out, "gallery").mkdirs()
        val cards = OfficialGalleryImporter.cards(gallery.readText())
        val wanted = if (codes == listOf("all")) {
            cards
        } else {
            codes.mapNotNull { code ->
                fun printed(data: JsonObject) = OfficialGalleryImporter.code(data)
                cards.firstOrNull { printed(it) == code || printed(it).startsWith("$code/") }
                    ?: cards.firstOrNull { printed(it).startsWith(code) }
            }
        }
        wanted.forEach { data ->
            val code = OfficialGalleryImporter.code(data)
            val name = code.replace('/', '_').replace('*', 's')
            val card = OfficialGalleryImporter.card(data, cards)
            File(out, "gallery/$name.rbcard").writeText(CardCodec.encode(card))
            val image = draw("gallery/$name", card, out)
            val scanFile = scans?.let { File(it, "$name.png") }?.takeIf { it.isFile } ?: return@forEach
            val scan = Image.makeFromEncoded(scanFile.readBytes())
            val over = card.copy(art = listOf(ArtLayer(SCAN)))
            val overImage = Image.makeFromBitmap(
                CardExport.draw(
                    renderer.scene(over, {
                        if (it ==
                            SCAN
                        ) {
                            scan
                        } else {
                            null
                        }
                    }, YEAR),
                    COMPARE_HEIGHT,
                ).asSkiaBitmap(),
            )
            compare(listOf(scan, image, overImage), File(out, "gallery/$name-compare.png"))
        }
    }

    private fun draw(name: String, card: RbCard, out: File): Image {
        val t0 = System.nanoTime()
        val scene = renderer.scene(card, { src ->
            CardCodec.fileFor(src, null)?.let { File(it.text) }?.takeIf { it.isFile }?.let { Image.makeFromEncoded(it.readBytes()) }
        }, YEAR)
        val t1 = System.nanoTime()
        val bitmap = CardExport.draw(scene, length = SAMPLE_HEIGHT)
        val t2 = System.nanoTime()
        File(out, "$name.png").writeBytes(CardExport.png(bitmap))
        println("$name: scene ${(t1 - t0) / MS} ms, draw ${(t2 - t1) / MS} ms, missing ${scene.missing}")
        return Image.makeFromBitmap(bitmap.asSkiaBitmap())
    }

    // The card in [f], its web artwork swapped for the picture saved beside it.
    private fun cardOf(f: File): RbCard {
        val card = if (f.extension == "json") CardImporters.import(f.readText()).card else CardCodec.decode(f.readText())
        val art = beside(f, "art") ?: return card
        return card.copy(art = card.art.map { if (CardCodec.isWeb(it.source)) it.copy(source = art.absolutePath) else it })
    }

    private fun beside(f: File, suffix: String): File? =
        listOf("jpg", "jpeg", "png").map { File(f.parentFile, "${f.nameWithoutExtension}-$suffix.$it") }.firstOrNull { it.isFile }

    // [images] side by side at the same height, left to right.
    private fun compare(images: List<Image>, to: File) {
        val h = COMPARE_HEIGHT.toFloat()
        val widths = images.map { it.width * h / it.height }
        val surface = Surface.makeRasterN32Premul((widths.sum() + GAP * (images.size - 1)).toInt(), COMPARE_HEIGHT)
        surface.canvas.clear(BACKDROP)
        var x = 0f
        images.forEachIndexed { i, image ->
            surface.canvas.drawImageRect(
                image,
                Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                Rect.makeXYWH(x, 0f, widths[i], h),
                SAMPLING,
                null,
                true,
            )
            x += widths[i] + GAP
        }
        surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)?.bytes?.let(to::writeBytes)
    }

    private companion object {
        const val YEAR = 2026
        const val SCAN = "scan"
        const val SAMPLE_HEIGHT = 2080
        const val COMPARE_HEIGHT = 1040
        const val GAP = 16f
        const val BACKDROP = 0xFF202020.toInt()
        const val MS = 1_000_000
        val SAMPLING = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)
    }
}
