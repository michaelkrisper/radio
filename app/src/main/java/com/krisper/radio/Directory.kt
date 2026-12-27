package com.krisper.radio

import org.json.JSONArray
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale

/** Station search on radio-browser.info, a free directory maintained by listeners. */
object Directory {
    private val HOSTS = listOf("de1", "fi1")
    private const val LIMIT = 100

    /** The directory has no listener numbers; clicks of the last day come closest. */
    enum class Order(val key: String) { CLICKS("clickcount"), VOTES("votes"), TREND("clicktrend") }

    /** Everything without `query`, worldwide without `country`. Blocking. */
    fun search(query: String, country: String?, order: Order): List<Station> {
        val path = "/json/stations/search?order=${order.key}&reverse=true&hidebroken=true&limit=$LIMIT" +
            (if (query.isEmpty()) "" else "&name=" + URLEncoder.encode(query, "UTF-8")) +
            (if (country == null) "" else "&countrycode=$country")
        var failure: IOException? = null
        for (host in HOSTS) {
            try {
                return parse(Http.get("https://$host.api.radio-browser.info$path", "User-Agent" to "Radio/1.0", timeoutMs = 10_000).expectOk().text())
            } catch (e: IOException) {
                failure = e
            }
        }
        throw failure!!
    }

    fun parse(json: String): List<Station> {
        val all = JSONArray(json)
        return (0 until all.length()).map(all::getJSONObject)
            // HLS carries neither titles nor ad markers; nearly every station has a plain stream too.
            .filter { it.optInt("hls") == 0 }
            .map { o ->
                val tags = o.optString("tags").split(',').map(String::trim).filter(String::isNotEmpty).take(2)
                val rate = o.optInt("bitrate").takeIf { it in 1..999 }?.let { "$it kbit/s" }
                Station(
                    id = o.getString("stationuuid"),
                    name = o.getString("name").trim(),
                    sub = (listOf(country(o.optString("countrycode"))) + tags + listOfNotNull(rate)).filter(String::isNotEmpty).joinToString(" · "),
                    url = o.optString("url_resolved").ifEmpty { o.getString("url") },
                    logo = o.optString("favicon").trim().takeIf { it.startsWith("http") }.orEmpty(),
                )
            }
            .filter { it.name.isNotEmpty() }
            .distinctBy { it.url }
    }

    private fun country(code: String): String =
        if (code.length == 2) Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.ENGLISH) else ""
}
