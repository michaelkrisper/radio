package com.krisper.radio.stream

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

class Song(val title: String, val mp3: ByteArray)

/**
 * Vorrat eines Senders: ganze Songs, beim Hoeren mitgeschnitten, damit etwas
 * laeuft, waehrend Werbung wegfaellt. Liegt im Cache, je Datei eine Zeile Titel
 * und dann MP3; der Name ist die Uhrzeit.
 */
class Songs(private val dir: File, private val millis: () -> Long = System::currentTimeMillis) {
    private val rec = ByteArrayOutputStream()
    private var title = ""

    /** Ob der laufende Song von Anfang an dabei ist. */
    private var whole = false

    fun heard(chunk: ByteArray, title: String) {
        if (title != this.title) {
            if (whole && rec.size() >= MIN_BYTES) keep()
            // Der erste Titel nach dem Verbinden laeuft schon.
            whole = this.title.isNotEmpty() && title.isNotEmpty()
            this.title = title
            rec.reset()
        }
        if (!whole) return
        rec.write(chunk, 0, chunk.size)
        if (rec.size() > MAX_BYTES) {
            whole = false
            rec.reset()
        }
    }

    /** Werbung mitten im Song: der Rest fehlt, der naechste faengt unbekannt an. */
    fun interrupted() {
        whole = false
        title = ""
        rec.reset()
    }

    /** Der aelteste Song; danach ist er weg, ausser es ist der letzte. */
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
            files().dropLast(KEEP).forEach { it.delete() }
        } catch (_: IOException) {
            // Speicher voll: dann eben ohne diesen Song
        }
    }

    private fun files(): List<File> =
        dir.listFiles { f -> f.extension == "song" }.orEmpty().sortedBy { it.name }

    companion object {
        const val KEEP = 5
        const val MIN_BYTES = 90 * AdCut.BYTES_PER_S
        const val MAX_BYTES = 420 * AdCut.BYTES_PER_S
    }
}
