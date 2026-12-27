package com.krisper.radio.stream

import com.krisper.radio.Covers
import com.krisper.radio.Songs
import com.krisper.radio.Station
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Records the songs of one connection to a station and saves each once it is over:
 * complete if heard from start to end, else what there is of it.
 */
class Recorder(private val songs: Songs, private val station: Station, private val format: String, private val bytesPerS: Int) {
    private val rec = ByteArrayOutputStream()
    private var title = ""

    /** Whether the current song is worth recording. */
    private var wanted = false

    /** Whether it was heard from its start. */
    private var fromStart = false

    /** Bytes since connecting or since the last ad. */
    private var since = 0L

    fun heard(chunk: ByteArray, title: String) {
        if (title != this.title) {
            save(ended = true)
            this.title = title
            // On connecting, a song is already under way; some stations send their own
            // name first and the title only a moment later.
            fromStart = since >= SETTLE_S * bytesPerS
            wanted = isSong(title) && songs.wants(station.id, title)
        }
        since += chunk.size
        if (!wanted) return
        rec.write(chunk, 0, chunk.size)
        if (rec.size() > MAX_S * bytesPerS) {
            wanted = false
            rec.reset()
        }
    }

    /** By an ad or the end of the connection: the rest of the song is missing, the start of the next one unknown. */
    fun interrupted() {
        save(ended = false)
        title = ""
        wanted = false
        since = 0
    }

    private fun save(ended: Boolean) {
        val complete = fromStart && ended && rec.size() >= WHOLE_S * bytesPerS
        if (rec.size() >= MIN_S * bytesPerS) songs.add(station, format, title, rec.toByteArray(), complete)
        rec.reset()
    }

    /** Title and audio of a saved song that fits into this stream. */
    fun spare(): Pair<String, ByteArray>? = try {
        songs.spare(station.id, format)?.let { it.title to songs.audio(it).readBytes() }
    } catch (_: IOException) {
        null
    }

    /** During news and talk many stations send "Station - Slogan". */
    private fun isSong(title: String): Boolean {
        val (artist, song) = Covers.split(title)
        if (artist == null || song.isEmpty()) return false
        val words = Covers.words(artist)
        return words.isEmpty() || !Covers.words(station.name).containsAll(words)
    }

    companion object {
        const val SETTLE_S = 30
        const val MIN_S = 30

        /** Generously low: AAC often needs less than the declared bitrate. */
        const val WHOLE_S = 75
        const val MAX_S = 600
    }
}
