package com.isycat.cardstudio.riftbound.render

/** For a test that makes pictures or paths: Compose's graphics aren't set up before a program's first window. */
internal expect fun useComposeGraphics()

/** Whether the test runs on Linux, outside a browser. */
internal expect val runsOnLinux: Boolean
