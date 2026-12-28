// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.PackageInfoCompat
import com.tinteractive.mytvlive.BuildConfig
import com.tinteractive.mytvlive.quietly
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** What update.json announces: the newest version, where its APK is, its size and SHA-256, and what is new. */
data class Release(
    val version: String, val code: Long, val apkUrl: String, val size: Long, val sha256: String,
    /** What is new in plain text (the newest version's notes); empty when nothing is newer than what is installed. */
    val notes: String,
    /** The versions newer than the installed one with their notes, newest first, as JSON: see [Updates.newerVersions]. */
    val history: String = "[]",
)

/** What the settings show about updates. */
data class UpdateUi(
    /** False while the app has no place to fetch updates from (no release repository built in). */
    val supported: Boolean = false,
    val latest: String = "",
    val available: Boolean = false,
    val notes: String = "",
    /** The newer versions and their notes: [{"version","date","notes":[{"tag","text"}]}], in the viewer's language. */
    val history: String = "[]",
    val checkedAt: Long = 0L,
    val auto: Boolean = false,
    val phase: Phase = Phase.IDLE,
    val percent: Int = 0,
    val problem: Problem = Problem.NONE,
    /** This version was just installed by the updater and that was not said yet ("Updated to …"). */
    val justUpdated: String = "",
    /** Installing without Android's question, through the TV's own debug bridge ([TvAdb]). */
    val silent: Silent = Silent.UNAVAILABLE,
) {
    /** UNAVAILABLE: Network debugging is off. OFF: possible, not chosen or not allowed. ASKING: the TV shows its question. */
    enum class Silent { UNAVAILABLE, OFF, ASKING, ON }
    enum class Phase { IDLE, CHECKING, DOWNLOADING, INSTALLING }
    enum class Problem { NONE, OFFLINE, CORRUPT, FOREIGN_KEY, NEEDS_PERMISSION, CANCELLED, FAILED, NO_SPACE }
}

/**
 * Updates from the public GitHub releases of [BuildConfig.UPDATE_REPO] (as MyTV). A check reads only update.json
 * (a few KB): version, APK name, size, SHA-256 and what is new. Nothing is checked unless asked ("Check now", or the
 * weekly check when switched on). The APK is downloaded only on "Install", and installed only after:
 *  1. every request (each redirect too) went over https to GitHub's own hosts;
 *  2. size and SHA-256 equal what update.json says;
 *  3. it is this package, with a higher version code, signed with the same certificate.
 * Android's installer then asks the viewer to confirm (on Android 12+ not again once the app installed itself).
 * When the TV has Network debugging on and the viewer chose "without asking" in the settings, the verified file is
 * installed through the TV's own debug bridge instead ([TvAdb], [UpdateRules]); if that way is closed, the installer.
 */
object Updates {
    private const val MAX_APK_BYTES = 64L * 1024 * 1024
    private const val MAX_MANIFEST_BYTES = 256 * 1024
    private const val APK_NAME = "update.apk"
    private const val PREFS = "updates"
    private const val WEEK_MS = 7L * 24 * 3600 * 1000
    private const val RETRY_MS = 3600L * 1000
    private const val ACTION_RESULT = "com.tinteractive.mytvlive.INSTALL_RESULT"
    private const val TAG = "MyTVLive"
    private val GITHUB_HOSTS = setOf("github.com", "api.github.com")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var ui by mutableStateOf(UpdateUi())
        private set

    /** What the last look at the TV's debug bridge found (not kept: debugging can be switched off any time). */
    private var silent = UpdateUi.Silent.UNAVAILABLE

    private fun repo(): String? = BuildConfig.UPDATE_REPO.takeIf { Regex("[\\w.-]+/[\\w.-]+").matches(it) }
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun publish(c: Context, phase: UpdateUi.Phase = ui.phase, percent: Int = ui.percent, problem: UpdateUi.Problem = ui.problem) {
        val p = prefs(c)
        val code = p.getLong("code", 0L)
        ui = UpdateUi(
            supported = repo() != null,
            latest = p.getString("version", "").orEmpty(),
            available = code > BuildConfig.VERSION_CODE && code != p.getLong("rejected", -1L) && !p.getString("url", "").isNullOrEmpty(),
            notes = p.getString("notes", "").orEmpty(),
            history = p.getString("history", "[]").orEmpty(),
            checkedAt = p.getLong("checkedAt", 0L),
            auto = p.getBoolean("auto", false),
            phase = phase, percent = percent, problem = problem,
            justUpdated = p.getString("pending", "").orEmpty().takeIf { it == BuildConfig.VERSION_NAME && !p.getBoolean("announced", false) }.orEmpty(),
            silent = silent,
        )
    }

