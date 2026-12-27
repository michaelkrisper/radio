package com.krisper.radio

import org.json.JSONArray
import org.json.JSONObject

/** `id` comes from the directory, except for [DEFAULTS]. */
data class Station(val id: String, val name: String, val sub: String, val url: String, val logo: String) {
    fun toJson(): JSONObject =
        JSONObject().put("id", id).put("name", name).put("sub", sub).put("url", url).put("logo", logo)

    companion object {
        /**
         * The big networks pick ads by the player's user agent: this one never got
         * any, browsers and Android often did (as of 2026-12).
         */
        const val USER_AGENT = "Java/27"

        /** Favorites on first start, each with its best stream (AAC, 128 to 160 kbit/s). */
        val DEFAULTS: List<Station> = listOf(
            Station(
                "av-oldies", "Oldies but Goldies", "Antenne Vorarlberg",
                "https://web.radio.antennevorarlberg.at/av-oldies/stream/aacp",
                "https://www.antennevorarlberg.at/static/base/img/apple-touch-icon.168e05c8048c.png",
            ),
            Station(
                "ffh-oldies", "FFH Oldies", "Hits of the 60s and 70s",
                "https://mp3.ffh.de/ffhchannels/hqoldies.aac",
                "https://static.ffh.de/fileadmin/fm-dam/ffh.de/pages/musik/webradios/nologo/ffh_oldies_600x600_nologo.jpg",
            ),
            Station(
                "ffh-xmas", "Weihnachtsklassiker", "FFH",
                "https://mp3.ffh.de/ffhchannels/hqxmasclassics.aac",
                "https://static.ffh.de/fileadmin/fm-dam/ffh.de/pages/musik/webradios/nologo/xmas-classix_600x600_nologo.jpg",
            ),
        )

        fun of(o: JSONObject) =
            Station(o.getString("id"), o.getString("name"), o.getString("sub"), o.getString("url"), o.getString("logo"))

        fun parse(json: String): List<Station> = JSONArray(json).let { a -> List(a.length()) { of(a.getJSONObject(it)) } }
    }
}
