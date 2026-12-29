package com.isycat.cardstudio.riftbound.render.frame

import androidx.compose.ui.geometry.Size
import com.isycat.cardstudio.kit.card.CardHitMap
import com.isycat.cardstudio.kit.pictures.drawWhole
import com.isycat.cardstudio.riftbound.model.ArtLayer
import com.isycat.cardstudio.riftbound.model.ArtPlacement
import com.isycat.cardstudio.riftbound.model.CardElement
import com.isycat.cardstudio.riftbound.model.CardInfo
import com.isycat.cardstudio.riftbound.model.CardType
import com.isycat.cardstudio.riftbound.model.Domain
import com.isycat.cardstudio.riftbound.model.LayerTags
import com.isycat.cardstudio.riftbound.model.Rarity
import com.isycat.cardstudio.riftbound.model.RbCard
import com.isycat.cardstudio.riftbound.model.TextStyle
import com.isycat.cardstudio.riftbound.model.TextStyles
import com.isycat.cardstudio.riftbound.model.TokenType
import com.isycat.cardstudio.riftbound.render.ArtPlacer
import com.isycat.cardstudio.riftbound.render.CardRenderer.Companion.LONG
import com.isycat.cardstudio.riftbound.render.CardRenderer.Companion.SHORT
import com.isycat.cardstudio.riftbound.render.CardScene
import com.isycat.cardstudio.riftbound.render.Fonts
import com.isycat.cardstudio.riftbound.render.Icons
import com.isycat.cardstudio.riftbound.render.ImageSource
import com.isycat.cardstudio.riftbound.render.Svg
import com.isycat.cardstudio.riftbound.render.TextRun
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.Color
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathDirection
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What a [Layout] draws with: the pictures the designs use, the designs, how fine the speckled textures are, each
 * domain's colour by its slug, and how the card's own pictures are placed.
 */
internal class LayoutContext(
    val icons: Icons,
    val styles: StyleLibrary,
    val textureScale: Float,
    val domainColors: Map<String, Int>,
    val art: (SceneParts, ImageSource, ArtPlacement) -> Unit,
)

/** One card's layout on its design [s], drawing in the order the designs stack their parts. */
internal class Layout(val scene: SceneParts, val s: Style, val images: ImageSource, val year: Int, private val context: LayoutContext) {
    private val icons = context.icons
    private val styles = context.styles
    private val textureScale = context.textureScale
    private val domainColors = context.domainColors

    private fun art(scene: SceneParts, images: ImageSource, placement: ArtPlacement) = context.art(scene, images, placement)

    val card = scene.card
    val design = card.design
    val w = scene.w
    val h = scene.h
    val rarity = StyleLibrary.Key.rarityOf(card)
    val domains = StyleLibrary.Key.domainsOf(card)
    val olderSet = card.info.set.uppercase() in OLDER_SETS

    // Battlefields after the first set print their name further in from the frame.
    private val battlefieldNameShift =
        if (design.type == CardType.BATTLEFIELD && card.info.set.uppercase() !in FIRST_SETS) BATTLEFIELD_NAME_SHIFT else 0f
    val symbolFont = s["symbolFont"] ?: Style.EMPTY
    val accentShadow = s["accentShadow"]

    val isGearType = design.type == CardType.GEAR || (design.type == CardType.TOKEN && design.tokenType == TokenType.GEAR)
    val isEquipment = isGearType && design.equipment
    val tokenType = if (design.type == CardType.TOKEN) design.tokenType else null
    val hasCost = design.type.isMainDeck
    val hasMight = design.type == CardType.UNIT || design.type == CardType.UNIT_GEAR || isEquipment ||
        tokenType == TokenType.UNIT || tokenType == TokenType.BUFF
    val mightIsBonus = isEquipment || tokenType == TokenType.BUFF
    val hasFlavor = design.type != CardType.BATTLEFIELD && design.type != CardType.RUNE
    val name = card.name.ifBlank {
        if (design.type ==
            CardType.RUNE
        ) {
            domains.firstOrNull()?.let { "${it.displayName} Rune" }.orEmpty()
        } else {
            ""
        }
    }
    val trash = card.misc.trashIndicator && s["trashIndicator"] != null

    // The rarity a token's design and gem are looked up as.
    val printedRarity = if (design.type ==
        CardType.TOKEN
    ) {
        (if (card.info.rarity == Rarity.COMMON) Rarity.UNCOMMON else Rarity.EPIC)
    } else {
        card.info.rarity
    }

    /** Draws every part, with a [pause] after each. */
    suspend fun draw(pause: suspend () -> Unit) {
        val nameStyle = s["name"]
        val nameSize = nameStyle?.let { fit(name, it, it.numOrNull("maxWidth")) } ?: 0f
        val nameWidth = nameStyle?.let { measure(name, it, nameSize) } ?: 0f
        val nameX = if (nameStyle?.str("align") == "center") (w - nameWidth) / 2 else (nameStyle?.num("x") ?: 0f) + battlefieldNameShift
        val row = typeRow()
        pause()
        if (!card.misc.hideFrame) {
            backdrop()
            pause()
            barTint()
            pause()
            // The bar reaches past the name, or past a longer subtitle under it, as printed cards' bars do.
            domainBar(max(nameX + nameWidth, subtitleRight()))
            pause()
            templateBackgrounds()
            pause()
            domainCircles()
            pause()
            if (row.underFrame) row.tag(this)
            typeLine(row.right)
            pause()
            frame()
            pause()
        }
        art(scene, images, ArtPlacement.ABOVE_FRAME)
        pause()
        if (card.misc.hideFrame && row.underFrame) row.tag(this)
        row.items(this)
        pause()
        typeIcon()
        pause()
        if (nameStyle != null && name.isNotEmpty()) nameLine(nameStyle, nameSize, nameX)
        nameStyle?.let { nameSlot(it, nameWidth) }
        pause()
        subtitle()
        pause()
        energy()
        pause()
        power()
        pause()
        might()
        pause()
        val flavor = flavorText()
        pause()
        equipmentText(flavor != null)
        pause()
        rules(flavor)
        pause()
        flavor?.let { drawFlavor(it) }
        pause()
        trashIndicator()
        pause()
        setInfo()
        pause()
        illustrator()
        pause()
        rarityIcon()
        pause()
        domainIcons()
    }

    // ---- Text helpers ----

    /** The size [text] is set in [style] at so it's no wider than [maxWidth]: its own, or smaller. */
    fun fit(text: String, style: Style, maxWidth: Float?): Float {
        val size = style.num("fontSize", DEFAULT_FONT)
        if (maxWidth == null || text.isEmpty()) return size
        val width = measure(text, style, size)
        return if (width > maxWidth) size * (maxWidth / width) else size
    }

    fun run(text: String, style: Style, size: Float, family: String? = null): TextRun {
        val (italic, bold) = Fonts.style(style.str("fontStyle"))
        return TextRun(text, Fonts.font(family ?: style.str("fontFamily"), size, italic, bold), style.num("letterSpacing"))
    }

    fun measure(text: String, style: Style, size: Float): Float = run(text, style, size).width

    /** The shadow [style] asks for, or the design's accent shadow when [accent] and it has one. */
    fun shadowOf(style: Style, accent: Boolean = false, part: String? = null): Shadow? {
        val own = part?.let(::override)?.shadow
        if (own == false) return null
        if (style.bool("hasShadow") || own == true) {
            val color = override(part)?.shadowColor ?: style.str("shadowColor") ?: "#000000"
            return Shadow(
                style.num("shadowOffsetX"),
                style.num("shadowOffsetY"),
                style.num("shadowBlur"),
                parseColor(color) ?: Color.BLACK,
            )
        }
        val a = if (accent) accentShadow else null
        return a?.let {
            Shadow(
                it.num("offsetX"),
                it.num("offsetY"),
                it.num("blur") * 2,
                parseColor(it.str("color") ?: "#000") ?: Color.BLACK,
            )
        }
    }

    fun override(part: String?): TextStyle? {
        if (part == null) return null
        val all = card.misc.textStyles[TextStyles.ALL]
        val own = card.misc.textStyles[part]
        if (all == null) return own
        if (own == null) return all
        return TextStyle(own.color ?: all.color, own.shadow ?: all.shadow, own.shadowColor ?: all.shadowColor)
    }

    /** [style]'s text colour ([key]), or the card's own for [part]. */
    fun colorOf(style: Style, default: String, part: String?, key: String = "color"): Int =
        override(part)?.color?.let(::parseColor) ?: parseColor(style.color(key, default)) ?: Color.WHITE

    /**
     * One line of [text] in [style] at [size], its line box's top left at ([x], [top]) and [lineHeight] tall (the
     * size, as the designs set their lines), [scaleX] squeezing it.
     */
    fun line(
        c: Canvas,
        text: String,
        style: Style,
        size: Float,
        x: Float,
        top: Float,
        color: Int,
        shadow: Shadow?,
        scaleX: Float = 1f,
        family: String? = null,
        blend: BlendMode? = null,
    ) {
        val r = run(text, style, size, family)
        val paint = Paint().apply {
            this.color = color
            isAntiAlias = true
            shadow?.let { imageFilter = it.filter() }
            blend?.let { blendMode = it }
        }
        r.draw(c, x, r.baselineIn(top, size), paint, scaleX)
    }

    // ---- The design's backgrounds ----

