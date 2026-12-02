// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Group names as providers write them (patterns seen in a real list of 805 groups). */
class RegionsTest {
    private fun list(vararg groups: Pair<String, Int>) = groups.flatMap { (g, n) -> List(n) { i -> Channel("k:$g:$i", "$g $i", g, "s") } }

    private val sample = list(
        "NL| ALGEMEEN" to 31, "NL| FILMS" to 135, "EU| NETHERLANDS SD" to 30, "EU| LUXEMBOURG" to 6,
        "AR| MOROCCO" to 120, "AR| EGYPT" to 85, "AR| BEIN SPORTS HD" to 23,
        "IS| ISRAEL HD" to 96, "IS| HOT BOXES" to 39, "SK| SOUTH KOREA" to 53, "SK| COUPANG PPV" to 20,
        "PT| DESPORTO" to 100, "PT| CABO VERDE" to 27, "CH| SWITZERLAND" to 100, "CH| CHINA / HONGKONG" to 75, "CH| DAZN PPV" to 100,
        "SWEDEN SOCCER PPV" to 201, "DENMARK HD & HEVC" to 77, "24/7 COMEDY VIP" to 433, "24/7 DRAMA VIP" to 461, "18| FOR ADULTS" to 174,
        "LAT| MEXICO VIP" to 1258, "LAT| ARGENTINA" to 115, "UK| BBCI" to 116, "IR| IRAN" to 241, "IR| IRELAND" to 16, "MU| MUSIC CONCERTS" to 113,
        "" to 464, "BE| WALLONIË" to 147, "BE| ALGEMEEN" to 56,
    )
    private val result = Regions.analyse(sample)
    private fun keyOf(group: String) = result.keyOf(Channel("x", "x", group, "s"))

    @Test fun countriesFromCodesAndNames() {
        assertEquals("c:NL", keyOf("NL| ALGEMEEN"))
        assertEquals("c:NL", keyOf("EU| NETHERLANDS SD"))    // a region's group for a country that has its own place
        assertEquals("c:GB", keyOf("UK| BBCI"))
        assertEquals("c:SE", keyOf("SWEDEN SOCCER PPV"))
        assertEquals("c:DK", keyOf("DENMARK HD & HEVC"))
        assertEquals("c:BE", keyOf("BE| WALLONIË"))
    }

    @Test fun codesThatMeanAnotherCountry() {
        assertEquals("c:IL", keyOf("IS| ISRAEL HD"))
        assertEquals("c:IL", keyOf("IS| HOT BOXES"))         // not Iceland
        assertEquals("c:KR", keyOf("SK| COUPANG PPV"))       // not Slovakia
        assertEquals("c:PT", keyOf("PT| DESPORTO"))          // one small group of Cape Verde does not make PT Cape Verde
        assertEquals("c:CV", keyOf("PT| CABO VERDE"))
        assertEquals("c:CH", keyOf("CH| DAZN PPV"))
        assertEquals("c:CN", keyOf("CH| CHINA / HONGKONG"))
        assertEquals("c:IE", keyOf("IR| IRELAND"))
        assertEquals("c:IR", keyOf("IR| IRAN"))
    }

    @Test fun regionsAndThemes() {
        assertEquals("a:AR", keyOf("AR| MOROCCO"))           // the Arabic channels together, not Argentina
        assertEquals("a:AR", keyOf("AR| BEIN SPORTS HD"))
        assertEquals("a:LAT", keyOf("LAT| ARGENTINA"))
        assertEquals("a:EU", keyOf("EU| LUXEMBOURG"))
        assertEquals("t:24/7", keyOf("24/7 DRAMA VIP"))
        assertEquals("t:18", keyOf("18| FOR ADULTS"))
        assertEquals("t:MU", keyOf("MU| MUSIC CONCERTS"))    // not Mauritius
        assertEquals(Regions.OTHER, keyOf(""))
        val nl = result.regions.first { it.key == "c:NL" }
        assertEquals(31 + 135 + 30, nl.channels)
        assertEquals(Regions.Kind.AREA, result.regions.first { it.key == "a:AR" }.kind)
    }

    @Test fun namesAndHeaders() {
        assertEquals("KR", Regions.namedIn("SOUTH KOREA"))
        assertEquals("DZ", Regions.namedIn("ALGERIE AM +6H"))
        assertNull(Regions.namedIn("BUITENLAND"))
        assertNull(Regions.namedIn("ENTERTAINMENT HEVC"))
        assertEquals("NPO 1 HD", Regions.strip("NL| NPO 1 HD"))
        assertEquals("News", Regions.strip("UK: News"))
        assertEquals("RTL 4", Regions.strip("RTL 4"))
        assertEquals("24/7 Comedy", Regions.strip("24/7 Comedy"))
        assertTrue(Regions.isHeader("#### NL BASIS FHD ####"))
        assertTrue(Regions.isHeader("===== SPORTS ====="))
        assertFalse(Regions.isHeader("#1 Hits"))
    }

    @Test fun firstOnlyTheTvsCountry() {
        assertEquals(setOf("c:NL"), Regions.defaultShown(result.regions, "NL"))
        assertEquals(result.regions.size, Regions.defaultShown(result.regions, "JP").size)
        assertTrue("BE" in Regions.sameLanguage("nl"))
    }
}
