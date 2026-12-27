package com.krisper.radio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONException
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** The favorites, stored as JSON, plus every station the search has shown. */
class Stations(private val file: File) {
    private val list = MutableStateFlow(load())
    private val seen = ConcurrentHashMap<String, Station>()

    val favorites: StateFlow<List<Station>> = list

    fun find(id: String?): Station? = list.value.find { it.id == id } ?: id?.let(seen::get)

    fun at(url: String): Station? = list.value.find { it.url == url } ?: seen.values.find { it.url == url }

    fun show(found: List<Station>) = found.forEach { seen[it.id] = it }

    fun toggle(s: Station) {
        seen[s.id] = s
        save(if (list.value.any { it.id == s.id }) list.value.filter { it.id != s.id } else list.value + s)
    }

    fun first(s: Station) = save(listOf(s) + list.value.filter { it.id != s.id })

    private fun save(new: List<Station>) {
        list.value = new
        val tmp = File(file.path + ".tmp")
        tmp.writeText(JSONArray(new.map { it.toJson() }).toString())
        tmp.renameTo(file)
    }

    private fun load(): List<Station> = try {
        if (file.exists()) Station.parse(file.readText()) else Station.DEFAULTS
    } catch (_: JSONException) {
        Station.DEFAULTS
    }
}
