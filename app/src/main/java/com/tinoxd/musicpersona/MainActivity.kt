package com.tinoxd.musicpersona

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import com.tinoxd.musicpersona.data.Track
import com.tinoxd.musicpersona.ui.AppViewModel
import com.tinoxd.musicpersona.ui.Loadable
import com.tinoxd.musicpersona.ui.Tab
import com.tinoxd.musicpersona.ui.components.MiniPlayer
import com.tinoxd.musicpersona.ui.screens.AddToPlaylistSheetContent
import com.tinoxd.musicpersona.ui.screens.DetailScreen
import com.tinoxd.musicpersona.ui.screens.DiscoverScreen
import com.tinoxd.musicpersona.ui.screens.FreeAudioScreen
import com.tinoxd.musicpersona.ui.screens.LibraryScreen
import com.tinoxd.musicpersona.ui.screens.LyricsSheetContent
import com.tinoxd.musicpersona.ui.screens.NowPlayingScreen
import com.tinoxd.musicpersona.ui.screens.PlaylistDetailScreen
import com.tinoxd.musicpersona.ui.screens.PlaylistsScreen
import com.tinoxd.musicpersona.ui.screens.QueueSheetContent
import com.tinoxd.musicpersona.ui.screens.SettingsScreen
import com.tinoxd.musicpersona.ui.screens.openYoutubeMusic
import com.tinoxd.musicpersona.ui.theme.MusicPersonaTheme
import com.tinoxd.musicpersona.ui.theme.PersonaColors

@UnstableApi
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MusicPersonaTheme {
                val viewModel: AppViewModel = viewModel(factory = AppViewModel.Factory)
                PersonaRoot(viewModel)
            }
        }
    }
}

private sealed interface Overlay {
    data object None : Overlay
    data object NowPlaying : Overlay
    data object Queue : Overlay
    data object Settings : Overlay
    data object Lyrics : Overlay
    data class Detail(val browseId: String) : Overlay
    data class FreeAudio(val identifier: String) : Overlay
    data class PlaylistDetail(val playlistId: String) : Overlay
    data class AddToPlaylist(val track: Track) : Overlay
}