    /** At start: a download left from an earlier try is removed; the weekly check runs when it is due. */
    fun init(c: Context) {
        File(c.cacheDir, "updates").listFiles()?.forEach { it.delete() }
        // A try that did not end with that version running: forgotten.
        val p = prefs(c)
        if (p.contains("pending") && p.getString("pending", "") != BuildConfig.VERSION_NAME) p.edit().remove("pending").remove("reopenAt").apply()
        publish(c)
        continueInstall(c)
        weeklyCheck(c)
    }

    /** "Updated to …" was on screen: said once. */
    fun announced(c: Context) {
        prefs(c).edit().putBoolean("announced", true).remove("reopenAt").apply()
        publish(c)
    }

    /**
     * The app was replaced by a new version. When the viewer started that update a moment ago, the app opens again
     * (where Android allows a start from the background; otherwise it shows "Updated to …" at its next start).
     */
    fun afterUpdate(c: Context) {
        val p = prefs(c)
        val at = p.getLong("reopenAt", 0L)
        p.edit().remove("reopenAt").apply()
        if (at == 0L || System.currentTimeMillis() - at > REOPEN_WITHIN_MS || p.getString("pending", "") != BuildConfig.VERSION_NAME) return
        runCatching {
            c.packageManager.getLeanbackLaunchIntentForPackage(c.packageName)?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }.onFailure { Log.i(TAG, "not reopened after the update: ${it.javaClass.simpleName}") }
    }

    /** Back in the app: the install permission may have been given meanwhile. */
    fun onResume(c: Context) {
        val app = c.applicationContext
        if (ui.problem == UpdateUi.Problem.NEEDS_PERMISSION && app.packageManager.canRequestPackageInstalls()) publish(app, problem = UpdateUi.Problem.NONE)
        continueInstall(app)
    }

    /**
     * The viewer chose Install, was sent to Android's "install unknown apps" and allowed it: the install goes on by
     * itself, without choosing Install again. Android stops the app when that permission changes, so the wish is
     * kept on disk, for a few minutes.
     */
    private fun continueInstall(c: Context) {
        val app = c.applicationContext
        val p = prefs(app)
        val at = p.getLong("installWantedAt", 0L)
        if (at == 0L) return
        val fresh = System.currentTimeMillis() - at in 0..INSTALL_WANTED_MS
        if (fresh && !app.packageManager.canRequestPackageInstalls()) return      // not answered yet
        p.edit().remove("installWantedAt").apply()
        if (fresh && ui.available && ui.phase == UpdateUi.Phase.IDLE) install(app)
    }

    fun setAuto(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("auto", on).apply()
        publish(c)
        if (on) weeklyCheck(c)
    }

    /** The settings are on screen: is installing without asking possible on this TV, and is it on? Never asks the TV. */
    fun lookForSilent(c: Context) {
        val app = c.applicationContext
        if (silent == UpdateUi.Silent.ASKING) return
        scope.launch {
            val found = withContext(Dispatchers.IO) { silentNow(app) }
            if (silent != UpdateUi.Silent.ASKING) {
                silent = found
                publish(app)
            }
        }
    }

    /** Blocking. ON only when the viewer chose it and the TV still allows this app. */
    private fun silentNow(c: Context): UpdateUi.Silent = when {
        !TvAdb.reachable() -> UpdateUi.Silent.UNAVAILABLE
        !prefs(c).getBoolean("silent", false) -> UpdateUi.Silent.OFF
        runCatching { TvAdb.shell(UpdateRules.CLEAN) }.isSuccess -> UpdateUi.Silent.ON
        else -> UpdateUi.Silent.OFF
    }

