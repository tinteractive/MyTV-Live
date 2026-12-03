// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardRulesTest {
    private val hour = 3_600_000L
    private val now = 100 * hour
    private val film = Programme(now - hour, now + hour, "The Clockmaker")

    @Test fun aChannelWithCatchUpNamesTheProgramme() {
        val c = CardRules.card("Cinema One", film, catchUp = true, live = "Live")
        assertEquals("The Clockmaker", c.title)
        assertEquals("Cinema One", c.sub)
        assertEquals(film, c.programme)
    }

    @Test fun anyOtherChannelIsALiveCard() {
        for (c in listOf(CardRules.card("Arena 1", film, catchUp = false, live = "Live"), CardRules.card("Arena 1", null, catchUp = true, live = "Live"))) {
            assertEquals("Arena 1", c.title)
            assertEquals("Live", c.sub)
            assertNull(c.programme)
        }
    }

    @Test fun readsWhatACardAsksFor() {
        assertEquals(CardRules.Open("x1", film), CardRules.open("x1", film.start, film.stop, film.title, now))
        assertEquals(CardRules.Open("x1", null), CardRules.open("x1", 0, 0, null, now))
        assertNull(CardRules.open(null, film.start, film.stop, film.title, now))
        assertNull(CardRules.open(" ", 0, 0, null, now))
    }

    @Test fun aProgrammeThatMakesNoSenseOpensTheChannelLive() {
        // Ends before it starts, lasts for days, or has not begun: the channel, live.
        assertNull(CardRules.open("x1", now, now - hour, "a", now)!!.programme)
        assertNull(CardRules.open("x1", now - 80 * hour, now, "a", now)!!.programme)
        assertNull(CardRules.open("x1", now + hour, now + 2 * hour, "a", now)!!.programme)
        assertEquals(200, CardRules.open("x1", film.start, film.stop, "a".repeat(5000), now)!!.programme!!.title.length)
    }
}
