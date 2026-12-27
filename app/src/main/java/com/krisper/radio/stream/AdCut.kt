package com.krisper.radio.stream

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import kotlin.math.min

/**
 * Schneidet Werbung aus einem ICY-Strom. Der besteht aus Bloecken: `interval`
 * Bytes MP3, ein Laengenbyte, dann Metadaten (Titel). Beide Senderketten
 * kennzeichnen Werbung darin (FFH: `adw_ad='true'`, Antenne Vorarlberg:
 * `AdCreativeId='...'`). Solche Bloecke fallen weg; heraus kommt wieder ein
 * gueltiger ICY-Strom mit demselben Abstand.
 *
 * Die Kennzeichnung steht hinter dem Block, in dem die Werbung anfaengt. Darum
 * wird jeder Block (rund eine Sekunde) gehalten, bis seine Metadaten da sind.
 *
 * Antenne Vorarlberg schickt Werbung in ein, zwei Sekunden durch, FFH fast in
 * Echtzeit: verwerfen allein gaebe dort 20 Sekunden Stille. Dauert es laenger
 * als [WAIT_NS], kommt darum ein ganzer Song aus dem Vorrat. Er spielt fertig,
 * danach geht der Sender ab dem Ende der Werbung weiter. Der Strom ist dann um
 * ein paar Minuten voraus, und solange das reicht, braucht es fuer weitere
 * Werbung keinen Ersatz.
 */
class AdCut(
    private val interval: Int,
    private val songs: Songs,
    private val nanos: () -> Long = System::nanoTime,
) {
    private val audio = ByteArray(interval)
    private var filled = 0
    private var metaLeft = UNREAD
    private val meta = ByteArrayOutputStream()

    private val out = ArrayDeque<ByteArray>()
    private var outPos = 0
    private var sentTitle = ""
    private var sentBytes = 0L
    private var firstSent = 0L

    private var title = ""
    private var dropped = 0
    private var adSince = 0L
    private var bridged = false

    /** Ob gerade Werbung verworfen wird. */
    var inAd = false
        private set

    fun push(src: ByteArray, len: Int) {
        var i = 0
        while (i < len) {
            if (filled < interval) {
                val n = min(interval - filled, len - i)
                System.arraycopy(src, i, audio, filled, n)
                filled += n
                i += n
                continue
            }
            if (metaLeft == UNREAD) {
                metaLeft = (src[i++].toInt() and 0xff) * 16
            } else {
                val n = min(metaLeft, len - i)
                meta.write(src, i, n)
                metaLeft -= n
                i += n
            }
            if (metaLeft == 0) {
                block(decode(meta.toByteArray()))
                filled = 0
                metaLeft = UNREAD
                meta.reset()
            }
        }
    }

    /** Was fertig ist; 0, wenn erst mehr hineinmuss. */
    fun read(dst: ByteArray, offset: Int, length: Int): Int {
        val head = out.firstOrNull() ?: return 0
        val n = min(length, head.size - outPos)
        System.arraycopy(head, outPos, dst, offset, n)
        outPos += n
        if (outPos == head.size) {
            out.removeFirst()
            outPos = 0
        }
        return n
    }

    private fun block(text: String) {
        val wasAd = inAd
        val playing = title
        if (text.isNotEmpty()) {
            inAd = isAd(text)
            if (!inAd) title = titleOf(text)
        }
        if (!wasAd && !inAd) {
            val chunk = audio.copyOf()
            songs.heard(chunk, playing)
            emit(chunk, title)
            return
        }
        if (!wasAd) {
            dropped = 0
            adSince = nanos()
            bridged = false
            songs.interrupted()
        }
        dropped += interval
        if (inAd && !bridged && nanos() - adSince > WAIT_NS) {
            bridged = true
            bridge()
        }
        // Falls ein Sender das Ende einmal nicht meldet: lieber Werbung als Stille.
        if (dropped > MAX_AD_S * BYTES_PER_S) inAd = false
    }

    private fun bridge() {
        if (lead() > ENOUGH_S) return
        val song = songs.next() ?: return
        for (at in 0..song.mp3.size - interval step interval) {
            emit(song.mp3.copyOfRange(at, at + interval), song.title)
        }
    }

    /** Sekunden, die schon geliefert, aber in Echtzeit noch nicht gespielt sein koennen. */
    private fun lead(): Long =
        if (sentBytes == 0L) 0 else sentBytes / BYTES_PER_S - (nanos() - firstSent) / 1_000_000_000

    private fun emit(chunk: ByteArray, title: String) {
        if (sentBytes == 0L) firstSent = nanos()
        sentBytes += chunk.size
        out += chunk
        out += if (title == sentTitle) NO_META else metaOf(title)
        sentTitle = title
    }

    companion object {
        private const val UNREAD = -1

        /** Alle Sender schicken MP3 mit 128 kbit/s. */
        const val BYTES_PER_S = 16_000
        private const val MAX_AD_S = 300
        const val WAIT_NS = 2_500_000_000L
        private const val ENOUGH_S = 45
        private val NO_META = byteArrayOf(0)
        private val AD = Regex("adw_ad='true'|insertionType='|AdCreativeId='")
        private val TITLE = Regex("StreamTitle='(.*?)';", RegexOption.DOT_MATCHES_ALL)

        fun isAd(meta: String): Boolean = AD.containsMatchIn(meta)

        fun titleOf(meta: String): String = TITLE.find(meta)?.groupValues?.get(1)?.trim().orEmpty()

        fun metaOf(title: String): ByteArray {
            val text = "StreamTitle='${title.take(500)}';".toByteArray()
            val size = (text.size + 15) / 16
            return ByteArray(1 + size * 16).also {
                it[0] = size.toByte()
                text.copyInto(it, 1)
            }
        }

        private fun decode(b: ByteArray): String = try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString()
        } catch (_: CharacterCodingException) {
            String(b, Charsets.ISO_8859_1)
        }.trimEnd('\u0000')
    }
}
