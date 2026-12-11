package com.tinoxd.musicpersona.data.remote

import com.tinoxd.musicpersona.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Result wrappers so the UI can render precise loading / empty / error states. */
sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>
    data class Failure(val message: String, val hint: String? = null, val status: Int? = null) : ApiResult<Nothing>
}

data class CatalogueItem(
    val type: String,
    val title: String,
    val subtitle: String,
    val videoId: String?,
    val browseId: String?,
    val thumbnail: String?,
    val duration: String?,
    val durationSeconds: Int?
) {
    val isPlayableInApp: Boolean get() = false // YouTube catalogue items open in the official app.
}

data class CatalogueShelf(val title: String, val items: List<CatalogueItem>)

data class SearchResults(
    val query: String,
    val topResult: CatalogueItem?,
    val shelves: List<CatalogueShelf>,
    val songs: List<CatalogueItem>,
    val albums: List<CatalogueItem>,
    val artists: List<CatalogueItem>,
    val playlists: List<CatalogueItem>,
    val videos: List<CatalogueItem>
) {
    val isEmpty: Boolean
        get() = topResult == null && shelves.isEmpty() && songs.isEmpty() && albums.isEmpty() &&
            artists.isEmpty() && playlists.isEmpty() && videos.isEmpty()
}

data class DetailPage(
    val browseId: String,
    val type: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val thumbnail: String?,
    val year: Int?,
    val trackCount: Int?,
    val tracks: List<CatalogueItem>,
    val shelves: List<CatalogueShelf>
)

data class TrackInfo(
    val videoId: String,
    val title: String?,
    val artist: String?,
    val duration: String?,
    val durationSeconds: Int?,
    val thumbnail: String?,
    val playabilityStatus: String?,
    val playabilityReason: String?,
    val related: List<CatalogueItem>
)

data class Lyrics(
    val available: Boolean,
    val title: String,
    val artist: String?,
    val plainLyrics: String?,
    val syncedLyrics: String?,
    val instrumental: Boolean,
    val provider: String?
)

data class FreeAudioTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    val streamUrl: String,
    val thumbnail: String?
) {
    fun toTrack(): Track = Track(
        mediaId = "archive:$id",
        title = title,
        artist = artist,
        album = album ?: "Internet Archive",
        durationMs = durationMs,
        uri = streamUrl,
        artworkUri = thumbnail,
        isLocal = false,
        source = Track.Source.ARCHIVE
    )
}

/** One streamable Audius track (official public API, playback allowed). */
data class AudiusTrack(
    val id: String,
    val title: String,
    val artist: String,
    val genre: String?,
    val durationMs: Long,
    val artwork: String?,
    val streamUrl: String,
    val permalink: String?
) {
    fun toTrack(): Track = Track(
        mediaId = "audius:$id",
        title = title,
        artist = artist,
        album = genre ?: "Audius",
        durationMs = durationMs,
        uri = streamUrl,
        artworkUri = artwork,
        isLocal = false,
        source = Track.Source.AUDIUS
    )
}

data class FreeAudioPage(
    val title: String,
    val creator: String,
    val description: String,
    val license: String?,
    val thumbnail: String?,
    val tracks: List<FreeAudioTrack>
)

/**
 * Thin, dependency-free HTTP client for the Music Persona API.
 *
 * The API can be overridden at runtime (Settings → Backend). Requests are plain GETs with a
 * bounded timeout, JSON validation, and a typed error surface. No credentials are ever stored in
 * the APK.
 */
