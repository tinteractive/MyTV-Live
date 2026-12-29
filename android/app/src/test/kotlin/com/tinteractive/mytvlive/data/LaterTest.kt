// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LaterTest {
    private val hour = 3600_000L
    private val day = 24 * hour
    private val start = 100 * day
    private val film = Programme(start, start + 2 * hour, "Film")
    private val news = Programme(start + 2 * hour, start + 3 * hour, "News")

    @Test fun keptAndTakenOut() {
        val l = Later.toggle(emptyList(), "a", film)
        assertEquals(listOf(Saved("a", film.start, film.stop, "Film")), l)
        assertEquals(2, Later.toggle(l, "b", film).size)
        assertTrue(Later.toggle(l, "a", film).isEmpty())
    }

    @Test fun theOldestMakeRoom() {
        var l = emptyList<Saved>()
        for (i in 1..120) l = Later.toggle(l, "a", Programme(start + i * hour, start + (i + 1) * hour, "x$i"))
        assertEquals(100, l.size)
        assertEquals("x21", l.first().title)
        assertEquals("x120", l.last().title)
    }

    @Test fun goneWithTheArchive() {
        val l = Later.toggle(emptyList(), "a", film)
        val week = { _: String -> 7 }
        assertEquals(l, Later.tidy(l, start + 7 * day - 1, week))
        assertTrue(Later.tidy(l, start + 7 * day, week).isEmpty())
        // Still to come.
        assertEquals(l, Later.tidy(l, start - 3 * day, week))
    }

    @Test fun aChannelThatIsNotThereNowKeepsItsProgrammesForAMonth() {
        val l = Later.toggle(emptyList(), "a", film)
        assertEquals(l, Later.tidy(l, start + 30 * day) { null })
        assertTrue(Later.tidy(l, start + 31 * day) { null }.isEmpty())
    }

    @Test fun aProgrammeThatMovedIsFollowed() {
        val l = Later.toggle(emptyList(), "a", film)
        val late = film.copy(start = film.start + hour / 2, stop = film.stop + hour / 2)
        val repeat = film.copy(start = film.start + 5 * hour, stop = film.stop + 5 * hour)
        assertEquals(listOf(Saved("a", late.start, late.stop, "Film")), Later.moved(l) { listOf(repeat, late, news) })
        // Only a repeat, another programme at that time, or no guide: as it was.
        assertEquals(l, Later.moved(l) { listOf(repeat) })
        assertEquals(l, Later.moved(l) { listOf(news.copy(start = film.start)) })
        assertEquals(l, Later.moved(l) { emptyList() })
    }

    @Test fun aNewEndIsTakenOver() {
        val l = Later.toggle(emptyList(), "a", film)
        assertEquals(film.stop + hour, Later.moved(l) { listOf(film.copy(stop = film.stop + hour)) }.single().stop)
    }

    @Test fun writtenAndReadBack() {
        val l = Later.toggle(Later.toggle(emptyList(), "nl|one", film), "nl|two", news)
        assertEquals(l, Later.read(Later.write(l)))
        assertEquals(emptyList<Saved>(), Later.read(null))
        assertEquals(emptyList<Saved>(), Later.read("{"))
        assertEquals(emptyList<Saved>(), Later.read("[{\"channel\":\"a\",\"start\":5,\"stop\":4,\"title\":\"x\"},{\"channel\":\"a\",\"start\":5,\"stop\":9}]"))
    }
}
