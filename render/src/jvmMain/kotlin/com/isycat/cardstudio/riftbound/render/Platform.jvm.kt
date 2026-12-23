package com.isycat.cardstudio.riftbound.render

import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Typeface

internal actual fun fallbackTypeface(): Typeface = listOf("Arial", "Liberation Sans", "DejaVu Sans").firstNotNullOfOrNull {
    FontMgr.default.matchFamilyStyle(it, FontStyle.NORMAL)
}
    ?: FontMgr.default.legacyMakeTypeface("", FontStyle.NORMAL)
    ?: Typeface.makeEmpty()
