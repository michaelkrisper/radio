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

/** Fragt die Sender echt: `RADIO_LIVE=1 ./gradlew :app:testDebugUnitTest --rerun --tests '*LiveTest*'`. */
class LiveTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun every_station_plays_music_without_the_ad() {
        assumeTrue(System.getenv("RADIO_LIVE") != null)
        for (s in Station.entries) for (agent in listOf(Station.USER_AGENT, "Dalvik/2.1.0 (Linux; U; Android 16)")) {
            val c = URI(s.url).toURL().openConnection() as HttpURLConnection
            c.setRequestProperty("Icy-MetaData", "1")
            c.setRequestProperty("User-Agent", agent)
            c.readTimeout = 15_000
            val cut = AdCut(c.getHeaderField("icy-metaint").toInt(), Songs(tmp.newFolder()))
            val buf = ByteArray(4096)
            val out = StringBuilder()
            var got = 0
            var ad = false
            val t0 = System.nanoTime()
            c.inputStream.use { ins ->
                while (got < 5 * AdCut.BYTES_PER_S) {
                    val n = ins.read(buf)
                    assertTrue("${s.id}: Strom zu Ende", n > 0)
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
            println("${s.id} (${agent.take(6)}): Werbung=$ad, 5 s Musik nach ${(System.nanoTime() - t0) / 1_000_000} ms, ${AdCut.titleOf(out.toString())}")
            assertTrue("${s.id}: kein Titel", AdCut.titleOf(out.toString()).isNotEmpty())
            assertFalse("${s.id}: Werbung blieb drin", AdCut.isAd(out.toString()))
        }
    }
}
