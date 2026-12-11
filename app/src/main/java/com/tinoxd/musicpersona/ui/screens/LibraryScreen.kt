package com.tinoxd.musicpersona.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinoxd.musicpersona.data.LocalAlbum
import com.tinoxd.musicpersona.data.LocalArtist
import com.tinoxd.musicpersona.data.Track
import com.tinoxd.musicpersona.playback.PlayerUiState
import com.tinoxd.musicpersona.ui.LibraryState
import com.tinoxd.musicpersona.ui.components.Artwork
import com.tinoxd.musicpersona.ui.components.Chip
import com.tinoxd.musicpersona.ui.components.EmptyState
import com.tinoxd.musicpersona.ui.components.LoadingState
import com.tinoxd.musicpersona.ui.components.TrackRow
import com.tinoxd.musicpersona.ui.theme.PersonaColors

@Composable
fun LibraryScreen(
    library: LibraryState,
    playerState: PlayerUiState,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onScan: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
    onShuffleAll: (List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    favorites: List<Track>,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var section by remember { mutableIntStateOf(0) }

    val filtered = remember(library.tracks, query) {
        if (query.isBlank()) library.tracks
        else {
            val needle = query.trim().lowercase()
            library.tracks.filter {
                it.title.lowercase().contains(needle) ||
                    it.artist.lowercase().contains(needle) ||
                    it.album.lowercase().contains(needle)
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Cari lagu, artis, album…", color = PersonaColors.InkMuted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = PersonaColors.InkMuted) },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        Text(
                            "×",
                            color = PersonaColors.InkMuted,
                            fontSize = 20.sp,
                            modifier = Modifier.clickable { query = "" }.padding(12.dp)
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PersonaColors.Accent.copy(alpha = 0.6f),
                    unfocusedBorderColor = PersonaColors.Outline,
                    focusedTextColor = PersonaColors.Ink,
                    unfocusedTextColor = PersonaColors.Ink,
                    cursorColor = PersonaColors.Accent
                )
            )
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = onScan) {
                Icon(Icons.Default.Refresh, "Pindai ulang", tint = PersonaColors.Accent)
            }
        }

        if (hasPermission && library.tracks.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Lagu", "Album", "Artis", "Favorit").forEachIndexed { index, label ->
                    Chip(label = label, selected = section == index, onClick = { section = index })
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${filtered.size} lagu • ${library.albums.size} album • ${library.artists.size} artis",
                    color = PersonaColors.InkMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PersonaColors.Accent.copy(alpha = 0.14f))
                        .clickable { onShuffleAll(filtered) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Shuffle, null, tint = PersonaColors.Accent, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Acak", color = PersonaColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            !hasPermission -> EmptyState(
                title = "Akses musik diperlukan",
                message = "Music Persona memindai berkas audio di perangkat Anda. Tidak ada data yang dikirim ke mana pun.",
                icon = Icons.Default.LibraryMusic,
                actionLabel = "Izinkan akses",
                onAction = onRequestPermission
            )
            library.loading -> LoadingState("Memindai pustaka…")
            library.error != null -> EmptyState(
                title = "Pemindaian gagal",
                message = library.error,
                icon = Icons.Default.LibraryMusic,
                actionLabel = "Coba lagi",
                onAction = onScan
            )
            library.tracks.isEmpty() -> EmptyState(
                title = "Belum ada musik",
                message = "Tambahkan berkas audio ke penyimpanan perangkat, lalu pindai ulang.",
                icon = Icons.Default.LibraryMusic,
                actionLabel = "Pindai ulang",
                onAction = onScan
            )
            filtered.isEmpty() -> EmptyState(
                title = "Tidak ada hasil",
                message = "Tidak ada lagu yang cocok dengan \"$query\".",
                icon = Icons.Default.Search
            )
            else -> when (section) {
                0 -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(filtered, key = { _, track -> track.mediaId }) { index, track ->
                        TrackCard(
                            track = track,
                            index = index,
                            isPlaying = playerState.currentTrack?.mediaId == track.mediaId,
                            favorite = favorites.any { it.mediaId == track.mediaId },
                            onPlay = { onPlay(filtered, track) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) }
                        )
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }

                1 -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val albums = library.albums
                    items(albums, key = { it.id }) { album ->
                        AlbumRow(
                            album = album,
                            onClick = {
                                val albumTracks = library.tracks.filter { it.album == album.name && it.artist == album.artist }
                                albumTracks.firstOrNull()?.let { onPlay(albumTracks, it) }
                            }
                        )
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }

                2 -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val artists = library.artists
                    items(artists, key = { it.name }) { artist ->
                        ArtistRow(
                            artist = artist,
                            onClick = {
                                val artistTracks = library.tracks.filter { it.artist == artist.name }
                                artistTracks.firstOrNull()?.let { onPlay(artistTracks, it) }
                            }
                        )
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }

                else -> FavoritesSection(
                    favorites = favorites,
                    playerState = playerState,
                    onPlay = onPlay
                )
            }
        }
    }
}

