package com.krisper.radio.ui

import android.app.Application
import android.content.ComponentName
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.krisper.radio.Directory
import com.krisper.radio.RadioApp
import com.krisper.radio.RadioService
import com.krisper.radio.Station
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class RadioModel(app: Application) : AndroidViewModel(app), Player.Listener {
    data class State(
        val station: Station? = null,
        /** Playing or about to. */
        val on: Boolean = false,
        val loading: Boolean = false,
        val failed: Boolean = false,
        val title: String = "",
        /** Cover or logo. */
        val art: String = "",
    )

    data class Search(
        val query: String = "",
        val country: String? = "AT",
        val order: Directory.Order = Directory.Order.CLICKS,
        val busy: Boolean = false,
        val failed: Boolean = false,
        val found: List<Station> = emptyList(),
    )

    private val radio = app as RadioApp
    private val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, RadioService::class.java))).buildAsync()
    private var player: MediaController? = null
    private var searching: Job? = null

    val state = MutableStateFlow(State())
    val search = MutableStateFlow(Search())
    val favorites get() = radio.stations.favorites
    val inAd get() = radio.inAd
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
        val station = radio.stations.find(p.currentMediaItem?.mediaId)
        state.value = State(
            station = station,
            on = p.playWhenReady && p.playerError == null,
            loading = p.playbackState == Player.STATE_BUFFERING,
            failed = p.playerError != null,
            title = p.mediaMetadata.title?.toString().orEmpty(),
            art = p.mediaMetadata.artworkUri?.toString() ?: station?.logo.orEmpty(),
        )
    }

    /** A tap plays; the current station pauses. */
    fun tap(s: Station) {
        val p = player ?: return
        val now = state.value
        when {
            now.station?.id != s.id -> {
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

    fun toggle(s: Station) = radio.stations.toggle(s)

    fun first(s: Station) = radio.stations.first(s)

    fun find(
        query: String = search.value.query,
        country: String? = search.value.country,
        order: Directory.Order = search.value.order,
    ) {
        searching?.cancel()
        search.value = search.value.copy(query = query, country = country, order = order, busy = true, failed = false)
        searching = viewModelScope.launch {
            // search once typing rests for a moment
            delay(400)
            val found = try {
                withContext(Dispatchers.IO) { Directory.search(query.trim(), country, order) }
            } catch (_: IOException) {
                null
            }
            radio.stations.show(found.orEmpty())
            search.value = search.value.copy(busy = false, failed = found == null, found = found.orEmpty())
        }
    }

    override fun onCleared() = MediaController.releaseFuture(future)
}
