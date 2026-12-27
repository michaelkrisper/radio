package com.krisper.radio

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.krisper.radio.stream.AdCutDataSource
import com.krisper.radio.stream.Recorder
import com.krisper.radio.stream.TitleRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Plays the stations and the saved songs: in the background, on the lock screen, via Bluetooth and Android Auto. */
@OptIn(UnstableApi::class, ExperimentalApi::class)
class RadioService : MediaLibraryService() {
    private val app get() = application as RadioApp
    private val scope = MainScope()
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory().setUserAgent(Station.USER_AGENT)
            .setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(10_000).setReadTimeoutMs(15_000)
        val source = DataSource.Factory {
            AdCutDataSource(DefaultDataSource(this, http.createDataSource()), ::recorder) { app.inAd.value = it }
        }
        // Saved songs are plain streams without an index: seeking goes by the bitrate.
        val extractors = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
        player = ExoPlayer.Builder(this, TitleRenderer.Factory(this))
            .setMediaSourceFactory(ProgressiveMediaSource.Factory(source, extractors).setLoadErrorHandlingPolicy(Stubborn))
            // The song that replaces an ad arrives in one piece: take in all there is.
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(BUFFER_MS, BUFFER_MS, 2_000, 5_000)
                    .setTargetBufferBytes(BUFFER_BYTES)
                    .build(),
            )
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Without this, controllers built on Media3 may not change the volume.
            .setDeviceVolumeControlEnabled(true)
            // Wakes up when there is something to do instead of every 10 ms.
            .experimentalSetDynamicSchedulingEnabled(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(Events())
        session = MediaLibrarySession.Builder(this, player, Library())
            // Would wake watch and Bluetooth every three seconds; a live stream has no position.
            .setPeriodicPositionUpdateEnabled(false)
            .setSessionActivity(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            .build()
        // Those who only listen via headphones or car never open the app.
        scope.launch(Dispatchers.IO) { app.updater.check() }
        // Each new song gets its cover while there is a network.
        scope.launch {
            app.songs.all.collect { all ->
                val song = all.find { it.art == null } ?: return@collect
                withContext(Dispatchers.IO) { app.songs.cover(song, Covers.image(song.title)) }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession = session

    override fun onDestroy() {
        scope.cancel()
        showWidget(false)
        session.release()
        player.release()
        app.playing = false
        app.updater.installIfIdle()
        super.onDestroy()
    }

    private fun showWidget(on: Boolean) {
        val item = player.currentMediaItem ?: return
        Widget.show(this, Widget.Now(on, item.mediaMetadata.station?.toString().orEmpty(), player.mediaMetadata.title?.toString().orEmpty()))
    }

    private fun recorder(uri: Uri, format: String, bytesPerS: Int): Recorder? =
        app.stations.at(uri.toString())?.let { Recorder(app.songs, it, format, bytesPerS) }

    private inner class Events : Player.Listener {
        private var title: String? = null
        private var cover: Job? = null
        private var pause: Job? = null

        override fun onEvents(player: Player, events: Player.Events) = showWidget(player.playWhenReady && player.playerError == null)

        /** Cover of the song, else the logo; shown on the lock screen as well. */
        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            val now = mediaMetadata.title?.toString().orEmpty()
            if (now == title) return
            title = now
            cover?.cancel()
            cover = scope.launch {
                val item = player.currentMediaItem ?: return@launch
                // A saved song brings its cover along.
                if (app.songs.find(item.mediaId) != null) return@launch
                val found = if (now.isEmpty()) null else withContext(Dispatchers.IO) { Covers.find(now) }
                val art = (found ?: app.stations.find(item.mediaId)?.logo)?.ifEmpty { null }?.toUri()
                if (item.mediaMetadata.artworkUri == art) return@launch
                // Only the image changes: the player continues without interruption.
                player.replaceMediaItem(
                    player.currentMediaItemIndex,
                    item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkUri(art).build()).build(),
                )
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            app.playing = playWhenReady
            pause?.cancel()
            if (playWhenReady) return
            pause = scope.launch {
                // Only disconnecting ends the transfer: the kernel would keep receiving for minutes.
                delay(30_000)
                player.stop()
                // An update kills the process: wait until the pause turns out to last.
                delay(30_000)
                app.updater.installIfIdle()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId ?: return
            app.last = id
            // The favorites form a playlist so that "next" switches stations; when a
            // stream ends, though, the same one should reconnect.
            player.repeatMode = if (app.songs.find(id) == null) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
        }
    }

    private inner class Library : MediaLibrarySession.Callback {
        /** On the watch there is only room for pause: no switching of stations. */
        override fun onConnectAsync(
            session: MediaSession, controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.ConnectionResult> {
            if (controller.packageName != WATCH || !controller.isTrusted) return super.onConnectAsync(session, controller)
            return Futures.immediateFuture(
                MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller).setAvailablePlayerCommands(
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon().removeAll(
                        Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                        Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    ).build(),
                ).build(),
            )
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(
            LibraryResult.ofItem(
                MediaItem.Builder().setMediaId("root").setMediaMetadata(
                    MediaMetadata.Builder().setTitle(getString(R.string.app_name))
                        .setIsBrowsable(true).setIsPlayable(false).build(),
                ).build(),
                params,
            ),
        )

        override fun onGetChildren(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String,
            page: Int, pageSize: Int, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = Futures.immediateFuture(
            LibraryResult.ofItemList(if (page == 0) app.stations.favorites.value.map(::entry) else emptyList(), params),
        )

        override fun onGetItem(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(
            app.stations.find(mediaId)?.let { LibraryResult.ofItem(entry(it), null) }
                ?: LibraryResult.ofError(androidx.media3.session.SessionError.ERROR_BAD_VALUE),
        )

        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: List<MediaItem>,
            startIndex: Int, startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            Futures.immediateFuture(
                mediaItems.mapNotNull { app.songs.find(it.mediaId) }.ifEmpty { null }?.let(::offline)
                    ?: tuned(mediaItems.firstOrNull()?.mediaId),
            )

        override fun onPlaybackResumption(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            Futures.immediateFuture(
                app.songs.find(app.last)?.let { s -> offline(app.songs.all.value.filter { it.station == s.station }.queue(s)) }
                    ?: tuned(app.last),
            )
    }

    private fun offline(songs: List<Song>) = MediaSession.MediaItemsWithStartPosition(songs.map(::playable), 0, C.TIME_UNSET)

    /** The favorites as a playlist starting at the wanted one; a search hit plays alone. */
    private fun tuned(id: String?): MediaSession.MediaItemsWithStartPosition {
        val favorites = app.stations.favorites.value
        val start = favorites.indexOfFirst { it.id == id }
        val other = if (start < 0) app.stations.find(id) else null
        val list = if (other != null) listOf(other) else favorites
        return MediaSession.MediaItemsWithStartPosition(list.map(::playable), start.coerceAtLeast(0), C.TIME_UNSET)
    }

    /** Without a title: it would take precedence over the song title from the stream. */
    private fun playable(s: Station) = MediaItem.Builder().setMediaId(s.id).setUri(s.url).setMediaMetadata(
        MediaMetadata.Builder().setArtist(s.name).setStation(s.name).setArtworkUri(s.logo.ifEmpty { null }?.toUri())
            .setIsBrowsable(false).setIsPlayable(true).build(),
    ).build()

    private fun playable(s: Song) = MediaItem.Builder().setMediaId(s.mediaId).setUri(app.songs.audio(s).toUri()).setMediaMetadata(
        MediaMetadata.Builder().setTitle(s.title).setArtist(s.from).setStation(s.from)
            .setArtworkUri((s.art?.ifEmpty { null } ?: app.stations.find(s.station)?.logo?.ifEmpty { null })?.toUri())
            .setIsBrowsable(false).setIsPlayable(true).build(),
    ).build()

    private fun entry(s: Station) = MediaItem.Builder().setMediaId(s.id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(s.name).setSubtitle(s.sub).setArtworkUri(s.logo.ifEmpty { null }?.toUri())
            .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION).setIsBrowsable(false).setIsPlayable(true).build(),
    ).build()

    /**
     * Keeps trying without reception instead of giving up after three attempts:
     * once the player stops, the service must not start again from the
     * background. Gives up after about ten minutes to save power.
     */
    private object Stubborn : DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            val status = (loadErrorInfo.exception as? HttpDataSource.InvalidResponseCodeException)?.responseCode
            if (status in 400..499 || loadErrorInfo.errorCount > 120) return C.TIME_UNSET
            return super.getRetryDelayMsFor(loadErrorInfo)
        }

        override fun getMinimumLoadableRetryCount(dataType: Int): Int = Int.MAX_VALUE
    }

    private companion object {
        const val WATCH = "com.google.android.apps.wear.companion"
        const val BUFFER_MS = 600_000
        const val BUFFER_BYTES = 16 shl 20
    }
}
