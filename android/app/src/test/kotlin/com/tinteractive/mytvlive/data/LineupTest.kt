// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import com.tinteractive.mytvlive.data.Lineup.Quality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Names as providers write them (patterns from a real list). */
class LineupTest {
    @Test fun theChannelsOwnName() {
        assertEquals("NPO 1", Lineup.baseName("NL| NPO 1 FHD"))
        assertEquals("NPO 1", Lineup.baseName("NL-CW| NPO 1 ᴿᴬᵂ"))
        assertEquals("NPO 1", Lineup.baseName("PLAY+| NPO 1 ᴴᴰ"))
        assertEquals("VERONICA / DISNEY JR", Lineup.baseName("NL| VERONICA LQ / DISNEY JR LQ"))
        assertEquals("ESPN 1", Lineup.baseName("NL| ESPN 1 ULTRA"))
        assertEquals("Disney+", Lineup.baseName("DE| Disney+ ᴿᴬᵂ ⁶⁰ᶠᵖˢ"))
        assertEquals("HD", Lineup.baseName("HD"))                   // nothing would remain
    }

    @Test fun versionsMatch() {
        assertEquals(Lineup.matchKey("NL| SBS6 ᴿᴬᵂ"), Lineup.matchKey("NL| SBS 6 HD"))
        assertEquals(Lineup.matchKey("PLAY+| CRIME+ INVESTIGATION ᴴᴰ"), Lineup.matchKey("NL-CW| CRIME + INVESTIGATION ᴿᴬᵂ"))
        assertEquals(Lineup.matchKey("NL| 24KITCHEN"), Lineup.matchKey("PLAY+| 24KITCHEN ᴴᴰ"))
        assertTrue(Lineup.matchKey("NL| NPO 1 EXTRA HD") != Lineup.matchKey("NL| NPO 1 HD"))
    }

    @Test fun qualityFromNameOrGroup() {
        fun q(name: String, group: String = "") = Lineup.quality(Channel("k", name, group, "s"))
        assertEquals(Quality.FHD, q("NL| NPO 1 FHD"))
        assertEquals(Quality.HD, q("NL| NPO 1 HD"))
        assertEquals(Quality.HD, q("PLAY+| NPO 1 ᴴᴰ"))
        assertEquals(Quality.RAW, q("NL-CW| NPO 1 ᴿᴬᵂ"))
        assertEquals(Quality.SD, q("NL| NPO 1 LQ"))
        assertEquals(Quality.UHD, q("NL| NPO 1", "NL| NEDERLAND ULTRA 4K"))
        assertEquals(Quality.HD, q("NL| NPO POLITIEK"))
    }

    @Test fun channelsPerGroupInTheirOrder() {
        fun e(id: String, vararg groups: String) = Lineup.Entry(id, id, "NL", listOf(Channel(id, id, "", "s")), groups.toList())
        val m = Lineup.byGroup(listOf(e("c", "News"), e("a", "Sport", "News"), e("b", "Sport", "Sport")))
        assertEquals(listOf("c", "a"), m["News"]?.map { it.id })
        assertEquals(listOf("a", "b"), m["Sport"]?.map { it.id })
        assertEquals(setOf("News", "Sport"), m.keys)
    }

    @Test fun countsEachTvChannelOnce() {
        val ch = listOf(
            Channel("1", "NL| NPO 1 HD", "NL| ALGEMEEN", "u"), Channel("2", "NL| NPO 1 FHD", "NL| ALGEMEEN", "u"),
            Channel("3", "NL-CW| NPO 1 ᴿᴬᵂ", "NL| CAIWAY ᴿᴬᵂ", "u"), Channel("4", "NL| NPO 2 HD", "NL| ALGEMEEN", "u"),
            Channel("5", "NL| RADIO 538", "NL| RADIO LIVE", "u"), Channel("6", "NL: DAZN PPV 1", "NL| DAZN PPV", "u"),
            Channel("7", "NL| SKY RADIO", "NL| TELE2 RADIO ᴿᴬᵂ ᴳᴼᴸᴰ", "u"),
        )
        assertEquals(mapOf("c:NL" to 2), Lineup.tvCounts(ch) { "c:NL" })
        assertTrue(Lineup.isTv(ch[0]))
        assertTrue(!Lineup.isTv(ch[4]) && !Lineup.isTv(ch[5]) && !Lineup.isTv(ch[6]))
    }

    @Test fun oneEntryPerChannelInTheProvidersOrder() {
        val ch = listOf(
            Channel("1", "NL| NPO 1 HD", "NL| ALGEMEEN", "u1"), Channel("2", "NL| NPO 2 HD", "NL| ALGEMEEN", "u2"),
            Channel("3", "NL| NPO 1 FHD", "NL| ALGEMEEN", "u3"), Channel("4", "NL-CW| NPO 1 ᴿᴬᵂ", "NL| CAIWAY ᴿᴬᵂ", "u4"),
            Channel("5", "NL| NPO 1 LQ", "EU| NETHERLANDS SD", "u5"), Channel("6", "UK| BBC ONE HD", "UK| BBCI", "u6"),
            Channel("7", "BE| NPO 1", "BE| ALGEMEEN", "u7"),
        )
        val region = mapOf("UK| BBCI" to "c:GB", "BE| ALGEMEEN" to "c:BE")
        val entries = Lineup.build(ch, { region[it.group] ?: "c:NL" }, { it != "c:GB" })
        assertEquals(listOf("NPO 1", "NPO 2", "NPO 1"), entries.map { it.name })      // Belgium's NPO 1 is its own
        val npo1 = entries.first()
        assertEquals(listOf("3", "1", "4", "5"), npo1.versions.map { it.key })        // FHD, HD, RAW, SD
        assertEquals(listOf("NL| ALGEMEEN", "NL| CAIWAY ᴿᴬᵂ", "EU| NETHERLANDS SD"), npo1.groups)
        val best = Lineup.build(ch, { region[it.group] ?: "c:NL" }, { true }, Lineup.Preference.LIGHT).first()
        assertEquals("1", best.versions.first().key)
    }
}
