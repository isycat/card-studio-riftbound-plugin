package com.isycat.cardstudio.riftbound.ui

import com.isycat.cardstudio.riftbound.model.Domain
import kotlin.test.Test
import kotlin.test.assertEquals

class DomainsTest {
    private val now = listOf(Domain.entries[2], Domain.entries[0])
    private val third = Domain.entries[1]

    @Test
    fun `the first stays the main colour, and past two the newest replaces the second`() {
        assertEquals(listOf(now[0], third), domainsAfter(now, now.toSet() + third, most = 2))
        assertEquals(listOf(now[1]), domainsAfter(now, setOf(now[1]), most = 2))
        assertEquals(listOf(now[1], third), domainsAfter(listOf(now[1]), setOf(now[1], third), most = 2))
    }

    @Test
    fun `there is always one, and a rune has one`() {
        assertEquals(listOf(third), domainsAfter(listOf(third), emptySet(), most = 2))
        assertEquals(listOf(third), domainsAfter(listOf(now[0]), setOf(now[0], third), most = 1))
    }
}
