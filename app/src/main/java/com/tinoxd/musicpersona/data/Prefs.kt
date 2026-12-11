package com.tinoxd.musicpersona.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single source of truth for user settings and saved playlists. Backed by SharedPreferences and
 * exposed as StateFlows so Compose recomposes without polling.
 */
class Prefs(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("music_persona_prefs", Context.MODE_PRIVATE)

    private val _apiBase = MutableStateFlow(normalizeBase(prefs.getString(KEY_API_BASE, null)))
    val apiBase: StateFlow<String> = _apiBase.asStateFlow()

    private val _lastTab = MutableStateFlow(prefs.getInt(KEY_LAST_TAB, 0))
    val lastTab: StateFlow<Int> = _lastTab.asStateFlow()

    private val _shuffle = MutableStateFlow(prefs.getBoolean(KEY_SHUFFLE, false))
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()

    private val _repeatMode = MutableStateFlow(prefs.getInt(KEY_REPEAT, REPEAT_ALL))
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _fadeTransitions = MutableStateFlow(prefs.getBoolean(KEY_FADE, true))
    val fadeTransitions: StateFlow<Boolean> = _fadeTransitions.asStateFlow()

    private val _playlists = MutableStateFlow(loadPlaylists(prefs.getString(KEY_PLAYLISTS, null)))
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _favorites = MutableStateFlow(loadFavorites(prefs.getString(KEY_FAVORITES, null)))
    val favorites: StateFlow<List<Track>> = _favorites.asStateFlow()

    fun setApiBase(value: String) {
        val normalized = normalizeBase(value)
        _apiBase.value = normalized
        prefs.edit { putString(KEY_API_BASE, normalized) }
    }

    fun setLastTab(index: Int) {
        _lastTab.value = index
        prefs.edit { putInt(KEY_LAST_TAB, index) }
    }

    fun setShuffle(enabled: Boolean) {
        _shuffle.value = enabled
        prefs.edit { putBoolean(KEY_SHUFFLE, enabled) }
    }

    fun setRepeatMode(mode: Int) {
        _repeatMode.value = mode
        prefs.edit { putInt(KEY_REPEAT, mode) }
    }

    fun setFadeTransitions(enabled: Boolean) {
        _fadeTransitions.value = enabled
        prefs.edit { putBoolean(KEY_FADE, enabled) }
    }

    /** Serialised playback queue, restored on the next launch. */
    fun saveQueue(tracks: List<Track>, index: Int, positionMs: Long) {
        val array = JSONArray()
        tracks.take(500).forEach { array.put(trackToJson(it)) }
        prefs.edit {
            putString(KEY_QUEUE, array.toString())
            putInt(KEY_QUEUE_INDEX, index)
            putLong(KEY_QUEUE_POSITION, positionMs)
        }
    }

    fun loadQueue(): Triple<List<Track>, Int, Long> {
        val tracks = runCatching {
            val array = JSONArray(prefs.getString(KEY_QUEUE, "[]"))
            (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(::trackFromJson) }
        }.getOrElse { emptyList() }
        return Triple(
            tracks,
            prefs.getInt(KEY_QUEUE_INDEX, 0),
            prefs.getLong(KEY_QUEUE_POSITION, 0L)
        )
    }

    // ---------------------------------------------------------------- playlists

    fun createPlaylist(name: String): Playlist {
        val playlist = Playlist(
            id = "pl_" + System.currentTimeMillis().toString(36),
            name = name.trim().ifBlank { "New playlist" },
            trackKeys = emptyList()
        )
        savePlaylists(_playlists.value + playlist)
        return playlist
    }

    fun renamePlaylist(id: String, name: String) {
        savePlaylists(
            _playlists.value.map { if (it.id == id) it.copy(name = name.trim().ifBlank { it.name }) else it }
        )
    }

    fun deletePlaylist(id: String) {
        savePlaylists(_playlists.value.filterNot { it.id == id })
    }

    fun addToPlaylist(playlistId: String, track: Track) {
        val key = trackKey(track)
        savePlaylists(
            _playlists.value.map { playlist ->
                if (playlist.id != playlistId) playlist
                else if (playlist.trackKeys.contains(key)) playlist
                else playlist.copy(trackKeys = playlist.trackKeys + key)
            }
        )
        saveTrack(track)
    }

    fun removeFromPlaylist(playlistId: String, track: Track) {
        val key = trackKey(track)
        savePlaylists(
            _playlists.value.map { playlist ->
                if (playlist.id == playlistId) playlist.copy(trackKeys = playlist.trackKeys - key) else playlist
            }
        )
    }

    fun moveInPlaylist(playlistId: String, from: Int, to: Int) {
        savePlaylists(
            _playlists.value.map { playlist ->
                if (playlist.id != playlistId) playlist
                else {
                    val keys = playlist.trackKeys.toMutableList()
                    if (from !in keys.indices || to !in keys.indices) playlist
                    else {
                        keys.add(to, keys.removeAt(from))
                        playlist.copy(trackKeys = keys)
                    }
                }
            }
        )
    }

    // ---------------------------------------------------------------- favorites

    fun toggleFavorite(track: Track) {
        val key = trackKey(track)
        val current = _favorites.value
        val next = if (current.any { trackKey(it) == key }) {
            current.filterNot { trackKey(it) == key }
        } else {
            current + track
        }
        _favorites.value = next
        prefs.edit { putString(KEY_FAVORITES, tracksToJson(next)) }
    }

    fun isFavorite(track: Track): Boolean = _favorites.value.any { trackKey(it) == trackKey(track) }

    /** Look up a track previously persisted for a playlist key. */
    fun trackFor(key: String): Track? {
        val raw = prefs.getString(KEY_TRACKS, null) ?: return null
        return runCatching {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val json = array.optJSONObject(i) ?: continue
                if (json.optString("mediaId") == key || json.optString("uri") == key) return trackFromJson(json)
            }
            null
        }.getOrNull()
    }

    private fun saveTrack(track: Track) {
        val existing = runCatching { JSONArray(prefs.getString(KEY_TRACKS, "[]")) }.getOrElse { JSONArray() }
        val updated = JSONArray()
        var replaced = false
        for (i in 0 until existing.length()) {
            val json = existing.optJSONObject(i) ?: continue
            if (json.optString("mediaId") == track.mediaId) {
                updated.put(trackToJson(track))
                replaced = true
            } else {
                updated.put(json)
            }
        }
        if (!replaced) updated.put(trackToJson(track))
        prefs.edit { putString(KEY_TRACKS, updated.toString()) }
    }

    private fun savePlaylists(playlists: List<Playlist>) {
        _playlists.value = playlists
        prefs.edit { putString(KEY_PLAYLISTS, playlistsToJson(playlists)) }
    }

    // ------------------------------------------------------------------ codecs

    private fun loadPlaylists(raw: String?): List<Playlist> = runCatching {
        val array = JSONArray(raw ?: "[]")
        (0 until array.length()).mapNotNull { index ->
            val json = array.optJSONObject(index) ?: return@mapNotNull null
            val keys = json.optJSONArray("trackKeys") ?: JSONArray()
            Playlist(
                id = json.optString("id"),
                name = json.optString("name"),
                trackKeys = (0 until keys.length()).map { keys.optString(it) },
                createdAt = json.optLong("createdAt")
            )
        }
    }.getOrElse { emptyList() }

    private fun playlistsToJson(playlists: List<Playlist>): String {
        val array = JSONArray()
        playlists.forEach { playlist ->
            array.put(
                JSONObject().apply {
                    put("id", playlist.id)
                    put("name", playlist.name)
                    put("createdAt", playlist.createdAt)
                    put("trackKeys", JSONArray(playlist.trackKeys))
                }
            )
        }
        return array.toString()
    }

    private fun loadFavorites(raw: String?): List<Track> = runCatching {
        val array = JSONArray(raw ?: "[]")
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let(::trackFromJson)
        }
    }.getOrElse { emptyList() }

    private fun tracksToJson(tracks: List<Track>): String {
        val array = JSONArray()
        tracks.forEach { array.put(trackToJson(it)) }
        return array.toString()
    }

    companion object {
        const val REPEAT_OFF = 0
        const val REPEAT_ALL = 1
        const val REPEAT_ONE = 2

        private const val KEY_API_BASE = "api_base"
        private const val KEY_LAST_TAB = "last_tab"
        private const val KEY_SHUFFLE = "shuffle"
        private const val KEY_REPEAT = "repeat_mode"
        private const val KEY_FADE = "fade_transitions"
        private const val KEY_QUEUE = "queue_tracks"
        private const val KEY_QUEUE_INDEX = "queue_index"
        private const val KEY_QUEUE_POSITION = "queue_position"
        private const val KEY_PLAYLISTS = "playlists"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_TRACKS = "tracks"

        fun normalizeBase(raw: String?): String {
            val value = raw?.trim().orEmpty()
            if (value.isEmpty()) return ""
            val withScheme = if (value.startsWith("http", ignoreCase = true)) value else "https://$value"
            return withScheme.trimEnd('/')
        }

        fun trackKey(track: Track): String = track.mediaId.ifBlank { track.uri }

        fun trackToJson(track: Track): JSONObject = JSONObject().apply {
            put("mediaId", track.mediaId)
            put("title", track.title)
            put("artist", track.artist)
            put("album", track.album)
            put("durationMs", track.durationMs)
            put("uri", track.uri)
            put("artworkUri", track.artworkUri ?: "")
            put("albumId", track.albumId ?: -1L)
            put("isLocal", track.isLocal)
            put("videoId", track.videoId ?: "")
            put("source", track.source.name)
        }

        fun trackFromJson(json: JSONObject): Track = Track(
            mediaId = json.optString("mediaId"),
            title = json.optString("title"),
            artist = json.optString("artist"),
            album = json.optString("album"),
            durationMs = json.optLong("durationMs"),
            uri = json.optString("uri"),
            artworkUri = json.optString("artworkUri").takeIf { it.isNotBlank() },
            albumId = json.optLong("albumId", -1L).takeIf { it >= 0 },
            isLocal = json.optBoolean("isLocal", true),
            videoId = json.optString("videoId").takeIf { it.isNotBlank() },
            source = runCatching { Track.Source.valueOf(json.optString("source", "LOCAL")) }
                .getOrDefault(Track.Source.LOCAL)
        )
    }
}
