package com.tinoxd.musicpersona

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONObject
import org.json.JSONArray

private val Navy = Color(0xFF071321)
private val SurfaceBlue = Color(0xFF102238)
private val Sky = Color(0xFF65B7FF)
private val Muted = Color(0xFF91A6BA)

data class Song(val id: Long, val title: String, val artist: String, val uri: Uri)
data class OnlineSong(val title: String, val artist: String, val videoId: String)
private suspend fun searchOnline(apiBase: String, query: String): List<OnlineSong> = withContext(Dispatchers.IO) {
    val base = apiBase.trim().trimEnd('/')
    require(base.startsWith("https://")) { "Masukkan URL backend HTTPS Vercel." }
    val encoded = URLEncoder.encode(query, "UTF-8")
    val connection = URL(base + "/api?action=search&filter=songs&q=" + encoded).openConnection() as HttpURLConnection
    connection.connectTimeout = 20000
    connection.readTimeout = 30000
    try {
        val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        if (root.optInt("status") != 200) throw IllegalStateException(root.optString("error", "Pencarian gagal"))
        val array = root.optJSONArray("data") ?: JSONArray()
        buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val artist = item.optJSONArray("artists")?.optJSONObject(0)?.optString("name").orEmpty().ifBlank { "Unknown artist" }
                val id = item.optString("videoId")
                if (id.isNotBlank() && id != "null") add(OnlineSong(item.optString("title", "Unknown title"), artist, id))
            }
        }
    } finally { connection.disconnect() }
}

class MainActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Navy, surface = SurfaceBlue, primary = Sky,
                onBackground = Color.White, onSurface = Color.White
            )) {
                PersonaScreen(
                    loadSongs = { readSongs() },
                    playSong = { song ->
                        player.setMediaItem(MediaItem.fromUri(song.uri))
                        player.prepare()
                        player.play()
                    },
                    togglePlayback = {
                        if (player.isPlaying) player.pause() else player.play()
                    }
                )
            }
        }
    }

    private suspend fun readSongs(): List<Song> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST
        )
        val found = mutableListOf<Song>()
        contentResolver.query(
            collection, columns,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                found += Song(
                    id,
                    cursor.getString(titleIndex) ?: "Unknown title",
                    cursor.getString(artistIndex) ?: "Unknown artist",
                    ContentUris.withAppendedId(collection, id)
                )
            }
        }
        found
    }

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}

@Composable
private fun PersonaScreen(
    loadSongs: suspend () -> List<Song>,
    playSong: (Song) -> Unit,
    togglePlayback: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var songs by remember { mutableStateOf(emptyList<Song>()) }
    var selected by remember { mutableStateOf<Song?>(null) }
    var query by remember { mutableStateOf("") }
    var apiBase by remember { mutableStateOf("") }
    var onlineSongs by remember { mutableStateOf(emptyList<OnlineSong>()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var hasPermission by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val audioPermission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        hasPermission = ContextCompat.checkSelfPermission(
            context,
            audioPermission
        ) == PackageManager.PERMISSION_GRANTED
    }
    LaunchedEffect(hasPermission) {
        if (hasPermission) songs = loadSongs()
    }

    Column(Modifier.fillMaxSize().background(Navy).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).background(Sky.copy(alpha = .16f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.GraphicEq, null, tint = Sky) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("MUSIC PERSONA", color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 2.sp, fontSize = 17.sp)
                Text("Your sound, your space.", color = Muted, fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            Icon(Icons.Default.Equalizer, null, tint = Sky)
        }

        Spacer(Modifier.height(30.dp))
        Text(if (tab == 0) "Your library." else "Discover music.", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(if (tab == 0) "All the tracks on this device." else "Explore the online catalogue.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))

        Row(Modifier.fillMaxWidth().background(SurfaceBlue, RoundedCornerShape(16.dp)).padding(5.dp)) {
            listOf("Library", "Discover").forEachIndexed { index, label ->
                Box(
                    Modifier.weight(1f)
                        .background(if (tab == index) Sky.copy(alpha = .18f) else Color.Transparent, RoundedCornerShape(12.dp))
                        .clickable { tab = index }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (tab == index) Sky else Muted, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        if (tab == 0) {
            if (!hasPermission) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.LibraryMusic, null, tint = Sky, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Bring your music in", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Allow access to scan audio files on your phone.", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { permissionLauncher.launch(audioPermission) }) { Text("Scan device") }
                    }
                }
            } else if (songs.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No local music found yet.", color = Muted)
                }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(songs, key = { it.id }) { song ->
                        Row(
                            Modifier.fillMaxWidth().background(SurfaceBlue, RoundedCornerShape(14.dp))
                                .clickable {
                                    selected = song
                                    playSong(song)
                                    isPlaying = true
                                }.padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(42.dp).background(Color(0xFF1C3853), RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.MusicNote, null, tint = Sky)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(song.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artist, color = Muted, fontSize = 12.sp, maxLines = 1)
                            }
                            Icon(Icons.Default.PlayArrow, null, tint = Sky)
                        }
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search songs, artists, albums…", color = Muted) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Sky, unfocusedBorderColor = SurfaceBlue,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White
                )
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = apiBase, onValueChange = { apiBase = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("https://nama-project.vercel.app", color = Muted) }, label = { Text("Backend URL Vercel") }, singleLine = true)
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                if (query.isNotBlank()) scope.launch {
                    searching = true
                    searchError = null
                    try { onlineSongs = searchOnline(apiBase, query) }
                    catch (e: Exception) { searchError = e.message ?: "Gagal menghubungi backend" }
                    finally { searching = false }
                }
            }, enabled = query.isNotBlank() && !searching, modifier = Modifier.fillMaxWidth()) {
                Text(if (searching) "Searching…" else "Search YouTube Music")
            }
            searchError?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp) }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(onlineSongs, key = { it.videoId }) { item ->
                    Row(Modifier.fillMaxWidth().background(SurfaceBlue, RoundedCornerShape(14.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MusicNote, null, tint = Sky)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.artist, color = Muted, fontSize = 12.sp, maxLines = 1)
                        }
                        IconButton(onClick = {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/watch?v=" + item.videoId)))
                        }) { Icon(Icons.Default.OpenInNew, null, tint = Sky) }
                    }
                }
            }

        }

        if (selected != null) {
            Row(
                Modifier.fillMaxWidth().background(SurfaceBlue, RoundedCornerShape(16.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Album, null, tint = Sky, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(selected!!.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(selected!!.artist, color = Muted, fontSize = 11.sp)
                }
                IconButton(onClick = { togglePlayback(); isPlaying = !isPlaying }) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Sky)
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        NavigationBar(containerColor = Navy, contentColor = Sky) {
            NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.LibraryMusic, null) }, label = { Text("Library") })
            NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.Explore, null) }, label = { Text("Discover") })
        }
    }
}
