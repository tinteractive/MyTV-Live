// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VersionWatchTest {
    private val minute = 60_000L

    /** Plays [version] and stops it three times within a minute from [at]; what the last stop says. */
    private fun VersionWatch.stutter(version: Int, at: Long): Int? {
        plays(at); assertNull(hitch(version, at + 10_000))
        plays(at + 12_000); assertNull(hitch(version, at + 20_000))
        plays(at + 22_000)
        return hitch(version, at + 30_000)
    }

    @Test fun threeStopsInAShortTimeGoToTheNextVersion() {
        assertEquals(1, VersionWatch(3).stutter(0, minute))
    }

    @Test fun aStopNowAndThenIsFine() {
        val w = VersionWatch(3)
        for (i in 1..20) {
            w.plays(i * 2 * minute)
            assertNull(w.hitch(0, i * 2 * minute + 1000))
        }
    }

    @Test fun oneStopCountsOnce() {
        val w = VersionWatch(3)
        w.plays(minute)
        // Loading, then the connection gives up, then another error: all the same stop.
        for (s in 1..5) assertNull(w.hitch(0, minute + s * 1000))
    }

    @Test fun aSingleVersionStays() {
        assertNull(VersionWatch(1).stutter(0, minute))
    }

    @Test fun theOldOneIsBlamedOnlyWhenTheNextPlaysWell() {
        val w = VersionWatch(3)
        w.stutter(0, minute)
        w.plays(2 * minute)
        assertEquals(emptyList<Int>(), w.worse(1, 4 * minute))
        assertEquals(listOf(0), w.worse(1, 5 * minute))
        // Said once.
        assertEquals(emptyList<Int>(), w.worse(1, 6 * minute))
    }

    @Test fun whenAllStutterNoneIsBlamedAndItStaysOnTheFirst() {
        val w = VersionWatch(2)
        assertEquals(1, w.stutter(0, minute))
        assertEquals(0, w.stutter(1, 2 * minute))
        assertNull(w.stutter(0, 3 * minute))
        w.plays(4 * minute)
        assertEquals(emptyList<Int>(), w.worse(0, 10 * minute))
        // Half an hour later it may try again.
        assertEquals(1, w.stutter(0, 40 * minute))
    }

    @Test fun aVersionThatDoesNotStartIsWorseToo() {
        val w = VersionWatch(3)
        w.dead(0)
        w.dead(1)
        w.plays(minute)
        assertEquals(listOf(0, 1), w.worse(2, 5 * minute))
    }

    @Test fun leavingTheAppAndComingBackIsNoStutter() {
        val w = VersionWatch(2)
        w.stutter(0, minute)
        for (i in 1..5) {
            w.plays(2 * minute + i * 10_000)
            w.paused()
            // Connecting again on return.
            assertNull(w.hitch(1, 2 * minute + i * 10_000 + 5000))
        }
        // An hour away is not an hour of playing well.
        w.plays(60 * minute)
        assertEquals(emptyList<Int>(), w.worse(1, 61 * minute))
        assertEquals(listOf(0), w.worse(1, 63 * minute))
    }

    @Test fun withoutAConnectionNoVersionIsToBlame() {
        val w = VersionWatch(3)
        w.dead(0)
        w.dead(1)
        w.nothingPlays()
        w.plays(minute)
        assertEquals(emptyList<Int>(), w.worse(0, 5 * minute))
    }
}
