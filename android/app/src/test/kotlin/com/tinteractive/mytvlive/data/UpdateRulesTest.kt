// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRulesTest {
    @Test fun readsWhatPmSaid() {
        assertNull(UpdateRules.installResult(""))
        assertNull(UpdateRules.installResult("Performing Streamed Install"))
        assertEquals(UpdateUi.Problem.NONE, UpdateRules.installResult("Performing Streamed Install\nSuccess\n"))
        assertEquals(UpdateUi.Problem.NO_SPACE, UpdateRules.installResult("Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE]"))
        assertEquals(UpdateUi.Problem.FOREIGN_KEY, UpdateRules.installResult("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match]"))
        assertEquals(UpdateUi.Problem.FAILED, UpdateRules.installResult("Failure [INSTALL_FAILED_VERSION_DOWNGRADE]"))
    }

    @Test fun theScriptRunsApartAndOpensTheAppAgain() {
        val s = UpdateRules.installScript("com.tinteractive.mytvlive", "com.tinteractive.mytvlive.MainActivity", reopen = true)
        assertTrue(s.contains("pm install -r /data/local/tmp/mytvlive-update.apk"))
        assertTrue(s.contains("am start -n com.tinteractive.mytvlive/com.tinteractive.mytvlive.MainActivity"))
        assertTrue(s.contains("nohup") && s.endsWith("sleep 2"))
        assertTrue(!UpdateRules.installScript("a.b", "a.b.C", reopen = false).contains("am start"))
    }

    @Test fun refusesNamesThatCouldCarryACommand() {
        assertThrows(IllegalArgumentException::class.java) { UpdateRules.installScript("a.b; rm -rf /", "a.b.C", true) }
    }
}