    fun backdrop() {
        val b = s["backdrop"] ?: return
        if (design.type == CardType.RUNE && card.rules.isBlank()) return
        val color = parseColor(card.misc.backdrop ?: DEFAULT_BACKDROP) ?: return
        val x = b.num("x")
        val y = b.num("y")
        val bw = b.num("width")
        val bh = b.num("height")
        val fade = b.num("fadeHeight", DEFAULT_FADE)
        val clip = if (b.has("clipFunc")) svgPath(backdropClip(y)) else null
        scene.add(CardElement.TEXT_BOX, Rect.makeXYWH(x, y, bw, bh), key = "backdrop", label = "Text shade") { c ->
            val n = c.save()
            clip?.let { c.clipPath(it, ClipMode.INTERSECT, true) }
            val paint = Paint().apply {
                this.color = color
                if (fade > 0f && bh > 0f) {
                    val stop = min(fade / bh, 1f)
                    shader =
                        linearGradient(0f, y, 0f, y + bh, intArrayOf(color and 0x00FFFFFF, color, color), floatArrayOf(0f, stop, 1f))
                }
            }
            c.drawRect(Rect.makeXYWH(x, y, bw, bh), paint)
            c.restoreToCount(n)
        }
    }

    // The shape a backdrop is cut to: the text box's, with its notched foot.
    fun backdropClip(y: Float): String {
        val r = 21.5f
        return "M45 $y L701 $y L701 869 L693 878 L693 ${965 - r} A$r $r 0 0 1 ${693 - r} 965 L603 965 L591 975 L154 975 L145 965 " +
            "L${55 + r} 965 A$r $r 0 0 1 55 ${965 - r} L55 878 L45 869 Z"
    }

    fun barTint() {
        val bar = s["domainBar"] ?: return
        val tint = bar["tint"]?.takeIf { it.bool("isVisible") } ?: return
        val rect = Rect.makeXYWH(bar.num("x"), bar.num("y"), bar.num("width"), bar.num("height"))
        val color = parseColor(tint.str("color") ?: return) ?: return
        val inverts = tint.bool("invertsLightness")
        scene.add(CardElement.BAR, rect, key = "bar:tint", label = "Name bar tint") { c ->
            val n = c.save()
            c.clipRect(rect)
            if (inverts) {
                // The artwork seen through the bar with its light and dark swapped.
                val gamma = tint.num("invertGamma", 1f)
                val n2 = c.saveLayer(
                    rect,
                    Paint().apply {
                        colorFilter =
                            invertLightness(if (gamma < 1f) 1 + (1 - gamma) * BRIGHTEN else 1f)
                    },
                )
                c.drawRect(rect, Paint().apply { this.color = card.misc.background?.let(::parseColor) ?: Color.WHITE })
                card.art.filter { it.placement == ArtPlacement.BEHIND_FRAME && !it.hidden }.forEach { a ->
                    val image = images.image(a.source) ?: return@forEach
                    ArtPlacer(a, image.width.toFloat(), image.height.toFloat(), w, h).draw(c, image)
                }
                c.restoreToCount(n2)
            }
            val mode = when (tint.str("blendMode")) {
                "color" -> BlendMode.COLOR
                "hard-light" -> BlendMode.HARD_LIGHT
                else -> BlendMode.SRC_OVER
            }
            c.drawRect(
                rect,
                Paint().apply {
                    this.color = color
                    blendMode = if (inverts) BlendMode.SRC_OVER else mode
                },
            )
            c.restoreToCount(n)
        }
    }

    fun domainBar(nameRight: Float) {
        val bar = s["domainBar"] ?: return
        val bg = bar["background"]?.takeIf { it.visible } ?: return
        val x = bar.num("x")
        val y = bar.num("y")
        val bh = bar.num("height")
        val pad = bg.num("fitPadding", DEFAULT_FIT_PADDING)
        // A framed bar sits as far in from the right edge as from the left, as printed; the designs leave it a few pixels
        // short.
        val framed = bar.num("width").let { design -> (w - 2 * x).takeIf { abs(it - design) < BAR_SYMMETRY_SLACK } ?: design }
        val bw = if (bg.bool("fitToName")) min(w + pad, max(0f, nameRight + pad - x)) else framed
        if (bw <= 0f) return
        val texture = Textures.bar(
            Textures.Bar(
                shape = bg.str("shape") ?: "regular",
                color1 = bg.str("color"),
                color2 = bg.str("color2"),
                darkColor1 = bg.str("colorDark"),
                darkColor2 = bg.str("colorDark2"),
                barsPct = bg.numOrNull("barsPct")?.toDouble(),
                dissolvePct = bg.numOrNull("dissolvePct")?.toDouble(),
                darkPct = bg.numOrNull("darkPct")?.toDouble(),
                darkEndPct = bg.numOrNull("darkEndPct")?.toDouble(),
                darkEnds = bg.str("darkEnds"),
                darkPeak = bg.numOrNull("darkPeak")?.toDouble(),
                seamInset = bg.numOrNull("seamInset")?.toDouble(),
                width = bw.toDouble(),
                height = bh.toDouble(),
            ),
            textureScale,
        )
        val markDomain = (domains.getOrNull(1) ?: domains.getOrNull(0))?.displayName
        val markStartDomain = if (domains.size > 1) domains[0].displayName else null
        val rect = Rect.makeXYWH(x, y, bw, bh)
        val marks = styles.constants["domainMarkPaths"]
        val markSize = styles.constants.num("domainMarkSize", MARK_SIZE)
        // Where the type icon's capsule cuts the bar away, leaving a gap round it as printed.
        val cutout = bg["cutout"]?.let {
            RRect.makeXYWH(it.num("x"), it.num("y"), it.num("width"), it.num("height"), it.num("radius"))
        }
        scene.add(CardElement.BAR, rect, key = "bar", label = "Name bar") { c ->
            val n = c.save()
            c.clipRect(rect)
            cutout?.let { c.clipRRect(it, ClipMode.DIFFERENCE, true) }
            c.drawWhole(texture, rect, SamplingMode.DEFAULT, SAMPLING_PAINT)
            c.clipRect(Rect.makeXYWH(x + 1, y, bw - 2, bh))
            listOf(
                Triple(bg["marks"], markDomain, false),
                Triple(bg["marksStart"], markStartDomain, true),
            ).forEach { (m, domain, start) ->
                if (m == null || !m.bool("isVisible") || domain == null) return@forEach
                val d = marks?.str(domain) ?: return@forEach
                val path = svgPath(d)
                val paint = Paint().apply {
                    color = parseColor(m.str("color") ?: "#000") ?: Color.BLACK
                    isAntiAlias = true
                }
                Textures.marks(
                    columns = m.num("columns", 1f).toInt(),
                    rows = m.num("rows", 1f).toInt(),
                    size = m.numOrNull("size")?.toDouble(),
                    inset = m.num("inset").toDouble(),
                    gap = m.num("gap").toDouble(),
                    rowOverlap = m.num("rowOverlap").toDouble(),
                    offsetY = m.num("offsetY").toDouble(),
                    flushFirstRow = m.str("flushRow") == "first",
                    bothEnds = m.bool("bothEnds"),
                    fromStart = start,
                    barWidth = bw.toDouble(),
                    barHeight = bh.toDouble(),
                ).forEach { mark ->
                    val k = c.save()
                    c.translate(x + mark.x.toFloat(), y + mark.y.toFloat())
                    c.scale(mark.size.toFloat() / markSize, mark.size.toFloat() / markSize)
                    c.drawPath(path, paint)
                    c.restoreToCount(k)
                }
            }
            c.restoreToCount(n)
        }
    }

    fun templateBackgrounds() {
        val t = s["template"] ?: return
        t["energyBackground"]?.takeIf { it.bool("isVisible") }?.let { e ->
            val r = e.num("radius")
            val diamond = (e.str("shape") ?: if (isGearType) "diamond" else "circle") == "diamond"
            val image = Textures.energy(e.color("color", "#fff"), radius = r.toDouble(), diamond = diamond, scale = textureScale)
            val rect = Rect.makeXYWH(e.num("x") - r, e.num("y") - r, r * 2, r * 2)
            scene.add(CardElement.FRAME, rect, key = "frame:energy", label = "Energy disc") { c ->
                c.drawWhole(image, rect, SamplingMode.DEFAULT, SAMPLING_PAINT)
            }
        }
        t["textBackground"]?.takeIf { it.bool("isVisible") }?.let { b -> textBackground(b, "text-box", band = false) }
        t["textBackground2"]?.takeIf { it.bool("isVisible") }?.let { b -> textBackground(b, "text-box:2", band = b.has("clipFunc")) }
    }

    fun textBackground(b: Style, key: String, band: Boolean) {
        val split = b["split"]?.let {
            Textures.Split(
                it.str("color") ?: "#fff",
                it.str("accentColor") ?: "#fff",
                it.num("x").toDouble(),
                it.num("y").toDouble(),
                it.num("rotation").toDouble(),
                it.num("dissolve", SPLIT_DISSOLVE).toDouble(),
            )
        }
        val color = b.color("color", "#fff")
        val image = Textures.textBox(
            color,
            b.str("accentColor") ?: color,
            b.num("width").toDouble(),
            b.num("height").toDouble(),
            b.num("circleWidthPct", CIRCLE_W).toDouble(),
            b.num("circleHeightPct", CIRCLE_H).toDouble(),
            split,
            textureScale,
            smooth = band,
        )
        val rect = Rect.makeXYWH(b.num("x"), b.num("y"), b.num("width"), b.num("height"))
        val flipped = b.bool("isFlipped")
        val common = rarity == Rarity.COMMON || rarity == Rarity.UNCOMMON
        val clip = if (band) svgPath(bandPath(if (common) 0f else 2f, if (common) 2f else 0f)) else null
        scene.add(CardElement.TEXT_BOX, rect, key = key, label = "Text box") { c ->
            val n = c.save()
            clip?.let { c.clipPath(it, ClipMode.INTERSECT, true) }
            if (flipped) {
                c.translate(rect.left + rect.width / 2, rect.top + rect.height / 2)
                c.rotate(HALF_TURN)
                c.translate(-(rect.left + rect.width / 2), -(rect.top + rect.height / 2))
            }
            c.drawWhole(image, rect, SamplingMode.DEFAULT, SAMPLING_PAINT)
            c.restoreToCount(n)
        }
    }

