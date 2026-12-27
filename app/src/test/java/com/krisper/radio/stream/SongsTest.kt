package com.krisper.radio.stream

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SongsTest {
    @get:Rule val tmp = TemporaryFolder()

    private var clock = 1000L
    private val chunk = ByteArray(AdCut.BYTES_PER_S) { 7 }
    private fun songs() = Songs(tmp.root) { clock++ }
    private fun Songs.play(title: String, seconds: Int) = repeat(seconds) { heard(chunk, title) }

    @Test
    fun keeps_only_songs_heard_from_start_to_end() {
        val s = songs()
        s.play("angefangen", 200)
        s.play("ganz", 100)
        s.play("zu kurz", 30)
        s.play("zu lang", 500)
        s.play("unterbrochen", 100)
        s.interrupted()
        s.play("nach der Werbung", 100)
        s.play("läuft noch", 100)
        assertEquals("ganz", s.next()?.title)
        assertEquals(1, tmp.root.listFiles()!!.size)
    }

    @Test
    fun hands_out_the_oldest_once_but_never_runs_dry() {
        val s = songs()
        assertNull(s.next())
        for (t in listOf("0", "a", "b", "c")) s.play(t, 100)
        val first = s.next()!!
        assertEquals("a", first.title)
        assertArrayEquals(ByteArray(100 * chunk.size) { 7 }, first.mp3)
        assertEquals("b", s.next()?.title)
        assertEquals("b", s.next()?.title)
    }

    @Test
    fun keeps_a_handful() {
        val s = songs()
        for (i in 0..10) s.play("Song $i", 100)
        assertEquals(Songs.KEEP, tmp.root.listFiles()!!.size)
        assertEquals("Song 5", s.next()?.title)
    }
}
