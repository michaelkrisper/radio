package com.krisper.radio

import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.content.edit
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.krisper.radio.stream.AdCutDataSource
import com.krisper.radio.stream.Songs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File

/** Spielt die Sender: laeuft im Hintergrund, bedient Sperrbildschirm, Bluetooth und Android Auto. */
@OptIn(UnstableApi::class)
class RadioService : MediaLibraryService() {
    private val app get() = application as RadioApp
    private val scope = MainScope()
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory().setUserAgent(Station.USER_AGENT)
            .setConnectTimeoutMs(10_000).setReadTimeoutMs(15_000)
        val source = DataSource.Factory {
            AdCutDataSource(http.createDataSource(), ::songsOf) { app.inAd.value = it }
        }
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(ProgressiveMediaSource.Factory(source).setLoadErrorHandlingPolicy(Stubborn))
            // Der Ersatzsong fuer Werbung kommt am Stueck: alles aufnehmen, was da ist.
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
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        // Die Sender liegen als Liste im Player, damit "weiter" den Sender
        // wechselt; endet ein Strom, soll aber derselbe neu verbinden.
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.addListener(Events())
        session = MediaLibrarySession.Builder(this, player, Library())
            .setSessionActivity(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            .build()
        scope.launch { app.sleepAt.collectLatest(::sleep) }
        // Wer nur ueber Kopfhoerer oder Auto hoert, oeffnet die App nie.
        scope.launch(Dispatchers.IO) { app.updater.check() }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession = session

    override fun onDestroy() {
        scope.cancel()
        session.release()
        player.release()
        app.playing = false
        app.updater.installIfIdle()
        super.onDestroy()
    }

    private fun songsOf(uri: android.net.Uri): Songs {
        val id = Station.entries.find { it.url == uri.toString() }?.id ?: "andere"
        return Songs(File(cacheDir, "songs/$id"))
    }

    /** Zehn Sekunden leiser werden, dann Pause. */
    private suspend fun sleep(at: Long?) {
        player.volume = 1f
        if (at == null) return
        delay(at - SystemClock.elapsedRealtime() - FADE_STEPS * 1000L)
        for (i in FADE_STEPS - 1 downTo 0) {
            player.volume = i / FADE_STEPS.toFloat()
            delay(1000)
        }
        player.pause()
    }

    private inner class Events : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            app.playing = playWhenReady
            if (playWhenReady) return
            app.sleepAt.value = null
            // Ein Update beendet den Prozess: erst, wenn es bei der Pause bleibt.
            scope.launch {
                delay(60_000)
                app.updater.installIfIdle()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId ?: return
            getSharedPreferences(PREFS, MODE_PRIVATE).edit { putString(LAST, id) }
        }
    }

    private inner class Library : MediaLibrarySession.Callback {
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
            LibraryResult.ofItemList(if (page == 0) Station.entries.map(::entry) else emptyList(), params),
        )

        override fun onGetItem(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(
            Station.of(mediaId)?.let { LibraryResult.ofItem(entry(it), null) }
                ?: LibraryResult.ofError(androidx.media3.session.SessionError.ERROR_BAD_VALUE),
        )

        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: List<MediaItem>,
            startIndex: Int, startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            Futures.immediateFuture(tuned(mediaItems.firstOrNull()?.mediaId))

        override fun onPlaybackResumption(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            Futures.immediateFuture(tuned(getSharedPreferences(PREFS, MODE_PRIVATE).getString(LAST, null)))
    }

    /** Alle Sender als Liste, beim gewuenschten beginnend. */
    private fun tuned(id: String?): MediaSession.MediaItemsWithStartPosition {
        val start = Station.of(id) ?: Station.entries.first()
        return MediaSession.MediaItemsWithStartPosition(Station.entries.map(::playable), start.ordinal, C.TIME_UNSET)
    }

    /** Ohne Titel: ein gesetzter ginge dem laufenden Song aus dem Strom vor. */
    private fun playable(s: Station) = MediaItem.Builder().setMediaId(s.id).setUri(s.url).setMediaMetadata(
        MediaMetadata.Builder().setArtist(s.title).setStation(s.title).setIsBrowsable(false).setIsPlayable(true).build(),
    ).build()

    private fun entry(s: Station) = MediaItem.Builder().setMediaId(s.id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(s.title).setSubtitle(s.sub)
            .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION).setIsBrowsable(false).setIsPlayable(true).build(),
    ).build()

    /**
     * Im Funkloch weiterprobieren, statt nach drei Versuchen aufzugeben: haelt
     * der Player an, darf der Dienst im Hintergrund nicht wieder anlaufen. Nach
     * rund zehn Minuten ist Schluss, das kostet Strom.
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
        const val PREFS = "radio"
        const val LAST = "sender"
        const val FADE_STEPS = 10
        const val BUFFER_MS = 600_000
        const val BUFFER_BYTES = 16 shl 20
    }
}
