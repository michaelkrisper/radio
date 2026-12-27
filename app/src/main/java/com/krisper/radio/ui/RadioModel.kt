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
import com.krisper.radio.Song
import com.krisper.radio.Station
import com.krisper.radio.queue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class RadioModel(app: Application) : AndroidViewModel(app), Player.Listener {
    data class State(
        /** `mediaId` of the station or saved song. */
        val id: String? = null,
        val station: String = "",
        /** A saved song, not live. */
        val saved: Boolean = false,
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
    val songs get() = radio.songs.all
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
        val id = p.currentMediaItem?.mediaId
        val station = radio.stations.find(id)
        val song = radio.songs.find(id)
        state.value = State(
            id = id,
            station = station?.name ?: song?.from.orEmpty(),
            saved = song != null,
            on = p.playWhenReady && p.playerError == null,
            loading = p.playbackState == Player.STATE_BUFFERING,
            failed = p.playerError != null,
            title = p.mediaMetadata.title?.toString().orEmpty(),
            art = p.mediaMetadata.artworkUri?.toString() ?: station?.logo.orEmpty(),
        )
    }

    /** A tap plays; the current station or song pauses. */
    fun tap(id: String) {
        if (state.value.id != id) return play(listOf(id))
        val p = player ?: return
        if (state.value.on) return p.pause()
        p.prepare()
        p.play()
    }

    /** Plays saved songs in random order, the tapped one first. */
    fun offline(songs: List<Song>, first: Song? = null) {
        if (first != null && first.mediaId == state.value.id) return tap(first.mediaId)
        play(songs.queue(first).map { it.mediaId })
    }

    private fun play(ids: List<String>) {
        val p = player ?: return
        if (ids.isEmpty()) return
        p.setMediaItems(ids.map { MediaItem.Builder().setMediaId(it).build() })
        p.prepare()
        p.play()
    }

    fun next() = player?.seekToNextMediaItem()

    fun like(s: Song) {
        viewModelScope.launch(Dispatchers.IO) { radio.songs.like(s) }
    }

    fun delete(s: Song) {
        player?.let { p ->
            (0 until p.mediaItemCount).find { p.getMediaItemAt(it).mediaId == s.mediaId }?.let(p::removeMediaItem)
        }
        viewModelScope.launch(Dispatchers.IO) { radio.songs.delete(s) }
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
