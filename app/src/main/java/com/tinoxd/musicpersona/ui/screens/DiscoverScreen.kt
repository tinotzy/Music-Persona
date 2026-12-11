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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinoxd.musicpersona.data.Track
import com.tinoxd.musicpersona.data.remote.AudiusTrack
import com.tinoxd.musicpersona.data.remote.CatalogueItem
import com.tinoxd.musicpersona.data.remote.CatalogueShelf
import com.tinoxd.musicpersona.data.remote.SearchResults
import com.tinoxd.musicpersona.ui.DiscoverState
import com.tinoxd.musicpersona.ui.Loadable
import com.tinoxd.musicpersona.ui.components.Chip
import com.tinoxd.musicpersona.ui.components.EmptyState
import com.tinoxd.musicpersona.ui.components.ErrorState
import com.tinoxd.musicpersona.ui.components.LoadingState
import com.tinoxd.musicpersona.ui.theme.PersonaColors

private val FILTERS = listOf(
    "songs" to "Lagu",
    "albums" to "Album",
    "artists" to "Artis",
    "playlists" to "Playlist",
    "videos" to "Video"
)

@Composable
fun DiscoverScreen(
    discover: DiscoverState,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onFilterChange: (String) -> Unit,
    onOpenItem: (CatalogueItem) -> Unit,
    onOpenExternal: (CatalogueItem) -> Unit,
    onLoadFeed: () -> Unit,
    onLoadFreeAudio: (String) -> Unit,
    onOpenFreeAudio: (String) -> Unit,
    audius: Loadable<List<AudiusTrack>>,
    audiusQuery: String,
    onAudiusQueryChange: (String) -> Unit,
    onAudiusSearch: (String) -> Unit,
    onPlayAudius: (List<Track>, Track) -> Unit,
    onPlayAllAudius: (List<Track>) -> Unit,
    onAudiusPlayNext: (Track) -> Unit,
    onAudiusAddToQueue: (Track) -> Unit,
    onLoadAudius: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) { onLoadAudius() }
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = discover.query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text("Cari lagu, album, artis, playlist…", color = PersonaColors.InkMuted, fontSize = 13.sp)
            },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = PersonaColors.InkMuted) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PersonaColors.Accent.copy(alpha = 0.6f),
                unfocusedBorderColor = PersonaColors.Outline,
                focusedTextColor = PersonaColors.Ink,
                unfocusedTextColor = PersonaColors.Ink,
                cursorColor = PersonaColors.Accent
            ),
            trailingIcon = {
                Row(
                    Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(PersonaColors.Accent.copy(alpha = 0.16f))
                        .clickable { onSearch(discover.query) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Cari", color = PersonaColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(FILTERS) { (key, label) ->
                Chip(label = label, selected = discover.filter == key, onClick = { onFilterChange(key) })
            }
        }
        Spacer(Modifier.height(6.dp))

        when (val search = discover.search) {
            is Loadable.Idle -> DiscoverHome(
                feed = discover.feed,
                freeAudio = discover.freeAudio,
                recentQueries = discover.recentQueries,
                onLoadFeed = onLoadFeed,
                onLoadFreeAudio = onLoadFreeAudio,
                onOpenItem = onOpenItem,
                onOpenFreeAudio = onOpenFreeAudio,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                audius = audius,
                audiusQuery = audiusQuery,
                onAudiusQueryChange = onAudiusQueryChange,
                onAudiusSearch = onAudiusSearch,
                onPlayAudius = onPlayAudius,
                onPlayAllAudius = onPlayAllAudius,
                onAudiusPlayNext = onAudiusPlayNext,
                onAudiusAddToQueue = onAudiusAddToQueue
            )

            is Loadable.Loading -> LoadingState("Mencari di katalog…")

            is Loadable.Failed -> ErrorState(
                title = "Pencarian gagal",
                message = search.message,
                hint = search.hint,
                onRetry = { onSearch(discover.query) }
            )

            is Loadable.Ready<SearchResults> -> SearchResultsList(
                results = search.value,
                onOpenItem = onOpenItem,
                onOpenExternal = onOpenExternal
            )
        }
    }
}

