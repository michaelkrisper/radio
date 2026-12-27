package com.krisper.radio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krisper.radio.Covers

private enum class Pane { FAVORITES, SEARCH, SONGS }

@Composable
fun RadioScreen(model: RadioModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val favorites by model.favorites.collectAsStateWithLifecycle()
    val update by model.update.collectAsStateWithLifecycle()
    var pane by rememberSaveable { mutableStateOf(Pane.FAVORITES) }
    // The station whose saved songs are listed, null for all.
    var from by rememberSaveable { mutableStateOf<String?>(null) }
    val back = { pane = Pane.FAVORITES }
    BackHandler(pane != Pane.FAVORITES, back)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding()) {
        when (pane) {
            Pane.SEARCH -> SearchPane(model, state, favorites, Modifier.weight(1f), back)
            Pane.SONGS -> SongsPane(model, state, from, { from = it }, Modifier.weight(1f), back)
            Pane.FAVORITES -> FavoritesPane(
                model, state, favorites, Modifier.weight(1f),
                onSongs = {
                    from = it
                    pane = Pane.SONGS
                },
                onSearch = {
                    pane = Pane.SEARCH
                    if (model.search.value.found.isEmpty()) model.find()
                },
            )
        }
        NowPlaying(model, state)
        if (pane == Pane.FAVORITES) {
            Text(
                update ?: "v${model.version}",
                Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp),
                MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

/** Bar at the bottom: cover or logo, song, pause. */
@Composable
private fun NowPlaying(model: RadioModel, state: RadioModel.State) {
    val id = state.id ?: return
    val inAd by model.inAd.collectAsStateWithLifecycle()
    Surface(
        onClick = { model.tap(id) },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Picture(state.art, state.station, Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)))
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                val (artist, song) = Covers.split(state.title)
                val line = when {
                    state.failed -> if (state.saved) "Cannot be played" else "Station not reachable"
                    state.on && state.loading -> if (inAd) "Skipping ad …" else "Connecting …"
                    song.isEmpty() -> state.station
                    else -> song
                }
                Text(
                    line,
                    color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (artist != null) Text(artist, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (line != state.station) {
                    Text(
                        if (state.saved) "Offline · ${state.station}" else state.station, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (state.saved) {
                IconButton({ model.next() }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next song", Modifier.size(32.dp), MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = { model.tap(id) }, Modifier.size(60.dp)) {
                if (state.on && state.loading) {
                    CircularProgressIndicator(Modifier.size(36.dp))
                } else {
                    Icon(
                        if (state.on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.on) "Pause" else "Play",
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
