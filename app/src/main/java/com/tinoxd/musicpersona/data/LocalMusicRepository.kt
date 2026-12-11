package com.tinoxd.musicpersona.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the device music library through MediaStore. Works on Android 7 (API 24) through
 * Android 15 (API 35); album art is resolved lazily by [artworkForAlbum] via the
 * `content://media/external/audio/albumart` provider so no files are copied.
 */
class LocalMusicRepository(context: Context) {

    private val appContext = context.applicationContext
    private val resolver get() = appContext.contentResolver

    suspend fun loadTracks(): List<Track> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 15000"
        val tracks = ArrayList<Track>(256)
        runCatching {
            resolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdIndex = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durationIndex = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val nameIndex = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val mimeIndex = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIndex)
                    val mime = nameIndex.takeIf { mimeIndex >= 0 }?.let { cursor.getStringOrNull(mimeIndex) }
                    if (mime != null && !mime.startsWith("audio/")) continue
                    val albumId = albumIdIndex.takeIf { it >= 0 }?.let {
                        cursor.getLong(it).takeIf { value -> value > 0 }
                    }
                    val rawTitle = cursor.getStringOrNull(titleIndex)
                    val fallbackTitle = nameIndex.takeIf { it >= 0 }
                        ?.let { cursor.getStringOrNull(it) }
                        ?.substringBeforeLast('.')
                    tracks += Track(
                        mediaId = "local:$id",
                        title = rawTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle ?: "Unknown title",
                        artist = cursor.getStringOrNull(artistIndex)?.sanitizeArtist() ?: "Unknown artist",
                        album = cursor.getStringOrNull(albumIndex) ?: "Unknown album",
                        durationMs = durationIndex.takeIf { it >= 0 }?.let { cursor.getLong(it) } ?: 0L,
                        uri = ContentUris.withAppendedId(collection, id).toString(),
                        artworkUri = albumId?.let { albumArtUri(it).toString() },
                        albumId = albumId,
                        isLocal = true,
                        source = Track.Source.LOCAL
                    )
                }
            }
        }
        tracks
    }

    fun albumArtUri(albumId: Long): Uri =
        ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)

    fun groupAlbums(tracks: List<Track>): List<LocalAlbum> =
        tracks.filter { it.album.isNotBlank() && it.album != "Unknown album" }
            .groupBy { it.album to it.artist }
            .map { (key, value) ->
                LocalAlbum(
                    id = value.firstOrNull()?.albumId ?: key.hashCode().toLong(),
                    name = key.first,
                    artist = key.second,
                    trackCount = value.size,
                    artworkUri = value.firstNotNullOfOrNull { it.artworkUri }
                )
            }
            .sortedBy { it.name.lowercase() }

    fun groupArtists(tracks: List<Track>): List<LocalArtist> =
        tracks.filter { it.artist.isNotBlank() }
            .groupBy { it.artist }
            .map { (artist, value) ->
                LocalArtist(
                    name = artist,
                    trackCount = value.size,
                    artworkUri = value.firstNotNullOfOrNull { it.artworkUri }
                )
            }
            .sortedBy { it.name.lowercase() }

    private fun android.database.Cursor.getStringOrNull(index: Int): String? {
        if (index < 0 || isNull(index)) return null
        return getString(index)?.takeIf { it.isNotBlank() }
    }

    private fun String.sanitizeArtist(): String =
        if (this == "<unknown>" || isBlank()) "Unknown artist" else this
}