    /** The viewer switches installing without asking on (the TV then asks "Allow debugging?" once) or off. */
    fun setSilent(c: Context, on: Boolean) {
        val app = c.applicationContext
        if (silent == UpdateUi.Silent.ASKING) return
        if (!on) {
            prefs(app).edit().putBoolean("silent", false).apply()
            silent = UpdateUi.Silent.OFF
            publish(app)
            return
        }
        silent = UpdateUi.Silent.ASKING
        publish(app)
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { TvAdb.shell(UpdateRules.CLEAN, prompt = true) } }
            result.exceptionOrNull()?.let { Log.i(TAG, "silent updates not allowed: ${it.javaClass.simpleName}") }
            prefs(app).edit().putBoolean("silent", result.isSuccess).apply()
            silent = when {
                result.isSuccess -> UpdateUi.Silent.ON
                result.exceptionOrNull() is TvAdb.NotAvailable -> UpdateUi.Silent.UNAVAILABLE
                else -> UpdateUi.Silent.OFF
            }
            publish(app)
        }
    }

    private fun weeklyCheck(c: Context) {
        val p = prefs(c)
        val now = System.currentTimeMillis()
        if (!p.getBoolean("auto", false) || ui.phase != UpdateUi.Phase.IDLE) return
        if (now - p.getLong("checkedAt", 0L) < WEEK_MS || now - p.getLong("triedAt", 0L) < RETRY_MS) return
        check(c, asked = false)
    }

    fun check(c: Context, asked: Boolean) {
        val app = c.applicationContext
        val repo = repo() ?: return
        if (ui.phase != UpdateUi.Phase.IDLE) return
        publish(app, phase = UpdateUi.Phase.CHECKING, problem = UpdateUi.Problem.NONE)
        scope.launch {
            prefs(app).edit().putLong("triedAt", System.currentTimeMillis()).apply()
            val release = runCatching { withContext(Dispatchers.IO) { latestRelease(repo) } }
                .onFailure { Log.w(TAG, "update check failed: ${it.javaClass.simpleName}") }.getOrNull()
            if (release != null) {
                prefs(app).edit().putLong("checkedAt", System.currentTimeMillis())
                    .putString("version", release.version).putLong("code", release.code).putString("url", release.apkUrl)
                    .putLong("size", release.size).putString("sha256", release.sha256).putString("notes", release.notes)
                    .putString("history", release.history).apply()
            }
            publish(app, phase = UpdateUi.Phase.IDLE, problem = if (release == null && asked) UpdateUi.Problem.OFFLINE else UpdateUi.Problem.NONE)
        }
    }

    private fun latestRelease(repo: String): Release {
        val conn = githubGet("https://github.com/$repo/releases/latest/download/update.json")
        val text = try {
            // At most MAX_MANIFEST_BYTES (readNBytes needs Android 13; the Philips has 11).
            conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (out.size() < MAX_MANIFEST_BYTES) {
                    val n = input.read(buffer, 0, minOf(buffer.size, MAX_MANIFEST_BYTES - out.size()))
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
                out.toString("UTF-8")
            }
        } finally {
            conn.disconnect()
        }
        return parseManifest(repo, JSONObject(text), BuildConfig.VERSION_CODE.toLong(), java.util.Locale.getDefault().language)
    }

    /**
     * update.json → what to offer (pure, unit tested). {"version","code","apk","size","sha256","notes":{"en":…,"nl":…}}
     * The APK must be a plain file name in this repository's release of that version. [lang]: the notes' language.
     */
    fun parseManifest(repo: String, json: JSONObject, installed: Long, lang: String): Release {
        val version = json.getString("version").trim()
        require(Regex("\\d{4}\\.\\d{1,2}\\.\\d{1,4}").matches(version)) { "bad version" }
        val apk = json.getString("apk")
        require(Regex("[A-Za-z0-9._-]+\\.apk").matches(apk)) { "bad file name" }
        val sha = json.getString("sha256").lowercase()
        require(sha.matches(Regex("[0-9a-f]{64}"))) { "bad sha256" }
        val size = json.getLong("size")
        require(size in 1..MAX_APK_BYTES) { "bad size" }
        val code = json.getLong("code")
        val plain = json.optJSONObject("notes")?.let { n -> n.optString(lang).ifEmpty { n.optString("en") } }.orEmpty()
        val newer = newerVersions(json, installed, lang, version, plain)
        val first = newer.optJSONObject(0)?.optJSONArray("notes")?.optJSONObject(0)?.optString("text").orEmpty()
        return Release(version, code, "https://github.com/$repo/releases/download/v$version/$apk", size, sha, if (code > installed) plain.ifEmpty { first } else "",
            newer.toString())
    }

    /**
     * The versions newer than [installed] with their notes in [lang] (else English), newest first:
     * [{"version","date","notes":[{"tag","text"}]}]. From update.json's "releases" (each note: a tag new / improved /
     * fixed / security and a text per language); an update.json without it gives its one version with [plain].
     */
    internal fun newerVersions(json: JSONObject, installed: Long, lang: String, version: String, plain: String): org.json.JSONArray {
        val out = org.json.JSONArray()
        val releases = json.optJSONArray("releases")
        for (i in 0 until minOf(releases?.length() ?: 0, MAX_VERSIONS)) {
            val r = releases?.optJSONObject(i) ?: continue
            val v = r.optString("version")
            val code = codeOf(v) ?: continue
            if (code <= installed) continue
            val notes = org.json.JSONArray()
            val given = r.optJSONArray("notes")
            for (j in 0 until minOf(given?.length() ?: 0, MAX_NOTES)) {
                val n = given?.optJSONObject(j) ?: continue
                val text = n.optString(lang).ifEmpty { n.optString("en") }.take(MAX_NOTE_CHARS)
                if (text.isNotBlank()) notes.put(JSONObject().put("tag", n.optString("tag").takeIf { it in TAGS } ?: "improved").put("text", text))
            }
            if (notes.length() > 0) out.put(JSONObject().put("version", v).put("date", r.optString("date").takeIf { DATE.matches(it) }.orEmpty()).put("notes", notes))
        }
        if (out.length() == 0 && plain.isNotBlank() && (codeOf(version) ?: 0L) > installed) {
            val notes = org.json.JSONArray()
            plain.lineSequence().filter { it.isNotBlank() }.take(MAX_NOTES).forEach { notes.put(JSONObject().put("tag", "improved").put("text", it.take(MAX_NOTE_CHARS))) }
            out.put(JSONObject().put("version", version).put("date", "").put("notes", notes))
        }
        return out
    }

    /** 2026.12.3 → 2026120003, as the build does; null for anything else. */
    internal fun codeOf(version: String): Long? =
        VERSION.matchEntire(version)?.destructured?.let { (y, m, b) -> y.toLong() * 1_000_000 + m.toLong() * 10_000 + b.toLong() }

    private val VERSION = Regex("(\\d{4})\\.(\\d{1,2})\\.(\\d{1,4})")
    private val DATE = Regex("\\d{4}-\\d{2}-\\d{2}")
    private val TAGS = setOf("new", "improved", "fixed", "security")
    private const val MAX_VERSIONS = 20
    private const val MAX_NOTES = 30
    private const val MAX_NOTE_CHARS = 400

    // ---------------------------------------------------------------- install

    fun install(c: Context) {
        val app = c.applicationContext
        val p = prefs(app)
        val url = p.getString("url", "").orEmpty()
        if (!ui.available || url.isEmpty() || ui.phase != UpdateUi.Phase.IDLE) return
        val size = p.getLong("size", 0L)
        publish(app, phase = UpdateUi.Phase.DOWNLOADING, percent = 0, problem = UpdateUi.Problem.NONE)
        scope.launch {
            // Through the TV's debug bridge when that is open to the app right now; else Android's installer.
            silent = withContext(Dispatchers.IO) { silentNow(app) }
            val viaAdb = silent == UpdateUi.Silent.ON
            if (!viaAdb && !askInstallPermission(app)) return@launch
            if (app.cacheDir.usableSpace < UpdateRules.spaceNeeded(size)) {
                done(app, UpdateUi.Problem.NO_SPACE)
                return@launch
            }
            val file = File(File(app.cacheDir, "updates").apply { mkdirs() }, APK_NAME)
            val problem = withContext(Dispatchers.IO) {
                try {
                    download(url, file, size) { pct -> scope.launch { publish(app, percent = pct) } }
                    checkApk(app, file, size, p.getString("sha256", "").orEmpty())
                } catch (e: IOException) {
                    Log.w(TAG, "update download: ${e.javaClass.simpleName}")
                    UpdateUi.Problem.OFFLINE
                }
            }
            if (problem != UpdateUi.Problem.NONE) {
                if (problem == UpdateUi.Problem.FOREIGN_KEY) p.edit().putLong("rejected", p.getLong("code", 0L)).apply()
                done(app, problem)
                return@launch
            }
            // Kept before Android stops the app: the new version says "Updated to …" once.
            p.edit().putString("pending", p.getString("version", "")).putBoolean("announced", false).remove("reopenAt").commit()
            publish(app, phase = UpdateUi.Phase.INSTALLING)
            if (viaAdb) {
                // null: the bridge closed before the install began, so Android's installer does it after all.
                val result = withContext(Dispatchers.IO) { installViaAdb(app, file) }
                if (result != null) {
                    done(app, result)
                    return@launch
                }
                if (!askInstallPermission(app)) return@launch
            }
            // The installer cannot open the app again itself: the new version does (see afterUpdate).
            p.edit().putLong("reopenAt", System.currentTimeMillis()).commit()
            runCatching { withContext(Dispatchers.IO) { handToInstaller(app, file) } }.onFailure { done(app, UpdateUi.Problem.FAILED) }
        }
    }

    /** Android's installer needs "install unknown apps" for this app; without it its settings open and the try ends. */
    private fun askInstallPermission(app: Context): Boolean {
        if (app.packageManager.canRequestPackageInstalls()) return true
        prefs(app).edit().putLong("installWantedAt", System.currentTimeMillis()).commit()
        done(app, UpdateUi.Problem.NEEDS_PERMISSION)
        quietly {
            app.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        return false
    }

    /**
     * Blocking: copies the verified file to the TV's own temp folder and lets `pm install -r` run there, apart from
     * the app. On success Android stops the app before this returns, and the script opens it again. Returns why it
     * failed, or null when nothing was installed yet and Android's installer can still do it.
     */
    private fun installViaAdb(c: Context, apk: File): UpdateUi.Problem? {
        val activity = c.packageManager.getLeanbackLaunchIntentForPackage(c.packageName)?.component?.className ?: return null
        try {
            TvAdb.push(apk, UpdateRules.TMP_APK)
            TvAdb.shell(UpdateRules.installScript(c.packageName, activity, reopen = true))
        } catch (e: IOException) {
            Log.i(TAG, "update through the debug bridge not started: ${e.javaClass.simpleName}")
            quietly { TvAdb.shell(UpdateRules.CLEAN) }
            return UpdateRules.failure(e.message.orEmpty()).takeIf { it == UpdateUi.Problem.NO_SPACE }
        } catch (e: IllegalArgumentException) {
            return null
        }
        val until = System.currentTimeMillis() + ADB_INSTALL_MS
        while (System.currentTimeMillis() < until) {
            Thread.sleep(ADB_POLL_MS)
            val said = runCatching { TvAdb.shell("cat ${UpdateRules.TMP_LOG} 2>/dev/null") }.getOrDefault("")
            val result = UpdateRules.installResult(said) ?: continue
            if (result != UpdateUi.Problem.NONE) Log.w(TAG, "update through the debug bridge failed: ${said.trim().take(LOG_CHARS)}")
            quietly { TvAdb.shell(UpdateRules.CLEAN) }
            return result
        }
        quietly { TvAdb.shell(UpdateRules.CLEAN) }
        return UpdateUi.Problem.FAILED
    }

    private fun done(c: Context, problem: UpdateUi.Problem) {
        File(File(c.cacheDir, "updates"), APK_NAME).delete()
        publish(c, phase = UpdateUi.Phase.IDLE, percent = 0, problem = problem)
    }

    /** GET over https, following redirects one by one so every hop stays on GitHub. */
    private fun githubGet(address: String): HttpURLConnection {
        var url = URL(address)
        repeat(MAX_REDIRECTS) {
            val hostOk = url.host in GITHUB_HOSTS || url.host.endsWith(".githubusercontent.com")
            if (url.protocol != "https" || !hostOk) throw IOException("refused host")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_MS
                readTimeout = READ_MS
                setRequestProperty("User-Agent", "MyTVLive/${BuildConfig.VERSION_NAME}")
            }
            when (conn.responseCode) {
                in 200..299 -> return conn
                in 300..399 -> {
                    val next = conn.getHeaderField("Location")
                    conn.disconnect()
                    url = URL(url, next ?: throw IOException("empty redirect"))
                }
                else -> {
                    val code = conn.responseCode
                    conn.disconnect()
                    throw IOException("HTTP $code")
                }
            }
        }
        throw IOException("too many redirects")
    }

    private fun download(url: String, target: File, expected: Long, progress: (Int) -> Unit) {
        val conn = githubGet(url)
        try {
            val total = if (expected > 0) expected else MAX_APK_BYTES
            var received = 0L
            var last = -1
            conn.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        received += n
                        if (received > total) throw IOException("larger than announced")
                        out.write(buffer, 0, n)
                        val pct = (received * 100 / total).toInt()
                        if (pct >= last + 5) {
                            last = pct
                            progress(pct)
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun checkApk(c: Context, apk: File, size: Long, sha256: String): UpdateUi.Problem {
        if (apk.length() != size || hexSha256(apk) != sha256) return UpdateUi.Problem.CORRUPT
        val pm = c.packageManager
        @Suppress("DEPRECATION")
        val flags = PackageManager.GET_SIGNATURES or (if (android.os.Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else 0)
        val incoming = pm.getPackageArchiveInfo(apk.path, flags) ?: return UpdateUi.Problem.CORRUPT
        if (incoming.packageName != c.packageName) return UpdateUi.Problem.CORRUPT
        val installed = pm.getPackageInfo(c.packageName, flags)
        if (PackageInfoCompat.getLongVersionCode(incoming) <= PackageInfoCompat.getLongVersionCode(installed)) return UpdateUi.Problem.CORRUPT
        val mine = certificates(installed)
        val theirs = certificates(incoming)
        // Some builds cannot read certificates from a file that is not installed; Android's installer checks again.
        if (mine.isNotEmpty() && theirs.isNotEmpty() && mine != theirs) return UpdateUi.Problem.FOREIGN_KEY
        return UpdateUi.Problem.NONE
    }

    private fun certificates(info: android.content.pm.PackageInfo): Set<String> {
        @Suppress("DEPRECATION")
        val signers = (if (android.os.Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else null) ?: info.signatures
        return signers?.map { hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }?.toSet().orEmpty()
    }

    private fun hexSha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val b = ByteArray(1 shl 16)
            while (true) {
                val n = s.read(b)
                if (n < 0) break
                md.update(b, 0, n)
            }
        }
        return hex(md.digest())
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    private fun handToInstaller(c: Context, apk: File) {
        val installer = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(c.packageName)
            if (android.os.Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val callback = PendingIntent.getBroadcast(
                c, id, Intent(c, InstallResult::class.java).setAction(ACTION_RESULT), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(callback.intentSender)
        }
    }

    /** What Android's installer says (only through the app's own PendingIntent; not exported). */
    class InstallResult : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.action != ACTION_RESULT) return
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    @Suppress("DEPRECATION")
                    val ask = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    if (ask == null) done(c, UpdateUi.Problem.FAILED)
                    else runCatching { c.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { done(c, UpdateUi.Problem.FAILED) }
                }
                PackageInstaller.STATUS_SUCCESS -> done(c, UpdateUi.Problem.NONE)
                PackageInstaller.STATUS_FAILURE_ABORTED -> done(c, UpdateUi.Problem.CANCELLED)
                PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> done(c, UpdateUi.Problem.FOREIGN_KEY)
                PackageInstaller.STATUS_FAILURE_STORAGE -> done(c, UpdateUi.Problem.NO_SPACE)
                else -> done(c, UpdateUi.Problem.FAILED)
            }
        }
    }

    /** The app was replaced (an update): see [afterUpdate]. */
    class Replaced : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) afterUpdate(c)
        }
    }

    private const val REOPEN_WITHIN_MS = 10 * 60_000L
    private const val INSTALL_WANTED_MS = 10 * 60_000L
    private const val ADB_INSTALL_MS = 120_000L
    private const val ADB_POLL_MS = 1_000L
    private const val LOG_CHARS = 200
    private const val MAX_REDIRECTS = 6
    private const val CONNECT_MS = 10_000
    private const val READ_MS = 30_000
}
