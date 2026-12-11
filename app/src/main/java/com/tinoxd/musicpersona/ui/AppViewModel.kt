package com.tinoxd.musicpersona.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.util.UnstableApi
import com.tinoxd.musicpersona.MusicPersonaApp
import com.tinoxd.musicpersona.data.LocalAlbum
import com.tinoxd.musicpersona.data.LocalArtist
import com.tinoxd.musicpersona.data.Playlist
import com.tinoxd.musicpersona.data.Prefs
import com.tinoxd.musicpersona.data.Track
import com.tinoxd.musicpersona.data.remote.ApiResult
import com.tinoxd.musicpersona.data.remote.CatalogueItem
import com.tinoxd.musicpersona.data.remote.CatalogueShelf
import com.tinoxd.musicpersona.data.remote.DetailPage
import com.tinoxd.musicpersona.data.remote.FreeAudioPage
import com.tinoxd.musicpersona.data.remote.Lyrics
import com.tinoxd.musicpersona.data.remote.SearchResults
import com.tinoxd.musicpersona.playback.PlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Generic async screen state so loading / empty / error are always explicit. */
sealed interface Loadable<out T> {
    data object Idle : Loadable<Nothing>
    data object Loading : Loadable<Nothing>
    data class Ready<out T>(val value: T) : Loadable<T>
    data class Failed(val message: String, val hint: String? = null) : Loadable<Nothing>
}

enum class Tab { Library, Discover, Playlists }

data class LibraryState(
    val tracks: List<Track> = emptyList(),
    val albums: List<LocalAlbum> = emptyList(),
    val artists: List<LocalArtist> = emptyList(),
    val loading: Boolean = false,
    val scanned: Boolean = false,
    val error: String? = null
)

data class DiscoverState(
    val query: String = "",
    val filter: String = "songs",
    val search: Loadable<SearchResults> = Loadable.Idle,
    val feed: Loadable<List<CatalogueShelf>> = Loadable.Idle,
    val freeAudio: Loadable<List<CatalogueItem>> = Loadable.Idle,
    val audius: Loadable<List<com.tinoxd.musicpersona.data.remote.AudiusTrack>> = Loadable.Idle,
    val audiusQuery: String = "",
    val recentQueries: List<String> = emptyList()
)

data class DetailState(
    val browseId: String,
    val page: Loadable<DetailPage> = Loadable.Loading
)

data class FreeAudioState(
    val identifier: String,
    val page: Loadable<FreeAudioPage> = Loadable.Loading
)

data class LyricsState(
    val trackKey: String? = null,
    val state: Loadable<Lyrics> = Loadable.Idle
)

