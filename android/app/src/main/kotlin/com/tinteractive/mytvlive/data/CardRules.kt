// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

/**
 * The plain rules of the "Continue watching" card ([WatchNextCard]), with no Android in them. A card only promises
 * what opening it does: on a channel with catch-up it names the programme and opens it, where the viewer left it or else
 * from its start; on any other channel it names the channel and opens it live, so a programme that ended long ago is
 * never shown.
 */
object CardRules {
    const val EXTRA_CHANNEL = "com.tinteractive.mytvlive.CHANNEL"
    const val EXTRA_START = "com.tinteractive.mytvlive.START"
    const val EXTRA_STOP = "com.tinteractive.mytvlive.STOP"
    const val EXTRA_TITLE = "com.tinteractive.mytvlive.TITLE"

    private const val MAX_TEXT = 200
    private const val MAX_PROGRAMME_MS = 24 * 60 * 60 * 1000L

    /** What the card shows; [programme] is set when opening it plays that programme from the archive. */
    data class Card(val title: String, val sub: String, val programme: Programme?)

    /** What a card asks the app to open: a channel, live or (with [programme]) from the archive. */
    data class Open(val channel: String, val programme: Programme?)

    /** [catchUp]: [programme] can be watched from the archive on this channel. [live]: the word for "live". */
    fun card(channel: String, programme: Programme?, catchUp: Boolean, live: String): Card =
        if (programme != null && catchUp && programme.title.isNotBlank()) Card(programme.title, channel, programme) else Card(channel, live, null)

    /**
     * What an intent asks for, or null when it asks for nothing. The extras come from outside the app (the launcher
     * hands back what the card stored, but any app can start the activity): everything is checked, and whether the
     * channel exists and the programme can still be watched is decided by the caller.
     */
    fun open(channel: String?, start: Long, stop: Long, title: String?, now: Long): Open? {
        if (channel.isNullOrBlank() || channel.length > MAX_TEXT) return null
        val whole = start > 0 && stop > start && stop - start <= MAX_PROGRAMME_MS && start < now
        return Open(channel, if (whole) Programme(start, stop, title.orEmpty().take(MAX_TEXT)) else null)
    }
}
