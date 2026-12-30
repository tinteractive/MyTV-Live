// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/** Small settings: the app language and how far the setup wizard got. */
class Prefs(context: Context) : com.tinteractive.mytvlive.ChannelLock.Keep {
    private val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** App language tag (en, nl, de, fr), or null to follow the TV. */
    var language: String?
        get() = p.getString(KEY_LANGUAGE, null)
        set(v) { p.edit().putString(KEY_LANGUAGE, v).apply() }

    var setupDone: Boolean
        get() = p.getBoolean(KEY_SETUP_DONE, false)
        set(v) { p.edit().putBoolean(KEY_SETUP_DONE, v).apply() }

    /** The wizard step to come back to (after a language change, or when the app was closed half-way). */
    var setupStep: String?
        get() = p.getString(KEY_SETUP_STEP, null)
        set(v) { p.edit().putString(KEY_SETUP_STEP, v).apply() }

    /** The channel last watched ([com.tinteractive.mytvlive.data.Lineup.Entry.id]): the app starts on it. */
    var lastChannel: String?
        get() = p.getString(KEY_LAST_CHANNEL, null)
        set(v) { p.edit().putString(KEY_LAST_CHANNEL, v).apply() }

    /** The group zapping went through (null = all channels). */
    var lastGroup: String?
        get() = p.getString(KEY_LAST_GROUP, null)
        set(v) { p.edit().putString(KEY_LAST_GROUP, v).apply() }

    /** Preferred sound language (ISO code), null = the channel's own choice. */
    var soundLanguage: String?
        get() = p.getString(KEY_SOUND_LANGUAGE, null)
        set(v) { p.edit().putString(KEY_SOUND_LANGUAGE, v).apply() }

    /** Preferred subtitle language (ISO code), "" = no subtitles. */
    var subtitleLanguage: String
        get() = p.getString(KEY_SUBTITLE_LANGUAGE, "") ?: ""
        set(v) { p.edit().putString(KEY_SUBTITLE_LANGUAGE, v).apply() }

    /** Which version of a channel plays first: HIGH (FHD), BEST (4K), LIGHT (HD). */
    var quality: String
        get() = p.getString(KEY_QUALITY, "HIGH") ?: "HIGH"
        set(v) { p.edit().putString(KEY_QUALITY, v).apply() }

    /** Tunnelled playback (off by default: on a Philips Android 11 TV it restarted streams every 40 s). */
    var tunneling: Boolean
        get() = p.getBoolean(KEY_TUNNELING, false)
        set(v) { p.edit().putBoolean(KEY_TUNNELING, v).apply() }

    /** The reminders the viewer set, as [Reminders] writes them. */
    var reminders: String?
        get() = p.getString(KEY_REMINDERS, null)
        set(v) { p.edit().putString(KEY_REMINDERS, v).apply() }

    /** The programmes the viewer follows, as [Follows] writes them. */
    var follows: String?
        get() = p.getString(KEY_FOLLOWS, null)
        set(v) { p.edit().putString(KEY_FOLLOWS, v).apply() }

    /** Where programmes from the archive were left, as [Places] writes them. */
    var places: String?
        get() = p.getString(KEY_PLACES, null)
        set(v) { p.edit().putString(KEY_PLACES, v).apply() }

    /** The programmes kept to watch later, as [Later] writes them. */
    var later: String?
        get() = p.getString(KEY_LATER, null)
        set(v) { p.edit().putString(KEY_LATER, v).apply() }

    /** The versions of channels that stuttered, as [Troubles] writes them. */
    var troubles: String?
        get() = p.getString(KEY_TROUBLES, null)
        set(v) { p.edit().putString(KEY_TROUBLES, v).apply() }

    /** The PIN for locked channels (encrypted), and what is locked. */
    override var pin: String?
        get() = p.getString(KEY_PIN, null)?.let { s -> runCatching { Secrets.decrypt(s) }.getOrNull()?.ifEmpty { null } }
        set(v) { p.edit().putString(KEY_PIN, v?.let(Secrets::encrypt)).apply() }
    override var locks: String?
        get() = p.getString(KEY_LOCKS, null)
        set(v) { p.edit().putString(KEY_LOCKS, v).apply() }

    /** Channels played so far (counted up to a limit): the info bar's key hints are a memory aid for the first weeks. */
    var zaps: Int
        get() = p.getInt(KEY_ZAPS, 0)
        set(v) { p.edit().putInt(KEY_ZAPS, v).apply() }

    /** Up goes to the next channel (higher number) instead of the one above in the list. */
    var zapReverse: Boolean
        get() = p.getBoolean(KEY_ZAP_REVERSE, false)
        set(v) { p.edit().putBoolean(KEY_ZAP_REVERSE, v).apply() }

