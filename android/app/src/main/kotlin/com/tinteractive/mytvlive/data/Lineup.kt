// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import java.text.Normalizer
import java.util.Locale

/**
 * The channels as the viewer sees them: one entry per channel, whatever number of versions the provider has. A list
 * often has the same channel many times, from different sources and in different qualities ("NL| NPO 1 HD",
 * "NL| NPO 1 FHD", "PLAY+| NPO 1 ᴿᴬᵂ", "NL-CW| NPO 1 ᴿᴬᵂ", "NL| NPO 1 LQ"). They become one "NPO 1" with all its
 * versions behind it: the preferred quality plays, and when a stream fails another version can take over.
 *
 * Versions are matched within one country or region ([Regions]), on the name without the source code and the quality
 * words ("NPO 1"), with spaces between letters and digits ("SBS6" = "SBS 6").
 */
object Lineup {
    /** Quality of a version, from its name and group: [UHD] 4K and up, [FHD] 1080, [HD] 720 or unknown, [RAW] the source's own feed, [SD] low. */
    enum class Quality { SD, HD, RAW, FHD, UHD }

    /** What the viewer prefers; the order in which versions are tried. */
    enum class Preference(val order: List<Quality>) {
        HIGH(listOf(Quality.FHD, Quality.HD, Quality.RAW, Quality.UHD, Quality.SD)),
        BEST(listOf(Quality.UHD, Quality.FHD, Quality.RAW, Quality.HD, Quality.SD)),
        LIGHT(listOf(Quality.HD, Quality.SD, Quality.RAW, Quality.FHD, Quality.UHD)),
    }

    /**
     * One channel: [id] stays the same across refreshes (favourites and the last channel hang on it), [name] for the
     * screen, [versions] in the order they are tried, [groups] the provider's groups it appears in (their order).
     */
    data class Entry(
        val id: String,
        val name: String,
        val region: String,
        val versions: List<Channel>,
        val groups: List<String>,
    ) {
        val first: Channel get() = versions.first()
        val logo: String get() = versions.firstOrNull { it.logo.isNotEmpty() }?.logo.orEmpty()
        val epgId: String get() = versions.firstOrNull { it.epgId.isNotEmpty() }?.epgId.orEmpty()
        val catchUp: CatchUp? get() = versions.firstOrNull { it.catchUp != null }?.catchUp
    }

    /** The channels of each provider's group, in the order of [entries]. */
    fun byGroup(entries: List<Entry>): Map<String, List<Entry>> {
        val m = HashMap<String, ArrayList<Entry>>()
        for (e in entries) for (g in e.groups.distinct()) m.getOrPut(g) { ArrayList() } += e
        return m
    }

    private val QUALITY_WORDS = Regex(
        """(?i)(?<![\p{L}\p{N}])(?:F?HD|UHD|SD|LQ|HQ|4K|8K|ULTRA|HEVC|H\.?265|RAW|GOLD|VIP|SUPER|\d{2}\s?FPS|\d{3,4}P|BACKUP|ALT)(?![\p{L}\p{N}])""",
    )
    private val SOURCE = Regex("""^[^|:]{1,12}[|:]\s*""")
    private val LETTER_DIGIT = Regex("""(?<=\p{L})(?=\p{N})|(?<=\p{N})(?=\p{L})""")
    private val NOISE = Regex("""[^\p{L}\p{N}+&!/ ]""")
    private val SPACES = Regex("""\s+""")

    /** Superscripts ("ᴿᴬᵂ", "⁶⁰ᶠᵖˢ") as plain letters. */
    private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC)

    /** The channel's own name: without the source code and the quality words ("NL| NPO 1 FHD" → "NPO 1"). */
    fun baseName(name: String): String {
        val s = plain(name).replaceFirst(SOURCE, "").replace(QUALITY_WORDS, " ").replace(SPACES, " ").trim()
        return s.trim(' ', '-', '|', ':').ifEmpty { plain(name).trim() }
    }

    /** What versions of one channel have in common: [baseName], upper case, letters and digits apart. */
    fun matchKey(name: String): String =
        baseName(name).replace(LETTER_DIGIT, " ").replace("+", " + ").replace(NOISE, " ").replace(SPACES, " ").trim().uppercase(Locale.ROOT)

    private val UHD = Regex("""(?i)(?<![\p{L}\p{N}])(8K|4K|UHD|ULTRA|2160P|3840P)(?![\p{L}\p{N}])""")
    private val FHD = Regex("""(?i)(?<![\p{L}\p{N}])(FHD|1080P)(?![\p{L}\p{N}])""")
    private val SD = Regex("""(?i)(?<![\p{L}\p{N}])(SD|LQ|480P)(?![\p{L}\p{N}])""")
    private val HD = Regex("""(?i)(?<![\p{L}\p{N}])HD(?![\p{L}\p{N}])""")
    private val RAW = Regex("""(?i)(?<![\p{L}\p{N}])RAW(?![\p{L}\p{N}])""")

    /** Quality from the channel's name, else its group's. */
    fun quality(c: Channel): Quality = qualityIn(plain(c.name)) ?: qualityIn(plain(c.group)) ?: Quality.HD

    private fun qualityIn(s: String): Quality? = when {
        UHD.containsMatchIn(s) -> Quality.UHD
        FHD.containsMatchIn(s) -> Quality.FHD
        SD.containsMatchIn(s) -> Quality.SD
        RAW.containsMatchIn(s) -> Quality.RAW
        HD.containsMatchIn(s) -> Quality.HD
        else -> null
    }

    private val NOT_TV = Regex("""(?i)(?<!\p{L})(RADIO|PPV|EVENTS?)(?!\p{L})""")

    /** A TV channel, not radio or a pay-per-view event channel ("NL| DAZN PPV": a hundred numbered event slots). */
    fun isTv(c: Channel): Boolean = !NOT_TV.containsMatchIn(plain(c.group))

    /** Per region: how many TV channels it really has (each channel once, however many versions). */
    fun tvCounts(channels: List<Channel>, regionOf: (Channel) -> String): Map<String, Int> {
        val seen = HashMap<String, HashSet<String>>()
        for (c in channels) if (isTv(c)) seen.getOrPut(regionOf(c)) { HashSet() } += matchKey(c.name)
        return seen.mapValues { it.value.size }
    }

    /**
     * The entries of the shown regions, in the provider's order (where a channel first appears). [regionOf] gives a
     * channel's region key, [shown] whether that region is shown.
     */
    fun build(channels: List<Channel>, regionOf: (Channel) -> String, shown: (String) -> Boolean, preference: Preference = Preference.HIGH): List<Entry> {
        // Name and quality worked out once per channel (sorting would otherwise do it on every comparison).
        val byKey = LinkedHashMap<String, MutableList<Pair<Channel, Int>>>()
        val rank = preference.order.withIndex().associate { it.value to it.index }
        for (c in channels) {
            val region = regionOf(c)
            if (!shown(region)) continue
            val key = matchKey(c.name).ifEmpty { c.key }
            byKey.getOrPut("$region|$key") { ArrayList(2) } += c to rank.getValue(quality(c))
        }
        return byKey.map { (id, versions) ->
            val sorted = versions.sortedBy { it.second }.map { it.first }
            Entry(id, baseName(versions.first().first.name), id.substringBefore('|'), sorted, versions.map { it.first.group }.distinct())
        }
    }
}
