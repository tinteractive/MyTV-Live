// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GenreTest {
    @Test fun knowsTheWordsOfSeveralLanguages() {
        val expected = mapOf(
            "Film" to Genre.FILM, "Movie / Drama" to Genre.FILM, "Actiefilm" to Genre.FILM, "Películas" to Genre.FILM,
            "Sport" to Genre.SPORT, "Sports" to Genre.SPORT, "Voetbalmagazine" to Genre.SPORT, "Fußball" to Genre.SPORT,
            "Nieuws" to Genre.NEWS, "News / Current affairs" to Genre.NEWS, "Nachrichten" to Genre.NEWS,
            "Children's / Youth programmes" to Genre.KIDS, "Kinderfilm" to Genre.KIDS,
            "Documentaire" to Genre.DOCUMENTARY, "Série" to Genre.SERIES, "Dramaserie" to Genre.SERIES, "Soap" to Genre.SERIES,
            "Music / Ballet / Dance" to Genre.MUSIC, "Muziek" to Genre.MUSIC,
        )
        expected.forEach { (text, genre) -> assertEquals(text, genre, Genre.of(text)) }
        listOf("", "Talkshow", "Amusement", "Lifestyle", "12").forEach { assertNull(it, Genre.of(it)) }
    }
}
