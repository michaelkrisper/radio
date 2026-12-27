package com.krisper.radio

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/** Cover of the current song from the iTunes search; only the title is sent there. */
object Covers {
    private val found = object : LinkedHashMap<String, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 200
    }

    /** URL of the image, null without a match. Blocking. */
    fun find(title: String): String? {
        val (artist, song) = split(title)
        if (artist == null) return null
        synchronized(found) { found[title] }?.let { return it.ifEmpty { null } }
        val url = try {
            val term = URLEncoder.encode("$artist $song", "UTF-8")
            parse(
                Http.get("https://itunes.apple.com/search?media=music&entity=song&limit=5&country=AT&term=$term", timeoutMs = 10_000)
                    .expectOk().text(),
                artist,
            )
        } catch (_: IOException) {
            return null
        } catch (_: JSONException) {
            return null
        }
        synchronized(found) { found[title] = url.orEmpty() }
        return url
    }

    /** The image itself, null without a match. Blocking. */
    fun image(title: String): ByteArray? = try {
        find(title)?.let { Http.get(it, timeoutMs = 10_000).expectOk().body }
    } catch (_: IOException) {
        null
    }

    /** The first hit by that artist: for announcements and slogans iTunes finds just anything. */
    fun parse(json: String, artist: String): String? {
        val hits = JSONObject(json).getJSONArray("results")
        val want = words(artist)
        for (i in 0 until hits.length()) {
            val hit = hits.getJSONObject(i)
            if (words(hit.optString("artistName")).none { it in want }) continue
            return hit.optString("artworkUrl100").ifEmpty { null }?.replace("100x100", "300x300")
        }
        return null
    }

    fun words(s: String): Set<String> =
        s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filterTo(mutableSetOf()) { it.length > 2 && it != "the" && it != "and" && it != "und" }

    /** Stations send "Artist - Title". */
    fun split(title: String): Pair<String?, String> {
        val at = title.indexOf(" - ")
        return if (at < 0) null to title else title.take(at).trim() to title.drop(at + 3).trim()
    }
}
