package com.tinoxd.musicpersona.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinoxd.musicpersona.data.Track
import com.tinoxd.musicpersona.data.remote.AudiusTrack
import com.tinoxd.musicpersona.data.remote.CatalogueItem
import com.tinoxd.musicpersona.data.remote.DetailPage
import com.tinoxd.musicpersona.data.remote.FreeAudioPage
import com.tinoxd.musicpersona.ui.Loadable
import com.tinoxd.musicpersona.ui.components.Artwork
import com.tinoxd.musicpersona.ui.components.EmptyState
import com.tinoxd.musicpersona.ui.components.ErrorState
import com.tinoxd.musicpersona.ui.components.LoadingState
import com.tinoxd.musicpersona.ui.theme.PersonaColors

fun openYoutubeMusic(context: Context, videoId: String?) {
    if (videoId.isNullOrBlank()) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/watch?v=$videoId"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

fun openYoutubeMusicBrowse(context: Context, browseId: String?) {
    if (browseId.isNullOrBlank()) return
    val url = when {
        browseId.startsWith("UC") -> "https://music.youtube.com/channel/$browseId"
        browseId.startsWith("MPREb_") -> "https://music.youtube.com/playlist?list=OLAK5uy_$browseId"
        browseId.startsWith("VL") -> "https://music.youtube.com/playlist?list=${browseId.removePrefix("VL")}"
        else -> "https://music.youtube.com/"
    }
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
fun DetailScreen(
    state: Loadable<DetailPage>,
    onBack: () -> Unit,
    onOpenTrack: (CatalogueItem) -> Unit,
    onOpenExternal: (CatalogueItem) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().background(PersonaColors.Canvas)) {
        TopBar(title = "Detail", onBack = onBack)
        when (state) {
            is Loadable.Loading, is Loadable.Idle -> LoadingState("Memuat detail…")
            is Loadable.Failed -> ErrorState(
                title = "Gagal memuat detail",
                message = state.message,
                hint = state.hint,
                onRetry = onRetry
            )
            is Loadable.Ready -> DetailContent(state.value, onOpenTrack, onOpenExternal)
        }
    }
}

@Composable
private fun DetailContent(
    page: DetailPage,
    onOpenTrack: (CatalogueItem) -> Unit,
    onOpenExternal: (CatalogueItem) -> Unit
) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .background(
                        Brush.verticalGradient(listOf(PersonaColors.GradientTop, PersonaColors.Canvas))
                    )
            ) {
                Row(
                    Modifier.fillMaxSize().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Artwork(
                        page.thumbnail,
                        Modifier
                            .size(150.dp)
                            .aspectRatio(1f),
                        cornerRadius = if (page.type == "artist") 75 else 18
                    )
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            page.type.uppercase(),
                            color = PersonaColors.Accent,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            page.title.ifBlank { "Tanpa judul" },
                            color = PersonaColors.Ink,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (page.subtitle.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                page.subtitle,
                                color = PersonaColors.InkMuted,
                                fontSize = 11.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PersonaColors.Accent.copy(alpha = 0.16f))
                                .clickable {
                                    page.tracks.firstOrNull()?.let(onOpenExternal) ?: onOpenExternal(
                                        CatalogueItem(
                                            type = page.type,
                                            title = page.title,
                                            subtitle = page.subtitle,
                                            videoId = null,
                                            browseId = page.browseId,
                                            thumbnail = page.thumbnail,
                                            duration = null,
                                            durationSeconds = null
                                        )
                                    )
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.OpenInNew, null, tint = PersonaColors.Accent, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Buka di YouTube Music", color = PersonaColors.Accent, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        if (page.description.isNotBlank()) {
            item {
                Text(
                    page.description.take(700),
                    color = PersonaColors.InkMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
        }

        if (page.tracks.isNotEmpty()) {
            item {
                Text(
                    "DAFTAR LAGU (${page.tracks.size})",
                    color = PersonaColors.Accent,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp)
                )
            }
            itemsIndexed(page.tracks, key = { index, item -> item.videoId ?: "t$index" }) { index, item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenTrack(item) }
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        (index + 1).toString(),
                        color = PersonaColors.InkMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.width(24.dp),
                        textAlign = TextAlign.Center
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.title,
                            color = PersonaColors.Ink,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.subtitle.isNotBlank()) {
                            Text(
                                item.subtitle,
                                color = PersonaColors.InkMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (item.duration != null) {
                        Text(item.duration, color = PersonaColors.InkMuted, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = { onOpenExternal(item) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.OpenInNew, "Buka", tint = PersonaColors.InkMuted, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }

        page.shelves.filter { it.items.isNotEmpty() && it.title.isNotBlank() }.take(5).forEach { shelf ->
            item {
                Text(
                    shelf.title,
                    color = PersonaColors.Ink,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp)
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp)
                ) {
                    items(shelf.items.take(12), key = { it.type + it.title + it.videoId + it.browseId }) { item ->
                        BaseCard(
                            badge = item.type,
                            title = item.title,
                            subtitle = item.subtitle,
                            artwork = item.thumbnail,
                            onClick = { onOpenTrack(item) }
                        )
                    }
                }
            }
        }

        if (page.type == "artist") {
            item {
                Text(
                    "Artis ini bisa dijelajahi lebih jauh di YouTube Music. Music Persona menampilkan katalog resmi tanpa menyalin audio.",
                    color = PersonaColors.InkMuted.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                    modifier = Modifier.padding(20.dp)
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
fun FreeAudioScreen(
    state: Loadable<FreeAudioPage>,
    playerTracks: List<Track>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (List<Track>, Track) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().background(PersonaColors.Canvas)) {
        TopBar(title = "Audio gratis", onBack = onBack)
        when (state) {
            is Loadable.Loading, is Loadable.Idle -> LoadingState("Memuat koleksi…")
            is Loadable.Failed -> ErrorState(
                title = "Gagal memuat koleksi",
                message = state.message,
                hint = state.hint,
                onRetry = onRetry
            )
            is Loadable.Ready<FreeAudioPage> -> {
                val page = state.value
                val tracks = page.tracks.map { it.toTrack() }
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        Row(Modifier.padding(16.dp)) {
                            Artwork(page.thumbnail, Modifier.size(96.dp), cornerRadius = 14)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    page.title,
                                    color = PersonaColors.Ink,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    page.creator,
                                    color = PersonaColors.InkMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(PersonaColors.Sand.copy(alpha = 0.16f))
                                        .clickable { onPlayAll(tracks) }
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.PlayArrow, null, tint = PersonaColors.Sand, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Putar semua", color = PersonaColors.Sand, fontSize = 11.sp)
                                }
                            }
                        }
                        if (page.license != null) {
                            Text(
                                "Lisensi: ${page.license}",
                                color = PersonaColors.InkMuted,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (tracks.isEmpty()) {
                        item {
                            EmptyState(
                                title = "Tidak ada audio",
                                message = "Item ini tidak memiliki berkas audio yang bisa diputar di aplikasi.",
                                icon = Icons.Default.PlayArrow
                            )
                        }
                    }
                    itemsIndexed(tracks, key = { _, track -> track.mediaId }) { index, track ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPlayTrack(tracks, track) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                (index + 1).toString(),
                                color = PersonaColors.InkMuted,
                                fontSize = 11.sp,
                                modifier = Modifier.width(24.dp)
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    color = PersonaColors.Ink,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    listOfNotNull(
                                        track.artist.takeIf { it.isNotBlank() },
                                        track.durationLabel.takeIf { track.durationMs > 0 }
                                    ).joinToString(" • "),
                                    color = PersonaColors.InkMuted,
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(onClick = { onAddToQueue(track) }, modifier = Modifier.size(32.dp)) {
                                Text("+", color = PersonaColors.Accent, fontSize = 16.sp)
                            }
                        }
                    }
                    item {
                        Text(
                            "Audio disediakan oleh Internet Archive. Music Persona hanya memutar berkas yang dipublikasikan bebas/berlisensi Creative Commons.",
                            color = PersonaColors.InkMuted.copy(alpha = 0.8f),
                            fontSize = 10.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Audius shelf: the one online catalogue the app is allowed to stream itself (official public API).
 * Tracks are playable in-app; the section is labelled so nothing is implied about other sources.
 */
@Composable
fun AudiusSection(
    state: Loadable<List<AudiusTrack>>,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onPlayTrack: (List<Track>, Track) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.MusicNote, null, tint = PersonaColors.Accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("AUDIUS — BISA DIPUTAR DI APP", color = PersonaColors.Accent, style = MaterialTheme.typography.labelSmall)
        }
        Text(
            "Katalog resmi Audius (API publik). Streaming diizinkan, jadi lagu di bawah diputar langsung oleh Music Persona.",
            color = PersonaColors.InkMuted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Cari di Audius…", color = PersonaColors.InkMuted, fontSize = 12.sp) },
                shape = RoundedCornerShape(14.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PersonaColors.Accent.copy(alpha = 0.6f),
                    unfocusedBorderColor = PersonaColors.Outline,
                    focusedTextColor = PersonaColors.Ink,
                    unfocusedTextColor = PersonaColors.Ink,
                    cursorColor = PersonaColors.Accent
                )
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(PersonaColors.Accent.copy(alpha = 0.16f))
                    .clickable { onSearch(query) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) { Text("Cari", color = PersonaColors.Accent, fontSize = 12.sp) }
        }
        Spacer(Modifier.height(10.dp))
        when (state) {
            is Loadable.Idle -> Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.PlayArrow, null, tint = PersonaColors.Accent)
            }
            is Loadable.Loading -> LoadingState("Memuat Audius…", Modifier.height(110.dp))
            is Loadable.Failed -> Column(Modifier.padding(vertical = 10.dp)) {
                Text("Audius tidak bisa dimuat: ${state.message}", color = PersonaColors.Coral, fontSize = 11.sp)
                if (state.hint != null) {
                    Text(state.hint, color = PersonaColors.Sand, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Coba lagi",
                    color = PersonaColors.Accent,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable { onSearch(query) }
                )
            }
            is Loadable.Ready<List<AudiusTrack>> -> {
                val tracks = state.value.map { it.toTrack() }
                if (tracks.isEmpty()) {
                    Text(
                        if (query.isBlank()) "Belum ada lagu trending dari Audius."
                        else "Tidak ada lagu Audius untuk \"$query\".",
                        color = PersonaColors.InkMuted,
                        fontSize = 11.sp
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PersonaColors.Accent)
                                .clickable { onPlayAll(tracks) }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.PlayArrow, null, tint = PersonaColors.Canvas, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Putar semua (${tracks.size})", color = PersonaColors.Canvas, fontSize = 11.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    tracks.take(20).forEach { track ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPlayTrack(tracks, track) }
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Artwork(track.artworkUri, Modifier.size(40.dp), cornerRadius = 9)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    color = PersonaColors.Ink,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    track.artist + if (track.durationMs > 0) " • ${track.durationLabel}" else "",
                                    color = PersonaColors.InkMuted,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onPlayNext(track) }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    "Putar berikutnya",
                                    tint = PersonaColors.InkMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(onClick = { onAddToQueue(track) }, modifier = Modifier.size(30.dp)) {
                                Text("+", color = PersonaColors.Accent, fontSize = 15.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = PersonaColors.Ink)
        }
        Text(title, color = PersonaColors.Ink, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(PersonaColors.SurfaceHigh).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, description, tint = PersonaColors.Accent) }
}