    /** The picture: FIT (whole) or FILL (filling the screen). */
    var picture: String
        get() = p.getString(KEY_PICTURE, "FIT") ?: "FIT"
        set(v) { p.edit().putString(KEY_PICTURE, v).apply() }

    /** How the app looks ([com.tinteractive.mytvlive.ui.Look]): the theme and the size of the text. */
    var theme: String
        get() = p.getString(KEY_THEME, "DARK") ?: "DARK"
        set(v) { p.edit().putString(KEY_THEME, v).apply() }
    var textSize: String
        get() = p.getString(KEY_TEXT_SIZE, "NORMAL") ?: "NORMAL"
        set(v) { p.edit().putString(KEY_TEXT_SIZE, v).apply() }

    /** Favourite channels (entry ids), in the viewer's order. */
    var favourites: List<String>
        get() = ids(KEY_FAVOURITES)
        set(v) { p.edit().putString(KEY_FAVOURITES, org.json.JSONArray(v).toString()).apply() }

    /** The channels watched last, newest first. */
    var recent: List<String>
        get() = ids(KEY_RECENT)
        set(v) { p.edit().putString(KEY_RECENT, org.json.JSONArray(v).toString()).apply() }

    private fun ids(key: String): List<String> = runCatching {
        val a = org.json.JSONArray(p.getString(key, "[]"))
        List(a.length()) { a.getString(it) }
    }.getOrDefault(emptyList())

    /** After removing the last subscription: the last channel, recent ones, favourites, reminders and locks are forgotten. */
    fun forgetChannels() {
        p.edit().remove(KEY_LAST_CHANNEL).remove(KEY_LAST_GROUP).remove(KEY_LAST_VERSIONS).remove(KEY_RECENT).remove(KEY_FAVOURITES).remove(KEY_REMINDERS)
            .remove(KEY_FOLLOWS).remove(KEY_PIN).remove(KEY_LOCKS).remove(KEY_TROUBLES).remove(KEY_PLACES).remove(KEY_LATER)
            .apply()
    }

    /**
     * The last channel's versions, so it can start playing before the channel list is put together. Encrypted: an M3U
     * stream address often holds the user name and password.
     */
    var lastVersions: List<Channel>?
        get() = p.getString(KEY_LAST_VERSIONS, null)?.let { s ->
            runCatching {
                val a = org.json.JSONArray(Secrets.decrypt(s))
                List(a.length()) { i -> a.getJSONObject(i).let { o -> Channel(o.getString("k"), o.getString("n"), o.getString("g"), o.getString("s")) } }
            }.getOrNull()
        }
        set(v) {
            val a = org.json.JSONArray()
            v?.forEach { c -> a.put(org.json.JSONObject().put("k", c.key).put("n", c.name).put("g", c.group).put("s", c.stream)) }
            p.edit().putString(KEY_LAST_VERSIONS, if (v == null) null else Secrets.encrypt(a.toString())).apply()
        }

    companion object {
        private const val KEY_SOUND_LANGUAGE = "soundLanguage"
        private const val KEY_SUBTITLE_LANGUAGE = "subtitleLanguage"
        private const val KEY_QUALITY = "quality"
        private const val KEY_ZAPS = "zaps"
        private const val KEY_TUNNELING = "tunneling"
        private const val KEY_ZAP_REVERSE = "zapReverse"
        private const val KEY_PICTURE = "picture"
        private const val KEY_THEME = "theme"
        private const val KEY_TEXT_SIZE = "textSize"
        private const val KEY_FAVOURITES = "favourites"
        private const val KEY_RECENT = "recent"
        private const val KEY_LAST_VERSIONS = "lastVersions"
        private const val KEY_LAST_CHANNEL = "lastChannel"
        private const val KEY_LAST_GROUP = "lastGroup"
        private const val KEY_REMINDERS = "reminders"
        private const val KEY_FOLLOWS = "follows"
        private const val KEY_PLACES = "places"
        private const val KEY_LATER = "later"
        private const val KEY_TROUBLES = "troubles"
        private const val KEY_PIN = "pin"
        private const val KEY_LOCKS = "locks"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_SETUP_DONE = "setupDone"
        private const val KEY_SETUP_STEP = "setupStep"

        /** The TV's own language, whatever the app shows. */
        fun systemLocale(): Locale = Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()

        /** [base] in the chosen app language (Android 11 has no per-app language of its own). */
        fun wrap(base: Context): Context {
            val tag = Prefs(base).language
            if (tag == null) { Locale.setDefault(systemLocale()); return base }
            val locale = Locale.forLanguageTag(tag)
            Locale.setDefault(locale)   // dates and numbers follow too
            val cfg = Configuration(base.resources.configuration).apply { setLocale(locale) }
            return base.createConfigurationContext(cfg)
        }
    }
}