@Composable
private fun TrackCard(
    track: Track,
    index: Int,
    isPlaying: Boolean,
    favorite: Boolean,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    TrackRow(
        title = track.title,
        subtitle = "${track.artist}  •  ${track.durationLabel}",
        artwork = track.artworkUri,
        onClick = onPlay,
        isActive = isPlaying,
        leading = {
            if (isPlaying) {
                Icon(Icons.Default.PlayArrow, null, tint = PersonaColors.Accent, modifier = Modifier.size(18.dp))
            } else {
                Text(
                    (index + 1).toString(),
                    color = PersonaColors.InkMuted,
                    fontSize = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        },
        trailing = {
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.MoreVert, "Opsi", tint = PersonaColors.InkMuted, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    modifier = Modifier.background(PersonaColors.SurfaceHigh)
                ) {
                    DropdownMenuItem(
                        text = { Text("Putar berikutnya", color = PersonaColors.Ink) },
                        onClick = { menuOpen = false; onPlayNext() }
                    )
                    DropdownMenuItem(
                        text = { Text("Tambah ke antrean", color = PersonaColors.Ink) },
                        onClick = { menuOpen = false; onAddToQueue() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (favorite) "Hapus dari favorit" else "Simpan ke favorit", color = PersonaColors.Ink) },
                        onClick = { menuOpen = false; onToggleFavorite() }
                    )
                    DropdownMenuItem(
                        text = { Text("Tambah ke playlist", color = PersonaColors.Ink) },
                        onClick = { menuOpen = false; onAddToPlaylist() }
                    )
                }
            }
        }
    )
}

@Composable
private fun AlbumRow(album: LocalAlbum, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(album.artworkUri, Modifier.size(56.dp), cornerRadius = 12)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                album.name,
                color = PersonaColors.Ink,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${album.artist} • ${album.trackCount} lagu",
                color = PersonaColors.InkMuted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Default.PlayArrow, "Putar album", tint = PersonaColors.Accent)
    }
}

@Composable
private fun ArtistRow(artist: LocalArtist, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(52.dp)) {
            Artwork(artist.artworkUri, Modifier.fillMaxSize(), cornerRadius = 26)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                artist.name,
                color = PersonaColors.Ink,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${artist.trackCount} lagu",
                color = PersonaColors.InkMuted,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Icon(Icons.Default.PlayArrow, "Putar artis", tint = PersonaColors.Accent)
    }
}

@Composable
private fun FavoritesSection(
    favorites: List<Track>,
    playerState: PlayerUiState,
    onPlay: (List<Track>, Track) -> Unit
) {
    if (favorites.isEmpty()) {
        EmptyState(
            title = "Belum ada favorit",
            message = "Tekan ikon hati pada lagu untuk menyimpannya di sini.",
            icon = Icons.Default.Favorite
        )
    } else {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(favorites, key = { it.mediaId }) { track ->
                TrackRow(
                    title = track.title,
                    subtitle = track.artist,
                    artwork = track.artworkUri,
                    onClick = { onPlay(favorites, track) },
                    isActive = playerState.currentTrack?.mediaId == track.mediaId
                )
            }
        }
    }
}

/** Small shelf of recently added albums, used by the Library header. */
@Composable
fun AlbumShelf(albums: List<LocalAlbum>, onAlbumClick: (LocalAlbum) -> Unit) {
    if (albums.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(albums.take(12), key = { it.id }) { album ->
            Column(
                Modifier
                    .width(112.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onAlbumClick(album) }
                    .padding(4.dp)
            ) {
                Artwork(album.artworkUri, Modifier.size(104.dp), cornerRadius = 14)
                Spacer(Modifier.height(6.dp))
                Text(
                    album.name,
                    color = PersonaColors.Ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    album.artist,
                    color = PersonaColors.InkMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Placeholder base card used by Discover carousels. */
@Composable
fun BaseCard(badge: String, title: String, subtitle: String, artwork: Any?, onClick: () -> Unit) {
    Column(
        Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp))
            .background(PersonaColors.Surface.copy(alpha = 0.7f))
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Box {
            Artwork(artwork, Modifier.fillMaxWidth().height(116.dp), cornerRadius = 12)
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(PersonaColors.Canvas.copy(alpha = 0.7f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(badge.uppercase(), color = PersonaColors.Accent, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            color = PersonaColors.Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (subtitle.isNotBlank()) {
            Text(
                subtitle,
                color = PersonaColors.InkMuted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