    /** An equipment's band at the foot of the text box, with its rounded notches, [inset] and [extend] card units. */
    fun bandPath(inset: Float, extend: Float): String {
        val r = BAND_X + inset
        val i = BAND_X + BAND_W - inset
        val a = BAND_Y
        val c = BAND_Y + BAND_H + extend
        val u = Pair(r - NOTCH_X, c + NOTCH_Y)
        val f = Pair(i + NOTCH_X, c + NOTCH_Y)
        val top = u.second - NOTCH_R
        val m = u.first + sqrt(NOTCH_R * NOTCH_R - (c - u.second) * (c - u.second))
        fun angle(from: Pair<Float, Float>, x: Float, y: Float) = atan2(y - from.second, x - from.first)
        fun at(center: Pair<Float, Float>, t: Float) = "${center.first + NOTCH_R * cos(t)} ${center.second + NOTCH_R * sin(t)}"
        fun arc(center: Pair<Float, Float>, t: Float, e: Float): String {
            val turn = (((t - e) % TAU) + TAU) % TAU
            return "L${at(center, t)}A$NOTCH_R $NOTCH_R 0 ${if (turn > PI) 1 else 0} 0 ${at(center, e)}"
        }
        return "M$r $a L$i $a L$i $top" + arc(f, angle(f, i, top), angle(f, i - (m - r), c)) + "L$m $c" +
            arc(u, angle(u, m, c), angle(u, r, top)) + "Z"
    }

    fun domainCircles() {
        val e = s["domainCircles"] ?: return
        val marks = styles.constants["domainMarkPaths"]
        val markSize = styles.constants.num("domainMarkSize", MARK_SIZE)
        val radius = e.num("radius")
        data class Circle(
            val x: Float,
            val y: Float,
            val color: String,
            val dark: String,
            val icon: String?,
            val mark: String?,
            val size: Float,
            val dx: Float,
            val dy: Float,
        )
        val circles = buildList {
            add(
                Circle(
                    e.num(
                        "x",
                    ),
                    e.num(
                        "y",
                    ),
                    e.str(
                        "color",
                    ) ?: "#000",
                    e.str(
                        "colorDark",
                    ) ?: "#000",
                    e.str("icon"), e.str("mark"), e.num("size"), e.num("offsetX"), e.num("offsetY"),
                ),
            )
            if (e.has("icon2") || e.has("mark2")) {
                add(
                    Circle(
                        e.num("x"), e.num("y") + e.num("gap"), e.str("color2") ?: e.str("color") ?: "#000",
                        e.str("colorDark2") ?: e.str("colorDark") ?: "#000", e.str("icon2"), e.str("mark2"),
                        e.numOrNull("size2") ?: e.num("size"), e.num("offsetX2"), e.num("offsetY2"),
                    ),
                )
            }
        }
        val iconColor = parseColor(e.str("iconColor") ?: "#fff") ?: Color.WHITE
        circles.forEachIndexed { i, circle ->
            val rect = Rect.makeXYWH(circle.x - radius, circle.y - radius, radius * 2, radius * 2)
            val disc = Textures.energy(circle.color, circle.dark, ACCENT_OPACITY, radius.toDouble(), scale = textureScale)
            val markPath = circle.mark?.let { m ->
                marks?.json?.keys?.firstOrNull { it.equals(m, ignoreCase = true) }?.let { marks.str(it) }
            }
            scene.add(CardElement.FRAME, rect, key = "frame:circle:$i", label = "Domain circle ${i + 1}") { c ->
                c.drawWhole(disc, rect, SamplingMode.DEFAULT, SAMPLING_PAINT)
                val left = circle.x + circle.dx - circle.size / 2
                val top = circle.y + circle.dy - circle.size / 2
                if (markPath != null) {
                    val k = c.save()
                    c.translate(left, top)
                    c.scale(circle.size / markSize, circle.size / markSize)
                    c.drawPath(
                        svgPath(markPath),
                        Paint().apply {
                            color = iconColor
                            isAntiAlias = true
                        },
                    )
                    c.restoreToCount(k)
                } else if (circle.icon != null) {
                    val r = TextRun(circle.icon, Fonts.font(symbolFont.str("fontFamily") ?: Fonts.SYMBOLS, circle.size))
                    r.draw(
                        c,
                        left + (circle.size - r.width) / 2,
                        r.baselineIn(top, circle.size),
                        Paint().apply {
                            color = iconColor
                            isAntiAlias =
                                true
                        },
                    )
                }
            }
        }
    }

    // ---- The type row: the type's tag, the champion's name, the tags ----

