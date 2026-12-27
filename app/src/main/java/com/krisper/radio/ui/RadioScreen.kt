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

@Composable
fun RadioScreen(model: RadioModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val favorites by model.favorites.collectAsStateWithLifecycle()
    val update by model.update.collectAsStateWithLifecycle()
    var searching by rememberSaveable { mutableStateOf(false) }
    BackHandler(searching) { searching = false }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding()) {
        if (searching) {
            SearchPane(model, state, favorites, Modifier.weight(1f)) { searching = false }
        } else {
            FavoritesPane(model, state, favorites, Modifier.weight(1f)) {
                searching = true
                if (model.search.value.found.isEmpty()) model.find()
            }
        }
        NowPlaying(model, state)
        if (!searching) {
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
    val station = state.station ?: return
    val inAd by model.inAd.collectAsStateWithLifecycle()
    Surface(
        onClick = { model.tap(station) },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Picture(state.art, station.name, Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)))
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                val (artist, song) = Covers.split(state.title)
                val line = when {
                    state.failed -> "Station not reachable"
                    state.on && state.loading -> if (inAd) "Skipping ad …" else "Connecting …"
                    song.isEmpty() -> station.name
                    else -> song
                }
                Text(
                    line,
                    color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (artist != null) Text(artist, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (line != station.name) {
                    Text(
                        station.name, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = { model.tap(station) }, Modifier.size(60.dp)) {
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
