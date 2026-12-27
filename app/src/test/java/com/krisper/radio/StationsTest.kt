package com.krisper.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StationsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val file get() = tmp.root.resolve("favorites.json")
    private val rock = Station("r", "Rock", "Austria", "http://x.example/rock", "")

    @Test
    fun starts_with_the_three_and_remembers_changes() {
        val s = Stations(file)
        assertEquals(Station.DEFAULTS, s.favorites.value)
        s.toggle(rock)
        s.toggle(Station.DEFAULTS[0])
        s.first(rock)
        val want = listOf(rock, Station.DEFAULTS[1], Station.DEFAULTS[2])
        assertEquals(want, s.favorites.value)
        assertEquals(want, Stations(file).favorites.value)
    }

    @Test
    fun an_emptied_list_stays_empty() {
        val s = Stations(file)
        Station.DEFAULTS.forEach(s::toggle)
        assertEquals(emptyList<Station>(), Stations(file).favorites.value)
    }

    @Test
    fun knows_search_hits_and_survives_a_broken_file() {
        file.writeText("[{")
        val s = Stations(file)
        assertEquals(Station.DEFAULTS, s.favorites.value)
        assertNull(s.find("r"))
        assertNull(s.find(null))
        s.show(listOf(rock))
        assertEquals(rock, s.find("r"))
        assertEquals(rock, s.at(rock.url))
    }

    @Test
    fun reads_the_directory() {
        val json = """[
            {"stationuuid":"1","name":" Ö3 ","url":"http://a","url_resolved":"https://a/","favicon":"https://a/x.png","tags":"pop,orf,hits","countrycode":"AT","bitrate":192,"hls":0},
            {"stationuuid":"2","name":"Ö3 again","url":"http://a","url_resolved":"https://a/","favicon":"","tags":"","countrycode":"","bitrate":0,"hls":0},
            {"stationuuid":"3","name":"HLS only","url":"http://b","url_resolved":"http://b","favicon":"","tags":"","countrycode":"DE","bitrate":0,"hls":1},
            {"stationuuid":"4","name":"Plain","url":"http://c","url_resolved":"","favicon":"null","tags":"","countrycode":"","bitrate":1828,"hls":0}
        ]"""
        assertEquals(
            listOf(
                Station("1", "Ö3", "Austria · pop · orf · 192 kbit/s", "https://a/", "https://a/x.png"),
                Station("4", "Plain", "", "http://c", ""),
            ),
            Directory.parse(json),
        )
    }
}
