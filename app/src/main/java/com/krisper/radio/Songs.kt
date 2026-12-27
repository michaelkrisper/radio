package com.krisper.radio

import com.krisper.radio.stream.Adts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONException
import java.io.File
import java.io.IOException

/**
 * The saved songs: a list as JSON, and for each song the audio as received
 * (`<id>.song`) and the cover (`<id>.jpg`). Beyond [limit] bytes others
 * make room for new ones, except for those the user likes.
 */
class Songs(
    private val dir: File,
    private val limit: Long = 4L shl 30,
    private val millis: () -> Long = System::currentTimeMillis,
) {
    private val index = File(dir, "songs.json")
    private val list = MutableStateFlow(load())
    private var lastSpare = 0L

    /** Last recorded first. */
    val all: StateFlow<List<Song>> = list

    fun find(mediaId: String?): Song? {
        val id = mediaId?.substringAfter(Song.PREFIX, "")?.toLongOrNull() ?: return null
        return list.value.find { it.id == id }
    }

    /** Whether a recording of this song would be of use. */
    fun wants(station: String, title: String): Boolean = named(station, title)?.complete != true

    private fun named(station: String, title: String) = list.value.find { it.station == station && it.title == title }

    fun audio(s: Song) = File(dir, "${s.id}.song")

    private fun image(s: Song) = File(dir, "${s.id}.jpg")

    /** Replaces an incomplete recording of the same song if this one is complete or at least longer. */
    @Synchronized
    fun add(station: Station, format: String, title: String, audio: ByteArray, complete: Boolean) {
        val old = named(station.id, title)
        if (old != null && (old.complete || !complete && audio.size <= audio(old).length())) return
        val s = old?.copy(format = format, complete = complete)
            ?: Song(maxOf(millis(), (list.value.maxOfOrNull { it.id } ?: 0) + 1), title, station.id, station.name, format, complete)
        val tmp = File(dir, "tmp")
        val start = Adts.start(audio)
        try {
            dir.mkdirs()
            tmp.outputStream().use { it.write(audio, start, audio.size - start) }
            tmp.renameTo(audio(s))
        } catch (_: IOException) {
            // storage full: do without this song
            tmp.delete()
            return
        }
        val all = listOf(s) + list.value.filter { it.id != s.id }
        val surplus = surplus(all)
        save(all - surplus)
        surplus.forEach(::erase)
    }

    /** Incomplete songs go first, the shortest before the others, then the oldest. */
    private fun surplus(all: List<Song>): Set<Song> {
        val (complete, rest) = all.filter { !it.liked }.partition { it.complete }
        var room = limit
        return (complete + rest.sortedByDescending { audio(it).length() }).filterTo(mutableSetOf()) {
            room -= audio(it).length()
            room < 0
        }
    }

    /** A random song to fill the gap an ad leaves, preferably complete and neither the last one again nor the one just heard. */
    @Synchronized
    fun spare(station: String, format: String): Song? {
        val fitting = list.value.filter { it.station == station && it.format == format }
        val others = fitting.drop(1).filter { it.id != lastSpare }
        val s = others.filter { it.complete }.randomOrNull() ?: others.randomOrNull() ?: fitting.lastOrNull()
        lastSpare = s?.id ?: 0
        return s
    }

    fun like(s: Song) = change(s) { it.copy(liked = !it.liked) }

    /** Null if there is none. */
    @Synchronized
    fun cover(s: Song, jpg: ByteArray?) {
        val art = try {
            jpg?.let { image(s).writeBytes(it) }?.let { image(s).toURI().toString() }
        } catch (_: IOException) {
            null
        }
        change(s) { it.copy(art = art.orEmpty()) }
    }

    @Synchronized
    fun delete(s: Song) {
        save(list.value.filter { it.id != s.id })
        erase(s)
    }

    @Synchronized
    private fun change(s: Song, to: (Song) -> Song) = save(list.value.map { if (it.id == s.id) to(it) else it })

    private fun erase(s: Song) {
        audio(s).delete()
        image(s).delete()
    }

    private fun save(new: List<Song>) {
        list.value = new
        try {
            val tmp = File(index.path + ".tmp")
            tmp.writeText(JSONArray(new.map { it.toJson() }).toString())
            tmp.renameTo(index)
        } catch (_: IOException) {
            // storage full: the next change tries again
        }
    }

    private fun load(): List<Song> {
        val files = dir.list().orEmpty().toSet()
        val songs = try {
            if (index.name in files) Song.parse(index.readText()).filter { audio(it).name in files } else emptyList()
        } catch (_: JSONException) {
            emptyList()
        }
        // left behind when the process ended at the wrong moment
        val known = songs.mapTo(mutableSetOf()) { it.id.toString() }
        files.filter { it != index.name && it.substringBefore('.') !in known }.forEach { File(dir, it).delete() }
        return songs
    }
}
