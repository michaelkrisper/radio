package com.krisper.radio.stream

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import kotlin.math.min

/**
 * Cuts ads out of an ICY stream. It consists of blocks: `interval` bytes of
 * audio, a length byte, then metadata (the title). There the big networks mark
 * their ads (AdsWizz, e.g. FFH: `adw_ad='true'`; streaMonkey, e.g. Antenne
 * Vorarlberg: `AdCreativeId='...'`). Such blocks are dropped; the result is a
 * valid ICY stream with the same interval.
 *
 * The marker follows the block in which the ad starts. So every block (about a
 * second) is held back until its metadata has arrived.
 *
 * Antenne Vorarlberg sends an ad within a second or two, FFH almost in real
 * time: dropping it would leave 20 seconds of silence. If it takes longer than
 * [WAIT_NS], a whole saved song is inserted. It plays to its end, then the
 * station continues from where the ad ended. From then on the stream is a few
 * minutes ahead, and as long as that lasts further ads need no replacement.
 */
class AdCut(
    private val interval: Int,
    private val bytesPerS: Int,
    private val recorder: Recorder?,
    private val nanos: () -> Long = System::nanoTime,
) {
    private val audio = ByteArray(interval)
    private var filled = 0
    private var metaLeft = UNREAD
    private val meta = ByteArrayOutputStream()

    private val out = ArrayDeque<ByteArray>()
    private var outPos = 0
    private var sentTitle = ""

    private var title = ""
    private var dropped = 0
    private var adSince = 0L
    private var bridged = false

    /**
     * Seconds gained by inserted songs. Not derived from bytes and clock: with
     * AAC the declared bitrate is only approximate, so the error would keep growing.
     */
    private var ahead = 0L

    /** Whether an ad is being dropped right now. */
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

    /** What is ready; 0 if more input is needed first. */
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

    /** The connection has ended. */
    fun close() {
        recorder?.interrupted()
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
            recorder?.heard(chunk, playing)
            emit(chunk, title)
            return
        }
        if (!wasAd) {
            dropped = 0
            adSince = nanos()
            bridged = false
            recorder?.interrupted()
        }
        dropped += interval
        if (inAd && !bridged && nanos() - adSince > WAIT_NS) {
            bridged = true
            bridge()
        }
        // In case a station fails to mark the end: rather an ad than silence.
        if (dropped > MAX_AD_S * bytesPerS) inAd = false
        if (!inAd) ahead = (ahead - (nanos() - adSince) / 1_000_000_000).coerceAtLeast(0)
    }

    private fun bridge() {
        if (ahead > ENOUGH_S) return
        val (name, song) = recorder?.spare() ?: return
        ahead += song.size / bytesPerS
        for (at in 0..song.size - interval step interval) {
            emit(song.copyOfRange(at, at + interval), name)
        }
    }

    private fun emit(chunk: ByteArray, title: String) {
        out += chunk
        out += if (title == sentTitle) NO_META else metaOf(title)
        sentTitle = title
    }

    companion object {
        private const val UNREAD = -1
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
