package com.krisper.radio

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64

/**
 * Selbst-Update von radio.krisperapps.de. Die CI baut nach jedem Merge das APK
 * und legt es mit `version.json` dorthin, hinter Basic-Auth. Den Zugang bringt
 * das APK mit (`assets/update.json`, nicht im Repo); fehlt die Datei
 * (CI-Pruefbau), bleibt das Update aus. Die App sieht beim Oeffnen nach, laedt
 * Neues gleich und spielt es ein, sobald sie im Hintergrund ist und nichts
 * spielt: ein Update beendet den Prozess.
 *
 * Ohne Rueckfrage geht das, weil die App sich selbst aktualisiert
 * (`USER_ACTION_NOT_REQUIRED` samt `UPDATE_PACKAGES_WITHOUT_USER_ACTION` im
 * Manifest); nur "Apps aus dieser Quelle" will Android einmal erlaubt haben.
 */
class Updater(private val app: RadioApp) {
    data class Release(val code: Long, val name: String, val apk: String, val sha256: String)

    /** Fuer die Zeile ganz unten; null, solange es nichts zu sagen gibt. */
    val state = MutableStateFlow<String?>(null)

    /** Ob die App gerade zu sehen ist; nur dann darf nichts eingespielt werden. */
    @Volatile var foreground = false

    /** Android will einmal bestaetigt haben; das geht nur aus der sichtbaren App. */
    @Volatile var confirm: Intent? = null

    @Volatile private var ready: Release? = null
    @Volatile private var lastCheck = 0L
    private val apkFile get() = File(app.cacheDir, "update.apk")
    private val login: Pair<String, String>? by lazy {
        runCatching {
            val o = JSONObject(app.assets.open("update.json").bufferedReader().use { it.readText() })
            o.getString("user") to o.getString("pass")
        }.getOrNull()
    }

    init {
        // von einem eingespielten Update uebrig
        apkFile.delete()
        // Sitzungen eines beendeten Prozesses kommen nie mehr zum Abschluss und
        // blieben sonst ewig liegen; ein neuer Prozess laedt das Update neu.
        try {
            val pi = app.packageManager.packageInstaller
            pi.mySessions.forEach { pi.abandonSession(it.sessionId) }
        } catch (_: SecurityException) {
            // gehoert schon dem System
        }
    }

    /** Ob dieses APK seinen Update-Zugang mitbringt. */
    val available: Boolean get() = login != null

    val installed: Long get() = app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode

    /** Hoechstens stuendlich nachsehen und Neues gleich laden. Blockiert. */
    fun check() {
        val (user, pass) = login ?: return
        if (ready != null || System.currentTimeMillis() - lastCheck < HOUR_MS) return
        lastCheck = System.currentTimeMillis()
        val auth = "Authorization" to basic(user, pass)
        try {
            val res = Http.get("$BASE/version.json", auth)
            if (res.status == 401) {
                state.value = "Updates: Server kennt den Zugang nicht"
                return
            }
            val r = parse(res.expectOk().text())
            if (r.code <= installed) {
                state.value = null
                return
            }
            state.value = "Update ${r.name} wird geladen …"
            val apk = Http.get("$BASE/${r.apk}", auth, timeoutMs = 300_000).expectOk().body
            if (sha256(apk) != r.sha256.lowercase()) throw IOException("Prüfsumme stimmt nicht")
            apkFile.writeBytes(apk)
            ready = r
            state.value = "Update ${r.name} kommt, sobald nichts spielt und die App zu ist"
            if (!foreground) installIfIdle()
        } catch (e: IOException) {
            // naechstes Oeffnen versucht es wieder
            lastCheck = 0
            state.value = "Update: ${e.message}"
        }
    }

    /** Im Hintergrund und bei Pause: das geladene Update einspielen. */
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

    /** Antwort des Installers; bei Erfolg kommt sie nicht mehr an, der Prozess ist dann weg. */
    class Installed : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val up = RadioApp.instance.updater
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    up.confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    up.state.value = "Update: beim nächsten Öffnen einmal bestätigen"
                }
                PackageInstaller.STATUS_SUCCESS -> up.state.value = null
                else -> {
                    up.lastCheck = 0
                    up.state.value = "Update fehlgeschlagen: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}"
                }
            }
        }
    }

    companion object {
        const val BASE = "https://radio.krisperapps.de"
        private const val HOUR_MS = 3_600_000L

        /** `version.json`, wie sie die CI schreibt. */
        fun parse(json: String): Release {
            val o = JSONObject(json)
            return Release(o.getLong("versionCode"), o.getString("versionName"), o.getString("apk"), o.getString("sha256"))
        }

        fun basic(user: String, pass: String): String =
            "Basic " + Base64.getEncoder().encodeToString("$user:$pass".toByteArray(Charsets.UTF_8))

        fun sha256(b: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    }
}
