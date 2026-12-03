// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemindersTest {
    private val minute = 60_000L
    private val t = 1_000 * minute
    private val film = Reminder("c1", t, "The Clockmaker")
    private val news = Reminder("c2", t + 30 * minute, "Evening Edition")

    @Test fun setsAndRemoves() {
        val one = Reminders.toggle(emptyList(), news)
        val two = Reminders.toggle(one, film)
        assertEquals(listOf(film, news), two)
        assertTrue(Reminders.has(two, "c1", t))
        assertEquals(listOf(news), Reminders.toggle(two, film))
        assertFalse(Reminders.has(one, "c1", t))
    }

    @Test fun isSaidTwoMinutesBeforeAndNotLongAfter() {
        val list = listOf(film, news)
        assertNull(Reminders.due(list, t - 3 * minute))
        assertEquals(film, Reminders.due(list, t - 2 * minute))
        assertEquals(film, Reminders.due(list, t + 4 * minute))
        assertNull(Reminders.due(list, t + 5 * minute))
        // Said once; one that was missed goes too.
        assertEquals(listOf(news), Reminders.after(list, film, t))
        assertEquals(emptyList<Reminder>(), Reminders.after(list, null, t + 40 * minute))
    }

    @Test fun survivesBeingStored() {
        assertEquals(listOf(film, news), Reminders.read(Reminders.write(listOf(film, news))))
        assertEquals(emptyList<Reminder>(), Reminders.read("not json"))
        assertEquals(emptyList<Reminder>(), Reminders.read("""[{"channel":"","start":5},{"channel":"x","start":0}]"""))
    }
}
