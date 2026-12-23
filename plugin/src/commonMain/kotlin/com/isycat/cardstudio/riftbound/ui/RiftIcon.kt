package com.isycat.cardstudio.riftbound.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * The tab's icon: a rune stone, a diamond with a rift through it, in Material's 24dp grid so it sits among the rail's
 * Material icons. One colour (tinted by the rail like the others).
 */
val RiftIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Rift", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        // The stone's outline: a diamond with a diamond cut out of it.
        path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
            moveTo(12f, 1.5f)
            lineTo(21.5f, 12f)
            lineTo(12f, 22.5f)
            lineTo(2.5f, 12f)
            close()
            moveTo(12f, 4.6f)
            lineTo(6.3f, 12f)
            lineTo(12f, 19.4f)
            lineTo(17.7f, 12f)
            close()
        }
        // The rift: a jagged stroke down the middle.
        path(fill = SolidColor(Color.Black)) {
            moveTo(12.9f, 6.6f)
            lineTo(10.4f, 11.6f)
            lineTo(12.6f, 12.4f)
            lineTo(11.1f, 17.4f)
            lineTo(14.1f, 11.6f)
            lineTo(11.9f, 10.9f)
            lineTo(13.9f, 6.6f)
            close()
        }
    }.build()
}
