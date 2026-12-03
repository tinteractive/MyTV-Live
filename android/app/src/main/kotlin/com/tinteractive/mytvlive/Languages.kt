// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import java.util.Locale

/** The app's languages (language tags, as in tools/strings.py); English is the fallback. */
val LANGUAGES = listOf("en", "nl", "de", "fr", "es", "it", "pt")

/** Each language in its own name, for the language choice in Settings → About. */
val LANGUAGE_NAMES = mapOf(
    "en" to "English", "nl" to "Nederlands", "de" to "Deutsch", "fr" to "Français", "es" to "Español", "it" to "Italiano", "pt" to "Português",
)

/** The app language that fits the TV's language, or null when the app does not have it (English is then used). */
fun languageFor(locale: Locale): String? = locale.language.lowercase(Locale.ROOT).takeIf { it in LANGUAGES }
