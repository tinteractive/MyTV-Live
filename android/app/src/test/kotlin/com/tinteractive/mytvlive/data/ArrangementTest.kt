// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArrangementTest {
    private val provider = listOf("a", "b", "c", "d", "e")

    @Test fun nothingArrangedKeepsTheProvidersOrder() {
        assertEquals(provider to emptyList<String>(), Arrangement().apply(provider) { it })
    }

    @Test fun arrangedFirstThenNewOnesInTheProvidersOrder() {
        // "b" and "e" were arranged; "x" is gone from the provider's list; the rest is new.
        val a = Arrangement(order = listOf("e", "x", "b"))
        assertEquals(listOf("e", "b", "a", "c", "d"), a.apply(provider) { it }.first)
    }

    @Test fun switchedOffChannelsAreSplitOff() {
        val (shown, off) = Arrangement(order = listOf("e", "d"), off = setOf("d", "a")).apply(provider) { it }
        assertEquals(listOf("e", "b", "c"), shown)
        assertEquals(listOf("d", "a"), off)
    }

    @Test fun jsonRoundTrip() {
        val a = Arrangement(listOf("e", "b"), setOf("c"), listOf(Arrangement.OwnGroup("Sport", listOf("b", "d"))))
        assertEquals(a, Arrangement.parse(a.toJson()))
        assertNull(Arrangement.parse("not json"))
    }
}
