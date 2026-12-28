// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {
    private val min = 60_000L

    @Test fun countsDown() {
        val t = SleepTimer.of(30, now = 5 * min)
        assertEquals(30 * min, t.left(5 * min))
        assertEquals(29 * min, t.untilNotice(5 * min))
        assertEquals(0, t.untilNotice(34 * min))
        assertEquals(0, t.left(40 * min))
    }

    @Test fun endOfProgramme() {
        // The clock and the running time are not the same number.
        val t = SleepTimer.untilEnd(stop = 1_000 * min, wallNow = 975 * min, now = 7 * min)!!
        assertEquals(32 * min, t.endsAt)
        assertNull(t.minutes)
        assertNull(SleepTimer.untilEnd(stop = 1_000 * min, wallNow = 999 * min, now = 0))
        assertNull(SleepTimer.untilEnd(stop = 1_000 * min, wallNow = 1_010 * min, now = 0))
    }

    @Test fun staleAfterStandby() {
        val t = SleepTimer.of(60, now = 0)
        assertFalse(t.isStale(30 * min))
        assertTrue(t.isStale(59 * min))
        assertTrue(t.isStale(600 * min))
    }
}
