package com.krisper.radio.ui

import android.app.Application
import android.content.ComponentName
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.krisper.radio.RadioApp
import com.krisper.radio.RadioService
import com.krisper.radio.Station
import kotlinx.coroutines.flow.MutableStateFlow

class RadioModel(app: Application) : AndroidViewModel(app), Player.Listener {
    data class State(
        val station: Station? = null,
        /** Spielt oder will spielen. */
        val on: Boolean = false,
        val loading: Boolean = false,
        val failed: Boolean = false,
        val title: String = "",
    )

    private val radio = app as RadioApp
    private val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, RadioService::class.java))).buildAsync()
    private var player: MediaController? = null

    val state = MutableStateFlow(State())
    val inAd get() = radio.inAd
    val sleepAt get() = radio.sleepAt
    val update get() = radio.updater.state
    val version: String = app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()

    init {
        future.addListener({
            player = runCatching { future.get() }.getOrNull()?.also {
                it.addListener(this)
                refresh(it)
            }
        }, ContextCompat.getMainExecutor(app))
    }

    override fun onEvents(player: Player, events: Player.Events) = refresh(player)

    private fun refresh(p: Player) {
        state.value = State(
            station = Station.of(p.currentMediaItem?.mediaId),
            on = p.playWhenReady && p.playerError == null,
            loading = p.playbackState == Player.STATE_BUFFERING,
            failed = p.playerError != null,
            title = p.mediaMetadata.title?.toString().orEmpty(),
        )
    }

    /** Antippen spielt; der laufende Sender macht Pause. */
    fun tap(s: Station) {
        val p = player ?: return
        val now = state.value
        when {
            now.station != s -> {
                p.setMediaItem(MediaItem.Builder().setMediaId(s.id).build())
                p.prepare()
                p.play()
            }
            now.on -> p.pause()
            else -> {
                p.prepare()
                p.play()
            }
        }
    }

    fun sleepIn(minutes: Int?) {
        sleepAt.value = minutes?.let { SystemClock.elapsedRealtime() + it * 60_000L }
    }

    override fun onCleared() = MediaController.releaseFuture(future)
}
