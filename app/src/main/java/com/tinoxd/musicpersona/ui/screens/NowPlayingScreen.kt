package com.tinoxd.musicpersona.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tinoxd.musicpersona.data.Prefs
import com.tinoxd.musicpersona.data.Track
import com.tinoxd.musicpersona.data.remote.Lyrics
import com.tinoxd.musicpersona.playback.PlayerUiState
import com.tinoxd.musicpersona.ui.Loadable
import com.tinoxd.musicpersona.ui.components.Artwork
import com.tinoxd.musicpersona.ui.components.LoadingState
import com.tinoxd.musicpersona.ui.theme.PersonaColors

/**
 * Full-screen now-playing surface. Artwork is echoed as a dimmed backdrop so the screen feels
 * continuous with the album art instead of a flat panel.
 */
@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    lyrics: Loadable<Lyrics>,
    isFavorite: Boolean,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShowLyrics: () -> Unit
) {
    val track = state.currentTrack ?: return
    val context = LocalContext.current
    var sliderPosition by remember(state.currentIndex) { mutableFloatStateOf(-1f) }
    val displayPosition = if (sliderPosition >= 0f) sliderPosition else state.positionMs.toFloat()
    val duration = if (state.durationMs > 0L) state.durationMs else track.durationMs

    Box(Modifier.fillMaxSize().background(PersonaColors.Canvas)) {
        // Backdrop: blurred, over-scaled artwork under a vertical scrim.
        if (track.artworkUri != null) {
            Artwork(
                model = track.artworkUri,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(48.dp)
                    .alpha(0.35f),
                cornerRadius = 0
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            PersonaColors.Canvas.copy(alpha = 0.55f),
                            PersonaColors.Canvas.copy(alpha = 0.92f),
                            PersonaColors.Canvas
                        )
                    )
                )
        )

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, "Tutup", tint = PersonaColors.InkMuted)
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "SEDANG DIPUTAR",
                        color = PersonaColors.Accent,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        if (track.isLocal) "Pustaka lokal" else "Internet Archive",
                        color = PersonaColors.InkMuted,
                        fontSize = 10.sp
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onAddToPlaylist) {
                    Icon(Icons.Default.MoreHoriz, "Opsi lain", tint = PersonaColors.InkMuted)
                }
            }

            Spacer(Modifier.height(20.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Artwork(
                    model = track.artworkUri,
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .aspectRatio(1f)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(26.dp)),
                    cornerRadius = 26
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                track.title,
                color = PersonaColors.Ink,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                listOfNotNull(track.artist.takeIf { it.isNotBlank() }, track.album.takeIf { it.isNotBlank() && it != "Unknown album" })
                    .joinToString("  •  "),
                color = PersonaColors.InkMuted,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(18.dp))
            Slider(
                value = if (duration > 0) (displayPosition / duration).coerceIn(0f, 1f) else 0f,
                onValueChange = { fraction ->
                    if (duration > 0) sliderPosition = fraction * duration
                },
                onValueChangeFinished = {
                    if (sliderPosition >= 0f) {
                        onSeek(sliderPosition.toLong())
                        sliderPosition = -1f
                    }
                },
                colors = SliderDefaults.colors(
                    thumbColor = PersonaColors.Accent,
                    activeTrackColor = PersonaColors.Accent,
                    inactiveTrackColor = PersonaColors.SurfaceHigh
                )
            )
            Row(Modifier.fillMaxWidth()) {
                Text(
                    Track.formatDuration(displayPosition.toLong()),
                    color = PersonaColors.InkMuted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    Track.formatDuration(duration),
                    color = PersonaColors.InkMuted,
                    fontSize = 11.sp
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        Icons.Default.Shuffle,
                        "Acak",
                        tint = if (state.shuffle) PersonaColors.Accent else PersonaColors.InkMuted
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Default.SkipPrevious, "Sebelumnya", tint = PersonaColors.Ink, modifier = Modifier.size(34.dp))
                }
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(PersonaColors.Accent)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isBuffering) {
                        CircularProgressIndicator(color = PersonaColors.Canvas, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                    } else {
                        Icon(
                            if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            if (state.isPlaying) "Jeda" else "Putar",
                            tint = PersonaColors.Canvas,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Default.SkipNext, "Berikutnya", tint = PersonaColors.Ink, modifier = Modifier.size(34.dp))
                }
                IconButton(onClick = onCycleRepeat) {
                    Icon(
                        if (state.repeatMode == Prefs.REPEAT_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        "Ulangi",
                        tint = if (state.repeatMode == Prefs.REPEAT_OFF) PersonaColors.InkMuted else PersonaColors.Accent
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        "Favorit",
                        tint = if (isFavorite) PersonaColors.Coral else PersonaColors.InkMuted
                    )
                }
                IconButton(onClick = onShowLyrics) {
                    Icon(Icons.Default.Lyrics, "Lirik", tint = PersonaColors.InkMuted)
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(Icons.Default.PlaylistPlay, "Antrean", tint = PersonaColors.InkMuted)
                }
                if (track.videoId != null) {
                    IconButton(onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/watch?v=${track.videoId}"))
                        runCatching { context.startActivity(intent) }
                    }) {
                        Icon(Icons.Default.OpenInNew, "Buka di YouTube Music", tint = PersonaColors.InkMuted)
                    }
                }
            }

            LyricsPreview(lyrics, track)
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun LyricsPreview(lyrics: Loadable<Lyrics>, track: Track) {
    var expanded by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (expanded) 1f else 0.9f, tween(200), label = "lyricsAlpha")
    Spacer(Modifier.height(8.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(PersonaColors.Surface.copy(alpha = 0.85f))
            .border(1.dp, PersonaColors.Outline, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("LIRIK", color = PersonaColors.Accent, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            Text(
                if (expanded) "Ringkas" else "Selengkapnya",
                color = PersonaColors.InkMuted,
                fontSize = 11.sp,
                modifier = Modifier.clickable { expanded = !expanded }
            )
        }
        Spacer(Modifier.height(10.dp))
        when (lyrics) {
            is Loadable.Idle, is Loadable.Loading -> Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PersonaColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            }
            is Loadable.Failed -> Text(
                "Lirik tidak tersedia.\n${lyrics.message}",
                color = PersonaColors.InkMuted,
                style = MaterialTheme.typography.bodySmall
            )
            is Loadable.Ready<Lyrics> -> {
                val data = lyrics.value
                when {
                    data.instrumental -> Text("Instrumental — tanpa lirik.", color = PersonaColors.InkMuted, style = MaterialTheme.typography.bodySmall)
                    !data.available || data.plainLyrics.isNullOrBlank() -> Text(
                        "Lirik untuk \"${track.title}\" belum tersedia di basis data komunitas.",
                        color = PersonaColors.InkMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                    else -> Text(
                        data.plainLyrics,
                        color = PersonaColors.Sand.copy(alpha = alpha),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = if (expanded) 200 else 8,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Sumber: ${data.provider ?: "LRCLIB"} • lrclib.net",
                    color = PersonaColors.InkMuted.copy(alpha = 0.7f),
                    fontSize = 10.sp
                )
            }
        }
    }
}

/** Full lyrics sheet content (used from the mini player overflow). */
@Composable
fun LyricsSheetContent(lyrics: Loadable<Lyrics>, track: Track?) {
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        Text("Lirik", color = PersonaColors.Ink, style = MaterialTheme.typography.titleLarge)
        if (track != null) {
            Text(
                "${track.title} — ${track.artist}",
                color = PersonaColors.InkMuted,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.height(16.dp))
        when (lyrics) {
            is Loadable.Idle, is Loadable.Loading -> LoadingState("Mencari lirik…", Modifier.height(160.dp))
            is Loadable.Failed -> Text(lyrics.message, color = PersonaColors.Coral, style = MaterialTheme.typography.bodySmall)
            is Loadable.Ready<Lyrics> -> {
                val data = lyrics.value
                val text = when {
                    data.instrumental -> "Instrumental — tanpa lirik."
                    data.plainLyrics.isNullOrBlank() -> "Lirik belum tersedia di basis data komunitas."
                    else -> data.plainLyrics
                }
                Text(text, color = PersonaColors.Sand, fontSize = 14.sp, textAlign = TextAlign.Start)
                if (data.available) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Sumber: ${data.provider ?: "LRCLIB"} • lrclib.net",
                        color = PersonaColors.InkMuted,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}
