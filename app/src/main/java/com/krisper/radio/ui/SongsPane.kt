package com.krisper.radio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krisper.radio.Covers
import com.krisper.radio.Song

/** The saved songs, of one station or of all; those with a heart on top. */
@Composable
fun SongsPane(
    model: RadioModel, state: RadioModel.State, from: String?, onFrom: (String?) -> Unit, modifier: Modifier, onClose: () -> Unit,
) {
    val all by model.songs.collectAsStateWithLifecycle()
    val shown = all.filter { from == null || it.station == from }.sortedByDescending { it.liked }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Text("Saved songs", Modifier.weight(1f), MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)
            FilledTonalButton({ model.offline(shown) }, enabled = shown.isNotEmpty()) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, Modifier.padding(end = 8.dp))
                Text("Shuffle")
            }
        }
        val stations = all.associate { it.station to it.from }
        if (stations.size > 1) {
            FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
                FilterChip(from == null, { onFrom(null) }, { Text("All") })
                for ((id, name) in stations) FilterChip(from == id, { onFrom(id) }, { Text(name) })
            }
        }
        if (shown.isEmpty()) {
            Text(
                "Nothing here yet. Songs are saved while you listen.",
                Modifier.padding(20.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
            )
        }
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.id }) { s ->
                SongRow(s, state.on && state.id == s.mediaId, { model.offline(shown, s) }, { model.like(s) }, { model.delete(s) }, Modifier.animateItem())
            }
        }
    }
}

/** A long press offers to delete the song. */
@Composable
private fun SongRow(s: Song, on: Boolean, onTap: () -> Unit, onHeart: () -> Unit, onDelete: () -> Unit, modifier: Modifier) {
    var menu by remember { mutableStateOf(false) }
    val (artist, song) = Covers.split(s.title)
    val sub = listOfNotNull("incomplete".takeIf { !s.complete }, artist, s.from).joinToString(" · ")
    Box(modifier) {
        Hit(s.art.orEmpty(), song, sub, on, onTap, onLongPress = { menu = true }) { Heart(s.liked, onHeart) }
        DropdownMenu(menu, { menu = false }) { Menu { menu = false }.Item("Delete", onDelete) }
    }
}
