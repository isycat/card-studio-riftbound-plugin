package com.isycat.cardstudio.riftbound.render

import kotlin.math.roundToInt

/**
 * A layered file's layers cut to the card's rounded corners so that, stacked as the files stack them (each over the ones
 * before it, source over), they come out as the flat card, which is drawn whole and cut once ([CardScene.draw]). Cut one
 * by one, each layer's soft edge would let a little of the layers under it through along the curve. There, from the top
 * down, a layer keeps the share of its opacity that shows in the flat card: the card's coverage, times what the layers
 * above let through as drawn, over what they let through as cut. Under an opaque layer that's nothing, so the layers
 * below are cleared there, and the topmost layer takes the soft edge.
 */
internal object LayerCorners {
    /**
     * The card's coverage in a [size] x [size] box of pixels at one of its corners, its top left at ([left], [top]): 0
     * (clear) to 255 (solid), rows top to bottom.
     */
    class Box(val left: Int, val top: Int, val size: Int, val coverage: IntArray)

    /** Cuts [pictures] (the bottom one first, drawn without their corners cut) to the card in [boxes], in place. */
    fun cut(pictures: List<PartPicture>, boxes: List<Box>) = boxes.forEach { box ->
        val throughDrawn = FloatArray(box.size * box.size) { 1f }
        val throughCut = FloatArray(box.size * box.size) { 1f }
        pictures.asReversed().forEach { cut(it, box, throughDrawn, throughCut) }
    }

    // Cuts [picture] where it meets [box], given what the pictures above let through there as drawn ([throughDrawn])
    // and as cut ([throughCut]), and adds its own share to both.
    private fun cut(picture: PartPicture, box: Box, throughDrawn: FloatArray, throughCut: FloatArray) {
        val left = maxOf(box.left, picture.left)
        val right = minOf(box.left + box.size, picture.left + picture.width)
        val top = maxOf(box.top, picture.top)
        val bottom = minOf(box.top + box.size, picture.top + picture.height)
        for (y in top until bottom) {
            for (x in left until right) {
                val i = (y - box.top) * box.size + (x - box.left)
                val coverage = box.coverage[i]
                val p = ((y - picture.top) * picture.width + (x - picture.left)) * CHANNELS + ALPHA
                val alpha = picture.rgba[p].toInt() and FULL
                if (coverage == FULL || alpha == 0) continue
                val kept = if (coverage == 0 || throughCut[i] <= 0f) {
                    0
                } else {
                    (alpha * coverage / MAX * throughDrawn[i] / throughCut[i]).roundToInt().coerceIn(0, alpha)
                }
                picture.rgba[p] = kept.toByte()
                throughDrawn[i] *= 1 - alpha / MAX
                throughCut[i] *= 1 - kept / MAX
            }
        }
    }

    private const val CHANNELS = 4
    private const val ALPHA = 3
    private const val FULL = 0xFF
    private const val MAX = 255f
}
