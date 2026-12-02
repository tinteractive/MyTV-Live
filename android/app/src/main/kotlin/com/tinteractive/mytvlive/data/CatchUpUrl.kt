// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The address of a programme from the archive (catch-up). Xtream: the server's timeshift address, with the start in the
 * server's own time zone. M3U: the channel's `catchup` type and `catchup-source` template (the usual placeholders:
 * {utc} / ${start}, {utcend} / ${end}, {lutc} / {now} / ${now}, {duration}, {offset}, {Y} {m} {d} {H} {M} {S}).
 */
object CatchUpUrl {
    private val XTREAM_START = DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm")

    /**
     * [c] a version of the channel with catch-up; [xtream] the server when it is an Xtream channel; [serverZone] the
     * server's time zone (Xtream); [now] epoch millis. Null when this channel has no catch-up.
     */
    fun of(c: Channel, p: Programme, xtream: Xtream?, serverZone: ZoneId, now: Long): String? {
        val cu = c.catchUp ?: return null
        val start = p.start / MS
        val end = minOf(p.stop, now) / MS
        val duration = (end - start).coerceAtLeast(MIN_SECONDS)
        if (c.key.startsWith("x:") && xtream != null) {
            val minutes = (p.stop - p.start + MINUTE_MS - 1) / MINUTE_MS + EXTRA_MINUTES
            return xtream.timeshiftUrl(c.stream, minutes, XTREAM_START.format(Instant.ofEpochMilli(p.start).atZone(serverZone)))
        }
        val stream = c.stream
        val joiner = if ('?' in stream) "&" else "?"
        return when (cu.mode) {
            "shift" -> "$stream${joiner}utc=$start&lutc=${now / MS}"
            "append" -> stream + fill(cu.source, start, end, duration, now / MS)
            "default", "" -> if (cu.source.isNotEmpty()) fill(cu.source, start, end, duration, now / MS) else "$stream${joiner}utc=$start&lutc=${now / MS}"
            "flussonic", "fs" -> flussonic(stream, start, duration)
            else -> if (cu.source.isNotEmpty()) fill(cu.source, start, end, duration, now / MS) else null
        }
    }

    /** Placeholders in a catch-up template; the date parts in the TV's own time zone (as players commonly do). */
    fun fill(template: String, start: Long, end: Long, duration: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochSecond(start).atZone(zone)
        fun two(n: Int) = n.toString().padStart(2, '0')
        // The ${…} forms first, so their {…} part is not replaced on its own (leaving a stray "$").
        return template
            .replace("\${start}", "$start").replace("\${end}", "$end").replace("\${now}", "$now")
            .replace("\${duration}", "$duration").replace("\${offset}", "${now - start}")
            .replace("{utc}", "$start").replace("{start}", "$start")
            .replace("{utcend}", "$end").replace("{end}", "$end")
            .replace("{lutc}", "$now").replace("{now}", "$now").replace("{timestamp}", "$now")
            .replace("{duration}", "$duration").replace("{offset}", "${now - start}")
            .replace("{Y}", "${t.year}").replace("{m}", two(t.monthValue)).replace("{d}", two(t.dayOfMonth))
            .replace("{H}", two(t.hour)).replace("{M}", two(t.minute)).replace("{S}", two(t.second))
    }

    /** Flussonic: …/index.m3u8 → …/index-<start>-<duration>.m3u8; a .ts stream → …/timeshift_abs-<start>.ts. */
    private fun flussonic(stream: String, start: Long, duration: Long): String =
        if (stream.contains(".m3u8")) stream.replace(Regex("""/([^/]*?)\.m3u8"""), "/$1-$start-$duration.m3u8")
        else stream.replace(Regex("""/([^/?]*)$"""), "/timeshift_abs-$start.ts")

    private const val MS = 1000L
    private const val MINUTE_MS = 60_000L
    private const val MIN_SECONDS = 60L
    /** A little extra, so the end of a programme that runs late is not cut off. */
    private const val EXTRA_MINUTES = 5
}
