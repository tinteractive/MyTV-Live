// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Playlists and their channel lists, in the app's private storage (never backed up, see the manifest). Password and
 * M3U link are encrypted with [Secrets]; the channel list is a gzip'd [ChannelCodec] file per playlist.
 */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("playlists", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "channels").apply { mkdirs() }

    fun playlists(): List<Playlist> {
        val a = runCatching { JSONArray(prefs.getString(KEY_LIST, "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            runCatching {
                Playlist(
                    id = o.getString("id"),
                    name = o.optString("name"),
                    kind = Playlist.Kind.valueOf(o.getString("kind")),
                    server = o.optString("server"),
                    user = o.optString("user"),
                    password = Secrets.decrypt(o.optString("password")),
                    url = Secrets.decrypt(o.optString("url")),
                )
            }.onFailure { Log.w(TAG, "playlist ${o.optString("id")} unreadable: ${it.javaClass.simpleName}") }.getOrNull()
        }
    }

    fun save(p: Playlist) {
        val o = JSONObject()
            .put("id", p.id).put("name", p.name).put("kind", p.kind.name)
            .put("server", p.server).put("user", p.user)
            .put("password", Secrets.encrypt(p.password)).put("url", Secrets.encrypt(p.url))
        val others = runCatching { JSONArray(prefs.getString(KEY_LIST, "[]")) }.getOrDefault(JSONArray())
        // In its own place: the list keeps the order the subscriptions were added in.
        val list = (0 until others.length()).mapNotNull { others.optJSONObject(it) }.toMutableList()
        val at = list.indexOfFirst { it.optString("id") == p.id }
        if (at >= 0) list[at] = o else list += o
        prefs.edit().putString(KEY_LIST, JSONArray(list).toString()).apply()
    }

    /** The subscription in use: one at a time, whatever number is kept (the first one when none was chosen). */
    fun active(): Playlist? = playlists().let { all -> all.firstOrNull { it.id == prefs.getString(KEY_ACTIVE, null) } ?: all.firstOrNull() }

    fun setActive(id: String) { prefs.edit().putString(KEY_ACTIVE, id).apply() }

    fun remove(id: String) {
        val others = runCatching { JSONArray(prefs.getString(KEY_LIST, "[]")) }.getOrDefault(JSONArray())
        val list = JSONArray()
        for (i in 0 until others.length()) others.optJSONObject(i)?.takeIf { it.optString("id") != id }?.let { list.put(it) }
        prefs.edit().putString(KEY_LIST, list.toString()).remove(KEY_INFO + id).remove(KEY_ORG + id).apply()
        file(id).delete()
        File(dir, "$id.regions.json").delete()
        File(dir, "$id.guide.gz").delete()
        File(dir, "$id.arrangement.json").delete()
    }

    /** The viewer's order, switched-off channels and own groups ([Arrangement]); null when never arranged. */
    fun arrangement(id: String): Arrangement? = runCatching {
        File(dir, "$id.arrangement.json").takeIf { it.isFile }?.readText()?.let(Arrangement::parse)
    }.getOrNull()

    fun saveArrangement(id: String, a: Arrangement) {
        val tmp = temp(id)
        tmp.writeText(a.toJson())
        replace(tmp, File(dir, "$id.arrangement.json"))
    }

    fun saveChannels(id: String, channels: List<Channel>) {
        val tmp = temp(id)
        BufferedOutputStream(GZIPOutputStream(tmp.outputStream())).use { ChannelCodec.write(channels, it) }
        replace(tmp, file(id))
    }

    fun channels(id: String): List<Channel>? = try {
        file(id).takeIf { it.isFile }?.let { f -> BufferedInputStream(GZIPInputStream(f.inputStream())).use { ChannelCodec.read(it) } }
    } catch (e: IOException) {
        Log.w(TAG, "channel cache unreadable: ${e.javaClass.simpleName}"); null
    }

    fun info(id: String): PlaylistInfo? = prefs.getString(KEY_INFO + id, null)?.let { s ->
        runCatching {
            val o = JSONObject(s)
            val epg = o.optJSONArray("epg") ?: JSONArray()
            PlaylistInfo(
                refreshedAt = o.getLong("at"), channels = o.getInt("channels"), groups = o.getInt("groups"),
                catchUp = o.optInt("catchUp"), epgUrls = List(epg.length()) { Secrets.decrypt(epg.getString(it)) },
                expires = if (o.has("expires")) o.getLong("expires") else null,
                timezone = o.optString("tz").ifEmpty { null },
            )
        }.getOrNull()
    }

    fun saveInfo(id: String, i: PlaylistInfo) {
        val o = JSONObject().put("at", i.refreshedAt).put("channels", i.channels).put("groups", i.groups).put("catchUp", i.catchUp)
            .put("epg", JSONArray(i.epgUrls.map(Secrets::encrypt)))   // guide addresses carry the credentials too
        i.expires?.let { o.put("expires", it) }
        i.timezone?.let { o.put("tz", it) }
        prefs.edit().putString(KEY_INFO + id, o.toString()).apply()
    }

    /**
     * The viewer's choices for a playlist's channels: the countries, regions and themes shown ([Regions] keys; anything
     * new in the provider's list stays off), and whether names lose their provider code.
     */
    data class Organise(val shown: Set<String>, val stripNames: Boolean, val all: Boolean = false)

    fun organise(id: String): Organise? = prefs.getString(KEY_ORG + id, null)?.let { s ->
        runCatching {
            val o = JSONObject(s)
            val a = o.getJSONArray("shown")
            Organise(List(a.length()) { a.getString(it) }.toSet(), o.optBoolean("strip", true), o.optBoolean("all", false))
        }.getOrNull()
    }

    fun saveOrganise(id: String, o: Organise) {
        prefs.edit().putString(KEY_ORG + id, JSONObject().put("shown", JSONArray(o.shown.toList())).put("strip", o.stripNames).put("all", o.all).toString()).apply()
    }

    /** The countries worked out from the last load ([Regions]), so the countries step needs no new analysis. */
    fun regions(id: String): List<Regions.Region>? = runCatching {
        val a = JSONArray(File(dir, "$id.regions.json").takeIf { it.isFile }?.readText() ?: return null)
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            fun list(k: String) = o.getJSONArray(k).let { l -> List(l.length()) { l.getString(it) } }
            Regions.Region(o.getString("key"), Regions.Kind.valueOf(o.getString("kind")), o.getString("code"), o.getInt("channels"), list("groups"), list("countries"))
        }
    }.getOrNull()

    fun saveRegions(id: String, regions: List<Regions.Region>) {
        val a = JSONArray()
        regions.forEach { r ->
            a.put(JSONObject().put("key", r.key).put("kind", r.kind.name).put("code", r.code).put("channels", r.channels)
                .put("groups", JSONArray(r.groups)).put("countries", JSONArray(r.countries)))
        }
        File(dir, "$id.regions.json").writeText(a.toString())
    }

    /** The TV guide of the last download, for the channels shown then. */
    fun guide(id: String): Guide? = try {
        File(dir, "$id.guide.gz").takeIf { it.isFile }?.let { f -> BufferedInputStream(GZIPInputStream(f.inputStream())).use { Guide.read(it) } }
    } catch (e: IOException) {
        Log.w(TAG, "guide unreadable: ${e.javaClass.simpleName}"); null
    }

    fun removeGuide(id: String) {
        File(dir, "$id.guide.gz").delete()
    }

    fun saveGuide(id: String, g: Guide) {
        val tmp = temp(id)
        BufferedOutputStream(GZIPOutputStream(tmp.outputStream())).use { g.write(it) }
        replace(tmp, File(dir, "$id.guide.gz"))
    }

    private fun file(id: String) = File(dir, "$id.bin.gz")

    /** A temporary file of its own for every write: two writers never share one. */
    private fun temp(id: String) = File.createTempFile("$id.", ".tmp", dir)

    /**
     * Puts [tmp] in place of [target] in one step: readers see the old file or the new one, never none (a failed write
     * leaves the old file as it was).
     */
    private fun replace(tmp: File, target: File) {
        try {
            java.nio.file.Files.move(tmp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        } finally {
            tmp.delete()
        }
    }

    /** Temporary files left by a write that was cut off (the app stopped half-way). */
    fun cleanTemp() {
        dir.listFiles { f -> f.name.endsWith(".tmp") }?.forEach { it.delete() }
    }

    private companion object {
        const val TAG = "MyTVLive"
        const val KEY_LIST = "list"
        const val KEY_ACTIVE = "active"
        const val KEY_INFO = "info."
        const val KEY_ORG = "org."
    }
}
