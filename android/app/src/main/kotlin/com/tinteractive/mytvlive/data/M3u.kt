// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import com.tinteractive.mytvlive.data.LoadException.Reason
import java.io.BufferedReader

/**
 * Reads an M3U playlist line by line (lists of tens of thousands of channels): names, groups (`group-title` or
 * `#EXTGRP`), logos, guide ids, channel numbers, catch-up attributes, and the guide addresses in the header.
 */
object M3u {
    private val ATTR = Regex("""([A-Za-z0-9_-]+)=("([^"]*)"|[^\s,]*)""")
    private const val PROGRESS_STEP = 500
    /** Stream addresses of films and series on Xtream servers: …/movie/user/pass/123.mkv, …/series/… */
    private val VOD = Regex("""^[a-z]+://[^/?#]+/(?:[^?#]*/)?(?:movie|series)/""", RegexOption.IGNORE_CASE)

    fun parse(reader: BufferedReader, onProgress: (Int) -> Unit = {}): LoadResult {
        val channels = ArrayList<Channel>(4096)
        val epg = LinkedHashSet<String>()
        val keys = HashMap<String, Int>()
        var header = false
        var headerCatchUp: CatchUp? = null
        var info: Map<String, String>? = null
        var name = ""
        var extGroup = ""
        while (true) {
            val line = reader.readLine()?.trim() ?: break
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTM3U") -> {
                    header = true
                    val a = attrs(line.removePrefix("#EXTM3U"))
                    listOfNotNull(a["url-tvg"], a["x-tvg-url"]).flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }.forEach { epg += it }
                    headerCatchUp = catchUp(a, null)
                }
                line.startsWith("#EXTINF") -> extinf(line).let { (a, n) -> info = a; name = n }
                line.startsWith("#EXTGRP:") -> extGroup = line.substringAfter(':').trim()
                line.startsWith("#") -> Unit
                else -> {
                    val a = info ?: continue
                    // Films and series in an Xtream "m3u_plus" list are not live channels.
                    if (!VOD.containsMatchIn(line)) channels += channel(a, name, extGroup, line, headerCatchUp, keys)
                    info = null; name = ""; extGroup = ""
                    if (channels.size % PROGRESS_STEP == 0) onProgress(channels.size)
                }
            }
        }
        if (!header && channels.isEmpty()) throw LoadException(Reason.NOT_A_PLAYLIST)
        if (channels.isEmpty()) throw LoadException(Reason.EMPTY)
        onProgress(channels.size)
        return LoadResult(channels, epg.toList())
    }

    private fun channel(a: Map<String, String>, name: String, extGroup: String, url: String, header: CatchUp?, keys: HashMap<String, Int>): Channel {
        val title = name.ifEmpty { a["tvg-name"].orEmpty() }.ifEmpty { url.substringBefore('?').trimEnd('/').substringAfterLast('/') }
        val epgId = a["tvg-id"].orEmpty()
        // Same id and name twice (an SD and HD copy): the second gets a suffix, so both keep their own place.
        val base = "m:$epgId|$title"
        val n = (keys[base] ?: 0) + 1
        keys[base] = n
        val ownCatchUp = CATCH_UP_ATTRS.any { it in a }
        return Channel(
            key = if (n == 1) base else "$base#$n",
            name = title,
            group = a["group-title"].orEmpty().ifEmpty { extGroup },
            stream = url,
            logo = a["tvg-logo"].orEmpty(),
            epgId = epgId,
            number = a["tvg-chno"]?.toIntOrNull() ?: 0,
            catchUp = if (ownCatchUp) catchUp(a, header) else header?.takeIf { it.days > 0 },
        )
    }

    private val CATCH_UP_ATTRS = listOf("catchup", "catchup-type", "catchup-days", "catchup-source", "timeshift", "tvg-rec")

    /** Catch-up from attributes, falling back to the header's values; null when there is none. */
    internal fun catchUp(a: Map<String, String>, fallback: CatchUp?): CatchUp? {
        val mode = (a["catchup"] ?: a["catchup-type"])?.lowercase()
        val days = (a["catchup-days"] ?: a["timeshift"] ?: a["tvg-rec"])?.toIntOrNull()
        val source = a["catchup-source"]
        if (mode == "disabled" || days == 0 && mode == null) return null
        if (mode == null && days == null && source == null) return fallback
        return CatchUp(days = days ?: fallback?.days ?: 0, mode = mode ?: fallback?.mode ?: "default", source = source ?: fallback?.source.orEmpty())
    }

    /** `#EXTINF:-1 key="value" …,Name`: the attributes and the name (after the first comma outside quotes). */
    internal fun extinf(line: String): Pair<Map<String, String>, String> {
        val body = line.substringAfter(':')
        var quoted = false
        var cut = -1
        for (i in body.indices) {
            val ch = body[i]
            if (ch == '"') quoted = !quoted else if (ch == ',' && !quoted) { cut = i; break }
        }
        return if (cut < 0) attrs(body) to "" else attrs(body.substring(0, cut)) to body.substring(cut + 1).trim()
    }

    internal fun attrs(s: String): Map<String, String> =
        ATTR.findAll(s).associate { m -> m.groupValues[1].lowercase() to if (m.groupValues[2].startsWith('"')) m.groupValues[3] else m.groupValues[2] }
}
