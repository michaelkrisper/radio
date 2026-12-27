package com.krisper.radio.stream

import com.krisper.radio.Songs
import com.krisper.radio.Station
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

class AdCutTest {
    @get:Rule val tmp = TemporaryFolder()

    private val interval = 16_000
    private var clock = 0L

    /** A block as sent by the stations: audio (all the same byte), then metadata. */
    private fun block(fill: Char, meta: String = ""): ByteArray {
        val text = meta.toByteArray()
        val size = (text.size + 15) / 16
        return ByteArray(interval) { fill.code.toByte() } + size.toByte() + text.copyOf(size * 16)
    }

    private fun cut(recorder: Recorder? = null) = AdCut(interval, 16_000, recorder) { clock }

    /** Pushes everything through in odd bites and returns the blocks as "char:title". */
    private fun AdCut.run(vararg blocks: ByteArray): List<String> {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(777)
        for (b in blocks) {
            for (part in b.toList().chunked(1500)) push(part.toByteArray(), part.size)
            while (true) {
                val n = read(buf, 0, buf.size)
                if (n == 0) break
                out.write(buf, 0, n)
            }
        }
        val all = out.toByteArray()
        val res = mutableListOf<String>()
        var i = 0
        while (i < all.size) {
            val audio = all.copyOfRange(i, i + interval)
            assertTrue("mixed block", audio.all { it == audio[0] })
            val size = all[i + interval] * 16
            val meta = String(all, i + interval + 1, size).trimEnd('\u0000')
            res += audio[0].toInt().toChar() + ":" + AdCut.titleOf(meta)
            i += interval + 1 + size
        }
        return res
    }

    private val ffh = "StreamTitle='';StreamUrl='';adw_ad='true';durationMilliseconds='30093';insertionType='preroll';"
    private val av = "StreamTitle='';AdCreativeId='200964';AdTitle='x / Lutz';Advertiser='www.lutz.at';';"

    @Test
    fun music_passes_unchanged() {
        assertEquals(
            listOf("a:Abba - SOS", "b:", "c:Queen - Innuendo"),
            cut().run(block('a', "StreamTitle='Abba - SOS';"), block('b'), block('c', "StreamTitle='Queen - Innuendo';")),
        )
    }

    @Test
    fun ad_before_the_music_is_gone_and_the_title_survives() {
        for (ad in listOf(ffh, av)) {
            assertEquals(
                listOf("m:Abba - SOS", "n:"),
                cut().run(block('x', ad), block('x'), block('x', "StreamTitle='Abba - SOS';StreamUrl='1';"), block('m'), block('n')),
            )
        }
    }

    @Test
    fun ad_in_the_middle_is_gone() {
        assertEquals(
            listOf("a:A - 1", "c:B - 2"),
            cut().run(block('a', "StreamTitle='A - 1';"), block('x', av), block('x', av), block('x', "StreamTitle='B - 2';"), block('c')),
        )
    }

    @Test
    fun apostrophes_and_latin1_titles() {
        assertEquals("Kay Starr - (Everybody's Waitin' For) The Man", AdCut.titleOf("StreamTitle='Kay Starr - (Everybody's Waitin' For) The Man';StreamUrl='1';"))
        val latin1 = "StreamTitle='Marianne Rosenberg - Er gehört zu mir';".toByteArray(Charsets.ISO_8859_1).let { it.copyOf((it.size + 15) / 16 * 16) }
        val b = ByteArray(interval) { 'a'.code.toByte() } + (latin1.size / 16).toByte() + latin1
        assertEquals(listOf("a:Marianne Rosenberg - Er gehört zu mir"), cut().run(b))
    }

    /** With one saved song: a hundred blocks of "s". */
    private fun stocked() = Recorder(Songs(tmp.root), Station("s", "Station", "", "http://x.example", ""), "f", 16_000).apply {
        repeat(100) { heard(ByteArray(interval) { 's'.code.toByte() }, "Spare - Song") }
        interrupted()
    }

    @Test
    fun a_slow_ad_is_covered_by_a_whole_song() {
        val c = cut(stocked())
        assertEquals(emptyList<String>(), c.run(block('x', ffh), block('x')))
        clock += AdCut.WAIT_NS + 1
        val out = c.run(block('x'), block('x', "StreamTitle='Live - Song';"), block('m'))
        assertEquals(List(100) { if (it == 0) "s:Spare - Song" else "s:" } + "m:Live - Song", out)
    }

    @Test
    fun a_fast_ad_needs_no_song() {
        val c = cut(stocked())
        clock += 1_000_000_000
        assertEquals(listOf("m:Live - Song"), c.run(block('x', av), block('x'), block('x', "StreamTitle='Live - Song';"), block('m')))
    }

    @Test
    fun with_enough_lead_the_next_ad_needs_no_song() {
        val c = cut(stocked())
        c.run(block('x', ffh))
        clock += AdCut.WAIT_NS + 1
        assertEquals(100, c.run(block('x'), block('x', "StreamTitle='Live - Song';")).size)
        c.run(block('x', ffh))
        clock += AdCut.WAIT_NS + 1
        assertEquals(emptyList<String>(), c.run(block('x')))
    }

    @Test
    fun hours_at_a_wrong_bitrate_do_not_count_as_lead() {
        val c = AdCut(interval, 14_000, stocked()) { clock }
        repeat(2000) {
            clock += 1_000_000_000
            c.run(block('m', "StreamTitle='';"))
        }
        c.run(block('x', ffh))
        clock += AdCut.WAIT_NS + 1
        assertEquals(100, c.run(block('x')).size)
    }

    @Test
    fun used_up_lead_calls_for_another_song() {
        val c = cut(stocked())
        c.run(block('x', ffh))
        clock += 70_000_000_000
        assertEquals(100, c.run(block('x'), block('x', "StreamTitle='Live - Song';")).size)
        c.run(block('x', ffh))
        clock += AdCut.WAIT_NS + 1
        assertEquals(100, c.run(block('x')).size)
    }

    @Test
    fun an_ad_that_never_ends_stops_being_one() {
        val c = cut()
        c.run(block('x', ffh))
        assertTrue(c.inAd)
        repeat(300) { c.run(block('x')) }
        assertFalse(c.inAd)
    }
}
