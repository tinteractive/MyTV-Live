// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/**
 * A programme the viewer follows: every episode on [channel] gives a reminder. [title] is what they chose it by,
 * [seen] the episode numbers already told about (with when they were on), so a repeat is not told again.
 */
data class Follow(val channel: String, val title: String, val seen: Map<String, Long> = emptyMap())

/** Which programmes are the same show, and which are episodes to tell about. Plain rules, no Android in them. */
object Follows {
    private const val MAX = 50
    private const val MAX_SEEN = 40
    private const val MAX_TEXT = 200
    /** The same number again within this time is a repeat; later it may be another season. */
    private const val REPEAT_MS = 30 * 24 * 60 * 60_000L

    /** Small raised letters some guides add ("ᴺᵉʷ", "ᴸᶦᵛᵉ"). */
    private val RAISED = Regex("[\\u02B0-\\u02B8\\u1D2C-\\u1D6A\\u1D9B-\\u1DBF]+")
    private val MARKS = Regex("\\p{Mn}+")
    private const val EPISODE_WORD = "afl|aflevering|deel|ep|eps|episode|episodio|episódio|épisode|folge|teil|puntata|capítulo|capitulo|cap|part"
    private const val SEASON_WORD = "s|seizoen|season|staffel|saison|temporada|stagione"
    /** "S2 E5", "s02e05", "Seizoen 2 afl. 5". */
    private val SEASON_EPISODE = Regex("(?iu)(?<![\\p{L}\\p{N}])(?:$SEASON_WORD)\\.?\\s?(\\d{1,2})[\\s,:.-]*(?:e|$EPISODE_WORD)\\.?\\s?(\\d{1,4})(?![\\p{L}\\p{N}])")
    /** "afl. 5", "Folge 12", "ep 3/8". */
    private val EPISODE = Regex("(?iu)(?<![\\p{L}\\p{N}])(?:$EPISODE_WORD)\\.?\\s?(\\d{1,4})(?:\\s?/\\s?\\d{1,4})?(?![\\p{L}\\p{N}])")
    /** "(5/12)", "(5)"; a year in brackets is part of the title. */
    private val BRACKETS = Regex("\\(\\s*(\\d{1,3})\\s*(?:/\\s*\\d{1,3}\\s*)?\\)")
    private val SEASON = Regex("(?iu)(?<![\\p{L}\\p{N}])(?:seizoen|season|staffel|saison|temporada|stagione|s)\\.?\\s?\\d{1,2}(?![\\p{L}\\p{N}])")
    private val REPEAT = Regex("(?iu)\\((?:herh\\.?|herhaling|r|repeat|wdh\\.?|wh\\.?|rediff\\.?|hd|live)\\)")
    /** A time at the end: "RTL Weer 19:55". */
    private val TIME = Regex("\\s+\\d{1,2}[:.]\\d{2}\\s*(?:uur|uhr|h)?$", RegexOption.IGNORE_CASE)
    private val EDGES = Regex("^[\\s,:;.\\-–|()]+|[\\s,:;.\\-–|()]+$")
    private val SPACES = Regex("\\s+")

    /** What the episodes of one show have in common: the title without numbers of seasons and episodes, or a time. */
    fun key(title: String): String {
        keys[title]?.let { return it }
        if (keys.size > MAX_KEYS) keys.clear()
        return keyOf(title).also { keys[title] = it }
    }

    /** Asked for every programme of a channel, again and again: worked out once per title. */
    private val keys = java.util.concurrent.ConcurrentHashMap<String, String>()
    private const val MAX_KEYS = 5_000

