package com.krisper.radio.stream

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

class Song(val title: String, val audio: ByteArray)

/**
 * Spare songs of one station, recorded in full while listening, so that something
 * plays while an ad is skipped. Kept in the cache; each file holds a line with the
 * title, then the audio as received, and is named after the time.
 */
class Songs(private val dir: File, bytesPerS: Int, private val millis: () -> Long = System::currentTimeMillis) {
    private val min = 90 * bytesPerS
    private val max = 420 * bytesPerS
    private val rec = ByteArrayOutputStream()
    private var title = ""

    /** Whether the current song was recorded from its start. */
    private var whole = false

    fun heard(chunk: ByteArray, title: String) {
        if (title != this.title) {
            if (whole && rec.size() >= min) keep()
            // The first title after connecting is already under way.
            // Records only while one is missing: otherwise it would write to flash all day.
            whole = this.title.isNotEmpty() && title.isNotEmpty() && files().size < KEEP
            this.title = title
            rec.reset()
        }
        if (!whole) return
        rec.write(chunk, 0, chunk.size)
        if (rec.size() > max) {
            whole = false
            rec.reset()
        }
    }

    /** An ad within the song: its end is missing, the start of the next one unknown. */
    fun interrupted() {
        whole = false
        title = ""
        rec.reset()
    }

    /** The oldest song; it is gone afterwards unless it is the last one. */
    fun next(): Song? {
        val all = files()
        val file = all.firstOrNull() ?: return null
        return try {
            val bytes = file.readBytes()
            val nl = bytes.indexOf('\n'.code.toByte())
            Song(String(bytes, 0, nl), bytes.copyOfRange(nl + 1, bytes.size))
        } catch (_: IOException) {
            null
        } finally {
            if (all.size > 1) file.delete()
        }
    }

    private fun keep() {
        try {
            dir.mkdirs()
            val tmp = File(dir, "tmp")
            tmp.outputStream().use {
                it.write((title.replace('\n', ' ') + "\n").toByteArray())
                rec.writeTo(it)
            }
            tmp.renameTo(File(dir, "${millis()}.song"))
            // All stations together: their directories are siblings.
            dir.parentFile?.walk()?.filter { it.extension == "song" }?.sortedBy { it.name }?.toList()
                ?.dropLast(KEEP_ALL)?.forEach { it.delete() }
        } catch (_: IOException) {
            // storage full: do without this song
        }
    }

    private fun files(): List<File> =
        dir.listFiles { f -> f.extension == "song" }.orEmpty().sortedBy { it.name }

    companion object {
        const val KEEP = 2
        const val KEEP_ALL = 10
    }
}
