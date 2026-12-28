// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive

import com.tinteractive.mytvlive.data.Channel
import com.tinteractive.mytvlive.data.Lineup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelLockTest {
    private class Kept(override var pin: String? = null, override var locks: String? = null) : ChannelLock.Keep

    private fun entry(id: String, vararg groups: String) = Lineup.Entry(id, id, "c:NL", listOf(Channel(id, id, groups.first(), "s")), groups.toList())
    private val one = entry("one", "A")
    private val two = entry("two", "A", "B")
    private val three = entry("three", "C")
    private val all = listOf(one, two, three)
    private var time = 1_000L

    private fun ChannelLock.type(pin: String) = pin.forEach { digit(it - '0') }

    @Test fun theFirstLockChoosesAPinTwice() {
        val kept = Kept()
        val lock = ChannelLock(kept) { time }
        lock.need { lock.toggle(one); lock.cover(all, emptyMap()) }
        assertEquals(ChannelLock.Step.NEW, lock.ask?.step)
        lock.type("1234")
        assertEquals(ChannelLock.Step.REPEAT, lock.ask?.step)
        lock.type("1235")                                   // not the same: from the start
        assertEquals(ChannelLock.Step.NEW, lock.ask?.step)
        assertTrue(lock.ask!!.wrong)
        assertNull(kept.pin)
        lock.type("1234"); lock.type("1234")
        assertNull(lock.ask)
        assertEquals("1234", kept.pin)
        assertTrue(lock.isLocked(one))
        assertFalse(lock.hides(one))                        // open: the PIN was just given
        lock.close()
        assertTrue(lock.hides(one))
        assertFalse(lock.hides(two))
        // Read again from what was kept.
        val again = ChannelLock(kept) { time }
        again.cover(all, emptyMap())
        assertTrue(again.hides(one))
    }

    @Test fun aGroupLocksItsChannels() {
        val kept = Kept(pin = "1111")
        val lock = ChannelLock(kept) { time }
        lock.toggleGroup("B")
        lock.toggleGroup("own")
        lock.cover(all, mapOf("own" to listOf("three")))
        assertEquals(listOf(false, true, true), all.map(lock::hides))
        assertFalse(lock.isLockedItself(two))
        lock.toggleGroup("B")
        lock.cover(all, mapOf("own" to listOf("three")))
        assertEquals(listOf(false, false, true), all.map(lock::hides))
    }

    @Test fun wrongPinsArePausedAndBackGoesAway() {
        val lock = ChannelLock(Kept(pin = "4321")) { time }
        var went = 0
        lock.need { went++ }
        repeat(5) { lock.type("0000") }
        assertTrue(lock.blocked)
        lock.type("4321")
        assertEquals(0, went)                               // also the right one waits
        time += 61_000
        lock.type("432"); lock.erase(); lock.type("21")
        assertEquals(1, went)
        lock.need { went++ }                                // open: not asked again
        assertEquals(2, went)
        lock.close()
        lock.need { went++ }
        lock.cancel()
        assertNull(lock.ask)
        assertEquals(2, went)
    }

    @Test fun theLastLockTakesThePinAlong() {
        val kept = Kept(pin = "1111")
        val lock = ChannelLock(kept) { time }
        lock.toggle(one); lock.toggleGroup("B")
        lock.toggle(one)
        assertEquals("1111", kept.pin)
        lock.toggleGroup("B")
        assertNull(kept.pin)
        lock.need {}
        assertEquals(ChannelLock.Step.NEW, lock.ask?.step)
    }

    @Test fun anotherPinNeedsTheOldOne() {
        val kept = Kept(pin = "1111")
        val lock = ChannelLock(kept) { time }
        lock.change()
        assertEquals(ChannelLock.Step.ENTER, lock.ask?.step)
        lock.type("1111")
        assertEquals(ChannelLock.Step.NEW, lock.ask?.step)
        lock.type("2222"); lock.type("2222")
        assertEquals("2222", kept.pin)
        assertNull(lock.ask)
    }

    @Test fun choosingTheFirstPinInSettingsAsksItOnce() {
        val kept = Kept()
        val lock = ChannelLock(kept) { time }
        lock.change()
        lock.type("7777"); lock.type("7777")
        assertNull(lock.ask)
        assertEquals("7777", kept.pin)
    }
}