    inner class Row(
        val underFrame: Boolean,
        val right: Float,
        val tagDraw: (Canvas) -> Unit,
        val tagBounds: Rect?,
        val itemDraws: List<RowItem>,
    ) {
        fun tag(layout: Layout) {
            if (tagBounds != null) layout.scene.text(CardElement.TYPE, tagBounds, black(typeColor), "type:tag", "Type", draw = tagDraw)
        }

        fun items(layout: Layout) {
            if (!underFrame &&
                tagBounds != null
            ) {
                layout.scene.text(CardElement.TYPE, tagBounds, black(typeColor), "type:tag", "Type", draw = tagDraw)
            }
            // One part for each field the row prints: the name, the title and the tags.
            for ((key, items) in itemDraws.groupBy { it.key }) {
                val bounds =
                    items.map {
                        it.bounds
                    }.reduce { a, b -> Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom)) }
                val label = ROW_LABELS.getValue(key)
                layout.scene.text(CardElement.TYPE, bounds, false, key, label) { c -> items.forEach { it.draw(c) } }
            }
        }
    }

    /** One thing the type row prints after the type: [key] names its field, as the hit map does (`type:tags`). */
    class RowItem(val key: String, val bounds: Rect, val draw: (Canvas) -> Unit)

    var typeColor = Color.WHITE

    fun typeRow(): Row {
        val t = s["typeText"] ?: return Row(false, 0f, {}, null, emptyList())
        val slanted = t.str("shape") == "slanted" && !t.bool("isTextCutout")
        val text = if (t.has("text")) typeName().uppercase() else ""
        val f = t.num("fontSize", TYPE_SIZE)
        val textW = measure(text, t, f)
        val padL = t.num("paddingLeft", TYPE_PAD)
        val padR = t.num("paddingRight", TYPE_PAD)
        val x = t.num("x")
        val y = t.num("y")
        val k = f + TYPE_ROW_EXTRA
        var cursor = x + padL + textW
        typeColor = colorOf(t, "#fff", "type")
        val shadow = shadowOf(t, accent = true, part = "type")
        val bg = t.str("backgroundColor")?.takeIf { text.isNotEmpty() }
        var tagLeft = x
        var tagRight = cursor
        if (bg != null) {
            val left = x - t.num("extraPaddingLeft")
            val e = x + padL + textW + padR
            cursor = e + TAG_SLOPE * k
            tagLeft = left
            tagRight = cursor
        }
        val tagEnd = cursor
        // A cut-out type ("LEGEND") is printed as a hole in its tag, the art showing through the letters.
        val cutout = bg != null && t.bool("isTextCutout")
        val tagDraw: (Canvas) -> Unit = { c ->
            val n = if (cutout) c.saveLayer(null, null) else c.save()
            if (bg != null) {
                val left = x - t.num("extraPaddingLeft")
                val e = x + padL + textW + padR
                val p = TAG_SLOPE * k
                c.drawPath(
                    svgPath("M$left $y L${e + p} $y L$e ${y + k} L$left ${y + k} Z"),
                    Paint().apply {
                        color =
                            parseColor(bg) ?: Color.BLACK
                        isAntiAlias = true
                    },
                )
            }
            if (cutout) {
                line(c, text, t, f, x + padL, y + TYPE_TEXT_DROP, Color.BLACK, null, blend = BlendMode.DST_OUT)
            } else {
                line(c, text, t, f, x + padL, y + TYPE_TEXT_DROP, typeColor, shadow)
            }
            c.restoreToCount(n)
        }
        val tagBounds = Rect(tagLeft, y, max(tagRight, tagEnd), y + k)
        val items = mutableListOf<RowItem>()
        // The row's title style, when the card has no title: its slot follows what the row prints, as the tags take its place.
        var emptyTitle: Style? = null
        // What the row already prints, which a tag saying the same again leaves out.
        val printed = mutableSetOf<String>()
        fun rowItem(style: Style?, value: String, part: String, key: String): Unit? {
            if (style == null || style.str("align") != "row") return null
            if (value.isEmpty()) {
                if (part == "subtitle") emptyTitle = style
                return null
            }
            val d = style.num("fontSize", TAG_SIZE)
            val gap = style.num("gap")
            val v = measure(value, style, d)
            val squeeze = style.numOrNull("maxWidth")?.let { if (v > it) it / v else 1f } ?: 1f
            val ce = v * squeeze
            val top = y + (k - d) / 2
            var left = cursor + gap * (if (style.bool("hasBackground")) 2.5f else 2f)
            val color = colorOf(style, "#fff", part)
            val diamond = style.str("separator") == "diamond"
            val diamondAt = left
            if (diamond) left += DIAMOND * SQRT2 / 2 + gap
            var right = left + ce
            val hasBackground = style.bool("hasBackground")
            if (hasBackground) right = left - 4 + ce + 20
            val textLeft = left
            val sh = shadowOf(style, accent = true, part = part)
            items += RowItem(key, Rect(diamondAt - DIAMOND, y, right, y + k)) { c ->
                if (diamond) diamond(c, diamondAt, top + d / 2 - 3, color)
                if (hasBackground) {
                    slantedBox(
                        c,
                        textLeft - 4,
                        y,
                        ce + 20,
                        k,
                        parseColor(style.str("backgroundColor") ?: TAG_BG) ?: Color.BLACK,
                    )
                }
                line(c, value, style, d, textLeft, top, color, sh, squeeze)
            }
            cursor = right
            printed += value
            return Unit
        }
        // A design's own word there (an equipment's "Equipment") comes after the champion's name, as signature gear prints it.
        val nameTag = s["nameTag"]
        val word = nameTag?.str("text")
        if (word == null) nameTag?.let { rowItem(it, card.name.uppercase(), "type", "type:name") }
        rowItem(s["subname"], card.subtitle.uppercase(), "subtitle", "type:subtitle")
        if (word != null) rowItem(nameTag, word.uppercase(), "type", "type:tags")
        val tags = s["tags"]
        // Tags the card hasn't got would follow what the row prints.
        if (tags != null && card.tags.none { it.isNotBlank() }) {
            val gap = tags.num("gap") * if (tags.str("tagShape") == "slanted") 4 else 2
            scene.slot("tags", CardElement.TYPE, Rect.makeXYWH(cursor + gap, y, EMPTY_SLOT, k), "Tags")
        }
        if (tags != null && card.tags.isNotEmpty()) {
            val a = tags.num("fontSize", TAG_SIZE)
            val gap = tags.num("gap")
            val slantedTags = tags.str("tagShape") == "slanted"
            var q = cursor + gap * (if (slantedTags) 4 else 2)
            val top = y + (k - a) / 2
            val color = colorOf(tags, "#fff", "type")
            val sh = shadowOf(tags, accent = true, part = "type")
            card.tags.filter { it.isNotBlank() && it.uppercase() !in printed }.forEach { tag ->
                val value = tag.uppercase()
                val ce = measure(value, tags, a)
                val start = q
                var textLeft = q
                val diamond = !slantedTags && tags.str("separator") == "diamond"
                if (diamond) textLeft += DIAMOND * SQRT2 / 2 + gap
                val bgColor = parseColor(tags.str("backgroundColor") ?: TAG_BG) ?: Color.BLACK
                items += RowItem("type:tags", Rect(start - DIAMOND, y, textLeft + ce + 20, y + k)) { c ->
                    if (slantedTags) slantedBox(c, start - 4, y, ce + 20, k, bgColor)
                    if (diamond) diamond(c, start, top + a / 2 - 3, color)
                    line(c, value, tags, a, textLeft, top, color, sh)
                }
                q = textLeft + (if (slantedTags) ce + 20 else ce) + 2 * gap
                cursor = q
            }
        }
        emptyTitle?.let { scene.slot("subtitle", CardElement.SUBTITLE, Rect.makeXYWH(cursor + it.num("gap") * 2, y, EMPTY_SLOT, k)) }
        return Row(slanted, cursor, tagDraw, tagBounds, items)
    }

    fun typeName(): String = when (design.type) {
        CardType.TOKEN -> "Token ${design.tokenType.displayName}"
        CardType.UNIT -> when {
            design.champion && design.signature -> "Signature Champion Unit"
            design.champion -> "Champion Unit"
            design.signature -> "Signature Unit"
            else -> "Unit"
        }
        CardType.SPELL -> if (design.signature) "Signature Spell" else "Spell"
        CardType.GEAR -> if (design.signature) "Signature Gear" else "Gear"
        else -> design.type.displayName
    }

    fun diamond(c: Canvas, x: Float, y: Float, color: Int) {
        val d = DIAMOND * SQRT2 / 2
        c.drawPath(
            svgPath("M$x $y L${x + d} ${y + d} L$x ${y + 2 * d} L${x - d} ${y + d} Z"),
            Paint().apply {
                this.color = color
                isAntiAlias =
                    true
            },
        )
    }

    fun slantedBox(c: Canvas, x: Float, y: Float, bw: Float, bh: Float, color: Int) {
        val slope = TAG_SLOPE * bh
        c.drawPath(
            svgPath("M$x $y L${x + bw} $y L${x + bw - slope} ${y + bh} L${x - slope} ${y + bh} Z"),
            Paint().apply {
                this.color =
                    color
                isAntiAlias = true
            },
        )
    }

    fun typeLine(rowRight: Float) {
        val t = s["typeLine"] ?: return
        val x = t.num("x")
        val y = t.num("y")
        val th = t.num("height")
        val len = max(0f, rowRight + t.num("overhang") - x)
        val color = parseColor(t.str("color") ?: "#000") ?: Color.BLACK
        scene.add(CardElement.FRAME, Rect.makeXYWH(x, y, len, th), key = "frame:type-line", label = "Type line") { c ->
            c.drawPath(
                svgPath("M$x $y L${x + max(th, len - 5)} $y L${x + len} ${y + th} L$x ${y + th} Z"),
                Paint().apply {
                    this.color =
                        color
                    isAntiAlias = true
                },
            )
        }
    }

    fun frame() {
        val t = s["template"] ?: return
        val src = t.str("src") ?: return
        val svg = icons.frame(
            src,
            t.str("frameColor") ?: "#000",
            t.str("rarityColor") ?: "#000",
            strokeFill = src.endsWith("unitGearCommonUncommon.svg"),
            // From the VEN set on, the name bar runs right up to the frame, its black edges about half as wide.
            barEdges = olderSet,
        )
        if (svg == null) {
            scene.missing += src
            return
        }
        val clipTrash = trash && s.has("templateClipFunc")
        scene.add(CardElement.FRAME, scene.full) { c ->
            val n = c.save()
            if (clipTrash) c.clipPath(svgPath("M48 651L72 665L24 665Z"), ClipMode.DIFFERENCE, true)
            svg.draw(c, 0f, 0f, w, h)
            c.restoreToCount(n)
        }
        t["overlay"]?.let { o ->
            val overlay = icons.overlay(o.str("src") ?: return@let, o.str("color") ?: "#000") ?: return@let
            scene.add(CardElement.FRAME, scene.full, key = "frame:overlay", label = "Equipment band") { c ->
                overlay.draw(c, 0f, 0f, w, h)
            }
        }
    }

    // ---- The card's own text and numbers ----

    fun typeIcon() {
        val t = s["typeIcon"] ?: return
        val icon = t.str("icon") ?: return
        val family = symbolFont.str("fontFamily") ?: Fonts.SYMBOLS
        val glyphs = buildList {
            add(listOf(icon, t.num("x"), t.num("y"), t.num("iconSize"), t.str("color") ?: "#fff"))
            t.str("icon2")?.let { icon2 ->
                val dx = t["icon2Overrides"]?.get(icon)?.num("dx") ?: 0f
                add(
                    listOf(
                        icon2,
                        t.num("x2") + dx,
                        t.num("y2"),
                        t.numOrNull("iconSize2") ?: t.num("iconSize"),
                        t.str("color2") ?: t.str("color") ?: "#fff",
                    ),
                )
            }
        }
        val shadow = shadowOf(t, accent = true)
        val bounds = glyphs.map { g ->
            val size = g[3] as Float
            val box = max(ICON_BOX, ICON_GROWTH * size)
            Rect.makeXYWH((g[1] as Float) - (box - ICON_BOX) / 2, g[2] as Float, box, size)
        }.reduce { a, b -> Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom)) }
        scene.add(CardElement.TYPE, bounds, key = "type:icon", label = "Type icon") { c ->
            glyphs.forEach { g ->
                val size = g[3] as Float
                val box = max(ICON_BOX, ICON_GROWTH * size)
                val r = TextRun(g[0] as String, Fonts.font(family, size))
                val left = (g[1] as Float) - (box - ICON_BOX) / 2
                val paint = Paint().apply {
                    color = parseColor(g[4] as String) ?: Color.WHITE
                    isAntiAlias = true
                    shadow?.let { imageFilter = it.filter() }
                }
                r.draw(c, left + (box - r.width) / 2, r.baselineIn(g[2] as Float, size), paint)
            }
        }
    }

    fun nameLine(v: Style, size: Float, x: Float) {
        val top = v.num("y") + (v.num("fontSize", size) - size) / 2
        val color = colorOf(v, "#fff", "name")
        val shadow = shadowOf(v, part = "name")
        val width = measure(name, v, size)
        scene.text(CardElement.NAME, Rect.makeXYWH(x, top, width, size * 1.2f), black(color)) { c ->
            line(c, name, v, size, x, top, color, shadow)
        }
    }

    // The name's slot: the room the design gives it, or its own width when that's more.
    fun nameSlot(v: Style, nameWidth: Float) {
        val width = max(v.numOrNull("maxWidth") ?: 0f, max(nameWidth, EMPTY_SLOT))
        val x = if (v.str("align") == "center") (w - width) / 2 else v.num("x") + battlefieldNameShift
        scene.slot("name", CardElement.NAME, Rect.makeXYWH(x, v.num("y"), width, v.num("fontSize", TAG_SIZE) * LINE))
    }

    // The subtitle under the name, when the design prints it there.
    fun subtitleStyle(): Style? =
        s["subname"]?.takeIf { it.str("align") != "row" && design.type != CardType.LEGEND && card.subtitle.isNotBlank() }

    fun subtitleRight(): Float {
        val y = subtitleStyle() ?: return 0f
        val width = measure(card.subtitle.uppercase(), y, y.num("fontSize", TAG_SIZE))
        return y.num("x") + (y.numOrNull("maxWidth")?.let { min(width, it) } ?: width)
    }

    fun subtitle() {
        s["subname"]?.takeIf { it.str("align") != "row" && design.type != CardType.LEGEND }?.let { y ->
            val width = max(y.numOrNull("maxWidth") ?: 0f, EMPTY_SLOT)
            scene.slot("subtitle", CardElement.SUBTITLE, Rect.makeXYWH(y.num("x"), y.num("y"), width, y.num("fontSize", TAG_SIZE) * LINE))
        }
        val y = subtitleStyle() ?: return
        val text = card.subtitle.uppercase()
        val size = y.num("fontSize", TAG_SIZE)
        val width = measure(text, y, size)
        val squeeze = y.numOrNull("maxWidth")?.let { if (width > it) it / width else 1f } ?: 1f
        val color = colorOf(y, "#fff", "subtitle")
        val shadow = shadowOf(y, part = "subtitle")
        val x = y.num("x")
        val top = y.num("y")
        scene.text(CardElement.SUBTITLE, Rect.makeXYWH(x, top, width * squeeze, size * 1.2f), black(color)) { c ->
            line(c, text, y, size, x, top, color, shadow, squeeze)
        }
    }

    fun energy() {
        val e = s["energy"] ?: return
        if (!hasCost) return
        scene.slot("energy", CardElement.ENERGY, Rect.makeXYWH(e.num("x"), e.num("y"), e.num("width"), e.num("height")))
        val text = card.energy.trim().uppercase().takeIf { it.isNotEmpty() } ?: return
        val size = fit(text, e, e.num("width"))
        val color = colorOf(e, "#000", "energy")
        val shadow = shadowOf(e, part = "energy")
        val x = e.num("x")
        val top = e.num("y") + (e.num("height") - size) / 2
        val ew = e.num("width")
        scene.text(CardElement.ENERGY, Rect.makeXYWH(x, top, ew, size * 1.2f), black(color)) { c ->
            val r = run(text, e, size)
            line(c, text, e, size, x + (ew - r.width) / 2, top, color, shadow)
        }
    }

    fun power() {
        val p = s["power"] ?: return
        if (!hasCost) return
        val max = p.num("max", 3f).toInt()
        val count = card.power.coerceIn(0, max)
        val iconSize = p.num("iconSize")
        if (count == 0) {
            val box = Rect.makeXYWH(p.num("x") - 4, p.num("y") - POWER_TOP, p.num("width") + 8, iconSize + POWER_TOP + 5)
            return scene.slot("power", CardElement.POWER, box)
        }
        val step = iconSize + POWER_GAP
        val extra = (count - 1) * step
        val capsule = p["capsule"]
        val shape = capsule?.str("shape")
        val capsuleHeight = when (shape) {
            "regular" -> REGULAR_CAPSULE_H + extra
            "epic" -> PILL.h + 3 + extra
            else -> 0f
        }
        val iconsHeight = count * iconSize + (count - 1) * POWER_GAP
        val inner = capsuleHeight - p.num("paddingTop") - p.num("paddingBottom")
        val first = p.num("paddingTop") + (inner - iconsHeight) / 2
        val x = p.num("x")
        val y = p.num("y")
        val pw = p.num("width")
        val own = card.powerDomain?.trim()?.lowercase()
        val glyph = when {
            own == null || own.isEmpty() -> p.str("icon") ?: "P"
            own == Domain.ANY -> null
            else -> Domain.of(own)?.let { RichText.DOMAIN_GLYPHS.getValue(it) } ?: p.str("icon") ?: "P"
        }
        val color = parseColor(p.str("color") ?: "#fff") ?: Color.WHITE
        val family = p.str("fontFamily") ?: Fonts.SYMBOLS
        scene.add(CardElement.POWER, Rect.makeXYWH(x - 4, y - 25, pw + 8, max(capsuleHeight, iconsHeight) + 30)) { c ->
            if (capsule != null) {
                val k = c.save()
                c.translate(x, y)
                if (shape == "regular") {
                    regularCapsule(c, capsule, extra)
                } else if (shape == "epic") {
                    epicCapsule(c, capsule, extra)
                }
                c.restoreToCount(k)
            }
            repeat(count) { i ->
                val top = y + first + i * step
                if (glyph == null) {
                    icons.anyRune?.let {
                        c.drawImageRect(it, Rect.makeXYWH(x + (pw - iconSize) / 2, top, iconSize, iconSize), SAMPLING_PAINT)
                    }
                } else {
                    val r = TextRun(glyph, Fonts.font(family, iconSize))
                    r.draw(
                        c,
                        x + (pw - r.width) / 2,
                        r.baselineIn(top, iconSize),
                        Paint().apply {
                            this.color = color
                            isAntiAlias =
                                true
                        },
                    )
                }
            }
        }
    }

    fun regularCapsule(c: Canvas, capsule: Style, extra: Float) {
        val connector = CONNECTORS[capsule.str("connector") ?: "unit"] ?: CONNECTORS.getValue("unit")
        val colors = mapOf(
            "frame" to (parseColor(capsule.str("frameColor") ?: "#000") ?: Color.BLACK),
            "rarity" to (parseColor(capsule.str("rarityColor") ?: "#000") ?: Color.BLACK),
            "domain" to (parseColor(capsule.str("domainColor") ?: "#000") ?: Color.BLACK),
        )
        fun paint(key: String) = Paint().apply {
            color = colors.getValue(key)
            isAntiAlias = true
        }
        c.translate(-REGULAR_ORIGIN_X, -REGULAR_ORIGIN_Y)
        fun connectorPath(d: String) {
            val k = c.save()
            c.translate(connector.dx, connector.dy)
            c.drawPath(svgPath(d), paint(if (d == connector.data) "rarity" else "frame"))
            c.restoreToCount(k)
        }
        connector.wedge?.let { connectorPath(it) }
        LAYERS.forEach { key ->
            val r = CAPSULE_RECTS.getValue(key)
            c.drawRect(Rect.makeXYWH(r.left, r.top - 1, r.width, r.height + 2 + extra), paint(key))
        }
        LAYERS.forEach { key ->
            if (key == "frame" &&
                connector.topFrame != null
            ) {
                connectorPath(connector.topFrame)
            } else {
                c.drawPath(svgPath(CAPSULE_TOPS.getValue(key)), paint(key))
            }
        }
        val k = c.save()
        c.translate(0f, extra)
        LAYERS.forEach { key -> c.drawPath(svgPath(CAPSULE_BOTTOMS.getValue(key)), paint(key)) }
        c.restoreToCount(k)
        connectorPath(connector.data)
    }

    fun epicCapsule(c: Canvas, capsule: Style, extra: Float) {
        c.translate(-EPIC_ORIGIN_X, -EPIC_ORIGIN_Y)
        val ph = PILL.h + extra
        val rect = Rect.makeXYWH(PILL.x, PILL.y, PILL.w, ph)
        val rr = RRect.makeXYWH(PILL.x, PILL.y, PILL.w, ph, PILL.r)
        val domain = parseColor(capsule.str("domainColor") ?: "#000") ?: Color.BLACK
        val domain2 = capsule.str("domainColor2")?.let(::parseColor)
        val rarityColor = parseColor(capsule.str("rarityColor") ?: "#000") ?: Color.BLACK
        val k = c.save()
        c.clipRRect(rr, ClipMode.INTERSECT, true)
        c.drawRect(rect, Paint().apply { color = domain })
        c.drawRect(Rect.makeXYWH(PILL.x + PILL.w / 2, PILL.y, PILL.w / 2, ph), Paint().apply { color = domain2 ?: domain })
        if (domain2 != null) {
            val mid = PILL.x + PILL.w / 2
            val a = PILL_NOTCH * PILL_NOTCH_GROWTH
            val p = Paint().apply {
                color = rarityColor
                isAntiAlias = true
            }
            c.drawPath(svgPath("M${mid - a} ${PILL.y} L${mid + a} ${PILL.y} L$mid ${PILL.y + PILL_NOTCH} Z"), p)
            c.drawPath(svgPath("M${mid - a} ${PILL.y + ph} L${mid + a} ${PILL.y + ph} L$mid ${PILL.y + ph - PILL_NOTCH} Z"), p)
        }
        c.restoreToCount(k)
        c.drawRRect(
            rr,
            Paint().apply {
                color = rarityColor
                isAntiAlias = true
                mode = org.jetbrains.skia.PaintMode.STROKE
                strokeWidth =
                    3f
            },
        )
    }

    fun might() {
        if (!hasMight) return
        (s["might2"]?.takeIf { mightIsBonus } ?: s["might"])?.takeIf { it.has("width") }?.let { m ->
            val box = Rect.makeXYWH(m.num("x"), m.num("y"), m.num("width"), m.num("height", m.num("fontSize")))
            scene.slot("might", CardElement.MIGHT, box)
        }
        val text = card.might.trim().takeIf { it.isNotEmpty() } ?: return
        s["might2"]?.takeIf { mightIsBonus }?.let { return mightBonus(it, text) }
        val m = s["might"] ?: return
        val shown = text.removePrefix("+")
        val size = fit(shown, m, m.num("width"))
        val x = m.num("x") + m.num("textX")
        val top = m.num("y") + m.num("textY") + (m.num("height") - size) / 2
        val mw = m.num("width")
        val color = colorOf(m, "#fff", "might")
        val shadow = shadowOf(m, part = "might")
        scene.text(CardElement.MIGHT, Rect.makeXYWH(x, top, mw, size * 1.2f), black(color)) { c ->
            val r = run(shown, m, size)
            line(c, shown, m, size, x + (mw - r.width) / 2, top, color, shadow)
        }
    }

    fun mightBonus(m: Style, text: String) {
        val value = text.removePrefix("+").replace('−', '-').toIntOrNull()
        val sign = when {
            value == null -> if (text.startsWith("+") || text.startsWith("-") ||
                text.startsWith("−")
            ) {
                text.take(1).replace("-", "−")
            } else {
                ""
            }
            value > 0 || (value == 0 && m.bool("showPlusMinusSignForZero")) -> "+"
            value < 0 -> "−"
            else -> ""
        }
        val number = value?.let { abs(it).toString() } ?: text.trimStart('+', '-', '−')
        val size = m.num("fontSize", MIGHT2_SIZE)
        val signSize = m.num("plusMinusSignFontSize", size)
        val negative = (value ?: 0) < 0 || sign == "−"
        val numberWidth = measure(number, m, size)
        val signWidth = if (sign.isNotEmpty()) measure(sign, m, signSize) * (if (negative) NEGATIVE_SQUEEZE else 1f) else 0f
        val gap = if (sign.isNotEmpty()) m.num("plusMinusSignGap") else 0f
        val left = m.num("x") + m.num("textX") + (m.num("width") - (signWidth + gap + numberWidth)) / 2
        val numberLeft = left + signWidth + gap
        val signLeft = left + if (negative) NEGATIVE_SHIFT else 0f
        val top = m.num("y") + m.num("textY") + (m.num("height") - size) / 2
        val color = colorOf(m, "#000", "might")
        val shadow = shadowOf(m, part = "might")
        scene.text(CardElement.MIGHT, Rect.makeXYWH(left, top, signWidth + gap + numberWidth, size * 1.2f), black(color)) { c ->
            if (sign.isNotEmpty()) {
                val squeeze = if (negative) NEGATIVE_SQUEEZE else 1f
                line(c, sign, m, signSize, signLeft, top + (size - signSize) / 2, color, shadow, squeeze)
            }
            line(c, number, m, size, numberLeft, top, color, shadow)
        }
    }

    // ---- Rules, equipment and flavour text ----

    fun richText(text: String, style: Style, allItalic: Boolean = false) = RichText(
        RichText.parse(text, card.misc.italicReminders, card.misc.hideReminders, allItalic),
        style,
        symbolFont,
        icons,
        domainColors,
    )

    inner class Flavor(val style: Style, val laid: RichText.Laid, val blockHeight: Float)

    fun flavorText(): Flavor? {
        val le = s["flavorText"] ?: return null
        if (!hasFlavor || card.flavor.isBlank()) return null
        val width = le.num("width") - le.num("paddingLeft") - le.num("paddingRight")
        val full = le.bool("fullHeight")
        val laid = richText(card.flavor, le).layout(width, if (full) le.num("maxHeight") - FLAVOR_PAD * 2 else null)
        // Printed blocks leave more room under the text than over it.
        val block = if (full) le.num("maxHeight") else laid.height + FLAVOR_PAD * 2 + FLAVOR_PAD_BELOW
        return Flavor(le, laid, block)
    }

    fun drawFlavor(f: Flavor) {
        val le = f.style
        val top = h - le.num("bottom") - f.blockHeight
        val x = le.num("x")
        val block = le.str("shape") == "block" || le.str("shape") == "spellBlock"
        val blockW = le.numOrNull("blockWidth") ?: le.num("width")
        val bh = f.blockHeight
        if (block) {
            val start = parseColor(le.str("backgroundColorStart") ?: "#00000059") ?: 0
            val stop = parseColor(le.str("backgroundColorStop") ?: "#00000000") ?: 0
            val radius = le.num("cutoutRadius")
            val offset = le.num("cutoutOffset")
            val blockColor = parseColor(le.str("blockColor") ?: "#000") ?: Color.BLACK
            scene.add(CardElement.TEXT_BOX, Rect.makeXYWH(x, top, blockW, bh), key = "flavor-block", label = "Flavour block") { c ->
                val n = c.save()
                c.translate(x, top)
                c.clipRect(Rect.makeLTRB(1f, 1f, blockW - 1, bh - 1))
                c.clipPath(svgPath("M0 0L19 0L17 16L0 16Z"), ClipMode.DIFFERENCE, true)
                if (radius > 0f) c.clipPath(svgPath(circle(-offset, bh + 7, radius)), ClipMode.DIFFERENCE, true)
                c.drawRect(
                    Rect.makeWH(blockW, bh),
                    Paint().apply {
                        shader =
                            linearGradient(0f, 0f, blockW, 0f, intArrayOf(start, start, stop), floatArrayOf(0f, 0.5f, 1f))
                    },
                )
                c.restoreToCount(n)
                c.drawPath(
                    svgPath("M${x + 1} ${top + 1} L${x + 15} ${top + 1} L${x + 13} ${top + 13} L${x + 1} ${top + 13} Z"),
                    Paint().apply {
                        color =
                            blockColor
                        isAntiAlias = true
                    },
                )
            }
        }
        val color = colorOf(le, "#000", "flavor", key = "textColor")
        val textTop =
            top + FLAVOR_PAD + if (le.bool("fullHeight")) max(0f, (le.num("maxHeight") - FLAVOR_PAD * 2 - f.laid.height) / 2) else 0f
        val textX = x + le.num("paddingLeft")
        val shadow = shadowOf(le, part = "flavor")
        scene.text(CardElement.FLAVOR, Rect.makeXYWH(textX, textTop, le.num("width"), f.laid.height), black(color)) { c ->
            f.laid.draw(c, textX, textTop, color, shadow)
        }
    }

    fun circle(cx: Float, cy: Float, r: Float) = "M${cx + r} $cy A$r $r 0 1 0 ${cx - r} $cy A$r $r 0 1 0 ${cx + r} $cy Z"

    // The text box's style made [offset] card pixels bigger, as Misc's text sizes set it.
    fun sized(ue: Style, offset: Float): Style {
        if (offset == 0f) return ue
        return ue.with("fontSize" to kotlinx.serialization.json.JsonPrimitive(ue.num("fontSize", DEFAULT_FONT) + offset))
    }

    fun equipmentText(hasFlavorText: Boolean) {
        val d2 = s["description2"] ?: return
        val ue = s["description"] ?: return
        if (!mightIsBonus || hasFlavorText) return
        scene.slot("equipment", CardElement.EQUIPMENT, BAND_TEXT)
        if (card.equipment.isBlank()) return
        val style = sized(ue, card.misc.equipmentSizeOffset.toFloat()).with("textColor" to d2.json["textColor"])
        val laid = richText(card.equipment, style).layout(BAND_TEXT.width, BAND_TEXT.height)
        val top = BAND_TEXT.top + (BAND_TEXT.height - laid.height) / 2
        val color = colorOf(style, "#000", "rules", key = "textColor")
        rulesPart(CardElement.EQUIPMENT, laid, BAND_TEXT.left, top, BAND_TEXT.width, color, null, "equipment")
    }

    fun rules(flavor: Flavor?) {
        val ue = s["description"] ?: return
        val maxBottom = ue.numOrNull("maxBottom") ?: Float.MAX_VALUE
        val slotWidth = ue.num("width") + if (w > h) BATTLEFIELD_RULES_WIDEN else RULES_WIDEN
        val slotHeight = min(ue.num("height"), maxBottom - ue.num("y"))
        scene.slot("rules", CardElement.RULES, Rect.makeXYWH(ue.num("x"), ue.num("y"), slotWidth, slotHeight))
        if (flavor == null) flavorSlot()
        if (card.rules.isBlank()) return
        val boxH =
            min(ue.num("height"), maxBottom - ue.num("y")) -
                (if (ue.bool("alignWithFlavorText") && flavor != null) flavor.blockHeight else 0f)
        val style = sized(ue, card.misc.rulesSizeOffset.toFloat())
        // Printed cards set their rules a little wider than the designs give, and a battlefield's a little narrower.
        val width = ue.num("width") + if (w > h) BATTLEFIELD_RULES_WIDEN else RULES_WIDEN
        val laid = richText(card.rules, style).layout(width, boxH)
        val x = ue.num("x")
        val y = ue.num("y")
        val top = when (ue.str("verticalAlignText")) {
            "center" -> y + (boxH - laid.height) / 2
            "bottom" -> y + boxH - laid.height
            else -> y
        }
        val color = colorOf(ue, "#000", "rules", key = "textColor")
        val shadow = shadowOf(ue, part = "rules")
        rulesPart(CardElement.RULES, laid, x, top, width, color, shadow, "rules")
        val tb2 = s["template"]?.get("textBackground2")
        if (tb2 != null && tb2.bool("isVisible") && tb2.bool("isFlipped")) {
            // A battlefield prints its text twice, the second upside down for the player across the table.
            val fx = w - x - width
            val fy = tb2.num("y") + tb2.num("height") / 2 - boxH / 2
            val ftop = fy + (boxH - laid.height) / 2
            val bounds = Rect.makeXYWH(fx, ftop, width, laid.height)
            scene.text(CardElement.RULES, bounds, black(color), "rules:flipped", "Rules text (upside down)") { c ->
                val n = c.save()
                c.translate(fx + width / 2, ftop + laid.height / 2)
                c.rotate(HALF_TURN)
                c.translate(-(fx + width / 2), -(ftop + laid.height / 2))
                laid.draw(c, fx, ftop, color, shadow)
                c.restoreToCount(n)
            }
        }
    }

    // Where flavour text the card hasn't got would print: a line's block at the foot of the text box.
    fun flavorSlot() {
        val le = s["flavorText"]?.takeIf { hasFlavor } ?: return
        val line = le.num("fontSize", TAG_SIZE) * LINE + FLAVOR_PAD * 2 + FLAVOR_PAD_BELOW
        val block = if (le.bool("fullHeight")) le.num("maxHeight") else line
        scene.slot("flavor", CardElement.FLAVOR, Rect.makeXYWH(le.num("x"), h - le.num("bottom") - block, le.num("width"), block))
    }

    // A text part: black text keeps off the white layer, its badges and symbols (which are coloured) get white under them.
    fun rulesPart(
        element: CardElement,
        laid: RichText.Laid,
        x: Float,
        top: Float,
        width: Float,
        color: Int,
        shadow: Shadow?,
        key: String,
    ) {
        val bounds = Rect.makeXYWH(x - 4, top - 4, width + 8, laid.height + 8)
        scene.text(element, bounds, black(color), key, element.displayName, symbols = { c ->
            laid.draw(c, x, top, color, null, RichText.Part.MARKS)
        }) { c ->
            laid.draw(c, x, top, color, shadow)
        }
    }

    // ---- The bottom line and the icons ----

    fun trashIndicator() {
        if (!trash) return
        val t = s["trashIndicator"] ?: return
        val image = icons.image(t.str("src") ?: return) ?: return
        val rect = Rect.makeXYWH(t.num("x"), t.num("y"), t.num("width"), t.num("height"))
        scene.add(CardElement.FRAME, rect, key = "frame:trash", label = "Trash marker") { c ->
            c.drawWhole(image, rect, SamplingMode.DEFAULT, SAMPLING_PAINT)
        }
    }

    fun setInfo() {
        val si = s["setInfo"] ?: return
        val words = listOf("set" to card.info.set, "info:number" to card.info.number, "info:language" to card.info.language)
            .map { (row, words) -> row to words.trim() }.filter { it.second.isNotEmpty() }
        val text = words.joinToString(" • ") { it.second }
        val size = si.num("fontSize", SET_SIZE)
        if (text.isEmpty()) {
            return scene.slot(
                "info:set",
                CardElement.INFO,
                Rect.makeXYWH(si.num("x"), si.num("y"), EMPTY_SLOT, size * LINE),
                "Set and number",
            )
        }
        val color = colorOf(si, "#fff", "info")
        val shadow = shadowOf(si, part = "info")
        val x = si.num("x")
        val y = si.num("y")
        val width = measure(text, si, size) * SET_SQUEEZE
        scene.rows["info:set"] = words.mapIndexed { i, (row, its) ->
            val before = words.take(i).joinToString("") { "${it.second} • " }
            val from = x + measure(before, si, size) * SET_SQUEEZE
            CardHitMap.Row(row, CardHitMap.Box(from, y, from + measure(its, si, size) * SET_SQUEEZE, y + size * 1.2f))
        }
        scene.text(CardElement.INFO, Rect.makeXYWH(x, y, width, size * 1.2f), black(color), "info:set", "Set and number") { c ->
            line(c, text, si, size, x, y, color, shadow, SET_SQUEEZE)
        }
    }

    fun illustrator() {
        val il = s["illustrator"] ?: return
        // The copyright is printed after the artist, a white bullet between them when it starts with one.
        val copyrightLine = card.info.copyright.replace(CardInfo.YEAR, year.toString()).trim()
        val artist = card.info.artist.trim()
        val bullet = copyrightLine.startsWith("•") && artist.isNotEmpty()
        val copyright = copyrightLine.removePrefix("•").trim()
        val lead = when {
            artist.isEmpty() -> ""
            bullet -> "$artist • "
            copyright.isEmpty() -> artist
            else -> "$artist "
        }
        // A second domain icon takes another slot from the line.
        val second = s["domainIcons"]?.takeIf { it.str("icon2") != null }?.let { ICON_SLOT + it.num("gap") } ?: 0f
        val right = w - (if (w > h) BATTLEFIELD_INFO_RIGHT else INFO_RIGHT) - second
        val size = il.num("fontSize", ILLUSTRATOR_SIZE)
        if (lead.isEmpty() && copyright.isEmpty()) {
            val box = Rect.makeLTRB(right - EMPTY_SLOT, il.num("y"), right, il.num("y") + size * LINE)
            return scene.slot("info:artist", CardElement.INFO, box, "Artist")
        }
        val leadWidth = measure(lead, il, size)
        val measured = leadWidth + measure(copyright, il, size)
        val room = right - il.num("maxX")
        val squeeze = if (room > 0 && measured > room) room / measured else 1f
        val width = measured * squeeze
        val y = il.num("y")
        val color = colorOf(il, "#fff", "info")
        // Grey, but from the VEN set on an epic or two-domain frame prints it white, like the artist.
        val white = !olderSet && (rarity == Rarity.EPIC || domains.size > 1)
        val grey = card.misc.textStyles["info"]?.color?.let(::parseColor)
            ?: if (white) Color.WHITE else COPYRIGHT_GREY
        val shadow = shadowOf(il, part = "info")
        val brushW = BRUSH_H * BRUSH_RATIO
        val showBrush = artist.isNotEmpty()
        val left = right - width
        val copyrightFrom = left + leadWidth * squeeze
        scene.rows["info:artist"] = listOfNotNull(
            CardHitMap.Row("info", CardHitMap.Box(left, y, copyrightFrom, y + size)).takeIf { artist.isNotEmpty() },
            CardHitMap.Row("info:copyright", CardHitMap.Box(copyrightFrom, y, right, y + size)).takeIf { copyright.isNotEmpty() },
        )
        scene.text(
            CardElement.INFO,
            Rect.makeLTRB(left - (if (showBrush) brushW + 3 else 0f), y, right, y + size * 1.2f),
            black(color),
            "info:artist",
            "Artist",
        ) { c ->
            if (lead.isNotEmpty()) line(c, lead, il, size, left, y, color, shadow, squeeze)
            if (copyright.isNotEmpty()) line(c, copyright, il, size, copyrightFrom, y, grey, shadow, squeeze)
            if (showBrush) {
                icons.brush?.let { brush ->
                    val rect = Rect.makeXYWH(left - 3 - brushW, y + size / 2 - BRUSH_H / 2 - 2, brushW, BRUSH_H)
                    c.drawImageRect(
                        brush,
                        rect,
                        Paint().apply {
                            colorFilter = ColorFilter.makeBlend(color, BlendMode.SRC_IN)
                            isAntiAlias =
                                true
                        },
                    )
                }
            }
        }
    }

    fun rarityIcon() {
        val r = s["rarityIcon"] ?: return
        val image = icons.rarity(card.info.rarity.name.lowercase()) ?: return
        val size = r.num("size", RARITY_SIZE)
        val rect = Rect.makeXYWH(w / 2 - size / 2, h - r.num("bottom") - size / 2, size, size)
        scene.add(CardElement.ICONS, rect, key = "icons:rarity", label = "Rarity") { c ->
            val k = min(size / image.width, size / image.height)
            val iw = image.width * k
            val ih = image.height * k
            c.drawWhole(
                image,
                Rect.makeXYWH(rect.left + (size - iw) / 2, rect.top + (size - ih) / 2, iw, ih),
                SamplingMode.DEFAULT,
                SAMPLING_PAINT,
            )
        }
    }

    fun domainIcons() {
        val p = s["domainIcons"] ?: return
        data class Icon(val glyph: String, val color: String, val background: String?, val size: Float, val dx: Float, val dy: Float)
        val list = buildList {
            p.str("icon1")?.let {
                add(
                    Icon(
                        it,
                        p.str("color") ?: "#fff",
                        p.str("backgroundColor"),
                        p.num("size"),
                        p.num("iconOffsetX"),
                        p.num("iconOffsetY"),
                    ),
                )
            }
            p.str("icon2")?.let {
                add(
                    Icon(
                        it,
                        p.str("color2") ?: p.str("color") ?: "#fff",
                        p.str("backgroundColor2") ?: p.str("backgroundColor"),
                        p.numOrNull("size2") ?: p.num("size"),
                        p.num("iconOffsetX2"),
                        p.num("iconOffsetY2"),
                    ),
                )
            }
        }
        if (list.isEmpty()) {
            val box = Rect.makeXYWH(w - p.num("right") - ICON_SLOT, p.num("y") - 6, ICON_SLOT, ICON_SLOT)
            return scene.slot("domains", CardElement.ICONS, box, "Domain icons")
        }
        val gap = p.num("gap")
        val total = list.size * ICON_SLOT + (list.size - 1) * gap
        val left = w - p.num("right") - total
        val y = p.num("y")
        val center = p.num("backgroundCenterSize", BG_CENTER) / 2
        val family = symbolFont.str("fontFamily") ?: Fonts.SYMBOLS
        scene.add(CardElement.ICONS, Rect.makeXYWH(left, y - 6, total, ICON_SLOT), key = "icons:domains", label = "Domain icons") { c ->
            list.forEachIndexed { i, icon ->
                val x = left + i * (ICON_SLOT + gap)
                icon.background?.let { bg ->
                    c.drawCircle(
                        x + ICON_SLOT / 2,
                        y + center,
                        ICON_DISC / 2,
                        Paint().apply {
                            color = parseColor(bg) ?: Color.BLACK
                            isAntiAlias =
                                true
                        },
                    )
                }
                val r = TextRun(icon.glyph, Fonts.font(family, icon.size))
                val top = y + icon.dy + (if (icon.glyph == "o") 1f else 0f)
                r.draw(
                    c,
                    x + icon.dx + (ICON_SLOT - r.width) / 2,
                    r.baselineIn(top, icon.size),
                    Paint().apply {
                        color =
                            parseColor(icon.color) ?: Color.WHITE
                        isAntiAlias = true
                    },
                )
            }
        }
    }

    companion object {

        private const val DEFAULT_FONT = 16f
        private const val DEFAULT_BACKDROP = "#00000080"
        private const val DEFAULT_FADE = 50f
        private const val DEFAULT_FIT_PADDING = 12f
        private const val MARK_SIZE = 1000f
        private const val SPLIT_DISSOLVE = 60f
        private const val CIRCLE_W = 172f
        private const val CIRCLE_H = 200f
        private const val HALF_TURN = 180f
        private const val TAU = (2 * PI).toFloat()
        private const val ACCENT_OPACITY = 0.9
        private const val BRIGHTEN = 0.8f
        private const val TYPE_SIZE = 23f
        private const val TYPE_PAD = 6f
        private const val TYPE_ROW_EXTRA = 11.5f
        private const val TYPE_TEXT_DROP = 5.75f
        private const val TAG_SIZE = 24f
        private const val TAG_SLOPE = 0.3f
        private const val TAG_BG = "#0D0E08"
        private const val DIAMOND = 6f
        private const val SQRT2 = 1.4142135f
        private const val ICON_BOX = 40f
        private const val ICON_GROWTH = 1.5f
        private const val POWER_GAP = 12f
        private const val REGULAR_CAPSULE_H = 89.874f
        private const val REGULAR_ORIGIN_X = 32.913f
        private const val REGULAR_ORIGIN_Y = 131.196f
        private const val EPIC_ORIGIN_X = 41.357f
        private const val EPIC_ORIGIN_Y = 149.989f
        private const val PILL_NOTCH = 12.2f
        private const val PILL_NOTCH_GROWTH = 1.03f
        private const val MIGHT2_SIZE = 50f
        private const val NEGATIVE_SQUEEZE = 0.85f
        private const val NEGATIVE_SHIFT = 5f
        private const val FLAVOR_PAD = 20f
        private const val FLAVOR_PAD_BELOW = 8f
        private const val BAR_SYMMETRY_SLACK = 8f
        private const val SET_SIZE = 21f
        private const val SET_SQUEEZE = 0.98f
        private const val ILLUSTRATOR_SIZE = 20f

        // Where printed cards end the artist's line: just short of the domain icons, or of a battlefield's edge.
        private const val INFO_RIGHT = 79f
        private const val BATTLEFIELD_INFO_RIGHT = 32f
        private const val COPYRIGHT_GREY = 0xFF9F9FA0.toInt()

        // The sets printed before VEN, which print some frame details differently.
        private val OLDER_SETS = setOf("OGN", "OGS", "SFD", "UNL")
        private val FIRST_SETS = setOf("OGN", "OGS")
        private const val BATTLEFIELD_NAME_SHIFT = 7f
        private const val RULES_WIDEN = 16f
        private const val BATTLEFIELD_RULES_WIDEN = -27f
        private const val BRUSH_H = 14f
        private const val BRUSH_RATIO = 50f / 46f
        private const val RARITY_SIZE = 25f
        private const val ICON_SLOT = 36f

        // The width of the slot of a field that's empty and has no width of its own in the design, and a line's height for
        // a font size.
        private const val EMPTY_SLOT = 160f

        // The type row's parts' names, by their keys.
        private val ROW_LABELS = mapOf("type:name" to "Name", "type:subtitle" to "Title", "type:tags" to "Tags")
        private const val LINE = 1.2f

        // How far a power capsule reaches above its icons.
        private const val POWER_TOP = 25f
        private const val ICON_DISC = 28f
        private const val BG_CENTER = 27f

        // The equipment band at the foot of the text box, and its notches.
        private const val BAND_X = 57f
        private const val BAND_Y = 866.234f
        private const val BAND_W = 631f
        private const val BAND_H = 93.266f
        private const val NOTCH_R = 40.85f
        private const val NOTCH_X = 14.77f
        private const val NOTCH_Y = 15.39f

        /** Where an equipment's text goes in its band. */
        private val BAND_TEXT = Rect.makeXYWH(84.5f, 870f, 456f, 87f)

        private class Pill(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float)

        private val PILL = Pill(42.857f, 151.489f, 39.35f, 61.568f, 19.675f)

        private val LAYERS = listOf("frame", "rarity", "domain")

        // The power capsule under a common's energy: three nested shapes (the frame's colour, the rarity's, the domain's).
        private val CAPSULE_TOPS =
            mapOf(
                "frame" to "M87.826,172.891c0-15.164-12.293-27.457-27.457-27.457s-27.457,12.293-27.457,27.457v.261h54.913v-.261h0Z",
                "rarity" to "M83,173.152c0-12.499-10.103-22.631-22.565-22.631h0c-12.462,0-22.565,10.132-22.565,22.631v.065h45.13v-.065Z",
                "domain" to "M80.261,172.824c0-11.128-8.964-20.15-20.022-20.15s-20.022,9.021-20.022,20.15v.459h40.043v-.459h0Z",
            )
        private val CAPSULE_BOTTOMS =
            mapOf(
                "frame" to "M87.819,193.953c0,14.977-12.287,27.117-27.445,27.117s-27.445-12.141-27.445-27.117v-.258h54.89v.258Z",
                "rarity" to
                    "M83,193.723c0,12.29-10.103,22.254-22.565,22.254h0c-12.462,0-22.565-9.963-22.565-22.254v-.035l45.13-.029v.064h0Z",
                "domain" to "M80.257,194.109c0,10.899-8.964,19.734-20.022,19.734s-20.022-8.835-20.022-19.734v-.45h40.043v.45h0Z",
            )
        private val CAPSULE_RECTS =
            mapOf(
                "frame" to Rect.makeXYWH(32.913f, 172.8f, 54.928f, 21.239f),
                "rarity" to Rect.makeXYWH(37.877f, 171.956f, 45.13f, 22.289f),
                "domain" to Rect.makeXYWH(40.225f, 171.956f, 40.043f, 22.289f),
            )

        /** The flourish joining the power capsule to the energy circle, by the card type's. */
        private class Connector(
            val data: String,
            val dx: Float = 0f,
            val dy: Float = 0f,
            val topFrame: String? = null,
            val wedge: String? = null,
        )

        private val CONNECTORS =
            mapOf(
                "unit" to Connector(
                    "M79.959" +
                        ",172.796c-.023-3.567-.889-5.792-3.562-11.747-1.696-3.78-6.708-7.797-12.511-12.448" +
                        "-5.42-4.345-11.564-9.269-16.921-15.438" +
                        "l2.266-1.967c5.179,5.964,11.21,10.798,16.532,15.063,6.105,4.894,11.93,9.816,14.311,14.413,2.955" +
                        ",5.708,2.858,7.786,2.886,12.103" +
                        "l-3,.02h0Z",
                ),
                "spell" to Connector(
                    "M42.235,163.964l-1.785-.637c.065-.183,4.285-17.632,23.716-17.615,4.016.004,7.755.478,11.376.768" +
                        ",11.696.937,20.934,1.678,28.952-2.496" +
                        "l1.385,2.661c-8.782,4.571-18.882,3.762-30.577,2.825-3.594-.288-7.313-.539-11.269-.762-17.053-.96-21.561,14.596-21.798,15.255Z",
                    dx = -1.736f,
                    dy = 3.966f,
                ),
                "gear" to Connector(
                    "M82.686" +
                        ",171.998c-.023-3.567-.889-5.792-3.562-11.747-1.696-3.78-6.708-7.797-12.511-12.448" +
                        "-5.42-4.345-10.17-9.844-15.527-16.013" +
                        "l2.217-2.152c5.179,5.964,9.864,11.558,15.186,15.823,6.105,4.894,11.93,9.816,14.311,14.413,2.955" +
                        ",5.708,2.858,7.786,2.886,12.103" +
                        "l-3,.02h0Z",
                    dx = -2.727f,
                    dy = 0.798f,
                    topFrame =
                    "M78.132,149.123c-4.32-2.834-9.484-4.487-15.036-4.487-15.164,0-27.457,12.293-27.457,27.457v.261h54.913v-.261h.001" +
                        "c0-5.703-1.739-10.999-4.716-15.388",
                    wedge = "M56.141,129.638V147.606L73.489,148.91Z",
                ),
            )

        private val SAMPLING_PAINT = Paint().apply { isAntiAlias = true }

        /** Whether [color] is black ink: dark and opaque enough that it needs no white under it. */
        internal fun black(color: Int): Boolean =
            Color.getA(color) > BLACK_ALPHA && Color.getR(color) < BLACK_LEVEL && Color.getG(color) < BLACK_LEVEL &&
                Color.getB(color) < BLACK_LEVEL

        private const val BLACK_ALPHA = 200
        private const val BLACK_LEVEL = 40

        /** `#RGB`, `#RRGGBB` or `#RRGGBBAA` as a colour; null when it isn't one. */
        internal fun parseColor(value: String): Int? {
            val t = value.trim().removePrefix("#")
            if (t.isEmpty() || t.any { !it.isLetterOrDigit() } || t.length !in setOf(3, 4, 6, 8)) return null
            if (t.any { it.lowercaseChar() !in "0123456789abcdef" }) return null
            return Textures.parse(t).toColor()
        }

        // Light and dark swapped, the hues kept: a colour inverted, then turned half way round the colour wheel.
        private fun invertLightness(brightness: Float): ColorFilter {
            val hue = floatArrayOf(
                -0.574f, 1.43f, 0.144f, 0f, 0f,
                0.426f, 0.43f, 0.144f, 0f, 0f,
                0.426f, 1.43f, -0.856f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
            val invert = ColorFilter.makeMatrix(
                ColorMatrix(-1f, 0f, 0f, 0f, 1f, 0f, -1f, 0f, 0f, 1f, 0f, 0f, -1f, 0f, 1f, 0f, 0f, 0f, 1f, 0f),
            )
            val turn = ColorFilter.makeMatrix(ColorMatrix(hue))
            val bright = ColorFilter.makeMatrix(
                ColorMatrix(brightness, 0f, 0f, 0f, 0f, 0f, brightness, 0f, 0f, 0f, 0f, 0f, brightness, 0f, 0f, 0f, 0f, 0f, 1f, 0f),
            )
            return ColorFilter.makeComposed(bright, ColorFilter.makeComposed(turn, invert))
        }
    }
}
