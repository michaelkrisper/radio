package com.krisper.radio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SongsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dir get() = tmp.root.resolve("songs")
    private val a = Station("a", "Station A", "", "http://a.example", "")
    private val b = Station("b", "Station B", "", "http://b.example", "")

    private fun Songs.add(title: String, station: Station = a, format: String = "f", bytes: Int = 100, complete: Boolean = true) =
        add(station, format, title, ByteArray(bytes), complete)

    private fun Songs.titles() = all.value.map { it.title }

    @Test
    fun survives_a_restart_and_clears_leftovers() {
        val s = Songs(dir) { 5 }
        s.add("1")
        s.add("2", complete = false)
        s.like(s.all.value[1])
        s.cover(s.all.value[1], byteArrayOf(1))
        s.cover(s.all.value[0], null)
        dir.resolve("99.song").writeText("left behind")
        val again = Songs(dir)
        assertEquals(s.all.value, again.all.value)
        assertEquals(listOf("2" to "", "1" to dir.resolve("5.jpg").toURI().toString()), again.all.value.map { it.title to it.art })
        assertEquals(setOf("songs.json", "5.song", "5.jpg", "6.song"), dir.list()!!.toSet())
    }

    @Test
    fun the_shortest_incomplete_ones_make_room_then_the_oldest_but_none_with_a_heart() {
        val s = Songs(dir, limit = 350)
        s.add("liked", complete = false, bytes = 10)
        s.like(s.all.value.single())
        s.add("1")
        s.add("long", complete = false, bytes = 80)
        s.add("short", complete = false, bytes = 40)
        s.add("2")
        assertEquals(listOf("2", "short", "long", "1", "liked"), s.titles())
        s.add("3")
        assertEquals(listOf("3", "2", "1", "liked"), s.titles())
        s.add("4")
        assertEquals(listOf("4", "3", "2", "liked"), s.titles())
        assertEquals(4, dir.list()!!.count { it.endsWith(".song") })
    }

    @Test
    fun a_deleted_song_is_gone_until_it_is_streamed_again() {
        val s = Songs(dir)
        for (t in listOf("1", "2")) s.add(t)
        assertFalse(s.wants("a", "1"))
        s.delete(s.all.value[1])
        assertEquals(listOf("2"), s.titles())
        assertEquals(1, dir.list()!!.count { it.endsWith(".song") })
        assertTrue(s.wants("a", "1"))
    }

    @Test
    fun a_better_version_moves_to_the_top_and_keeps_heart_and_cover() {
        val s = Songs(dir)
        s.add("1", complete = false)
        s.add("2")
        val old = s.all.value[1]
        s.like(old)
        s.cover(old, byteArrayOf(1))
        s.add("1", bytes = 90)
        assertEquals(listOf("1", "2"), s.titles())
        val new = s.all.value[0]
        assertEquals(old.id, new.id)
        assertTrue(new.complete && new.liked && !new.art.isNullOrEmpty())
        assertEquals(90, s.audio(new).length())
    }

    @Test
    fun aac_is_saved_from_its_first_whole_frame() {
        val frame = byteArrayOf(-1, -15, 0x50, 0, 0x01, 0x40, 0, 1, 2, 3)
        val frames = List(5) { frame.toList() }.flatten().toByteArray()
        val s = Songs(dir)
        s.add(a, "f", "1", byteArrayOf(-1, -15, 9) + frames, true)
        assertArrayEquals(frames, s.audio(s.all.value.single()).readBytes())
    }

    @Test
    fun an_ad_gets_a_fitting_song_and_not_the_same_again() {
        val s = Songs(dir)
        s.add("other station", b)
        s.add("other format", format = "g")
        for (t in listOf("1", "2", "3")) s.add(t)
        s.add("cut off", complete = false)
        s.add("just heard")
        val lent = List(20) { s.spare("a", "f")!!.title }
        assertEquals(setOf("1", "2", "3"), lent.toSet())
        assertTrue(lent.zipWithNext().none { (x, y) -> x == y })
    }

    @Test
    fun offline_plays_everything_complete_once() {
        val s = Songs(dir)
        for (t in listOf("1", "2", "3")) s.add(t)
        s.add("cut off", complete = false)
        val all = s.all.value
        assertEquals(setOf("1", "2", "3"), all.queue().map { it.title }.toSet())
        assertEquals("2", all.queue(all.find { it.title == "2" }).map { it.title }.also { assertEquals(3, it.size) }.first())
        assertEquals(4, all.queue(all[0]).size)
        assertEquals(1, all.take(1).queue().size)
        assertEquals(all[0], s.find(all[0].mediaId))
        assertEquals(null, s.find("a"))
        assertFalse(all[0].complete)
    }
}
