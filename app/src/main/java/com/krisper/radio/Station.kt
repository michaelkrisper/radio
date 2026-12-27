package com.krisper.radio

/** Die Sender. `id` steht in Einstellungen und im Song-Vorrat: nicht umbenennen. */
enum class Station(val id: String, val title: String, val sub: String, val url: String) {
    FFH_OLDIES("ffh-oldies", "FFH Oldies", "Hits der 60er und 70er", "https://mp3.ffh.de/ffhchannels/hqoldies.mp3"),
    AV_OLDIES(
        "av-oldies", "Oldies but Goldies", "Antenne Vorarlberg",
        "https://web.radio.antennevorarlberg.at/av-oldies/stream/mp3",
    ),
    FFH_XMAS(
        "ffh-xmas", "Weihnachtsklassiker", "FFH",
        "https://mp3.ffh.de/ffhchannels/hqxmasclassics.mp3",
    ),
    ;

    companion object {
        /**
         * Beide Senderketten waehlen Werbung nach der Kennung des Players aus: bei
         * dieser kam nie welche, bei Browser und Android meistens (Stand 2026-12).
         */
        const val USER_AGENT = "Java/27"

        fun of(id: String?): Station? = entries.find { it.id == id }
    }
}
