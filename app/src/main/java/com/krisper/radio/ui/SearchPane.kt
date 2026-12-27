package com.krisper.radio.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krisper.radio.Directory
import com.krisper.radio.Station

private val COUNTRIES = listOf("AT" to "Austria", "DE" to "Germany", null to "Worldwide")
private val ORDERS = listOf(Directory.Order.CLICKS to "Most played", Directory.Order.VOTES to "Top rated", Directory.Order.TREND to "Trending")

@Composable
fun SearchPane(model: RadioModel, state: RadioModel.State, favorites: List<Station>, modifier: Modifier, onClose: () -> Unit) {
    val search by model.search.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            OutlinedTextField(
                search.query, { model.find(query = it) }, Modifier.weight(1f),
                placeholder = { Text("Station name") }, singleLine = true, shape = RoundedCornerShape(16.dp),
            )
        }
        FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            for ((code, name) in COUNTRIES) {
                FilterChip(search.country == code, { model.find(country = code) }, { Text(name) })
            }
        }
        FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            for ((order, name) in ORDERS) {
                FilterChip(search.order == order, { model.find(order = order) }, { Text(name) })
            }
        }
        if (search.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val note = when {
            search.busy -> null
            search.failed -> "The directory is not reachable."
            search.found.isEmpty() -> "Nothing found."
            else -> null
        }
        if (note != null) Text(note, Modifier.padding(20.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        // Otherwise the list would stay at the former top station, wherever that is now.
        val list = rememberLazyListState()
        LaunchedEffect(search.found) { list.scrollToItem(0) }
        LazyColumn(Modifier.weight(1f), list) {
            items(search.found, key = { it.id }) { s ->
                Hit(s.logo, s.name, s.sub, state.on && state.id == s.id, { model.tap(s.id) }) { Heart(favorites.any { it.id == s.id }) { model.toggle(s) } }
            }
        }
    }
}

/** Makes a station or song a favorite or removes it from them. */
@Composable
internal fun Heart(on: Boolean, onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(
            if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (on) "Remove from favorites" else "Add to favorites",
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/** A station or song; a tap plays it. */
@Composable
internal fun Hit(
    art: String, name: String, sub: String, on: Boolean,
    onTap: () -> Unit, onLongPress: (() -> Unit)? = null, button: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onLongClick = onLongPress, onClick = onTap).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Picture(art, name, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                name, color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                sub, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        button()
    }
}
