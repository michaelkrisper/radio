package com.krisper.radio

import org.json.JSONArray
import org.json.JSONObject

/** A saved song. `id` is the time of saving, `station` the id of its station and `from` the name. */
data class Song(
    val id: Long,
    val title: String,
    val station: String,
    val from: String,
    /** What the stream said about its audio: a song only fits into a stream of the same kind. */
    val format: String,
    /** Heard from start to end. */
    val complete: Boolean,
    /** Never deleted to make room. */
    val liked: Boolean = false,
    /** Cover as a file URI, empty without one, null until it has been looked for. */
    val art: String? = null,
) {
    val mediaId: String get() = PREFIX + id

    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("station", station).put("from", from)
        .put("format", format).put("complete", complete).put("liked", liked).putOpt("art", art)

    companion object {
        const val PREFIX = "song:"

        fun of(o: JSONObject) = Song(
            o.getLong("id"), o.getString("title"), o.getString("station"), o.getString("from"),
            o.getString("format"), o.getBoolean("complete"), o.getBoolean("liked"), if (o.has("art")) o.getString("art") else null,
        )

        fun parse(json: String): List<Song> = JSONArray(json).let { a -> List(a.length()) { of(a.getJSONObject(it)) } }
    }
}

/**
 * Songs for hours in random order, beginning with [first] if given; incomplete ones
 * only for want of others.
 */
fun List<Song>.queue(first: Song? = null): List<Song> =
    listOfNotNull(first) + filter { it.complete }.ifEmpty { this }.filter { it.id != first?.id }.shuffled().take(200)
