// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class GuideTest {
    private val xml = """<?xml version="1.0" encoding="UTF-8"?>
        <tv>
          <channel id="NPO1.nl"><display-name>NPO 1 HD</display-name></channel>
          <channel id="rtl4.nl"><display-name lang="nl">RTL 4</display-name></channel>
          <channel id="other.uk"><display-name>Other</display-name></channel>
          <programme start="20261130190000 +0100" stop="20261130200000 +0100" channel="NPO1.nl"><title>Het weer</title></programme>
          <programme start="20261130200000 +0100" stop="20261130202500 +0100" channel="NPO1.nl"><title lang="nl">Achtuurjournaal</title><desc>Nieuws &amp; weer</desc></programme>
          <programme start="20261130202500 +0100" stop="20261130211000 +0100" channel="NPO1.nl"><title>Ons land</title></programme>
          <programme start="20261130200000 +0100" stop="20261130213000 +0100" channel="rtl4.nl"><title>Quiz</title></programme>
          <programme start="20261130200000 +0100" stop="20261130210000 +0100" channel="other.uk"><title>Not wanted</title></programme>
        </tv>"""

    private val at2012 = XmlTv.time("20261130201200 +0100")

    private fun parse() = XmlTv.parse(ByteArrayInputStream(xml.toByteArray()), KXmlParser(), setOf("NPO1.nl"), setOf("RTL 4"),
        from = XmlTv.time("20261130000000 +0100"), to = XmlTv.time("20261203000000 +0100"), now = 1L)

    @Test fun readsTimes() {
        assertEquals(XmlTv.time("20261130190000 +0000"), XmlTv.time("20261130200000 +0100"))
        assertEquals(0L, XmlTv.time("bad"))
    }

    @Test fun nowAndNextByIdOrByName() {
        val g = parse()
        val (now, next) = g.nowAndNext("NPO1.nl", "NPO 1", at2012)
        assertEquals("Achtuurjournaal", now?.title)
        assertEquals("Nieuws & weer", now?.desc)
        assertEquals("Ons land", next?.title)
        // No guide id: found by its name (RTL 4 in the guide, "RTL4" in the list).
        assertEquals("Quiz", g.nowAndNext("", "NL| RTL4 FHD", at2012).first?.title)
        assertTrue(g.programmes("other.uk", "Other").isEmpty())      // not wanted
        assertNull(g.nowAndNext("", "Unknown", at2012).first)
    }

    @Test fun keptOnDisk() {
        val g = parse()
        val back = Guide.read(ByteArrayInputStream(ByteArrayOutputStream().also { g.write(it) }.toByteArray()))!!
        assertEquals(g.byChannel, back.byChannel)
        assertEquals(g.idByName, back.idByName)
    }
}
