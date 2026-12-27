package com.krisper.radio.stream

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.InterruptedIOException

/** Haengt [AdCut] zwischen die Verbindung und ExoPlayer, der den ICY-Strom selbst liest. */
@OptIn(UnstableApi::class)
class AdCutDataSource(
    private val upstream: DataSource,
    private val songs: (Uri) -> Songs,
    private val onAd: (Boolean) -> Unit,
) : DataSource {
    private var cut: AdCut? = null
    private val chunk = ByteArray(4096)

    override fun open(dataSpec: DataSpec): Long {
        cut = null
        val length = upstream.open(dataSpec)
        val interval = upstream.responseHeaders.entries
            .firstOrNull { it.key.equals("icy-metaint", ignoreCase = true) }
            ?.value?.firstOrNull()?.toIntOrNull() ?: 0
        if (interval > 0) cut = AdCut(interval, songs(dataSpec.uri))
        return length
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val cut = cut ?: return upstream.read(buffer, offset, length)
        while (true) {
            val ready = cut.read(buffer, offset, length)
            if (ready > 0) return ready
            // Waehrend Werbung wegfaellt, kommt hier lange nichts heraus; ein
            // Senderwechsel muss trotzdem durchkommen.
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
            val got = upstream.read(chunk, 0, chunk.size)
            if (got == C.RESULT_END_OF_INPUT) return got
            cut.push(chunk, got)
            onAd(cut.inAd)
        }
    }

    override fun close() {
        cut = null
        upstream.close()
    }

    override fun getUri(): Uri? = upstream.uri
    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders
    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)
}
