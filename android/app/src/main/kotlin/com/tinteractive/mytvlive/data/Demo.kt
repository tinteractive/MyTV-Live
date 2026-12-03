// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

/**
 * A demo subscription, to try the app without a provider: made-up channels with a made-up TV guide, all playing the
 * same open-licence film (Big Buck Bunny by the Blender Foundation, CC BY 3.0). Nothing is fetched to build it; only
 * playing a channel connects to the film's test stream.
 */
object Demo {
    const val NAME = "Demo"

    /** The guide's address in [LoadResult.epgUrls]: not fetched, [guide] makes it. */
    const val GUIDE = "demo:guide"

    private const val FILM = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 24 * HOUR_MS
    private const val DAYS_BACK = 2
    private const val DAYS_AHEAD = 3
    private const val ABOUT = "A demo programme. The film that plays is Big Buck Bunny, an open-licence work by the Blender Foundation."

    private class Station(val group: String, val name: String, val catchUp: Boolean)

    private val STATIONS = listOf(
        Station("News", "Harbour News", true), Station("News", "Daily Brief", true), Station("News", "World Desk", false), Station("News", "Metro 24", false),
        Station("Films", "Cinema One", true), Station("Films", "Matinee", true), Station("Films", "Late Movie", false), Station("Films", "Classics", false),
        Station("Nature", "Wild Planet", true), Station("Nature", "Blue Ocean", true), Station("Nature", "Summit", false), Station("Nature", "Cosmos Lab", false),
        Station("Sport", "Arena 1", false), Station("Sport", "Arena 2", false), Station("Sport", "Velo", false), Station("Sport", "Court Side", false),
        Station("Kids", "Pip & Co", true), Station("Kids", "Story Time", false),
        Station("Music", "Vinyl", false), Station("Music", "Live Stage", false),
    )

    private val SHOWS = mapOf(
        "News" to listOf("Morning Report", "The Harbour Hour", "World at Noon", "Weather and Tides", "Evening Edition", "Press Review", "Night Desk"),
        "Films" to listOf("Big Buck Bunny", "The Long Road Home", "A Quiet Summer", "Northern Lights", "The Clockmaker"),
        "Nature" to listOf("Big Buck Bunny", "Rivers of Ice", "The Secret Forest", "Islands in the Wind", "Under the Reef", "Night Skies"),
        "Sport" to listOf("Match Day Live", "The Climb", "Track and Field", "Game Review", "Coast to Coast Rally", "Final Whistle"),
        "Kids" to listOf("Big Buck Bunny", "Pip Builds a Boat", "Story Corner", "Little Explorers", "Sing Along"),
        "Music" to listOf("Live from the Hall", "Vinyl Hour", "Acoustic Sessions", "New Voices", "Late Night Jazz"),
    )
    private val LENGTHS = longArrayOf(30, 45, 60, 90, 30, 60)
    private val GENRES = mapOf("News" to "News", "Films" to "Film", "Nature" to "Nature", "Sport" to "Sport", "Kids" to "Children", "Music" to "Music")

    private fun idOf(name: String) = "demo." + name.lowercase().filter { it.isLetterOrDigit() }

    fun load(): LoadResult = LoadResult(
        STATIONS.mapIndexed { i, s ->
            Channel(key = idOf(s.name), name = s.name, group = s.group, stream = FILM, epgId = idOf(s.name), number = i + 1,
                catchUp = if (s.catchUp) CatchUp(days = DAYS_BACK, mode = "shift") else null)
        },
        epgUrls = listOf(GUIDE),
    )

    /**
     * The guide around [now]: the same programmes whenever it is made (they follow from the channel's name and the
     * day), from two days back to three days ahead.
     */
    fun guide(now: Long): Guide {
        val first = (now / DAY_MS - DAYS_BACK) * DAY_MS
        val end = first + (DAYS_BACK + DAYS_AHEAD + 1) * DAY_MS
        val byChannel = STATIONS.associate { s ->
            val shows = SHOWS.getValue(s.group)
            val list = ArrayList<Programme>()
            var t = first
            // A step that depends on the channel and the day, so two channels do not show the same evening.
            var n = (s.name.hashCode().toLong() and 0x7fffffff) + first / DAY_MS
            while (t < end) {
                val length = LENGTHS[(n % LENGTHS.size).toInt()] * 60_000L
                list += Programme(t, t + length, shows[(n % shows.size).toInt()], ABOUT, GENRES.getValue(s.group))
                t += length
                n = (n * 1_103_515_245L + 12_345L) and 0x7fffffff
            }
            idOf(s.name) to list
        }
        return Guide(byChannel, STATIONS.associate { Lineup.matchKey(it.name) to idOf(it.name) }, now)
    }
}
