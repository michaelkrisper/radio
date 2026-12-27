package com.krisper.radio.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krisper.radio.Station

@Composable
fun FavoritesPane(
    model: RadioModel, state: RadioModel.State, favorites: List<Station>, modifier: Modifier,
    onSongs: (String?) -> Unit, onSearch: () -> Unit,
) {
    val songs by model.songs.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Radio", Modifier.weight(1f), MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)
            IconButton({ onSongs(null) }, Modifier.padding(end = 4.dp)) {
                Icon(Icons.Rounded.LibraryMusic, contentDescription = "Saved songs", tint = MaterialTheme.colorScheme.primary)
            }
            FilledTonalButton(onSearch) {
                Icon(Icons.Rounded.Search, contentDescription = null, Modifier.padding(end = 8.dp))
                Text("Find stations")
            }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(favorites, key = { it.id }) { s ->
                val saved = songs.filter { it.station == s.id }
                Tile(s, state.on && state.id == s.id, { model.tap(s.id) }, Modifier.animateItem()) {
                    if (saved.isNotEmpty()) {
                        Item("Play offline") { model.offline(saved) }
                        Item("Saved songs") { onSongs(s.id) }
                    }
                    Item("Move to front") { model.first(s) }
                    Item("Remove") { model.toggle(s) }
                }
            }
        }
    }
}

/** Closes itself once an item is chosen. */
internal class Menu(private val close: () -> Unit) {
    @Composable
    fun Item(text: String, onClick: () -> Unit) = DropdownMenuItem({ Text(text) }, {
        close()
        onClick()
    })
}

/** A tap plays, a long press opens the menu. */
@Composable
private fun Tile(s: Station, on: Boolean, onTap: () -> Unit, modifier: Modifier, items: @Composable Menu.() -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    Column(modifier.clip(shape).combinedClickable(onLongClick = { menu = true }, onClick = onTap)) {
        Box {
            Picture(
                s.logo, s.name,
                Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)
                    .then(if (on) Modifier.border(4.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
            )
            DropdownMenu(menu, { menu = false }) { Menu { menu = false }.items() }
        }
        Text(
            s.name,
            Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}