@OptIn(ExperimentalAnimationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun PersonaRoot(viewModel: AppViewModel) {
    val context = LocalContext.current
    val state = viewModel.player.state.collectAsStateWithLifecycle()
    val library = viewModel.library.collectAsStateWithLifecycle()
    val discover = viewModel.discover.collectAsStateWithLifecycle()
    val detail = viewModel.detail.collectAsStateWithLifecycle()
    val freeAudio = viewModel.freeAudio.collectAsStateWithLifecycle()
    val lyrics = viewModel.lyrics.collectAsStateWithLifecycle()
    val tab = viewModel.tab.collectAsStateWithLifecycle()
    val snackbar = viewModel.snackbar.collectAsStateWithLifecycle()
    val playlists = viewModel.prefs.playlists.collectAsStateWithLifecycle()
    val favorites = viewModel.prefs.favorites.collectAsStateWithLifecycle()
    val fadeTransitions = viewModel.prefs.fadeTransitions.collectAsStateWithLifecycle()

    var overlay by remember { mutableStateOf<Overlay>(Overlay.None) }
    var hasPermission by remember { mutableStateOf(hasAudioPermission(context)) }
    val snackbarHost = remember { SnackbarHostState() }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) viewModel.scanLibrary(force = true)
        else viewModel.notify("Tanpa izin akses audio, pustaka lokal tidak bisa dipindai.")
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) viewModel.scanLibrary()
    }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    LaunchedEffect(snackbar.value) {
        snackbar.value?.let { message ->
            snackbarHost.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    LaunchedEffect(Unit) { viewModel.player.restoreQueue() }

    // Surface playback errors as snackbars and clear them.
    val playerError = state.value.error
    LaunchedEffect(playerError) {
        if (playerError != null) {
            snackbarHost.showSnackbar(playerError)
            viewModel.player.clearError()
        }
    }

    // Resume lyrics when the active track changes.
    val activeTrack = state.value.currentTrack
    LaunchedEffect(activeTrack?.mediaId) {
        activeTrack?.let { if (it.isPlayable) viewModel.loadLyrics(it) }
    }

    BackHandler(enabled = overlay != Overlay.None) { overlay = Overlay.None }

    val currentPlaylist = (overlay as? Overlay.PlaylistDetail)?.let { overlayState ->
        playlists.value.firstOrNull { it.id == overlayState.playlistId }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(PersonaColors.GradientTop.copy(alpha = 0.55f), PersonaColors.Canvas, PersonaColors.Canvas)
                )
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHost) },
            bottomBar = {
                Column(Modifier.navigationBarsPadding()) {
                    MiniPlayer(
                        state = state.value,
                        onExpand = { overlay = Overlay.NowPlaying },
                        onTogglePlayPause = { viewModel.player.togglePlayPause() },
                        onNext = { viewModel.player.next() }
                    )
                    NavigationBar(
                        containerColor = PersonaColors.CanvasElevated.copy(alpha = 0.96f),
                        tonalElevation = 0.dp
                    ) {
                        val items = listOf(
                            Triple(Tab.Library, "Pustaka", Icons.Default.LibraryMusic),
                            Triple(Tab.Discover, "Jelajah", Icons.Default.Explore),
                            Triple(Tab.Playlists, "Playlist", Icons.Default.PlaylistPlay)
                        )
                        items.forEach { (target, label, icon) ->
                            NavigationBarItem(
                                selected = tab.value == target,
                                onClick = { viewModel.selectTab(target) },
                                icon = { Icon(icon, label) },
                                label = { Text(label, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = PersonaColors.Canvas,
                                    selectedTextColor = PersonaColors.Accent,
                                    indicatorColor = PersonaColors.Accent,
                                    unselectedIconColor = PersonaColors.InkMuted,
                                    unselectedTextColor = PersonaColors.InkMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
            ) {
                AppHeader(
                    subtitle = when (tab.value) {
                        Tab.Library -> "Pustaka perangkat"
                        Tab.Discover -> "Katalog & penemuan"
                        Tab.Playlists -> "Koleksi pribadi"
                    },
                    onSettings = { overlay = Overlay.Settings }
                )
                Spacer(Modifier.height(10.dp))

                AnimatedContent(
                    targetState = tab.value,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 })
                            .togetherWith(fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { -it / 12 })
                    },
                    label = "tabContent"
                ) { activeTab ->
                    when (activeTab) {
                        Tab.Library -> LibraryScreen(
                            library = library.value,
                            playerState = state.value,
                            hasPermission = hasPermission,
                            onRequestPermission = { permissionLauncher.launch(audioPermission()) },
                            onScan = { viewModel.scanLibrary(force = true) },
                            onPlay = { tracks, track -> viewModel.playTrack(tracks, track) },
                            onShuffleAll = { viewModel.shufflePlay(it) },
                            onPlayNext = { viewModel.playNext(it) },
                            onAddToQueue = { viewModel.addToQueue(it) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onAddToPlaylist = { overlay = Overlay.AddToPlaylist(it) },
                            favorites = favorites.value
                        )

                        Tab.Discover -> DiscoverScreen(
                            discover = discover.value,
                            onQueryChange = { viewModel.updateQuery(it) },
                            onSearch = { query ->
                                if (query.isBlank()) viewModel.notify("Ketik kata kunci dulu.")
                                else if (!hasNetwork(context)) viewModel.notify("Tidak ada koneksi internet.")
                                else viewModel.search(query)
                            },
                            onFilterChange = { viewModel.updateFilter(it) },
                            onOpenItem = { item ->
                                when {
                                    item.browseId != null -> overlay = Overlay.Detail(item.browseId)
                                    item.videoId != null -> openYoutubeMusic(context, item.videoId)
                                    else -> viewModel.notify("Item ini tidak punya detail yang bisa dibuka.")
                                }
                            },
                            onOpenExternal = { item ->
                                if (item.browseId != null) {
                                    com.tinoxd.musicpersona.ui.screens.openYoutubeMusicBrowse(context, item.browseId)
                                } else {
                                    openYoutubeMusic(context, item.videoId)
                                }
                            },
                            onLoadFeed = { viewModel.loadFeed() },
                            onLoadFreeAudio = { viewModel.loadFreeAudio(it) },
                            onOpenFreeAudio = { overlay = Overlay.FreeAudio(it) },
                            audius = discover.value.audius,
                            audiusQuery = discover.value.audiusQuery,
                            onAudiusQueryChange = { viewModel.updateAudiusQuery(it) },
                            onAudiusSearch = { query ->
                                if (!hasNetwork(context)) {
                                    viewModel.notify("Tidak ada koneksi internet.")
                                } else {
                                    viewModel.loadAudius(query)
                                }
                            },
                            onPlayAudius = { tracks, track -> viewModel.playTrack(tracks, track) },
                            onPlayAllAudius = { tracks ->
                                if (tracks.isEmpty()) viewModel.notify("Belum ada lagu Audius untuk diputar.")
                                else viewModel.playTrack(tracks, tracks.first())
                            },
                            onAudiusPlayNext = { viewModel.playNext(it) },
                            onAudiusAddToQueue = { viewModel.addToQueue(it) },
                            onLoadAudius = {
                                if (discover.value.audius is Loadable.Idle) {
                                    if (hasNetwork(context)) viewModel.loadAudius("")
                                    else viewModel.notify("Tidak ada koneksi internet — Audius butuh jaringan.")
                                }
                            }
                        )

                        Tab.Playlists -> PlaylistsScreen(
                            playlists = playlists.value,
                            resolveTracks = { viewModel.playlistTracks(it) },
                            playerState = state.value,
                            onOpenPlaylist = { overlay = Overlay.PlaylistDetail(it.id) },
                            onCreate = { name -> viewModel.createPlaylist(name) }
                        )
                    }
                }
            }
        }

        // ------------------------------------------------------------- overlays

        AnimatedContent(
            targetState = overlay,
            transitionSpec = {
                when {
                    targetState is Overlay.NowPlaying || initialState is Overlay.NowPlaying ->
                        (slideInVertically(tween(320)) { it / 3 } + fadeIn(tween(240)))
                            .togetherWith(slideOutVertically(tween(260)) { it / 3 } + fadeOut(tween(180)))
                    else -> fadeIn(tween(200)).togetherWith(fadeOut(tween(160)))
                }
            },
            label = "overlay"
        ) { current ->
            when (current) {
                Overlay.None -> Box(Modifier.fillMaxSize())
                Overlay.NowPlaying -> Box(Modifier.fillMaxSize().background(PersonaColors.Canvas)) {
                    NowPlayingScreen(
                        state = state.value,
                        lyrics = lyrics.value.state,
                        isFavorite = activeTrack?.let { viewModel.prefs.isFavorite(it) } == true,
                        onClose = { overlay = Overlay.None },
                        onTogglePlayPause = { viewModel.player.togglePlayPause() },
                        onNext = { viewModel.player.next() },
                        onPrevious = { viewModel.player.previous() },
                        onSeek = { viewModel.player.seekTo(it) },
                        onToggleShuffle = { viewModel.player.toggleShuffle() },
                        onCycleRepeat = {
                            val mode = viewModel.player.cycleRepeat()
                            viewModel.notify(
                                when (mode) {
                                    0 -> "Mode ulang: mati"
                                    1 -> "Mode ulang: semua lagu"
                                    else -> "Mode ulang: lagu ini"
                                }
                            )
                        },
                        onToggleFavorite = { activeTrack?.let { viewModel.toggleFavorite(it) } },
                        onOpenQueue = { overlay = Overlay.Queue },
                        onAddToPlaylist = { activeTrack?.let { overlay = Overlay.AddToPlaylist(it) } },
                        onShowLyrics = { overlay = Overlay.Lyrics }
                    )
                }
                Overlay.Settings -> Box(Modifier.fillMaxSize().background(PersonaColors.Canvas).statusBarsPadding()) {
                    SettingsScreen(
                        apiBase = viewModel.prefs.apiBase.collectAsStateWithLifecycle().value,
                        effectiveApiBase = viewModel.effectiveApiBase(),
                        fadeTransitions = fadeTransitions.value,
                        playlistsCount = playlists.value.size,
                        favoritesCount = favorites.value.size,
                        libraryCount = library.value.tracks.size,
                        onBack = { overlay = Overlay.None },
                        onApiBaseSave = { viewModel.setApiBase(it) },
                        onTestBackend = { viewModel.testBackend() },
                        onToggleFade = { viewModel.prefs.setFadeTransitions(it) },
                        onRescan = { viewModel.scanLibrary(force = true); viewModel.notify("Memindai ulang pustaka…") }
                    )
                }
                is Overlay.Detail -> Box(Modifier.fillMaxSize().background(PersonaColors.Canvas).statusBarsPadding()) {
                    DetailScreen(
                        state = detail.value?.page ?: Loadable.Loading,
                        onBack = { viewModel.closeDetail(); overlay = Overlay.None },
                        onOpenTrack = { item ->
                            if (item.browseId != null) {
                                item.browseId.let { viewModel.openDetail(it); overlay = Overlay.Detail(it) }
                            } else openYoutubeMusic(context, item.videoId)
                        },
                        onOpenExternal = { item ->
                            if (item.browseId != null) {
                                com.tinoxd.musicpersona.ui.screens.openYoutubeMusicBrowse(context, item.browseId)
                            } else openYoutubeMusic(context, item.videoId)
                        },
                        onRetry = { (overlay as? Overlay.Detail)?.let { viewModel.openDetail(it.browseId) } }
                    )
                }
                is Overlay.FreeAudio -> Box(Modifier.fillMaxSize().background(PersonaColors.Canvas).statusBarsPadding()) {
                    FreeAudioScreen(
                        state = freeAudio.value?.page ?: Loadable.Loading,
                        playerTracks = state.value.queue,
                        onBack = { viewModel.closeFreeAudio(); overlay = Overlay.None },
                        onRetry = { (overlay as? Overlay.FreeAudio)?.let { viewModel.openFreeAudio(it.identifier) } },
                        onPlayTrack = { tracks, track -> viewModel.playTrack(tracks, track) },
                        onPlayAll = { tracks -> viewModel.playTrack(tracks, tracks.first()) },
                        onPlayNext = { viewModel.playNext(it) },
                        onAddToQueue = { viewModel.addToQueue(it) }
                    )
                }
                is Overlay.PlaylistDetail -> {
                    val playlist = currentPlaylist
                    if (playlist == null) {
                        Box(Modifier.fillMaxSize().background(PersonaColors.Canvas))
                    } else {
                        val tracks = viewModel.playlistTracks(playlist)
                        Box(Modifier.fillMaxSize().background(PersonaColors.Canvas).statusBarsPadding()) {
                            PlaylistDetailScreen(
                                playlist = playlist,
                                tracks = tracks,
                                playerState = state.value,
                                onBack = { overlay = Overlay.None },
                                onPlay = { list, track -> viewModel.playTrack(list, track) },
                                onPlayAll = { list -> list.firstOrNull()?.let { viewModel.playTrack(list, it) } },
                                onShuffle = { list ->
                                    viewModel.player.toggleShuffle()
                                    if (list.isNotEmpty()) viewModel.playTrack(list.shuffled(), list.shuffled().first())
                                },
                                onRemove = { track ->
                                    viewModel.prefs.removeFromPlaylist(playlist.id, track)
                                    viewModel.notify("Dihapus dari ${playlist.name}")
                                },
                                onDelete = {
                                    viewModel.deletePlaylist(playlist)
                                    overlay = Overlay.None
                                }
                            )
                        }
                    }
                }
                else -> Box(Modifier.fillMaxSize())
            }
        }

        // Modal sheets for queue / add-to-playlist / lyrics.
        if (overlay == Overlay.Queue) {
            ModalBottomSheet(
                onDismissRequest = { overlay = Overlay.NowPlaying },
                containerColor = PersonaColors.Surface,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                Box(Modifier.fillMaxWidth().background(PersonaColors.Canvas)) {
                    QueueSheetContent(
                        state = state.value,
                        onPlayAt = { viewModel.player.playAt(it) },
                        onRemoveAt = { viewModel.player.removeAt(it) },
                        onMove = { from, to -> viewModel.player.moveItem(from, to) },
                        onClose = { overlay = Overlay.NowPlaying }
                    )
                }
            }
        }

        if (overlay == Overlay.Lyrics) {
            ModalBottomSheet(
                onDismissRequest = { overlay = Overlay.NowPlaying },
                containerColor = PersonaColors.Surface,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                Box(Modifier.background(PersonaColors.Surface)) {
                    LyricsSheetContent(lyrics = lyrics.value.state, track = activeTrack)
                }
            }
        }

        val addTarget = (overlay as? Overlay.AddToPlaylist)?.track
        if (addTarget != null) {
            ModalBottomSheet(
                onDismissRequest = { overlay = Overlay.None },
                containerColor = PersonaColors.Surface,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                AddToPlaylistSheetContent(
                    track = addTarget,
                    playlists = playlists.value.map { it.id to it.name },
                    onCreateAndAdd = { name ->
                        val created = viewModel.createPlaylist(name)
                        viewModel.addToPlaylist(created, addTarget)
                        overlay = Overlay.None
                    },
                    onPick = { id ->
                        playlists.value.firstOrNull { it.id == id }?.let { viewModel.addToPlaylist(it, addTarget) }
                        overlay = Overlay.None
                    },
                    onClose = { overlay = Overlay.None }
                )
            }
        }
    }
}

@Composable
private fun AppHeader(subtitle: String, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(40.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Brush.linearGradient(listOf(PersonaColors.AccentDeep, PersonaColors.Accent.copy(alpha = 0.55f)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Equalizer, null, tint = PersonaColors.Canvas)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "MUSIC PERSONA",
                color = PersonaColors.Ink,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.5.sp,
                fontSize = 14.sp
            )
            Text(subtitle, color = PersonaColors.InkMuted, fontSize = 11.sp)
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Default.Settings, "Pengaturan", tint = PersonaColors.InkMuted)
        }
    }
}

private fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

private fun hasAudioPermission(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(context, audioPermission()) == PackageManager.PERMISSION_GRANTED

private fun hasNetwork(context: android.content.Context): Boolean {
    val manager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        ?: return true
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
