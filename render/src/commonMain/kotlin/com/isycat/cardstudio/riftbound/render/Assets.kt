package com.isycat.cardstudio.riftbound.render

import com.isycat.cardstudio.kit.io.BundledFiles
import com.isycat.cardstudio.kit.io.LocalFile
import com.isycat.cardstudio.kit.io.canonicalPath
import com.isycat.cardstudio.kit.io.isFile
import com.isycat.cardstudio.kit.io.localFile
import com.isycat.cardstudio.kit.io.readBytes
import com.isycat.cardstudio.kit.platform.ConcurrentMap
import com.isycat.cardstudio.kit.platform.getOrPut
import com.isycat.cardstudio.kit.platform.locked
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Data
import org.jetbrains.skia.svg.SVGDOM
import org.jetbrains.skia.svg.SVGLength
import org.jetbrains.skia.Image as SkiaImage

/**
 * The pictures the designs are drawn with, bundled under `riftbound/`: the frames (SVG, coloured per card), the
 * rarity gems, the rainbow rune, the artist's brush and the trash markers. A folder put first ([roots]) can replace
 * any of them with a file under the same path.
 */
class Icons(private val roots: List<LocalFile> = emptyList()) {
    private class Loaded<T>(val value: T?)

    private val images = ConcurrentMap<String, Loaded<SkiaImage>>()
    private val texts = ConcurrentMap<String, Loaded<String>>()
    private val frames = ConcurrentMap<String, Loaded<Svg>>()

    /** The bundled file at [path] (under `riftbound/`), or a replacement from a root folder. */
    fun read(path: String): ByteArray? {
        val clean = path.removePrefix("/")
        roots.forEach { dir ->
            val inside = canonicalPath(dir) ?: return@forEach
            localFile(dir, clean)?.takeIf { it.isFile && canonicalPath(it)?.startsWith(inside) == true }?.let { return it.readBytes() }
        }
        return BundledFiles.read("riftbound/$clean")
    }

    fun image(path: String): SkiaImage? = images.getOrPut(path) {
        Loaded(read(path)?.let { runCatching { SkiaImage.makeFromEncoded(it) }.getOrNull() })
    }.value

    private fun text(path: String): String? = texts.getOrPut(path) { Loaded(read(path)?.decodeToString()) }.value

    val anyRune: SkiaImage? get() = image("icons/any-rune.png")
    val brush: SkiaImage? get() = image("icons/brush.png")

    /** A rarity's gem: `common`, `uncommon`, `rare`, `epic` or `showcase`. */
    fun rarity(slug: String): SkiaImage? = image("icons/rarity/$slug.png")

    /**
     * The frame at [src] (`frames/unitEpic.svg`) painted in [frameColor] and [rarityColor], as the frames' colour classes
     * are painted. [strokeFill] outlines the frame's own fill as well, which closes the hairline gaps one frame has.
     * Without [barEdges], the black lines at the name bar's ends are left out and the lines above and below it are 4px
     * rather than 6, as later sets print them.
     */
    fun frame(src: String, frameColor: String, rarityColor: String, strokeFill: Boolean = false, barEdges: Boolean = true): Svg? =
        frames.getOrPut("$src|$frameColor|$rarityColor|$strokeFill|$barEdges") {
            val svg = text(src)?.let { if (barEdges) it else laterBar(it) }
            val css =
                """
                .frameColorFill { fill: $frameColor; ${if (strokeFill) "stroke: $frameColor; stroke-width: 0.6px;" else ""} }
                .frameColorStroke { stroke: $frameColor; }
                .rarityColor, .rarityColorFill { fill: $rarityColor; }
                .rarityColorStroke { stroke: $rarityColor; }
                """.trimIndent()
            Loaded(svg?.let { Svg.of(withStyle(it, css)) })
        }.value

    /** An overlay (an equipment's band) at [src] painted in [color]. */
    fun overlay(src: String, color: String): Svg? = frames.getOrPut("overlay|$src|$color") {
        val css = ".overlayColor { fill: $color; }\n.overlayColorStroke { stroke: $color; }"
        Loaded(text(src)?.let { Svg.of(withStyle(it, css)) })
    }.value

    // The upright black lines at each end of a common frame's name bar.
    private val barEdge = Regex("""<line x1="(\d+)" y1="575" x2="\1" y2="660"[^>]*/>""")

    // The lines along the top and bottom of a common frame's name bar.
    private val barTop = Regex("""(<line [^>]*y1="575" [^>]*y2="575"[^>]*stroke-width=")6"""")
    private val barBottom = Regex("""(<line [^>]*)y1="662"( [^>]*)y2="662"([^>]*stroke-width=")6"""")

    // A common frame's name bar as later sets print it: no upright ends, 4px lines with the bottom one's lower edge kept.
    private fun laterBar(svg: String): String = svg.replace(barEdge, "")
        .replace(barTop, "$1" + "4\"")
        .replace(barBottom, "$1" + "y1=\"663\"$2" + "y2=\"663\"$3" + "4\"")

    // [svg] with [css] added to the end of its style sheet (or a new one), so its rules win.
    private fun withStyle(svg: String, css: String): String {
        val end = svg.indexOf("</style>")
        if (end >= 0) return svg.substring(0, end) + "\n" + css + "\n" + svg.substring(end)
        val open = Regex("<svg[^>]*>").find(svg) ?: return svg
        return svg.substring(0, open.range.last + 1) + "<style>$css</style>" + svg.substring(open.range.last + 1)
    }
}

/**
 * An SVG picture. Skia's SVG document isn't safe to draw from two threads at once, so drawing it is serialised; the
 * scenes record it into pictures, which are.
 */
class Svg private constructor(private val dom: SVGDOM, val width: Float, val height: Float) {
    /** Draws the picture stretched over [x], [y], [w] × [h]. */
    fun draw(canvas: Canvas, x: Float, y: Float, w: Float, h: Float) = locked(dom) {
        if (width <= 0f || height <= 0f) return@locked
        val n = canvas.save()
        canvas.translate(x, y)
        canvas.scale(w / width, h / height)
        dom.setContainerSize(width, height)
        dom.render(canvas)
        canvas.restoreToCount(n)
    }

    companion object {
        fun of(text: String): Svg? = runCatching {
            val styled = SvgStyles.inline(text)
            val dom = SVGDOM(Data.makeFromBytes(styled.encodeToByteArray()))
            val root = dom.root ?: return null
            val box = root.viewBox
            val (w, h) =
                if (box != null && box.width > 0f && box.height > 0f) {
                    box.width to box.height
                } else {
                    root.width.value to root.height.value
                }
            // With a view box, the document fills whatever it's given; the size it's drawn at is ours to choose.
            if (box != null) {
                root.width = SVGLength(w)
                root.height = SVGLength(h)
            }
            Svg(dom, w, h)
        }.getOrNull()
    }
}
