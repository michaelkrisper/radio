package com.krisper.radio.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krisper.radio.Station
import kotlinx.coroutines.delay

@Composable
fun RadioScreen(model: RadioModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val inAd by model.inAd.collectAsStateWithLifecycle()
    val update by model.update.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (s in Station.entries) {
            StationCard(s, state.takeIf { it.station == s }, inAd, Modifier.weight(1f)) { model.tap(s) }
        }
        Sleep(model)
        Text(
            update ?: "Version ${model.version}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StationCard(
    station: Station, state: RadioModel.State?, inAd: Boolean, modifier: Modifier, onTap: () -> Unit,
) {
    val on = state?.on == true
    Surface(
        onClick = onTap,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
    ) {
        Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(station.title, style = MaterialTheme.typography.titleLarge)
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                when {
                    state?.failed == true ->
                        Text("Sender nicht erreichbar", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
                    on && state.loading ->
                        Text(if (inAd) "Werbung wird übersprungen …" else "Verbinde …", color = muted, style = MaterialTheme.typography.bodyLarge)
                    on && state.title.isNotEmpty() -> {
                        val (artist, song) = split(state.title)
                        Text(song, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (artist != null) {
                            Text(artist, color = muted, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    else -> Text(station.sub, color = muted, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Box(Modifier.padding(start = 16.dp).size(56.dp), contentAlignment = Alignment.Center) {
                if (on && state.loading) {
                    CircularProgressIndicator(Modifier.size(40.dp))
                } else {
                    Icon(
                        if (on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (on) "Pause" else "Abspielen",
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun Sleep(model: RadioModel) {
    val at by model.sleepAt.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(at) {
        while (at != null) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    val left = at?.let { ((it - now).coerceAtLeast(0) + 59_999) / 60_000 }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (left == null) "Einschlafen" else "Aus in $left min",
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        for (min in listOf(15, 30, 60)) {
            FilterChip(selected = false, onClick = { model.sleepIn(min) }, label = { Text("$min") })
        }
        if (at != null) FilterChip(selected = true, onClick = { model.sleepIn(null) }, label = { Text("Aus") })
    }
}

/** Die Sender schicken "Interpret - Titel". */
private fun split(title: String): Pair<String?, String> {
    val at = title.indexOf(" - ")
    return if (at < 0) null to title else title.take(at) to title.drop(at + 3)
}
