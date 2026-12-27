package com.krisper.radio

import android.app.Application
import kotlinx.coroutines.flow.MutableStateFlow
import java.net.CookieHandler
import java.net.CookieManager

class RadioApp : Application() {
    lateinit var updater: Updater
        private set

    /** Einschlafzeit in `SystemClock.elapsedRealtime()`; null: aus. */
    val sleepAt = MutableStateFlow<Long?>(null)

    /** Ob gerade Werbung verworfen wird. */
    val inAd = MutableStateFlow(false)

    /** Ob gespielt wird oder werden soll; solange kommt kein Update. */
    @Volatile var playing = false

    override fun onCreate() {
        super.onCreate()
        instance = this
        updater = Updater(this)
        // Mit Sitzungs-Cookie laesst Antenne Vorarlberg nach einem Abriss die
        // Werbung oft weg.
        CookieHandler.setDefault(CookieManager())
    }

    companion object {
        lateinit var instance: RadioApp
            private set
    }
}
