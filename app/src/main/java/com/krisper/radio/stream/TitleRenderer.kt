package com.krisper.radio.stream

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.BaseRenderer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.extractor.metadata.MetadataInputBuffer
import androidx.media3.extractor.metadata.icy.IcyDecoder

/**
 * Reports the titles in the stream when they are due. Media3's own MetadataRenderer
 * makes the player wake up every 10 ms; for titles once a second is enough.
 */
@OptIn(UnstableApi::class)
class TitleRenderer(private val output: MetadataOutput, looper: Looper) : BaseRenderer(C.TRACK_TYPE_METADATA) {
    private val handler = Handler(looper)
    private val decoder = IcyDecoder()
    private val input = MetadataInputBuffer()
    private var next: Metadata? = null
    private var ended = false

    override fun getName() = "TitleRenderer"
    override fun isReady() = true
    override fun isEnded() = ended && next == null
    override fun getDurationToProgressUs(positionUs: Long, elapsedRealtimeUs: Long) = 1_000_000L

    override fun supportsFormat(format: Format): Int = RendererCapabilities.create(
        if (format.sampleMimeType == MimeTypes.APPLICATION_ICY) C.FORMAT_HANDLED else C.FORMAT_UNSUPPORTED_TYPE,
    )

    override fun onPositionReset(positionUs: Long, joining: Boolean, sampleStreamIsResetToKeyFrame: Boolean) = forget()
    override fun onDisabled() = forget()

    private fun forget() {
        next = null
        ended = false
    }

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        while (true) {
            if (next == null && !ended) read()
            val due = next ?: return
            // `input` still holds the time of `next`
            if (input.timeUs > positionUs) return
            next = null
            handler.post { output.onMetadata(due) }
        }
    }

    private fun read() {
        input.clear()
        if (readSource(formatHolder, input, 0) != C.RESULT_BUFFER_READ) return
        if (input.isEndOfStream) {
            ended = true
            return
        }
        input.flip()
        next = decoder.decode(input)
    }

    class Factory(context: Context) : DefaultRenderersFactory(context) {
        override fun buildMetadataRenderers(
            context: Context, output: MetadataOutput, outputLooper: Looper, extensionRendererMode: Int, out: ArrayList<Renderer>,
        ) {
            out += TitleRenderer(output, outputLooper)
        }
    }
}
