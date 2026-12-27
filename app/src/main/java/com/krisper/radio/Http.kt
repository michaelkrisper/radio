package com.krisper.radio

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** For self-update, station search and images; ExoPlayer reads the streams. */
object Http {
    class Res(val status: Int, val body: ByteArray) {
        val ok: Boolean get() = status in 200..299
        fun text(): String = String(body, Charsets.UTF_8)
        fun expectOk(): Res {
            if (!ok) throw IOException("HTTP $status")
            return this
        }
    }

    fun get(url: String, vararg headers: Pair<String, String>, timeoutMs: Int = 30_000): Res {
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = timeoutMs
        for ((k, v) in headers) c.setRequestProperty(k, v)
        try {
            val status = c.responseCode
            // HttpURLConnection does not follow redirects from http to https.
            if (status in 300..399 && url.startsWith("http://")) {
                val to = c.getHeaderField("Location").orEmpty()
                if (to.startsWith("https://")) return get(to, *headers, timeoutMs = timeoutMs)
            }
            val stream = (if (status in 200..299) c.inputStream else c.errorStream) ?: return Res(status, ByteArray(0))
            val out = ByteArrayOutputStream(1 shl 16)
            stream.use { it.copyTo(out) }
            return Res(status, out.toByteArray())
        } finally {
            c.disconnect()
        }
    }
}
