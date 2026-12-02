// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class ChannelCodecTest {
    @Test fun roundTrip() {
        val list = listOf(
            Channel("x:1", "Noord 1", "NL | Algemeen", "1", "http://logo/1.png", "noord1.nl", 1, CatchUp(7, "xtream")),
            Channel("m:|Ünïcødé 📺", "Ünïcødé 📺", "", "http://s/2.ts"),
        )
        val bytes = ByteArrayOutputStream().also { ChannelCodec.write(list, it) }.toByteArray()
        assertEquals(list, ChannelCodec.read(ByteArrayInputStream(bytes)))
    }

    @Test fun otherVersionIsIgnored() {
        assertNull(ChannelCodec.read(ByteArrayInputStream(byteArrayOf(0, 0, 0, 99, 0, 0, 0, 0))))
    }
}