    private fun keyOf(title: String): String {
        val plain = Normalizer.normalize(title.replace(RAISED, " "), Normalizer.Form.NFKC)
        val bare = listOf(SEASON_EPISODE, EPISODE, BRACKETS, REPEAT, SEASON).fold(plain) { s, r -> s.replace(r, " ") }
            .replace(SPACES, " ").trim().replace(TIME, "")
        // A title that is nothing but such a number ("Part 2") stays as it is.
        val kept = bare.replace(EDGES, "").ifEmpty { plain.trim() }
        return Normalizer.normalize(kept.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(MARKS, "").replace(SPACES, " ")
    }

    /** The episode's number, from the guide or else from the title; "" when neither says. */
    fun episode(p: Programme): String = p.episode.ifEmpty {
        SEASON_EPISODE.find(p.title)?.let { "${it.groupValues[1].toInt()}.${it.groupValues[2].toInt()}" }
            ?: (EPISODE.find(p.title) ?: BRACKETS.find(p.title))?.let { it.groupValues[1].toInt().toString() }
            ?: ""
    }

    /**
     * An XMLTV episode number as "season.episode": "xmltv_ns" counts from 0 ("1.4.0/1" → "2.5"), "onscreen" is as
     * printed ("S2 E5"). "" when it does not number an episode.
     */
    fun number(system: String, text: String): String {
        val t = text.trim()
        if (system == "xmltv_ns") {
            val parts = t.split('.').map { it.substringBefore('/').trim().toIntOrNull() }
            val episode = parts.getOrNull(1) ?: return ""
            return listOfNotNull(parts[0]?.plus(1), episode + 1).joinToString(".")
        }
        SEASON_EPISODE.find(t)?.let { return "${it.groupValues[1].toInt()}.${it.groupValues[2].toInt()}" }
        return (EPISODE.find(t) ?: ONLY_NUMBER.find(t))?.groupValues?.get(1)?.toInt()?.toString().orEmpty()
    }

    private val ONLY_NUMBER = Regex("^[eE]?\\s?(\\d{1,4})$")

    /**
     * The starts of the episodes to tell about from [now] on, among [programmes] of the follow's channel. Repeats of
     * an episode told about, or on earlier in the list, are left out; but only when the numbers mean something (some
     * guides give every edition of the news the same one).
     */
    fun starts(f: Follow, programmes: List<Programme>, now: Long): Set<Long> {
        val key = key(f.title)
        val mine = programmes.filter { key(it.title) == key }.sortedBy { it.start }
        val told = (mine.map(::episode).filter { it.isNotEmpty() } + f.seen.keys).toSet().size > 1
        val met = HashMap(f.seen)
        return mine.filter { it.start >= now - Reminders.LATE_MS }.mapNotNullTo(LinkedHashSet()) { p ->
            val n = episode(p)
            if (told && n.isNotEmpty()) {
                val before = met[n]
                if (before != null && before != p.start && p.start - before < REPEAT_MS) return@mapNotNullTo null
                met[n] = p.start
            }
            p.start
        }
    }

    fun of(list: List<Follow>, channel: String, title: String): Follow? {
        val mine = list.filter { it.channel == channel }
        if (mine.isEmpty()) return null
        val key = key(title)
        return mine.firstOrNull { key(it.title) == key }
    }

    fun add(list: List<Follow>, f: Follow): List<Follow> = if (of(list, f.channel, f.title) != null) list else (list + f).takeLast(MAX)

    /** [f] with the episode [p] told about; without a number only the show itself is known. */
    fun told(f: Follow, p: Programme): Follow {
        val n = episode(p).ifEmpty { return f }
        return f.copy(seen = (f.seen + (n to p.start)).entries.sortedBy { it.value }.takeLast(MAX_SEEN).associate { it.key to it.value })
    }

    fun read(json: String?): List<Follow> = runCatching {
        val a = JSONArray(json ?: "[]")
        (0 until minOf(a.length(), MAX)).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val channel = o.optString("channel")
            val title = o.optString("title")
            val seen = o.optJSONObject("seen") ?: JSONObject()
            if (channel.isBlank() || title.isBlank()) null
            else Follow(channel.take(MAX_TEXT), title.take(MAX_TEXT), seen.keys().asSequence().take(MAX_SEEN).associateWith { seen.optLong(it) })
        }
    }.getOrDefault(emptyList())

    fun write(list: List<Follow>): String =
        JSONArray(list.map { JSONObject().put("channel", it.channel).put("title", it.title).put("seen", JSONObject(it.seen)) }).toString()
}
