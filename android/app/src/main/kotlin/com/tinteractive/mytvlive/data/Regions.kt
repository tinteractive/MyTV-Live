// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import java.text.Normalizer
import java.util.Locale

/**
 * Countries, regions and themes in a provider's list, worked out per group. Providers start group names with a code
 * ("NL| Algemeen", "UK| BBCI", "SWEDEN Soccer", "24/7 Comedy"), but the codes are not reliable country codes: "AR|" is
 * usually the Arabic world, "SK|" can be South Korea, "IS|" Israel, "CH|" holds Switzerland and China. The group's
 * own words say more ("SK| SOUTH KOREA"), so:
 *
 * 1. Each group: a country named in it (English, the country's own language, the app's languages, common variants).
 * 2. Each code: one country (its code agrees with what its groups name, or its groups name one other country), a region
 *    (its groups name several countries, or it is a known region code), or a theme (no country at all).
 * 3. A group that names a country goes to that country, except inside a region, where it only does so when that
 *    country has a place of its own (so "EU| NETHERLANDS SD" joins the Netherlands, while "AR| MOROCCO" stays with the
 *    Arabic channels and the list of countries stays short).
 */
object Regions {
    enum class Kind { COUNTRY, AREA, THEME, OTHER }

    /** [key] identifies it in the viewer's choices ("c:NL", "a:AR", "t:24/7", "o:"); [code] the country or the provider's code. */
    data class Region(val key: String, val kind: Kind, val code: String, val channels: Int, val groups: List<String>, val countries: List<String>)

    class Result(val regions: List<Region>, private val byGroup: Map<String, String>) {
        fun keyOf(c: Channel): String = byGroup[c.group] ?: OTHER
    }

    const val OTHER = "o:"

    /** A country as a locale (for its name in a language); the root locale for a code that is not a country's. */
    fun country(iso: String): Locale = runCatching { Locale.Builder().setRegion(iso).build() }.getOrDefault(Locale.ROOT)

    /** Provider codes for a group of countries. */
    val AREAS = setOf("LAT", "LATAM", "LATINO", "AFR", "AFRICA", "ASIA", "EXYU", "BALKAN", "CRB", "CARIB", "EU", "EUR", "NA", "KU", "KURD", "MENA", "ARAB", "ARABIC")

    /** Codes that are a theme, not a place (some look like country codes: MU is not Mauritius here). */
    private val THEMES = setOf(
        "24/7", "18", "18+", "XXX", "ADULT", "ADULTS", "4K", "8K", "UHD", "MU", "MUSIC", "FORMULA", "F1", "PPV", "VOD", "SPORT", "SPORTS", "WC",
        "NBA", "NFL", "NHL", "MLB", "UFC", "WWE", "RADIO", "KIDS",
    )

    /** Provider codes that are not ISO codes, for a country. */
    private val ALIASES = mapOf(
        "UK" to "GB", "USA" to "US", "GER" to "DE", "DEU" to "DE", "FRA" to "FR", "ITA" to "IT", "ESP" to "ES", "SPA" to "ES", "POR" to "PT",
        "TUR" to "TR", "POL" to "PL", "NED" to "NL", "NLD" to "NL", "HOL" to "NL", "BEL" to "BE", "SWE" to "SE", "NOR" to "NO", "DEN" to "DK",
        "SUI" to "CH", "AUT" to "AT", "GRE" to "GR", "ROM" to "RO", "RUS" to "RU", "ALB" to "AL", "CAN" to "CA", "AUS" to "AU", "IND" to "IN",
        "PAK" to "PK", "BRA" to "BR", "MEX" to "MX", "ARG" to "AR", "IRL" to "IE", "FIN" to "FI", "HUN" to "HU", "CZE" to "CZ", "BUL" to "BG",
        "CRO" to "HR", "SRB" to "RS", "UKR" to "UA", "ISR" to "IL", "AFG" to "AF", "BAN" to "BD", "TAI" to "TW", "EST" to "EE",
    )

    /** Country names providers write differently from the usual ones. */
    private val EXTRA_NAMES = mapOf(
        "HOLLAND" to "NL", "NEDERLAND" to "NL", "HONGKONG" to "HK", "HONG KONG" to "HK", "KOREA" to "KR", "SOUTH KOREA" to "KR",
        "KAZACHSTAN" to "KZ", "KAZAKSTAN" to "KZ", "AZERBAYCAN" to "AZ", "SAUDIA ARABIA" to "SA", "SAUDI" to "SA", "PALASTINA" to "PS",
        "PALESTINE" to "PS", "DOMINICANA" to "DO", "ETHOPIA" to "ET", "MACEDONIA" to "MK", "BOSNIA" to "BA", "KOSOVO" to "XK",
        "CRNA GORA" to "ME", "CABO VERDE" to "CV", "VIETNAM" to "VN", "TAIWAN" to "TW", "ENGLAND" to "GB", "SCOTLAND" to "GB",
        "WALES" to "GB", "TURKIYE" to "TR", "CZECH" to "CZ", "USA" to "US", "UAE" to "AE", "EMIRATES" to "AE", "IVORY COAST" to "CI",
        "RUSSIA" to "RU", "SYRIA" to "SY", "IRAN" to "IR", "LAOS" to "LA", "BURMA" to "MM", "WALLONIE" to "BE",
    )

    private val ISO: Set<String> = Locale.getISOCountries().toSet()

