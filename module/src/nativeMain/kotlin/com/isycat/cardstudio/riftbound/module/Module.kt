@file:OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)

package com.isycat.cardstudio.riftbound.module

import com.isycat.cardstudio.modules.entry.openModule
import com.isycat.cardstudio.riftbound.plugin.RiftboundModule
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.experimental.ExperimentalNativeApi

/** What a program calls as it loads the library. */
@CName("ditto_module")
fun module(target: COpaquePointer?, receive: COpaquePointer?): COpaquePointer? = openModule(target, receive) { RiftboundModule() }
