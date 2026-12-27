package com.krisper.radio.stream

import com.krisper.radio.Station
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.HttpURLConnection
import java.net.URI

/** Asks the real stations: `RADIO_LIVE=1 ./gradlew :app:testDebugUnitTest --rerun --tests '*LiveTest*'`. */
class LiveTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun every_station_plays_music_without_the_ad() {
        assumeTrue(System.getenv("RADIO_LIVE") != null)
        for (s in Station.DEFAULTS) for (agent in listOf(Station.USER_AGENT, "Dalvik/2.1.0 (Linux; U; Android 16)")) {
            val c = URI(s.url).toURL().openConnection() as HttpURLConnection
            c.setRequestProperty("Icy-MetaData", "1")
            c.setRequestProperty("User-Agent", agent)
            c.readTimeout = 15_000
            val bytesPerS = (c.getHeaderField("icy-br")?.toIntOrNull() ?: 128) * 125
            val cut = AdCut(c.getHeaderField("icy-metaint").toInt(), bytesPerS, Songs(tmp.newFolder(), bytesPerS))
            val buf = ByteArray(4096)
            val out = StringBuilder()
            var got = 0
            var ad = false
            val t0 = System.nanoTime()
            c.inputStream.use { ins ->
                while (got < 5 * bytesPerS) {
                    val n = ins.read(buf)
                    assertTrue("${s.id}: stream ended", n > 0)
                    cut.push(buf, n)
                    ad = ad || cut.inAd
                    while (true) {
                        val r = cut.read(buf, 0, buf.size)
                        if (r == 0) break
                        got += r
                        out.append(String(buf, 0, r, Charsets.ISO_8859_1))
                    }
                }
            }
            println("${s.id} (${agent.take(6)}): ad=$ad, 5 s of music after ${(System.nanoTime() - t0) / 1_000_000} ms, ${AdCut.titleOf(out.toString())}")
            assertTrue("${s.id}: no title", AdCut.titleOf(out.toString()).isNotEmpty())
            assertFalse("${s.id}: ad got through", AdCut.isAd(out.toString()))
        }
    }
}
