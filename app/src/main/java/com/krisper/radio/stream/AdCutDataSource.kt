package com.krisper.radio.stream

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.InterruptedIOException

/** Puts [AdCut] between the connection and ExoPlayer, which parses the ICY stream itself. */
@OptIn(UnstableApi::class)
class AdCutDataSource(
    private val upstream: DataSource,
    /** For a stream, given its format and bytes per second. */
    private val recorder: (Uri, String, Int) -> Recorder?,
    private val onAd: (Boolean) -> Unit,
) : DataSource {
    private var cut: AdCut? = null
    private val chunk = ByteArray(4096)

    override fun open(dataSpec: DataSpec): Long {
        cut = null
        onAd(false)
        val length = upstream.open(dataSpec)
        val interval = header("icy-metaint")?.toIntOrNull() ?: 0
        val kbitPerS = header("icy-br")?.toIntOrNull()?.takeIf { it in 8..2000 } ?: 128
        val type = header("content-type")?.substringBefore(';')?.lowercase().orEmpty()
        // Others, such as Ogg, cannot be played from the middle of a stream.
        val recorder = if (type in PLAIN) recorder(dataSpec.uri, "$type $kbitPerS", kbitPerS * 125) else null
        if (interval > 0) cut = AdCut(interval, kbitPerS * 125, recorder)
        return length
    }

    /** Some servers send values twice ("128, 128"). */
    private fun header(name: String): String? = upstream.responseHeaders.entries
        .firstOrNull { it.key.equals(name, ignoreCase = true) }
        ?.value?.firstOrNull()?.substringBefore(',')?.trim()

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val cut = cut ?: return upstream.read(buffer, offset, length)
        while (true) {
            val ready = cut.read(buffer, offset, length)
            if (ready > 0) return ready
            // Nothing comes out for a long time while an ad is skipped; switching
            // stations has to work nevertheless.
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
            val got = upstream.read(chunk, 0, chunk.size)
            if (got == C.RESULT_END_OF_INPUT) return got
            cut.push(chunk, got)
            onAd(cut.inAd)
        }
    }

    override fun close() {
        cut?.close()
        cut = null
        upstream.close()
    }

    override fun getUri(): Uri? = upstream.uri
    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders
    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    private companion object {
        val PLAIN = setOf("audio/mpeg", "audio/mp3", "audio/aac", "audio/aacp")
    }
}
