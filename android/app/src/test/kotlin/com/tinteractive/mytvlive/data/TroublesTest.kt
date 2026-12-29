// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TroublesTest {
    private val day = 24 * 3600_000L
    private fun channel(n: Int) = Channel("x:$n", "NL| Example $n", "NL", "$n")
    private val a = channel(1)
    private val b = channel(2)
    private val c = channel(3)
    private var saved: String? = null
    private fun troubles(playlist: String = "p") = Troubles(playlist, saved) { saved = it }

    @Test fun theOneThatStutteredGoesLastForADay() {
        troubles().mark(listOf(a), 0)
        assertEquals(listOf(b, c, a), troubles().order(listOf(a, b, c), day - 1))
        assertEquals(listOf(a, b, c), troubles().order(listOf(a, b, c), day + 1))
    }

    @Test fun theSecondTimeForAWeek() {
        troubles().mark(listOf(a), 0)
        troubles().mark(listOf(a), 2 * day)
        assertEquals(listOf(b, a), troubles().order(listOf(a, b), 8 * day))
        assertEquals(listOf(a, b), troubles().order(listOf(a, b), 10 * day))
    }

    @Test fun theWorstOneComesLast() {
        val t = troubles()
        t.mark(listOf(a, b), 0)
        t.mark(listOf(a), 1)
        assertEquals(listOf(c, b, a), t.order(listOf(a, b, c), 2))
    }

    @Test fun forgottenAfterAMonth() {
        troubles().mark(listOf(a), 0)
        troubles().mark(listOf(b), 40 * day)
        troubles().mark(listOf(a), 40 * day)
        assertEquals(listOf(a, c), troubles().order(listOf(a, c), 42 * day))
    }

    @Test fun anotherSubscriptionIsNotTouched() {
        troubles().mark(listOf(a), 0)
        assertEquals(listOf(a, b), troubles("other").order(listOf(a, b), 1))
    }

    @Test fun noNamesOrAddressesAreKept() {
        val m3u = Channel("http://tv.example/live/user/secret/1.ts", "Example", "NL", "http://tv.example/live/user/secret/1.ts")
        troubles().mark(listOf(m3u), 0)
        assertFalse(saved.orEmpty().contains("secret"))
        assertFalse(saved.orEmpty().contains("example", ignoreCase = true))
    }

    @Test fun damagedDataIsIgnored() {
        saved = "{\"x\":3"
        assertEquals(listOf(a, b), troubles().order(listOf(a, b), 1))
    }
}
