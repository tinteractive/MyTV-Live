// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

/**
 * The plain rules behind installing an update through the TV's own adb ([Updates], as in MyTV), with no Android in
 * them, so they are checked on a computer. The verified APK is copied to /data/local/tmp and `pm install -r` runs
 * there as adb's shell user, so Android does not ask "Do you want to update this app?".
 */
object UpdateRules {
    const val TMP_APK = "/data/local/tmp/mytvlive-update.apk"
    const val TMP_LOG = "/data/local/tmp/mytvlive-update.txt"

    /** Removes what an earlier try left. Also the first command of a try: it shows whether the app is allowed. */
    const val CLEAN = "rm -f $TMP_APK $TMP_LOG"

    /** Free space needed before a try: the download, the copy on the TV and Android's own staged copy. */
    fun spaceNeeded(size: Long): Long = size * 5 / 2

    /** What `pm install -r` wrote so far: null while it has not finished, NONE for Success, else why not. */
    fun installResult(out: String): UpdateUi.Problem? {
        val o = out.trim()
        if (o.isEmpty()) return null
        if (o.lines().any { it.trim() == "Success" }) return UpdateUi.Problem.NONE
        if (!o.contains("Failure") && !o.contains("Error") && !o.contains("Exception")) return null
        return failure(o)
    }

    /** Why an install or a copy to the TV failed, from what Android said. */
    fun failure(msg: String): UpdateUi.Problem = when {
        msg.contains("INSUFFICIENT_STORAGE") || msg.contains("No space left", ignoreCase = true) || msg.contains("ENOSPC") -> UpdateUi.Problem.NO_SPACE
        msg.contains("UPDATE_INCOMPATIBLE") || msg.contains("INCONSISTENT_CERTIFICATES") || msg.contains("NO_CERTIFICATES") ||
            msg.contains("SIGNATURE") -> UpdateUi.Problem.FOREIGN_KEY
        else -> UpdateUi.Problem.FAILED
    }

    /**
     * The shell line that installs the copied file. It runs on the TV apart from the app (setsid, nohup, nothing left
     * open), because Android stops the app while it replaces it, and that closes the app's adb link. It then deletes
     * the copy, and on Success opens [activity] again when [reopen] (the app was on screen). The trailing sleep
     * matters: the "shell:" stream runs on a pty, and when the outer sh exits, the pty hangs up its process group
     * before the background child has called setsid; two seconds let it leave first.
     */
    fun installScript(pkg: String, activity: String, reopen: Boolean): String {
        require(Regex("[A-Za-z0-9_.]+").matches(pkg) && Regex("[A-Za-z0-9_.]+").matches(activity))
        val back = if (reopen) "; grep -q Success $TMP_LOG && am start -n $pkg/$activity" else ""
        val body = "pm install -r $TMP_APK > $TMP_LOG 2>&1; rm -f $TMP_APK$back"
        return "rm -f $TMP_LOG; \$(command -v setsid) nohup sh -c '$body' > /dev/null 2>&1 < /dev/null & sleep 2"
    }
}