class MusicApi(
    private val baseProvider: () -> String,
    private val fallbackProvider: () -> String = { "" }
) {

    private val lock = Any()

    suspend fun health(): ApiResult<Boolean> = withContext(Dispatchers.IO) {
        get("health").let { result ->
            when (result) {
                is ApiResult.Success -> ApiResult.Success(true)
                is ApiResult.Failure -> result
            }
        }
    }

    suspend fun search(query: String, filter: String = "all"): ApiResult<SearchResults> =
        withContext(Dispatchers.IO) {
            val payload = get("search", mapOf("q" to query, "filter" to filter))
            when (payload) {
                is ApiResult.Failure -> payload
                is ApiResult.Success -> runCatching {
                    val data = payload.value
                    val shelves = parseShelves(data.optJSONArray("shelves"))
                    ApiResult.Success(
                        SearchResults(
                            query = data.optString("query", query),
                            topResult = data.optJSONObject("topResult")?.toCatalogueItem(),
                            shelves = shelves,
                            songs = parseItems(data.optJSONArray("songs")),
                            albums = parseItems(data.optJSONArray("albums")),
                            artists = parseItems(data.optJSONArray("artists")),
                            playlists = parseItems(data.optJSONArray("playlists")),
                            videos = parseItems(data.optJSONArray("videos"))
                        )
                    )
                }.getOrElse { failure("Format respons pencarian tidak dikenali.") }
            }
        }

    suspend fun detail(browseId: String): ApiResult<DetailPage> = withContext(Dispatchers.IO) {
        val payload = get("detail", mapOf("id" to browseId))
        when (payload) {
            is ApiResult.Failure -> payload
            is ApiResult.Success -> runCatching {
                val data = payload.value
                val header = data.optJSONObject("header")
                ApiResult.Success(
                    DetailPage(
                        browseId = data.optString("browseId", browseId),
                        type = data.optString("type", "collection"),
                        title = header?.optString("title", "") ?: "",
                        subtitle = header?.optString("subtitle", "") ?: "",
                        description = header?.optString("description", "") ?: "",
                        thumbnail = header?.optString("thumbnail")?.takeIf { it.isNotBlank() && it != "null" },
                        year = header?.optInt("year", 0)?.takeIf { it > 0 },
                        trackCount = header?.optInt("trackCount", 0)?.takeIf { it > 0 },
                        tracks = parseItems(data.optJSONArray("tracks")),
                        shelves = parseShelves(data.optJSONArray("shelves"))
                    )
                )
            }.getOrElse { failure("Format respons detail tidak dikenali.") }
        }
    }

    suspend fun feed(feed: String): ApiResult<List<CatalogueShelf>> = withContext(Dispatchers.IO) {
        val payload = get(feed)
        when (payload) {
            is ApiResult.Failure -> payload
            is ApiResult.Success -> ApiResult.Success(parseShelves(payload.value.optJSONArray("shelves")))
        }
    }

    suspend fun trackInfo(videoId: String): ApiResult<TrackInfo> = withContext(Dispatchers.IO) {
        val payload = get("track", mapOf("id" to videoId))
        when (payload) {
            is ApiResult.Failure -> payload
            is ApiResult.Success -> runCatching {
                val data = payload.value
                ApiResult.Success(
                    TrackInfo(
                        videoId = data.optString("videoId", videoId),
                        title = data.optString("title").takeIf { it.isNotBlank() && it != "null" },
                        artist = data.optString("artist").takeIf { it.isNotBlank() && it != "null" },
                        duration = data.optString("duration").takeIf { it.isNotBlank() && it != "null" },
                        durationSeconds = data.optInt("durationSeconds", 0).takeIf { it > 0 },
                        thumbnail = data.optString("thumbnail").takeIf { it.isNotBlank() && it != "null" },
                        playabilityStatus = data.optJSONObject("playability")?.optString("status"),
                        playabilityReason = data.optJSONObject("playability")?.optString("reason"),
                        related = parseItems(data.optJSONArray("related"))
                    )
                )
            }.getOrElse { failure("Format respons lagu tidak dikenali.") }
        }
    }

    suspend fun lyrics(title: String, artist: String?, durationSeconds: Int? = null): ApiResult<Lyrics> =
        withContext(Dispatchers.IO) {
            val payload = get(
                "lyrics",
                buildMap {
                    put("title", title)
                    if (!artist.isNullOrBlank()) put("artist", artist)
                    if (durationSeconds != null && durationSeconds > 0) put("duration", durationSeconds.toString())
                }
            )
            when (payload) {
                is ApiResult.Failure -> payload
                is ApiResult.Success -> runCatching {
                    val data = payload.value
                    ApiResult.Success(
                        Lyrics(
                            available = data.optBoolean("available", false),
                            title = data.optString("title", title),
                            artist = data.optString("artist").takeIf { it.isNotBlank() && it != "null" },
                            plainLyrics = data.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" },
                            syncedLyrics = data.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" },
                            instrumental = data.optBoolean("instrumental", false),
                            provider = data.optString("provider").takeIf { it.isNotBlank() }
                        )
                    )
                }.getOrElse { failure("Format respons lirik tidak dikenali.") }
            }
        }

    /**
     * Audius is the one catalogue the app streams itself, so it must stay usable even when the
     * deployed backend is unreachable: the official discovery API is public and key-free, so the
     * app falls back to it directly. Nothing secret or authenticated is involved.
     */
    suspend fun audiusSearch(query: String): ApiResult<List<AudiusTrack>> = withContext(Dispatchers.IO) {
        val viaBackend = parseAudius(get("audius", mapOf("mode" to "search", "q" to query)))
        if (viaBackend is ApiResult.Success) viaBackend else audiusDirect(search = query, trending = false)
    }

    suspend fun audiusTrending(): ApiResult<List<AudiusTrack>> = withContext(Dispatchers.IO) {
        val viaBackend = parseAudius(get("audius", mapOf("mode" to "trending", "limit" to "20")))
        if (viaBackend is ApiResult.Success) viaBackend else audiusDirect(search = null, trending = true)
    }

    /** Direct call to the public Audius discovery API (used only when our backend is unreachable). */
    private fun audiusDirect(search: String?, trending: Boolean): ApiResult<List<AudiusTrack>> {
        val url = if (trending) {
            "$AUDIUS_API/tracks/trending?app_name=$AUDIUS_APP&limit=20"
        } else {
            "$AUDIUS_API/tracks/search?app_name=$AUDIUS_APP&limit=20&query=${encode(search.orEmpty())}"
        }
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "MusicPersona-Android/2.0")
            }
            val status = connection.responseCode
            val body = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299 || body.isBlank()) {
                return failure(
                    "Audius tidak bisa dihubungi (HTTP $status).",
                    "Backend Music Persona belum bisa diakses dan koneksi langsung ke Audius gagal.",
                    status
                )
            }
            val json = runCatching { JSONObject(body) }.getOrNull()
                ?: return failure("Audius mengirim respons yang tidak dikenali.")
            parseAudius(ApiResult.Success(JSONObject().put("tracks", rewriteAudius(json.optJSONArray("data")))))
        } catch (error: IOException) {
            failure(
                "Tidak bisa menghubungi Audius: ${error.message ?: "jaringan bermasalah"}.",
                "Periksa koneksi internet perangkat."
            )
        } catch (error: Exception) {
            failure(error.message ?: "Gagal memuat katalog Audius.")
        } finally {
            connection?.disconnect()
        }
    }

    /** Converts raw Audius API tracks into the same shape the backend returns. */
    private fun rewriteAudius(array: JSONArray?): JSONArray {
        val out = JSONArray()
        if (array == null) return out
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id")
            if (id.isBlank()) continue
            val artwork = item.optJSONObject("artwork")
            out.put(
                JSONObject()
                    .put("id", id)
                    .put("title", item.optString("title", "Untitled"))
                    .put("artist", item.optJSONObject("user")?.optString("name")?.takeIf { it.isNotBlank() }
                        ?: item.optJSONObject("user")?.optString("handle").orEmpty().ifBlank { "Audius" })
                    .put("genre", item.optString("genre"))
                    .put("durationSeconds", item.optInt("duration", 0))
                    .put("artwork", artwork?.optString("480x480")?.takeIf { it.isNotBlank() }
                        ?: artwork?.optString("150x150").orEmpty())
                    .put("permalink", if (item.optString("permalink").isNotBlank()) "https://audius.co${item.optString("permalink")}" else "")
                    .put("streamUrl", "$AUDIUS_API/tracks/${encode(id)}/stream?app_name=$AUDIUS_APP")
                    .put("isStreamable", item.optBoolean("is_streamable", true))
            )
        }
        return out
    }

    private fun parseAudius(payload: ApiResult<JSONObject>): ApiResult<List<AudiusTrack>> = when (payload) {
        is ApiResult.Failure -> payload
        is ApiResult.Success -> runCatching {
            val array = payload.value.optJSONArray("tracks") ?: JSONArray()
            val tracks = ArrayList<AudiusTrack>(array.length())
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id")
                val streamUrl = item.optString("streamUrl")
                if (id.isBlank() || !streamUrl.startsWith("https://")) continue
                if (!item.optBoolean("isStreamable", true)) continue
                tracks += AudiusTrack(
                    id = id,
                    title = item.optString("title", "Untitled"),
                    artist = item.optString("artist", "Audius"),
                    genre = item.optString("genre").takeIf { it.isNotBlank() && it != "null" },
                    durationMs = item.optInt("durationSeconds", 0) * 1000L,
                    artwork = item.optString("artwork").takeIf { it.isNotBlank() && it != "null" },
                    streamUrl = streamUrl,
                    permalink = item.optString("permalink").takeIf { it.isNotBlank() && it != "null" }
                )
            }
            ApiResult.Success(tracks)
        }.getOrElse { failure("Format respons Audius tidak dikenali.") }
    }

    suspend fun freeAudioSearch(query: String): ApiResult<List<CatalogueItem>> = withContext(Dispatchers.IO) {
        val payload = get("archive", mapOf("q" to query, "limit" to "18"))
        when (payload) {
            is ApiResult.Failure -> payload
            is ApiResult.Success -> ApiResult.Success(parseItems(payload.value.optJSONArray("items")))
        }
    }

    suspend fun freeAudioItem(identifier: String): ApiResult<FreeAudioPage> = withContext(Dispatchers.IO) {
        val payload = get("archive_item", mapOf("id" to identifier))
        when (payload) {
            is ApiResult.Failure -> payload
            is ApiResult.Success -> runCatching {
                val data = payload.value
                val tracks = ArrayList<FreeAudioTrack>()
                val array = data.optJSONArray("tracks") ?: JSONArray()
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val url = item.optString("streamUrl")
                    if (!url.startsWith("https://")) continue
                    tracks += FreeAudioTrack(
                        id = item.optString("id"),
                        title = item.optString("title", "Untitled"),
                        artist = item.optString("artist", "Internet Archive"),
                        album = item.optString("album").takeIf { it.isNotBlank() && it != "null" },
                        durationMs = item.optInt("durationSeconds", 0) * 1000L,
                        streamUrl = url,
                        thumbnail = item.optString("thumbnail").takeIf { it.isNotBlank() }
                    )
                }
                ApiResult.Success(
                    FreeAudioPage(
                        title = data.optString("title", identifier),
                        creator = data.optString("creator", "Internet Archive"),
                        description = data.optString("description", ""),
                        license = data.optString("license").takeIf { it.isNotBlank() && it != "null" },
                        thumbnail = data.optString("thumbnail").takeIf { it.isNotBlank() },
                        tracks = tracks
                    )
                )
            }.getOrElse { failure("Format respons audio gratis tidak dikenali.") }
        }
    }

    // ------------------------------------------------------------------ internals

    private fun get(action: String, params: Map<String, String> = emptyMap()): ApiResult<JSONObject> {
        val primary = request(action, baseProvider(), params)
        if (primary is ApiResult.Success || primary is ApiResult.Failure && primary.status != null) return primary
        val fallback = fallbackProvider().trim().trimEnd('/')
        if (fallback.isBlank() || fallback == baseProvider().trim().trimEnd('/')) return primary
        val secondary = request(action, fallback, params)
        return if (secondary is ApiResult.Success) secondary else primary
    }

    private fun request(action: String, baseUrl: String, params: Map<String, String>): ApiResult<JSONObject> {
        val url = synchronized(lock) {
            val builder = StringBuilder(baseUrl).append("/api?action=").append(encode(action))
            params.forEach { (key, value) -> builder.append('&').append(encode(key)).append('=').append(encode(value)) }
            builder.toString()
        }
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "MusicPersona-Android/2.0")
                instanceFollowRedirects = true
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (body.isBlank()) {
                return failure("Backend tidak mengirim data (HTTP $status).", status = if (status >= 400) status else null)
            }
            val json = runCatching { JSONObject(body) }.getOrElse {
                return failure("Respons backend bukan JSON yang valid.", status = status)
            }
            if (status == 401 || status == 403) {
                return failure(
                    "Backend menolak akses (HTTP $status).",
                    "Deployment Vercel masih dilindungi Deployment Protection. Matikan proteksi untuk endpoint ini di dashboard Vercel.",
                    status
                )
            }
            if (status !in 200..299 || json.optInt("status", status) !in 200..299) {
                return failure(
                    json.optString("error").ifBlank { "Backend membalas HTTP $status." },
                    json.optString("hint").takeIf { it.isNotBlank() && it != "null" },
                    status
                )
            }
            ApiResult.Success(json.optJSONObject("data") ?: JSONObject())
        } catch (error: IOException) {
            failure("Tidak bisa menghubungi backend: ${error.message ?: "jaringan bermasalah"}.", status = null)
        } catch (error: SecurityException) {
            failure("Izin jaringan ditolak oleh sistem.", status = null)
        } catch (error: Exception) {
            failure(error.message ?: "Terjadi kesalahan tak terduga.", status = null)
        } finally {
            connection?.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun failure(message: String, hint: String? = null, status: Int? = null) =
        ApiResult.Failure(message, hint, status)

    private fun parseItems(array: JSONArray?): List<CatalogueItem> {
        if (array == null) return emptyList()
        val items = ArrayList<CatalogueItem>(array.length())
        for (index in 0 until array.length()) {
            val json = array.optJSONObject(index) ?: continue
            items += json.toCatalogueItem()
        }
        return items
    }

    private fun parseShelves(array: JSONArray?): List<CatalogueShelf> {
        if (array == null) return emptyList()
        val shelves = ArrayList<CatalogueShelf>(array.length())
        for (index in 0 until array.length()) {
            val json = array.optJSONObject(index) ?: continue
            val items = parseItems(json.optJSONArray("items"))
            if (items.isEmpty()) continue
            shelves += CatalogueShelf(json.optString("title"), items)
        }
        return shelves
    }

    private fun JSONObject.toCatalogueItem(): CatalogueItem = CatalogueItem(
        type = optString("type", "song"),
        title = optString("title", "Untitled"),
        subtitle = optString("subtitle", ""),
        videoId = optString("videoId").takeIf { it.isNotBlank() && it != "null" },
        browseId = optString("browseId").takeIf { it.isNotBlank() && it != "null" },
        thumbnail = optString("thumbnail").takeIf { it.isNotBlank() && it != "null" },
        duration = optString("duration").takeIf { it.isNotBlank() && it != "null" },
        durationSeconds = optInt("durationSeconds", 0).takeIf { it > 0 }
    )

    companion object {
        private const val AUDIUS_API = "https://discoveryprovider.audius.co/v1"
        private const val AUDIUS_APP = "MusicPersona"
        const val YOUTUBE_MUSIC_WEB = "https://music.youtube.com/watch?v="
        const val YOUTUBE_MUSIC_SEARCH = "https://music.youtube.com/search?q="

        /** Concurrent lyrics lookup used by the now-playing screen. */
        suspend fun lyricsFor(api: MusicApi, title: String, artist: String?, duration: Int?) =
            coroutineScope { async { api.lyrics(title, artist, duration) }.await() }
    }
}