    /** Upper case, without accents, only letters, digits and single spaces. */
    private fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").uppercase(Locale.ROOT)
            .replace(Regex("[^A-Z0-9/+]+"), " ").trim()

    private val NAMES: Map<String, String> by lazy {
        val m = HashMap<String, String>()
        val langs = listOf("en", "nl", "de", "fr", "es", "it", "pt").map { Locale.forLanguageTag(it) }
        val native = Locale.getAvailableLocales().filter { it.country.length == 2 }.groupBy { it.country }
        for (iso in ISO) {
            val place = country(iso)
            (langs + native[iso].orEmpty()).forEach { l -> norm(place.getDisplayCountry(l)).takeIf { it.length >= 4 }?.let { m.putIfAbsent(it, iso) } }
        }
        EXTRA_NAMES.forEach { (k, v) -> m[norm(k)] = v }
        m
    }

    private val PREFIX = Regex("""^[\s\[(|#★•▎_.-]*([^\s|:\]▎»>]+)""")

    /** The provider's code at the start of a group ("NL", "24/7", "SWEDEN"), normalised; null for an empty group. */
    fun prefixOf(group: String): String? = PREFIX.find(group)?.groupValues?.get(1)?.let(::norm)?.takeIf { it.isNotEmpty() }

    /** The country a code stands for, if it is one (ISO code, provider alias or country name). */
    private fun isoOfCode(code: String): String? = ALIASES[code] ?: code.takeIf { it.length == 2 && it in ISO } ?: NAMES[code]

    /** A country named in [text] (whole words, longest name first), or null. */
    fun namedIn(text: String): String? {
        val words = norm(text).split(' ').filter { it.isNotEmpty() }
        for (len in 3 downTo 1) {
            for (i in 0..words.size - len) NAMES[words.subList(i, i + len).joinToString(" ")]?.let { return it }
        }
        return null
    }

    private class Group(val name: String, val prefix: String?, val named: String?, val channels: Int)

    fun analyse(channels: List<Channel>): Result {
        val groups = channels.groupingBy { it.group }.eachCount().map { (g, n) ->
            val p = prefixOf(g)
            val rest = if (p != null) g.substring((PREFIX.find(g)?.range?.last ?: -1) + 1) else g
            Group(g, p, namedIn(rest), n)
        }
        // What each provider code stands for.
        val byCode = HashMap<String, String>()
        val ownPlace = HashSet<String>()
        for ((code, list) in groups.filter { it.prefix != null }.groupBy { it.prefix!! }) {
            val total = list.sumOf { it.channels }
            val named = list.filter { it.named != null }.groupBy { it.named!! }.mapValues { e -> e.value.sumOf { it.channels } }
            val iso = isoOfCode(code)
            val key = when {
                code in THEMES -> "t:$code"
                code in AREAS -> "a:$code"
                iso != null && (named.isEmpty() || iso in named) -> "c:$iso"
                // The code is not what its groups say: one other country with a real share is the code's country.
                named.size == 1 && (iso == null || named.values.first() * SHARE >= total) -> "c:${named.keys.first()}"
                iso != null && named.size == 1 -> "c:$iso"
                named.size >= 2 -> "a:$code"
                else -> "t:$code"
            }
            byCode[code] = key
            if (key.startsWith("c:")) ownPlace += key.substring(2)
        }
        val byGroup = HashMap<String, String>()
        for (g in groups) {
            val def = g.prefix?.let { byCode[it] }
            byGroup[g.name] = when {
                g.name.isBlank() || def == null -> OTHER
                g.named != null && (!def.startsWith("a:") || g.named in ownPlace) -> "c:${g.named}"
                else -> def
            }
        }
        val regions = groups.groupBy { byGroup.getValue(it.name) }.map { (key, list) ->
            val kind = when (key.take(2)) { "c:" -> Kind.COUNTRY; "a:" -> Kind.AREA; "t:" -> Kind.THEME; else -> Kind.OTHER }
            Region(key, kind, key.substringAfter(':'), list.sumOf { it.channels }, list.map { it.name }.sorted(),
                list.mapNotNull { it.named }.distinct())
        }.sortedByDescending { it.channels }
        return Result(regions, byGroup)
    }

    private const val SHARE = 4   // a quarter of the code's channels

    /** Countries that share the TV's language (nl: Netherlands, Belgium, Suriname, …), for suggestions. */
    fun sameLanguage(language: String): Set<String> =
        Locale.getAvailableLocales().filter { it.language == language && it.country.length == 2 }.map { it.country }.toSet()

    /** At first: only the TV's own country, when the list has it; otherwise everything (the viewer then chooses). */
    fun defaultShown(regions: List<Region>, own: String): Set<String> =
        if (regions.any { it.key == "c:$own" }) setOf("c:$own") else regions.map { it.key }.toSet()

    /** A channel or group name without its provider code: "NL| NPO 1 HD" → "NPO 1 HD" (only before |, :, ] or ▎). */
    fun strip(name: String): String = STRIP.replace(name, "").ifBlank { name }

    private val STRIP = Regex("""^[\s\[(]*[A-Za-z0-9/+]{1,6}\s*[|:\]▎»]\s*""")

    /** Headers some providers put in the list as channels ("#### NL BASIS FHD ####"). */
    fun isHeader(name: String): Boolean = HEADER.containsMatchIn(name)

    private val HEADER = Regex("""^\W*([#=*★•~_-])\1{2,}""")
}
