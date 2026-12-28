// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FollowsTest {
    private val hour = 3_600_000L
    private fun p(start: Int, title: String, episode: String = "") = Programme(start * hour, (start + 1) * hour, title, episode = episode)

    @Test fun episodesOfOneShowHaveOneKey() {
        val same = listOf("Het Dorp", "Het Dorp S2 E5", "Het Dorp S02E05", "Het Dorp (5/12)", "Het Dorp (5)", "Het Dorp afl. 5", "Het dorp - Aflevering 12",
            "Het Dorp: Seizoen 3, afl. 4", "Het Dorp (herh.)", "Het Dorp ᴺᵉʷ")
        assertEquals(setOf("het dorp"), same.map(Follows::key).toSet())
        assertEquals(Follows.key("Het Weer"), Follows.key("Het Weer 19:55"))
        assertEquals("la serie", Follows.key("La Série - Épisode 3"))
        assertEquals("der hof", Follows.key("Der Hof, Folge 112"))
    }

    @Test fun numbersThatBelongToTheTitleStay() {
        assertEquals("24", Follows.key("24"))
        assertEquals("studio 5", Follows.key("Studio 5"))
        assertNotEquals(Follows.key("The War (2019)"), Follows.key("The War (1998)"))
        assertNotEquals(Follows.key("Het Dorp"), Follows.key("Het Dorp Extra"))
        assertEquals("part 2", Follows.key("Part 2"))
    }

    @Test fun readsEpisodeNumbers() {
        assertEquals("2.5", Follows.number("xmltv_ns", "1.4.0/1"))
        assertEquals("5", Follows.number("xmltv_ns", ".4."))
        assertEquals("", Follows.number("xmltv_ns", ". ."))
        assertEquals("2.5", Follows.number("onscreen", "S2 E5"))
        assertEquals("12", Follows.number("onscreen", "E12"))
        assertEquals("", Follows.number("dd_progid", "EP01234567.0012"))
        assertEquals("2.5", Follows.episode(p(1, "Het Dorp S02E05")))
        assertEquals("5", Follows.episode(p(1, "Het Dorp (5/12)")))
        assertEquals("", Follows.episode(p(1, "Het Dorp")))
    }

    @Test fun repeatsAreLeftOut() {
        val f = Follow("c", "Het Dorp")
        val list = listOf(p(10, "Het Dorp", "1.1"), p(12, "Nieuws"), p(14, "Het Dorp", "1.1"), p(34, "Het Dorp", "1.2"), p(38, "Het Dorp", "1.2"))
        assertEquals(setOf(10 * hour, 34 * hour), Follows.starts(f, list, 9 * hour))
        // The first one was missed: its repeat is worth telling about.
        assertEquals(setOf(14 * hour, 34 * hour), Follows.starts(f, list, 12 * hour))
        // Told about, so the repeat is not.
        assertEquals(setOf(34 * hour), Follows.starts(Follows.told(f, list[0]), list, 12 * hour))
    }

    @Test fun oneNumberForEveryEditionMeansNothing() {
        val news = listOf(p(10, "Nieuws", "1.1"), p(12, "Nieuws", "1.1"), p(14, "Nieuws", "1.1"))
        assertEquals(3, Follows.starts(Follow("c", "Nieuws"), news, 9 * hour).size)
        assertEquals(3, Follows.starts(Follow("c", "Nieuws"), news.map { it.copy(episode = "") }, 9 * hour).size)
    }

    @Test fun keptAndFound() {
        val list = Follows.add(emptyList(), Follow("c", "Het Dorp (1/8)", mapOf("1" to 5L)))
        assertEquals(list, Follows.read(Follows.write(list)))
        assertEquals(list, Follows.add(list, Follow("c", "Het Dorp (2/8)")))
        assertEquals(list[0], Follows.of(list, "c", "Het Dorp (7/8)"))
        assertNull(Follows.of(list, "d", "Het Dorp"))
        assertEquals(emptyList<Follow>(), Follows.read("nonsense"))
        assertEquals(emptyList<Follow>(), Follows.read(null))
    }
}
