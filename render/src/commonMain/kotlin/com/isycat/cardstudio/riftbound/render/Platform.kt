package com.isycat.cardstudio.riftbound.render

import org.jetbrains.skia.Typeface

/** A plain sans for a font that isn't there: the system's Arial or its nearest match, or the one the web app brings. */
internal expect fun fallbackTypeface(): Typeface
