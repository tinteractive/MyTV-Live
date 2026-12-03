// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

/** One subscription. The secret parts (password, M3U link) are encrypted at rest by [Store]. */
data class Playlist(
    val id: String,
    val name: String,
    val kind: Kind,
    /** Xtream Codes: server address, user name and password. */
    val server: String = "",
    val user: String = "",
    val password: String = "",
    /** M3U: the link from the provider. */
    val url: String = "",
) {
    /** DEMO: no provider; the made-up channels of [Demo]. */
    enum class Kind { XTREAM, M3U, DEMO }
}

/**
 * Catch-up of a channel. [days] 0 means available, number of days unknown. [mode] is the M3U `catchup` type
 * (default, append, shift, flussonic, xc, …) or "xtream"; [source] is the M3U `catchup-source` template.
 */
data class CatchUp(val days: Int, val mode: String = "", val source: String = "")

/**
 * A live channel. [key] identifies it across refreshes of the provider's list (favourites, order and groups hang on
 * it). [stream] is the M3U stream address, or the Xtream stream id (the address is built when playing, so the
 * password is not stored with every channel).
 */
data class Channel(
    val key: String,
    val name: String,
    val group: String,
    val stream: String,
    val logo: String = "",
    val epgId: String = "",
    val number: Int = 0,
    val catchUp: CatchUp? = null,
)

/** Xtream account details, shown after loading. [expires] in epoch millis, null = no end date. */
data class Account(
    val status: String,
    val expires: Long?,
    val maxConnections: Int,
    val trial: Boolean,
    val formats: List<String>,
    /** The server's time zone (catch-up addresses use its local time). */
    val timezone: String? = null,
)

/** What a playlist gave: its channels, guide addresses and (Xtream) account. */
data class LoadResult(val channels: List<Channel>, val epgUrls: List<String>, val account: Account? = null)

/** Summary of the last successful load, kept with the playlist. */
data class PlaylistInfo(
    val refreshedAt: Long,
    val channels: Int,
    val groups: Int,
    val catchUp: Int,
    val epgUrls: List<String>,
    val expires: Long?,
    /** Xtream: the server's time zone, for catch-up addresses. */
    val timezone: String? = null,
) {
    companion object {
        fun of(r: LoadResult, now: Long) = PlaylistInfo(
            refreshedAt = now,
            channels = r.channels.size,
            groups = r.channels.mapTo(HashSet()) { it.group }.size,
            catchUp = r.channels.count { it.catchUp != null },
            epgUrls = r.epgUrls,
            expires = r.account?.expires,
            timezone = r.account?.timezone,
        )
    }
}

/** Why loading failed, in terms the viewer can act on. */
class LoadException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason { NO_CONNECTION, NOT_FOUND, LOGIN, EXPIRED, NOT_A_PLAYLIST, EMPTY }
}
