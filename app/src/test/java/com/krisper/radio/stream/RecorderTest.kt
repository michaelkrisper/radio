package com.krisper.radio.stream

import com.krisper.radio.Songs
import com.krisper.radio.Station
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecorderTest {
    @get:Rule val tmp = TemporaryFolder()

    private val chunk = ByteArray(16_000) { 7 }
    private val songs by lazy { Songs(tmp.root) }
    private fun recorder() = Recorder(songs, Station("s", "Radio Test", "", "http://x.example", ""), "audio/aac 128", 16_000)
    private fun Recorder.play(title: String, seconds: Int) = repeat(seconds) { heard(chunk, title) }

    /** Oldest first, incomplete ones with a question mark. */
    private fun saved() = songs.all.value.reversed().map { it.title + if (it.complete) "" else "?" }

    @Test
    fun knows_which_songs_were_heard_from_start_to_end() {
        val r = recorder()
        r.play("A - joined late", 200)
        r.play("A - whole", 100)
        r.play("A - jingle", 20)
        r.play("A - cut short", 60)
        r.play("A - endless", 700)
        r.play("A - before the ad", 100)
        r.interrupted()
        r.play("A - after the ad", 100)
        r.play("A - until the end", 100)
        r.interrupted()
        assertEquals(
            listOf("A - joined late?", "A - whole", "A - cut short?", "A - before the ad?", "A - after the ad?", "A - until the end?"),
            saved(),
        )
    }

    @Test
    fun a_title_that_follows_the_station_name_on_connecting_is_under_way() {
        val r = recorder()
        r.play("Radio Test", 2)
        r.play("A - 1", 100)
        r.play("A - 2", 100)
        r.play("", 1)
        assertEquals(listOf("A - 1?", "A - 2"), saved())
    }

    @Test
    fun talk_is_not_a_song() {
        val r = recorder()
        r.play("A - 1", 100)
        for (title in listOf("", "News at ten", "RADIO TEST - We love music", "A - ")) r.play(title, 100)
        r.play("Test Band - Song", 100)
        r.play("", 1)
        assertEquals(listOf("A - 1?", "Test Band - Song"), saved())
    }

    @Test
    fun a_more_complete_version_replaces_the_former_one() {
        fun size() = songs.audio(songs.all.value.single { it.title == "A - 1" }).length() / chunk.size
        recorder().run { play("A - 1", 50); interrupted() }
        recorder().run { play("A - 1", 40); interrupted() }
        assertEquals(50, size())
        recorder().run { play("A - 1", 120); interrupted() }
        assertEquals(120, size())
        recorder().run { play("", 30); play("A - 1", 110); play("", 1) }
        assertEquals(110, size())
        recorder().run { play("A - 1", 130); interrupted() }
        assertEquals(110, size())
        assertEquals(listOf("A - 1"), saved())
    }

    @Test
    fun lends_a_song_for_an_ad() {
        val r = recorder()
        assertNull(r.spare())
        r.play("A - 1", 100)
        r.interrupted()
        val (title, audio) = r.spare()!!
        assertEquals("A - 1", title)
        assertArrayEquals(ByteArray(100 * chunk.size) { 7 }, audio)
    }
}
