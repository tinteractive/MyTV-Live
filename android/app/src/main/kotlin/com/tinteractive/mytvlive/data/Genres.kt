// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import java.text.Normalizer
import java.util.Locale

/** What kind of programme is on, from the guide's own words for it, which differ per guide and language. */
enum class Genre(words: String) {
    // The first that fits wins: "children's film" is for children, "sports news" is sport, "film documentary" a documentary.
    KIDS("kind kinder kids child children jeugd jugend youth enfant jeunesse infantil infantiles bambini ragazzi crianca criancas cartoon cartoons tekenfilm animatie"),
    SPORT("sport sports sportif deporte deportes desporto esporte esportes voetbal fussball fußball football futbol calcio futebol soccer tennis racing"),
    NEWS("news nieuws nachrichten actualite actualites journal information noticias notizie telegiornale actualiteiten current weather weer wetter meteo"),
    DOCUMENTARY("documentaire documentaires documentary documentaries dokumentation doku documental documentales documentario documentari docu natuur nature natur wildlife"),
    MUSIC("muziek music musik musique musica concert konzert concierto concerto"),
    SERIES("serie series serien soap soaps sitcom telenovela telenovelas feuilleton krimiserie novela"),
    FILM("film films movie movies speelfilm spielfilm cinema cine pelicula peliculas filme filmes telefilm"),
    ;

    private val words = words.split(' ').toSet()

    companion object {
        /** The order in the channel list. */
        val SHOWN = listOf(FILM, SERIES, SPORT, NEWS, KIDS, DOCUMENTARY, MUSIC)

        private val MARKS = Regex("\\p{Mn}+")
        private val SPLIT = Regex("[^\\p{L}]+")

        /** The genre [text] ("Movie / Drama", "Sportmagazine", "Série") stands for; null for the rest. */
        fun of(text: String): Genre? {
            if (text.isEmpty()) return null
            val said = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(MARKS, "").split(SPLIT).filter { it.isNotEmpty() }
            return entries.firstOrNull { g -> said.any { it in g.words } }
                // Dutch and German write words together: "voetbalmagazine", "Actiefilm", "Dramaserie".
                ?: entries.firstOrNull { g -> said.any { s -> g.words.any { it.length >= LONG_WORD && (s.startsWith(it) || s.endsWith(it)) } } }
        }

        private const val LONG_WORD = 4
    }
}
