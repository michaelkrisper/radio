package com.krisper.radio

import android.app.Application
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.net.CookieHandler
import java.net.CookieManager

class RadioApp : Application() {
    lateinit var updater: Updater
        private set

    lateinit var stations: Stations
        private set

    val songs by lazy {
        // Spare songs of versions up to 0.1.
        File(cacheDir, "songs").deleteRecursively()
        Songs(File(filesDir, "songs"))
    }

    /** `mediaId` of the last station or saved song, for the widget and the play button. */
    var last: String?
        get() = getSharedPreferences("radio", MODE_PRIVATE).getString("station", null)
        set(id) = getSharedPreferences("radio", MODE_PRIVATE).edit { putString("station", id) }

    /** Whether an ad is being skipped right now. */
    val inAd = MutableStateFlow(false)

    /** Playing or about to; no update is installed meanwhile. */
    @Volatile var playing = false

    override fun onCreate() {
        super.onCreate()
        instance = this
        updater = Updater(this)
        stations = Stations(File(filesDir, "favorites.json"))
        // With its session cookie Antenne Vorarlberg often leaves out the ads
        // after a reconnect.
        CookieHandler.setDefault(CookieManager())
    }

    companion object {
        lateinit var instance: RadioApp
            private set
    }
}
