package com.tinoxd.musicpersona.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tinoxd.musicpersona.data.Track
import com.tinoxd.musicpersona.playback.PlayerUiState
import com.tinoxd.musicpersona.ui.components.Artwork
import com.tinoxd.musicpersona.ui.components.EmptyState
import com.tinoxd.musicpersona.ui.theme.PersonaColors

/** Bottom-sheet content showing the live playback queue with reordering + removal. */
@Composable
fun QueueSheetContent(
    state: PlayerUiState,
    onPlayAt: (Int) -> Unit,
    onRemoveAt: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onClose: () -> Unit
) {
    Column(Modifier.fillMaxHeight(0.85f).fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Antrean", color = PersonaColors.Ink, style = MaterialTheme.typography.titleLarge)
                Text(
                    "${state.queue.size} trek",
                    color = PersonaColors.InkMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Tutup", tint = PersonaColors.InkMuted) }
        }
        if (state.queue.isEmpty()) {
            EmptyState(
                title = "Antrean kosong",
                message = "Pilih lagu dari pustaka untuk memulai pemutaran.",
                icon = Icons.Default.PlayArrow
            )
            return@Column
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(state.queue, key = { index, track -> track.mediaId + index }) { index, track ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (index == state.currentIndex) PersonaColors.Accent.copy(alpha = 0.12f)
                            else PersonaColors.Surface.copy(alpha = 0.5f)
                        )
                        .clickable { onPlayAt(index) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Artwork(track.artworkUri, Modifier.size(40.dp), cornerRadius = 8)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            track.title,
                            color = if (index == state.currentIndex) PersonaColors.Accent else PersonaColors.Ink,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            track.artist,
                            color = PersonaColors.InkMuted,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { if (index > 0) onMove(index, index - 1) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Text("↑", color = PersonaColors.InkMuted)
                    }
                    IconButton(
                        onClick = { if (index < state.queue.lastIndex) onMove(index, index + 1) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Text("↓", color = PersonaColors.InkMuted)
                    }
                    IconButton(onClick = { onRemoveAt(index) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, "Hapus dari antrean", tint = PersonaColors.InkMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
fun AddToPlaylistSheetContent(
    track: Track?,
    playlists: List<Pair<String, String>>,
    onCreateAndAdd: (String) -> Unit,
    onPick: (String) -> Unit,
    onClose: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tambah ke playlist", color = PersonaColors.Ink, style = MaterialTheme.typography.titleLarge)
                if (track != null) {
                    Text(
                        track.title,
                        color = PersonaColors.InkMuted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Tutup", tint = PersonaColors.InkMuted) }
        }
        Spacer(Modifier.height(12.dp))
        if (playlists.isEmpty()) {
            Text(
                "Belum ada playlist. Buat baru di bawah.",
                color = PersonaColors.InkMuted,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
        }
        playlists.forEach { (id, name) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onPick(id) }
                    .padding(vertical = 12.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.DragHandle, null, tint = PersonaColors.Accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(12.dp))
                Text(name, color = PersonaColors.Ink, style = MaterialTheme.typography.titleMedium)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(PersonaColors.Accent.copy(alpha = 0.16f))
                .clickable { onCreateAndAdd("Playlist " + (playlists.size + 1)) }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Text("+ Playlist baru", color = PersonaColors.Accent, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun BoxOverlay(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth()) { content() }
}
