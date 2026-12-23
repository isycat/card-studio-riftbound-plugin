package com.isycat.cardstudio.riftbound.render

import com.isycat.cardstudio.kit.io.BundledFiles
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.Typeface

internal actual fun fallbackTypeface(): Typeface =
    BundledFiles.read(BundledFiles.FALLBACK_FONT)?.let { runCatching { FontMgr.default.makeFromData(Data.makeFromBytes(it)) }.getOrNull() }
        ?: Typeface.makeEmpty()
