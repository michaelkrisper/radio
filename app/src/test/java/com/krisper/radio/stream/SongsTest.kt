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
    private val chunk = ByteArray(16_000) { 7 }
    private fun songs(station: String = "a") = Songs(tmp.root.resolve(station), 16_000) { clock++ }
    private fun Songs.play(title: String, seconds: Int) = repeat(seconds) { heard(chunk, title) }

    @Test
    fun keeps_only_songs_heard_from_start_to_end() {
        val s = songs()
        s.play("joined late", 200)
        s.play("complete", 100)
        s.play("too short", 30)
        s.play("too long", 500)
        s.play("interrupted", 100)
        s.interrupted()
        s.play("after the ad", 100)
        s.play("still playing", 100)
        assertEquals("complete", s.next()?.title)
        assertEquals(1, tmp.root.resolve("a").listFiles()!!.size)
    }

    @Test
    fun hands_out_the_oldest_once_but_never_runs_dry() {
        val s = songs()
        assertNull(s.next())
        for (t in listOf("0", "a", "b", "c")) s.play(t, 100)
        val first = s.next()!!
        assertEquals("a", first.title)
        assertArrayEquals(ByteArray(100 * chunk.size) { 7 }, first.audio)
        assertEquals("b", s.next()?.title)
        assertEquals("b", s.next()?.title)
    }

    @Test
    fun stops_recording_once_there_are_enough() {
        val s = songs()
        for (i in 0..10) s.play("Song $i", 100)
        assertEquals(Songs.KEEP, tmp.root.resolve("a").listFiles()!!.size)
        assertEquals("Song 1", s.next()?.title)
    }

    @Test
    fun all_stations_together_stay_small() {
        for (n in 0..9) songs("station $n").let { s -> for (i in 0..5) s.play("Song $i", 100) }
        assertEquals(Songs.KEEP_ALL, tmp.root.walk().count { it.isFile })
        assertNull(songs("station 0").next())
        assertEquals("Song 1", songs("station 9").next()?.title)
    }
}
