// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.xmlpull.v1.XmlPullParser
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * One programme: times in epoch millis. [genre]: the guide's first category for it ("Film", "Sport"), when it gives
 * one; [episode]: "season.episode" or the episode's number, when the guide numbers them ([Follows.number]).
 */
data class Programme(val start: Long, val stop: Long, val title: String, val desc: String = "", val genre: String = "", val episode: String = "")

/**
 * The TV guide for the channels shown: programmes per guide channel id, and the guide's channel names (as
 * [Lineup.matchKey]) to find a channel without a guide id. [fetchedAt]: when it was downloaded.
 */
class Guide(val byChannel: Map<String, List<Programme>>, val idByName: Map<String, String>, val fetchedAt: Long) {
    fun programmes(epgId: String, name: String): List<Programme> =
        byChannel[epgId] ?: idByName[Lineup.matchKey(name)]?.let { byChannel[it] } ?: emptyList()

    /** What is on at [time], and what follows. */
    fun nowAndNext(epgId: String, name: String, time: Long): Pair<Programme?, Programme?> {
        val list = programmes(epgId, name)
        val i = list.indexOfFirst { time < it.stop }
        if (i < 0) return null to null
        val p = list[i]
        return if (p.start <= time) p to list.getOrNull(i + 1) else null to p
    }

    fun write(out: OutputStream) {
        val d = DataOutputStream(out)
        d.writeInt(VERSION); d.writeLong(fetchedAt)
        d.writeInt(idByName.size)
        idByName.forEach { (n, id) -> d.writeUTF(n); d.writeUTF(id) }
        d.writeInt(byChannel.size)
        byChannel.forEach { (id, list) ->
            d.writeUTF(id); d.writeInt(list.size)
            list.forEach { p -> d.writeLong(p.start); d.writeLong(p.stop); d.writeUTF(p.title); d.writeUTF(p.desc); d.writeUTF(p.genre); d.writeUTF(p.episode) }
        }
        d.flush()
    }

    companion object {
        /** 2: with the genre; 3: with the episode. A guide kept by an earlier version is still read, without those. */
        private const val VERSION = 3
        private const val WITH_GENRE = 2
        private const val FIRST = 1

        fun read(input: InputStream): Guide? {
            val d = DataInputStream(input)
            val version = d.readInt()
            if (version !in FIRST..VERSION) return null
            val at = d.readLong()
            val names = HashMap<String, String>()
            repeat(d.readInt()) { names[d.readUTF()] = d.readUTF() }
            val by = HashMap<String, List<Programme>>()
            repeat(d.readInt()) {
                val id = d.readUTF()
                by[id] = List(d.readInt()) {
                    Programme(d.readLong(), d.readLong(), d.readUTF(), d.readUTF(), if (version >= WITH_GENRE) d.readUTF() else "", if (version >= VERSION) d.readUTF() else "")
                }
            }
            return Guide(by, names, at)
        }
    }
}

/**
 * Reads an XMLTV guide (often tens of megabytes) as a stream, keeping only the [wantedIds] channels, the channels whose
 * name is one of [wantedNames] ([Lineup.matchKey] form) and programmes between [from] and [to].
 */
object XmlTv {
    private const val MAX_DESC = 600
    private const val MAX_GENRE = 40

    fun parse(input: InputStream, parser: XmlPullParser, wantedIds: Set<String>, wantedNames: Set<String>, from: Long, to: Long, now: Long): Guide {
        parser.setInput(input, null)
        val idByName = HashMap<String, String>()
        // The guide ids matched by name (looked up for every programme: a set, not a search through the map).
        val matchedIds = HashSet<String>()
        val byChannel = HashMap<String, MutableList<Programme>>()
        var channelId: String? = null
        // The programme being read: its channel (null = not wanted), times, title and description.
        var progChannel: String? = null
        var start = 0L
        var stop = 0L
        var title = ""
        var desc = ""
        var genre = ""
        var episode = ""
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "channel" -> channelId = parser.getAttributeValue(null, "id")
                    "display-name" -> channelId?.let { id ->
                        val n = Lineup.matchKey(parser.nextText())
                        if (n in wantedNames && idByName.putIfAbsent(n, id) == null) matchedIds += id
                    }
                    "programme" -> {
                        val id = parser.getAttributeValue(null, "channel").orEmpty()
                        start = time(parser.getAttributeValue(null, "start"))
                        stop = time(parser.getAttributeValue(null, "stop"))
                        progChannel = id.takeIf { (it in wantedIds || it in matchedIds) && stop > from && start < to && start > 0 }
                        title = ""; desc = ""; genre = ""; episode = ""
                    }
                    "title" -> if (progChannel != null && title.isEmpty()) title = parser.nextText().trim()
                    "desc" -> if (progChannel != null && desc.isEmpty()) desc = parser.nextText().trim().take(MAX_DESC)
                    "category" -> if (progChannel != null && genre.isEmpty()) genre = parser.nextText().trim().take(MAX_GENRE)
                    "episode-num" -> if (progChannel != null && episode.isEmpty()) {
                        val system = parser.getAttributeValue(null, "system").orEmpty()
                        episode = Follows.number(system, parser.nextText())
                    }
                }
            } else if (event == XmlPullParser.END_TAG) {
                when (parser.name) {
                    "channel" -> channelId = null
                    "programme" -> progChannel?.let { id -> byChannel.getOrPut(id) { ArrayList() } += Programme(start, if (stop > start) stop else start, title, desc, genre, episode) }
                }
            }
            event = parser.next()
        }
        // In time order, overlaps and doubles removed (a later programme cuts the one before short).
        val clean = byChannel.mapValues { (_, list) ->
            val sorted = list.sortedBy { it.start }.distinctBy { it.start }
            sorted.zipWithNext { a, b -> if (a.stop > b.start) a.copy(stop = b.start) else a } + sorted.takeLast(1)
        }
        return Guide(clean, idByName, now)
    }

    /** "20261130200000 +0100" → epoch millis (0 when unreadable). */
    fun time(s: String?): Long {
        if (s == null || s.length < DATE_DIGITS) return 0L
        return runCatching {
            val y = s.substring(0, 4).toInt(); val mo = s.substring(4, 6).toInt(); val d = s.substring(6, 8).toInt()
            val h = s.substring(8, 10).toInt(); val mi = s.substring(10, 12).toInt(); val se = s.substring(12, 14).toInt()
            val utc = java.time.LocalDateTime.of(y, mo, d, h, mi, se).toEpochSecond(java.time.ZoneOffset.UTC) * 1000
            val off = s.substring(DATE_DIGITS).trim()
            val offsetMs = if (off.length >= 5 && (off[0] == '+' || off[0] == '-')) {
                val sign = if (off[0] == '-') -1 else 1
                sign * (off.substring(1, 3).toInt() * 60 + off.substring(3, 5).toInt()) * 60_000L
            } else 0L
            utc - offsetMs
        }.getOrDefault(0L)
    }

    private const val DATE_DIGITS = 14
}
