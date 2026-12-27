package com.krisper.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoversTest {
    private val json = """{"resultCount":2,"results":[
        {"artistName":"Karaoke Kings","artworkUrl100":"https://i/k/100x100bb.jpg"},
        {"artistName":"The J. Geils Band","artworkUrl100":"https://i/j/100x100bb.jpg"}]}"""

    @Test
    fun takes_the_first_hit_by_that_artist() {
        assertEquals("https://i/j/300x300bb.jpg", Covers.parse(json, "J. Geils Band"))
        assertNull(Covers.parse(json, "Radio Arabella"))
        assertNull(Covers.parse("""{"resultCount":0,"results":[]}""", "Abba"))
    }

    @Test
    fun splits_artist_and_song() {
        assertEquals("Bee Gees" to "Tragedy", Covers.split("Bee Gees - Tragedy"))
        assertEquals(null to "Superfly Live", Covers.split("Superfly Live"))
    }
}
