// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlacesTest {
    private val minute = 60_000L
    private val day = 24 * 60 * minute
    private val start = 100 * day
    private val film = Programme(start, start + 120 * minute, "Film")
    private val news = Programme(start + 120 * minute, start + 130 * minute, "News")
    private val now = start + day

    @Test fun halfWayIsRemembered() {
        val l = Places.left(emptyList(), "nl|one", film, 34 * minute, now)
        assertEquals(34 * minute, Places.of(l, "nl|one", film))
        assertNull(Places.of(l, "nl|two", film))
        assertNull(Places.of(l, "nl|one", news))
    }

    @Test fun theLastPlaceCounts() {
        var l = Places.left(emptyList(), "a", film, 34 * minute, now)
        l = Places.left(l, "a", film, 60 * minute, now)
        assertEquals(1, l.size)
        assertEquals(60 * minute, Places.of(l, "a", film))
    }

    @Test fun theFirstMinutesAndTheEndAreNot() {
        val l = Places.left(emptyList(), "a", film, 34 * minute, now)
        assertNull(Places.of(Places.left(l, "a", film, minute, now), "a", film))
        // 120 minutes: watched with less than 6 left.
        assertEquals(113 * minute, Places.of(Places.left(l, "a", film, 113 * minute, now), "a", film))
        assertNull(Places.of(Places.left(l, "a", film, 115 * minute, now), "a", film))
    }

    @Test fun aShortProgrammeKeepsAPlaceToo() {
        assertEquals(5 * minute, Places.of(Places.left(emptyList(), "a", news, 5 * minute, now), "a", news))
        assertNull(Places.of(Places.left(emptyList(), "a", news, 9 * minute, now), "a", news))
    }

    @Test fun aProgrammeThatNowEndsEarlierIsWatched() {
        val l = Places.left(emptyList(), "a", film, 100 * minute, now)
        assertNull(Places.of(l, "a", film.copy(stop = start + 90 * minute)))
    }

    @Test fun oldOnesAreForgottenAndTheListStaysShort() {
        var l = Places.left(emptyList(), "a", film, 34 * minute, now)
        l = Places.left(l, "b", Programme(start + 40 * day, start + 41 * day, "x"), 34 * minute, start + 41 * day)
        assertEquals(listOf("b"), l.map { it.channel })
        for (i in 1..150) l = Places.left(l, "c$i", film, 34 * minute, now)
        assertEquals(100, l.size)
        assertEquals("c150", l.first().channel)
    }

    @Test fun writtenAndReadBack() {
        val l = Places.left(emptyList(), "nl|one", film, 34 * minute, now)
        assertEquals(l, Places.read(Places.write(l)))
        assertEquals(emptyList<Place>(), Places.read(null))
        assertEquals(emptyList<Place>(), Places.read("{"))
        assertEquals(emptyList<Place>(), Places.read("[{\"channel\":\"\",\"start\":1,\"at\":999999},{\"channel\":\"a\",\"start\":1,\"at\":-5}]"))
    }
}