@UnstableApi
class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MusicPersonaApp
    val prefs: Prefs = app.prefs
    val player: PlayerController = app.player

    private val _library = MutableStateFlow(LibraryState())
    val library: StateFlow<LibraryState> = _library.asStateFlow()

    private val _discover = MutableStateFlow(DiscoverState())
    val discover: StateFlow<DiscoverState> = _discover.asStateFlow()

    private val _detail = MutableStateFlow<DetailState?>(null)
    val detail: StateFlow<DetailState?> = _detail.asStateFlow()

    private val _freeAudio = MutableStateFlow<FreeAudioState?>(null)
    val freeAudio: StateFlow<FreeAudioState?> = _freeAudio.asStateFlow()

    private val _lyrics = MutableStateFlow(LyricsState())
    val lyrics: StateFlow<LyricsState> = _lyrics.asStateFlow()

    private val _tab = MutableStateFlow(Tab.entries.getOrElse(prefs.lastTab.value) { Tab.Library })
    val tab: StateFlow<Tab> = _tab.asStateFlow()

    private val _snackbar = MutableStateFlow<String?>(null)
    val snackbar: StateFlow<String?> = _snackbar.asStateFlow()

    private var libraryScanJob: kotlinx.coroutines.Job? = null
    private var searchJob: kotlinx.coroutines.Job? = null
    private val recentQueries = ArrayDeque<String>()

    init {
        restoreRecentQueries()
    }

    // ------------------------------------------------------------------ tabs

    fun selectTab(tab: Tab) {
        _tab.value = tab
        prefs.setLastTab(tab.ordinal)
        if (tab == Tab.Discover && _discover.value.feed is Loadable.Idle) loadFeed()
    }

    // --------------------------------------------------------------- library

    fun scanLibrary(force: Boolean = false) {
        if (libraryScanJob?.isActive == true) return
        if (!force && _library.value.scanned && _library.value.tracks.isNotEmpty()) return
        _library.update { it.copy(loading = true, error = null) }
        libraryScanJob = viewModelScope.launch {
            runCatching { app.library.loadTracks() }
                .onSuccess { tracks ->
                    _library.update {
                        it.copy(
                            tracks = tracks,
                            albums = app.library.groupAlbums(tracks),
                            artists = app.library.groupArtists(tracks),
                            loading = false,
                            scanned = true,
                            error = null
                        )
                    }
                }
                .onFailure { error ->
                    _library.update {
                        it.copy(
                            loading = false,
                            scanned = true,
                            error = error.message ?: "Gagal memindai pustaka musik."
                        )
                    }
                }
        }
    }

    fun filteredTracks(query: String): List<Track> {
        val tracks = _library.value.tracks
        if (query.isBlank()) return tracks
        val needle = query.trim().lowercase()
        return tracks.filter {
            it.title.lowercase().contains(needle) ||
                it.artist.lowercase().contains(needle) ||
                it.album.lowercase().contains(needle)
        }
    }

    fun albumTracks(album: LocalAlbum): List<Track> =
        _library.value.tracks.filter { it.album == album.name && it.artist == album.artist }

    fun artistTracks(artist: LocalArtist): List<Track> =
        _library.value.tracks.filter { it.artist == artist.name }

    // -------------------------------------------------------------- playback

    fun playTrack(tracks: List<Track>, track: Track) {
        val index = tracks.indexOfFirst { it.mediaId == track.mediaId }.coerceAtLeast(0)
        player.playQueue(tracks, index)
    }

    fun shufflePlay(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        if (!player.state.value.shuffle) player.toggleShuffle()
        player.playQueue(shuffled, 0)
    }

    fun playNext(track: Track) {
        player.playNext(track)
        notify("Akan diputar berikutnya: ${track.title}")
    }

    fun addToQueue(track: Track) {
        player.addToQueue(track)
        notify("Ditambahkan ke antrean: ${track.title}")
    }

    // -------------------------------------------------------------- discover

    fun updateQuery(query: String) = _discover.update { it.copy(query = query) }

    fun updateFilter(filter: String) {
        _discover.update { it.copy(filter = filter) }
        val current = _discover.value.query
        if (current.isNotBlank()) search(current, filter)
    }

    fun search(query: String, filter: String? = null) {
        val clean = query.trim()
        if (clean.isBlank()) {
            _discover.update { it.copy(search = Loadable.Idle) }
            return
        }
        val activeFilter = filter ?: _discover.value.filter
        searchJob?.cancel()
        _discover.update { it.copy(query = clean, filter = activeFilter, search = Loadable.Loading) }
        searchJob = viewModelScope.launch {
            when (val result = app.api.search(clean, activeFilter)) {
                is ApiResult.Success -> {
                    _discover.update { it.copy(search = Loadable.Ready(result.value)) }
                    pushRecentQuery(clean)
                }
                is ApiResult.Failure -> _discover.update {
                    it.copy(search = Loadable.Failed(result.message, result.hint))
                }
            }
        }
    }

    fun loadFeed() {
        _discover.update { it.copy(feed = Loadable.Loading) }
        viewModelScope.launch {
            when (val result = app.api.feed("home")) {
                is ApiResult.Success -> _discover.update { it.copy(feed = Loadable.Ready(result.value)) }
                is ApiResult.Failure -> _discover.update { it.copy(feed = Loadable.Failed(result.message, result.hint)) }
            }
        }
    }

    fun updateAudiusQuery(query: String) = _discover.update { it.copy(audiusQuery = query) }

    /** Audius is the one online catalogue the app may stream itself (official public API). */
    fun loadAudius(query: String = "") {
        val clean = query.trim()
        _discover.update { it.copy(audius = Loadable.Loading, audiusQuery = clean) }
        viewModelScope.launch {
            val result = if (clean.isBlank()) app.api.audiusTrending() else app.api.audiusSearch(clean)
            _discover.update {
                it.copy(
                    audius = when (result) {
                        is ApiResult.Success -> Loadable.Ready(result.value)
                        is ApiResult.Failure -> Loadable.Failed(result.message, result.hint)
                    }
                )
            }
        }
    }

    fun loadFreeAudio(query: String) {
        val clean = query.trim().ifBlank { "creative commons music" }
        _discover.update { it.copy(freeAudio = Loadable.Loading) }
        viewModelScope.launch {
            when (val result = app.api.freeAudioSearch(clean)) {
                is ApiResult.Success -> _discover.update { it.copy(freeAudio = Loadable.Ready(result.value)) }
                is ApiResult.Failure -> _discover.update { it.copy(freeAudio = Loadable.Failed(result.message, result.hint)) }
            }
        }
    }

    fun openDetail(browseId: String) {
        _detail.value = DetailState(browseId)
        viewModelScope.launch {
            val result = app.api.detail(browseId)
            _detail.update {
                when (result) {
                    is ApiResult.Success -> DetailState(browseId, Loadable.Ready(result.value))
                    is ApiResult.Failure -> DetailState(browseId, Loadable.Failed(result.message, result.hint))
                }
            }
        }
    }

    fun closeDetail() { _detail.value = null }

    fun openFreeAudio(identifier: String) {
        _freeAudio.value = FreeAudioState(identifier)
        viewModelScope.launch {
            val result = app.api.freeAudioItem(identifier)
            _freeAudio.update {
                when (result) {
                    is ApiResult.Success -> FreeAudioState(identifier, Loadable.Ready(result.value))
                    is ApiResult.Failure -> FreeAudioState(identifier, Loadable.Failed(result.message, result.hint))
                }
            }
        }
    }

    fun closeFreeAudio() { _freeAudio.value = null }

    // ----------------------------------------------------------------- lyrics

    fun loadLyrics(track: Track) {
        val key = Prefs.trackKey(track)
        if (_lyrics.value.trackKey == key && _lyrics.value.state is Loadable.Ready) return
        _lyrics.value = LyricsState(key, Loadable.Loading)
        viewModelScope.launch {
            val duration = (track.durationMs / 1000).toInt().takeIf { it > 0 }
            val result = app.api.lyrics(track.title, track.artist.takeIf { it != "Unknown artist" }, duration)
            _lyrics.value = LyricsState(key, when (result) {
                is ApiResult.Success -> Loadable.Ready(result.value)
                is ApiResult.Failure -> Loadable.Failed(result.message, result.hint)
            })
        }
    }

    // -------------------------------------------------------------- playlists

    fun playlists(): List<Playlist> = prefs.playlists.value

    fun playlistTracks(playlist: Playlist): List<Track> =
        playlist.trackKeys.mapNotNull { prefs.trackFor(it) }

    fun createPlaylist(name: String): Playlist {
        val created = prefs.createPlaylist(name)
        notify("Playlist \"${created.name}\" dibuat")
        return created
    }

    fun deletePlaylist(playlist: Playlist) {
        prefs.deletePlaylist(playlist.id)
        notify("Playlist dihapus")
    }

    fun addToPlaylist(playlist: Playlist, track: Track) {
        prefs.addToPlaylist(playlist.id, track)
        notify("Ditambahkan ke ${playlist.name}")
    }

    fun toggleFavorite(track: Track) {
        prefs.toggleFavorite(track)
        val isFav = prefs.isFavorite(track)
        notify(if (isFav) "Disimpan ke Favorit" else "Dihapus dari Favorit")
    }

    // --------------------------------------------------------------- settings

    fun setApiBase(value: String) {
        prefs.setApiBase(value)
        _discover.update { it.copy(search = Loadable.Idle, feed = Loadable.Idle, freeAudio = Loadable.Idle) }
        notify(if (prefs.apiBase.value.isBlank()) "Memakai backend bawaan" else "Backend diperbarui")
    }

    fun effectiveApiBase(): String = prefs.apiBase.value.ifBlank { com.tinoxd.musicpersona.BuildConfig.DEFAULT_API_BASE }

    suspend fun testBackend(): Pair<Boolean, String> = when (val result = app.api.health()) {
        is ApiResult.Success -> true to "Backend terhubung — OK"
        is ApiResult.Failure -> false to result.message
    }

    // ------------------------------------------------------------------- misc

    fun notify(message: String) { _snackbar.value = message }

    fun consumeSnackbar() { _snackbar.value = null }

    private fun pushRecentQuery(query: String) {
        recentQueries.remove(query)
        recentQueries.addFirst(query)
        while (recentQueries.size > 8) recentQueries.removeLast()
        _discover.update { it.copy(recentQueries = recentQueries.toList()) }
    }

    private fun restoreRecentQueries() {
        // Recent searches are intentionally session-scoped only; nothing is persisted.
        _discover.update { it.copy(recentQueries = emptyList()) }
    }

    override fun onCleared() {
        super.onCleared()
        searchJob?.cancel()
        libraryScanJob?.cancel()
        // The player itself is owned by the Application; do not release it here.
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { AppViewModel(this[androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application) }
        }
    }
}
