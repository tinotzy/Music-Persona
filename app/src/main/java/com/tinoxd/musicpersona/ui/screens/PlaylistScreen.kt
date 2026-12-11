package com.tinoxd.musicpersona.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinoxd.musicpersona.data.Playlist
import com.tinoxd.musicpersona.data.Track
import com.tinoxd.musicpersona.playback.PlayerUiState
import com.tinoxd.musicpersona.ui.components.Artwork
import com.tinoxd.musicpersona.ui.components.EmptyState
import com.tinoxd.musicpersona.ui.components.TrackRow
import com.tinoxd.musicpersona.ui.theme.PersonaColors

@Composable
fun PlaylistsScreen(
    playlists: List<Playlist>,
    resolveTracks: (Playlist) -> List<Track>,
    playerState: PlayerUiState,
    onOpenPlaylist: (Playlist) -> Unit,
    onCreate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreate by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Playlist Anda",
                color = PersonaColors.Ink,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(PersonaColors.Accent.copy(alpha = 0.16f))
                    .clickable { showCreate = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Add, null, tint = PersonaColors.Accent, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Buat", color = PersonaColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (playlists.isEmpty()) {
            EmptyState(
                title = "Belum ada playlist",
                message = "Buat playlist pertama Anda, lalu tambahkan lagu dari pustaka lokal atau koleksi gratis.",
                icon = Icons.Default.PlaylistAdd,
                actionLabel = "Buat playlist",
                onAction = { showCreate = true }
            )
        } else {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(playlists, key = { it.id }) { playlist ->
                    val tracks = resolveTracks(playlist)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenPlaylist(playlist) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(listOf(PersonaColors.GradientTop, PersonaColors.SurfaceHigh))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PlaylistAdd, null, tint = PersonaColors.Accent, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                playlist.name,
                                color = PersonaColors.Ink,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${tracks.size} lagu",
                                color = PersonaColors.InkMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Icon(Icons.Default.PlayArrow, "Buka", tint = PersonaColors.Accent)
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = PersonaColors.SurfaceHigh,
            title = { Text("Playlist baru", color = PersonaColors.Ink) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    singleLine = true,
                    placeholder = { Text("Nama playlist", color = PersonaColors.InkMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PersonaColors.Accent,
                        unfocusedBorderColor = PersonaColors.Outline,
                        focusedTextColor = PersonaColors.Ink,
                        unfocusedTextColor = PersonaColors.Ink
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreate(name)
                    showCreate = false
                }) { Text("Buat", color = PersonaColors.Accent) }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("Batal", color = PersonaColors.InkMuted) }
            }
        )
    }
}

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    tracks: List<Track>,
    playerState: PlayerUiState,
    onBack: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onRemove: (Track) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmDelete by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(PersonaColors.Canvas)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 40.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = PersonaColors.Ink)
            }
            Text(
                playlist.name,
                color = PersonaColors.Ink,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Default.Delete, "Hapus playlist", tint = PersonaColors.Coral)
            }
        }
        if (tracks.isEmpty()) {
            EmptyState(
                title = "Playlist kosong",
                message = "Tambahkan lagu dari pustaka lokal melalui menu ⋮ pada setiap lagu.",
                icon = Icons.Default.PlaylistAdd
            )
        } else {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PersonaColors.Accent)
                        .clickable { onPlayAll(tracks) }
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PlayArrow, null, tint = PersonaColors.Canvas, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Putar", color = PersonaColors.Canvas, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PersonaColors.SurfaceHigh)
                        .clickable { onShuffle(tracks) }
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shuffle, null, tint = PersonaColors.Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Acak", color = PersonaColors.Accent, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(tracks, key = { it.mediaId + playlist.id }) { track ->
                    TrackRow(
                        title = track.title,
                        subtitle = "${track.artist} • ${track.durationLabel}",
                        artwork = track.artworkUri,
                        onClick = { onPlay(tracks, track) },
                        isActive = playerState.currentTrack?.mediaId == track.mediaId,
                        trailing = {
                            IconButton(onClick = { onRemove(track) }, modifier = Modifier.size(30.dp)) {
                                Text("−", color = PersonaColors.Coral, fontSize = 18.sp)
                            }
                        }
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = PersonaColors.SurfaceHigh,
            title = { Text("Hapus playlist?", color = PersonaColors.Ink) },
            text = {
                Text(
                    "Playlist \"${playlist.name}\" akan dihapus. Berkas musik tidak terhapus.",
                    color = PersonaColors.InkMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Hapus", color = PersonaColors.Coral) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Batal", color = PersonaColors.InkMuted) }
            }
        )
    }
}
