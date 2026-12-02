// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/** The language list, the resource folders, the APK's locale filter and the texts agree. */
class LanguagesTest {
    private val res = listOf("src/main/res", "app/src/main/res").map(::File).first { it.isDirectory }

    /** Same mapping as QUALIFIER in tools/strings.py. */
    private fun folder(tag: String) = if (tag == "en") "values" else "values-$tag"

    private fun keys(f: File): Set<String> =
        Regex("<string name=\"([^\"]+)\"").findAll(f.readText()).map { it.groupValues[1] }.toSet()

    @Test fun everyLanguageHasANameAndTexts() {
        assertEquals(LANGUAGES.toSet(), LANGUAGE_NAMES.keys)
        for (l in LANGUAGES) assertTrue("texts for $l", File(res, folder(l) + "/strings.xml").isFile)
    }

    @Test fun everyTextFolderIsALanguage() {
        val folders = res.listFiles().orEmpty().filter { File(it, "strings.xml").isFile }.map { it.name }.toSet()
        assertEquals(LANGUAGES.map(::folder).toSet(), folders)
    }

    /** The APK keeps only the languages in localeFilters: a language missing there silently shows English. */
    @Test fun everyLanguageIsKeptInTheApk() {
        val gradle = listOf("build.gradle.kts", "app/build.gradle.kts").map(::File).first { it.isFile }.readText()
        val block = gradle.substringAfter("localeFilters += listOf(").substringBefore(")")
        val kept = Regex("\"([^\"]+)\"").findAll(block).map { it.groupValues[1] }.toSet()
        assertEquals(LANGUAGES.toSet(), kept)
    }

    @Test fun everyLanguageHasEveryText() {
        val english = keys(File(res, "values/strings.xml"))
        assertTrue(english.isNotEmpty())
        for (l in LANGUAGES) assertEquals("keys of $l", english, keys(File(res, folder(l) + "/strings.xml")))
    }

    @Test fun theTvsLanguageIsRecognised() {
        assertEquals("nl", languageFor(Locale.forLanguageTag("nl-BE")))
        assertEquals("de", languageFor(Locale.forLanguageTag("de-AT")))
        assertEquals("fr", languageFor(Locale.forLanguageTag("fr-CA")))
        assertEquals("en", languageFor(Locale.forLanguageTag("en-GB")))
        assertNull(languageFor(Locale.forLanguageTag("ja-JP")))
    }
}
