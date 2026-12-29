// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import com.tinteractive.mytvlive.LANGUAGES
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * What the viewer arranged, as one JSON file kept on a phone (through the organise page) and put back after a new
 * installation or on another TV: order, switched-off channels, own groups, favourites, countries and settings.
 *
 * Not in the file: the subscription, any address, and what belongs to this TV only (tunnelled playback, the last
 * channel). Everything read back is checked, so a damaged or crafted file cannot store what the app does not expect.
 * A value that is missing or unknown leaves the TV's own as it is: older and newer files both work.
 */
object Backup {
    const val FORMAT = 1
    const val FILE_NAME = "mytv-live.json"
    private const val APP = "MyTV Live"
    private const val MAX_IDS = 200_000
    private const val MAX_ID = 300
    private const val MAX_GROUPS = 500
    private const val MAX_REGIONS = 5_000
    private const val MAX_NAME = 40
    private val TAG = Regex("[A-Za-z0-9-]{0,35}")
    private val CHOICE = Regex("[A-Z]{1,20}")

    data class Content(
        val arrangement: Arrangement,
        val favourites: List<String>,
        val countries: Store.Organise? = null,
        val settings: Settings = Settings(),
    )

    /** Null = not in the file. [language] "" = the TV's, [sound] "" = the channel's own choice, [subtitles] "" = none. */
    data class Settings(
        val language: String? = null,
        val sound: String? = null,
        val subtitles: String? = null,
        val quality: String? = null,
        val picture: String? = null,
        val zapReverse: Boolean? = null,
        val theme: String? = null,
        val textSize: String? = null,
    )

    fun write(c: Content, version: String, created: String): String {
        val channels = JSONObject()
            .put("order", JSONArray(ids(c.arrangement.order)))
            .put("off", JSONArray(ids(c.arrangement.off)))
            .put("own", JSONArray(c.arrangement.own.map { JSONObject().put("name", it.name).put("ids", JSONArray(ids(it.ids))) }))
            .put("favourites", JSONArray(ids(c.favourites)))
        val s = c.settings
        val settings = JSONObject()
            .putOpt("language", s.language).putOpt("sound", s.sound).putOpt("subtitles", s.subtitles)
            .putOpt("quality", s.quality).putOpt("picture", s.picture).putOpt("zapReverse", s.zapReverse)
            .putOpt("theme", s.theme).putOpt("textSize", s.textSize)
        val o = JSONObject().put("app", APP).put("format", FORMAT).put("version", version).put("created", created)
            .put("channels", channels).put("settings", settings)
        c.countries?.let { o.put("countries", JSONObject().put("shown", JSONArray(it.shown.toList())).put("all", it.all).put("strip", it.stripNames)) }
        return o.toString(1)
    }

    /** The file's content, checked; null when it is not a file of this app. */
    fun read(json: String): Content? = try {
        val o = JSONObject(json)
        val channels = o.optJSONObject("channels")
        if (o.opt("app") != APP || o.optInt("format") < 1 || channels == null) null else content(o, channels)
    } catch (e: JSONException) {
        null
    }

    private fun content(o: JSONObject, channels: JSONObject): Content {
        val own = channels.optJSONArray("own")?.let { a -> (0 until minOf(a.length(), MAX_GROUPS)).mapNotNull(a::optJSONObject) }.orEmpty()
            .map { g -> Arrangement.OwnGroup(((g.opt("name") as? String).orEmpty()).trim().take(MAX_NAME), ids(texts(g.optJSONArray("ids")))) }
            .filter { it.name.isNotEmpty() && it.ids.isNotEmpty() }.distinctBy { it.name }
        val s = o.optJSONObject("settings") ?: JSONObject()
        fun text(key: String, ok: (String) -> Boolean) = (s.opt(key) as? String)?.takeIf(ok)
        return Content(
            Arrangement(ids(texts(channels.optJSONArray("order"))), ids(texts(channels.optJSONArray("off"))).toSet(), own),
            ids(texts(channels.optJSONArray("favourites"))),
            o.optJSONObject("countries")?.let { c ->
                val shown = texts(c.optJSONArray("shown")).filter { it.length <= MAX_ID }.take(MAX_REGIONS).toSet()
                Store.Organise(shown, c.opt("strip") as? Boolean ?: true, c.opt("all") as? Boolean ?: false)
            },
            Settings(
                language = text("language") { it.isEmpty() || it in LANGUAGES },
                sound = text("sound", TAG::matches),
                subtitles = text("subtitles", TAG::matches),
                quality = text("quality", CHOICE::matches),
                picture = text("picture", CHOICE::matches),
                zapReverse = s.opt("zapReverse") as? Boolean,
                theme = text("theme", CHOICE::matches),
                textSize = text("textSize", CHOICE::matches),
            ),
        )
    }

    private fun texts(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.opt(it) as? String }

    /** Channel ids are "region|NAME"; anything that looks like an address stays out, both ways. */
    private fun ids(list: Collection<String>): List<String> =
        list.filter { it.isNotEmpty() && it.length <= MAX_ID && "://" !in it }.distinct().take(MAX_IDS)
}
