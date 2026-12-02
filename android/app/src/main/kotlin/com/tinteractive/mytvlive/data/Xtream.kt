// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import com.tinteractive.mytvlive.data.LoadException.Reason
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder

/** An Xtream Codes server: account check, live categories and live streams, guide and stream addresses. */
class Xtream(server: String, private val user: String, private val pass: String) {
    val base: String = normalize(server)

    private val credentials get() = "username=${enc(user)}&password=${enc(pass)}"

    fun apiUrl(action: String? = null) = "$base/player_api.php?$credentials" + (action?.let { "&action=$it" }.orEmpty())

    val epgUrl get() = "$base/xmltv.php?$credentials"

    /** A programme from the archive: [minutes] long from [start] (yyyy-MM-dd:HH-mm in the server's time zone). */
    fun timeshiftUrl(streamId: String, minutes: Long, start: String) = "$base/timeshift/${enc(user)}/${enc(pass)}/$minutes/$start/$streamId.ts"

    /** Address of a live stream; [ext] "ts" (MPEG-TS) or "m3u8" (HLS), as the account allows. */
    fun streamUrl(streamId: String, ext: String) = "$base/live/${enc(user)}/${enc(pass)}/$streamId.$ext"

    fun load(onProgress: (Int) -> Unit = {}): LoadResult {
        val account = parseAccount(Http.text(apiUrl()))
        val groups = parseCategories(Http.text(apiUrl("get_live_categories")))
        // Read as it arrives, one channel at a time: tens of thousands do not fit a cheap box's heap as one text.
        val channels = Http.reading {
            Http.open(apiUrl("get_live_streams")).bufferedReader(Charsets.UTF_8).use { parseStreams(it, groups) }
        }
        if (channels.isEmpty()) throw LoadException(Reason.EMPTY)
        onProgress(channels.size)
        return LoadResult(channels, listOf(epgUrl), account)
    }

    companion object {
        /** Accepts what people type: no scheme, a trailing slash, or a full player_api.php / get.php address. */
        fun normalize(server: String): String {
            var s = server.trim().substringBefore('?')
            if (!s.contains("://")) s = "http://$s"
            for (suffix in listOf("/player_api.php", "/get.php", "/xmltv.php")) s = s.removeSuffix(suffix)
            return s.trimEnd('/')
        }

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        private fun obj(json: String) = try { JSONObject(json) } catch (e: JSONException) { throw LoadException(Reason.NOT_A_PLAYLIST, e) }

        private fun arr(json: String) = try {
            if (json.trimStart().startsWith("{")) JSONArray() else JSONArray(json)   // some servers send {} for "none"
        } catch (e: JSONException) {
            throw LoadException(Reason.NOT_A_PLAYLIST, e)
        }

        /** Text of a field; "" for a missing field or JSON null (optString would give "null"). */
        private fun JSONObject.str(k: String): String = if (isNull(k)) "" else optString(k)

        fun parseAccount(json: String): Account {
            // Some servers answer a wrong login with an empty list instead of auth 0.
            if (json.trimStart().startsWith("[")) throw LoadException(Reason.LOGIN)
            val root = obj(json)
            val u = root.optJSONObject("user_info") ?: throw LoadException(Reason.LOGIN)
            if (u.optInt("auth", 0) != 1) throw LoadException(Reason.LOGIN)
            val status = u.str("status")
            if (status.equals("Expired", ignoreCase = true)) throw LoadException(Reason.EXPIRED)
            if (status.isNotEmpty() && !status.equals("Active", ignoreCase = true)) throw LoadException(Reason.LOGIN)
            val formats = u.optJSONArray("allowed_output_formats")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()
            return Account(
                status = status,
                expires = u.str("exp_date").toLongOrNull()?.takeIf { it > 0 }?.times(1000),
                maxConnections = u.str("max_connections").toIntOrNull() ?: 0,
                trial = u.str("is_trial") == "1",
                formats = formats,
                timezone = root.optJSONObject("server_info")?.str("timezone")?.ifEmpty { null },
            )
        }

        fun parseCategories(json: String): Map<String, String> {
            val a = arr(json)
            return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.associate { it.str("category_id") to it.str("category_name").trim() }
        }

        fun parseStreams(json: String, groups: Map<String, String>): List<Channel> = parseStreams(java.io.StringReader(json), groups)

        fun parseStreams(reader: java.io.Reader, groups: Map<String, String>): List<Channel> {
            val out = ArrayList<Channel>()
            try {
                JsonObjects.forEach(reader) { o -> stream(o, groups)?.let(out::add) }
            } catch (e: JSONException) {
                throw LoadException(Reason.NOT_A_PLAYLIST, e)
            }
            return out
        }

        private fun stream(o: JSONObject, groups: Map<String, String>): Channel? {
                val id = o.str("stream_id")
                if (id.isEmpty()) return null
                val archive = o.optInt("tv_archive", 0) == 1
                return Channel(
                    key = "x:$id",
                    name = o.str("name").trim(),
                    group = groups[o.str("category_id")].orEmpty(),
                    stream = id,
                    logo = o.str("stream_icon"),
                    epgId = o.str("epg_channel_id"),
                    number = o.optInt("num", 0),
                    catchUp = if (archive) CatchUp(days = o.optInt("tv_archive_duration", 0), mode = "xtream") else null,
                )
        }
    }
}