@Composable
private fun SearchResultsList(
    results: SearchResults,
    onOpenItem: (CatalogueItem) -> Unit,
    onOpenExternal: (CatalogueItem) -> Unit
) {
    if (results.isEmpty) {
        EmptyState(
            title = "Tidak ada hasil",
            message = "Tidak ada yang cocok dengan \"${results.query}\". Coba kata kunci lain atau ganti filter.",
            icon = Icons.Default.Search
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        results.topResult?.let { top ->
            item {
                Spacer(Modifier.height(10.dp))
                Text("HASIL TERATAS", color = PersonaColors.Accent, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(8.dp))
                TopResultCard(top, onOpenItem, onOpenExternal)
            }
        }
        val sections = listOf(
            "Lagu" to results.songs,
            "Album" to results.albums,
            "Artis" to results.artists,
            "Playlist" to results.playlists,
            "Video" to results.videos
        )
        sections.forEach { (label, items) ->
            if (items.isNotEmpty()) {
                item { SectionLabel(label) }
                items(items.take(12), key = { it.type + it.title + it.videoId + it.browseId }) { item ->
                    CatalogueRow(item, onOpenItem, onOpenExternal)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun DiscoverHome(
    feed: Loadable<List<CatalogueShelf>>,
    freeAudio: Loadable<List<CatalogueItem>>,
    recentQueries: List<String>,
    onLoadFeed: () -> Unit,
    onLoadFreeAudio: (String) -> Unit,
    onOpenItem: (CatalogueItem) -> Unit,
    onOpenFreeAudio: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    audius: Loadable<List<AudiusTrack>>,
    audiusQuery: String,
    onAudiusQueryChange: (String) -> Unit,
    onAudiusSearch: (String) -> Unit,
    onPlayAudius: (List<Track>, Track) -> Unit,
    onPlayAllAudius: (List<Track>) -> Unit,
    onAudiusPlayNext: (Track) -> Unit,
    onAudiusAddToQueue: (Track) -> Unit
) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            AudiusSection(
                state = audius,
                query = audiusQuery,
                onQueryChange = onAudiusQueryChange,
                onSearch = onAudiusSearch,
                onPlayTrack = onPlayAudius,
                onPlayAll = onPlayAllAudius,
                onPlayNext = onAudiusPlayNext,
                onAddToQueue = onAudiusAddToQueue
            )
        }
        if (recentQueries.isNotEmpty()) {
            item {
                SectionLabel("PENCARIAN TERAKHIR")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recentQueries) { q ->
                        Chip(label = q, selected = false, onClick = { onQueryChange(q); onSearch(q) })
                    }
                }
            }
        }

        item {
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.TrendingUp, null, tint = PersonaColors.Accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("TRENDING DI YOUTUBE MUSIC", color = PersonaColors.Accent, style = MaterialTheme.typography.labelSmall)
            }
        }

        when (feed) {
            is Loadable.Idle, is Loadable.Loading -> item {
                LoadingState("Memuat tangga lagu…", Modifier.height(140.dp))
            }
            is Loadable.Failed -> item {
                Box(Modifier.fillMaxWidth().height(160.dp)) {
                    ErrorState(
                        title = "Gagal memuat",
                        message = feed.message,
                        hint = feed.hint,
                        onRetry = onLoadFeed
                    )
                }
            }
            is Loadable.Ready<List<CatalogueShelf>> -> {
                if (feed.value.isEmpty()) {
                    item {
                        EmptyState(
                            title = "Belum ada data",
                            message = "Katalog tidak mengembalikan konten untuk wilayah ini.",
                            icon = Icons.Default.TrendingUp
                        )
                    }
                }
                feed.value.take(6).forEach { shelf ->
                    item {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            shelf.title.ifBlank { "Rekomendasi" },
                            color = PersonaColors.Ink,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(shelf.items.take(12), key = { it.type + it.title + it.videoId + it.browseId }) { item ->
                                BaseCard(
                                    badge = item.type,
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    artwork = item.thumbnail,
                                    onClick = { onOpenItem(item) }
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                Modifier.padding(top = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.LibraryMusic, null, tint = PersonaColors.Sand, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("AUDIO GRATIS — INTERNET ARCHIVE", color = PersonaColors.Sand, style = MaterialTheme.typography.labelSmall)
            }
            Text(
                "Koleksi berlisensi bebas yang bisa diputar langsung di aplikasi.",
                color = PersonaColors.InkMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        when (freeAudio) {
            is Loadable.Idle -> item {
                Row(
                    Modifier
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(PersonaColors.Sand.copy(alpha = 0.14f))
                        .clickable { onLoadFreeAudio("jazz") }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Jelajahi audio gratis", color = PersonaColors.Sand, fontSize = 12.sp)
                }
            }
            is Loadable.Loading -> item { LoadingState("Memuat koleksi…", Modifier.height(120.dp)) }
            is Loadable.Failed -> item {
                Text(
                    "Koleksi tidak bisa dimuat: ${freeAudio.message}",
                    color = PersonaColors.InkMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            is Loadable.Ready<List<CatalogueItem>> -> {
                items(freeAudio.value, key = { "arc" + it.title + it.browseId + it.videoId }) { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PersonaColors.Surface.copy(alpha = 0.6f))
                            .clickable { item.browseId?.let(onOpenFreeAudio) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Album, null, tint = PersonaColors.Sand, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.title,
                                color = PersonaColors.Ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                item.subtitle,
                                color = PersonaColors.InkMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.Default.PlayArrow, null, tint = PersonaColors.Sand)
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(PersonaColors.Surface.copy(alpha = 0.5f))
                    .padding(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Icons.Default.Info, null, tint = PersonaColors.InkMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Katalog dari YouTube Music hanya untuk metadata. Memutar trek berhak cipta dilakukan lewat aplikasi YouTube Music resmi — Music Persona tidak membuka atau membundel aliran audio yang dilindungi.",
                    color = PersonaColors.InkMuted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = PersonaColors.Accent,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)
    )
}

@Composable
private fun TopResultCard(
    item: CatalogueItem,
    onOpenItem: (CatalogueItem) -> Unit,
    onOpenExternal: (CatalogueItem) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(PersonaColors.SurfaceHigh)
            .clickable { onOpenItem(item) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        com.tinoxd.musicpersona.ui.components.Artwork(item.thumbnail, Modifier.size(64.dp), cornerRadius = 14)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                color = PersonaColors.Ink,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                item.subtitle.ifBlank { item.type },
                color = PersonaColors.InkMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = { onOpenExternal(item) }) {
            Icon(Icons.Default.OpenInNew, "Buka di YouTube Music", tint = PersonaColors.Accent)
        }
    }
}

@Composable
private fun CatalogueRow(
    item: CatalogueItem,
    onOpenItem: (CatalogueItem) -> Unit,
    onOpenExternal: (CatalogueItem) -> Unit
) {
    val icon = when (item.type) {
        "artist" -> Icons.Default.Person
        "album" -> Icons.Default.Album
        "playlist" -> Icons.Default.PlaylistPlay
        else -> Icons.Default.PlayArrow
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onOpenItem(item) }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (item.thumbnail != null) {
            com.tinoxd.musicpersona.ui.components.Artwork(
                item.thumbnail,
                Modifier.size(48.dp),
                cornerRadius = if (item.type == "artist") 24 else 10
            )
        } else {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = PersonaColors.InkMuted)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                color = PersonaColors.Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(item.subtitle.takeIf { it.isNotBlank() }, item.duration).joinToString(" • "),
                color = PersonaColors.InkMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = { onOpenExternal(item) }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.OpenInNew, "Buka", tint = PersonaColors.InkMuted, modifier = Modifier.size(16.dp))
        }
    }
}

/** Display-only caption for content that can only be opened outside the app. */
@Composable
fun AttributionNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = PersonaColors.InkMuted.copy(alpha = 0.85f),
        fontSize = 10.sp,
        modifier = modifier.padding(top = 4.dp)
    )
}
