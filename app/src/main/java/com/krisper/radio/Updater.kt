package com.krisper.radio

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Self-update from GitHub releases. After every merge CI builds the APK and
 * publishes it together with `version.json`. The app checks when opened and once a day
 * while the phone lies idle ([UpdateJob]), downloads a new version right away and
 * installs it once it is in the background and nothing plays: an update kills the process.
 *
 * This works without a prompt because the app updates itself
 * (`USER_ACTION_NOT_REQUIRED` plus `UPDATE_PACKAGES_WITHOUT_USER_ACTION` in the
 * manifest); Android only wants "install unknown apps" allowed once.
 */
class Updater(private val app: RadioApp) {
    data class Release(val code: Long, val name: String, val apk: String, val sha256: String)

    /** For the line at the very bottom; null while there is nothing to say. */
    val state = MutableStateFlow<String?>(null)

    /** Whether the app is visible; nothing may be installed then. */
    @Volatile var foreground = false

    /** Android wants a confirmation once; only a visible app can ask for it. */
    @Volatile var confirm: Intent? = null

    @Volatile private var ready: Release? = null
    @Volatile private var lastCheck = 0L
    private val apkFile get() = File(app.cacheDir, "update.apk")

    /** Debug builds are usually signed with another key, so an update could not be installed. */
    private val enabled = app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0

    init {
        // left over from an installed update
        apkFile.delete()
        // Sessions of a dead process never complete and would stay around forever;
        // a new process downloads the update again.
        try {
            val pi = app.packageManager.packageInstaller
            pi.mySessions.forEach { pi.abandonSession(it.sessionId) }
        } catch (_: SecurityException) {
            // already owned by the system
        }
        if (enabled) UpdateJob.schedule(app)
    }

    private val installed: Long get() = app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode

    /** Checks at most once an hour and downloads a new version right away. Blocking. */
    fun check() {
        if (!enabled || ready != null || System.currentTimeMillis() - lastCheck < HOUR_MS) return
        lastCheck = System.currentTimeMillis()
        try {
            val res = Http.get("$RELEASES/latest/download/version.json")
            // A release may exist a few minutes before its files do.
            if (res.status == 404) return
            val r = parse(res.expectOk().text())
            if (r.code <= installed) {
                state.value = null
                return
            }
            state.value = "Downloading update ${r.name} …"
            val apk = Http.get("$RELEASES/download/v${r.name}/${r.apk}", timeoutMs = 300_000).expectOk().body
            if (sha256(apk) != r.sha256.lowercase()) throw IOException("checksum mismatch")
            apkFile.writeBytes(apk)
            ready = r
            state.value = "Update ${r.name} installs once nothing plays and the app is closed"
            if (!foreground) installIfIdle()
        } catch (e: IOException) {
            // the next start tries again
            lastCheck = 0
            state.value = "Update: ${e.message}"
        }
    }

    /** In the background and paused: install the downloaded update. */
    fun installIfIdle() {
        val r = ready ?: return
        if (foreground || app.playing) return
        ready = null
        try {
            val pi = app.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName)
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = pi.createSession(params)
            pi.openSession(id).use { s ->
                s.openWrite("radio.apk", 0, apkFile.length()).use { out ->
                    apkFile.inputStream().use { it.copyTo(out) }
                    s.fsync(out)
                }
                val done = PendingIntent.getBroadcast(
                    app, id, Intent(app, Installed::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                s.commit(done.intentSender)
            }
        } catch (e: Exception) {
            ready = r
            state.value = "Update ${r.name}: ${e.message}"
        }
    }

    /** The installer's answer; on success it never arrives, the process is gone by then. */
    class Installed : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val up = RadioApp.instance.updater
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    up.confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    up.state.value = "Update: confirm once when you next open the app"
                }
                PackageInstaller.STATUS_SUCCESS -> up.state.value = null
                // Not again right away: Android asks if silent updates follow each other closely.
                else -> up.state.value = "Update failed: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}"
            }
        }
    }

    companion object {
        private const val RELEASES = "https://github.com/michaelkrisper/radio/releases"
        private const val HOUR_MS = 3_600_000L

        /** `version.json` as written by CI. */
        fun parse(json: String): Release {
            val o = JSONObject(json)
            return Release(o.getLong("versionCode"), o.getString("versionName"), o.getString("apk"), o.getString("sha256"))
        }

        fun sha256(b: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    }
}
