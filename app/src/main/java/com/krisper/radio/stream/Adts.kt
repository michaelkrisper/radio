package com.krisper.radio.stream

/** The framing of AAC streams. */
object Adts {
    private const val SEARCH = 1 shl 14
    private const val IN_A_ROW = 4

    /**
     * Where the first whole frame begins, 0 for anything but AAC. ExoPlayer can seek
     * only in files that start with one, and a recording starts anywhere.
     */
    fun start(b: ByteArray): Int = (0 until minOf(SEARCH, b.size)).find { framed(b, it) } ?: 0

    /** Several in a row, for the start marker also occurs by chance. */
    private fun framed(b: ByteArray, from: Int): Boolean {
        var at = from
        repeat(IN_A_ROW) {
            if (at + 6 > b.size || b.u(at) != 0xff || b.u(at + 1) and 0xf6 != 0xf0) return false
            val size = (b.u(at + 3) and 3 shl 11) or (b.u(at + 4) shl 3) or (b.u(at + 5) shr 5)
            if (size < 7) return false
            at += size
        }
        return true
    }

    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xff
}
