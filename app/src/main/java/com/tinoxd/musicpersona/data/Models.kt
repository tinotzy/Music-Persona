package com.tinoxd.musicpersona.data

/**
 * A playable item. Local tracks carry a `content://` MediaStore URI, free/CC items carry an
 * `https://` archive.org URL, and catalogue-only items carry a YouTube videoId that can only be
 * opened in the official app (we never resolve those streams).
 */
data class Track(
    val mediaId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: String,
    val artworkUri: String? = null,
    val albumId: Long? = null,
    val isLocal: Boolean = true,
    val videoId: String? = null,
    val source: Source = Source.LOCAL
) {
    enum class Source { LOCAL, ARCHIVE, AUDIUS }

    val isPlayable: Boolean get() = uri.startsWith("content://") || uri.startsWith("https://") || uri.startsWith("file://")
    val durationLabel: String get() = formatDuration(durationMs)

    companion object {
        fun formatDuration(ms: Long): String {
            if (ms <= 0L) return "--:--"
            val total = ms / 1000
            val hours = total / 3600
            val minutes = (total % 3600) / 60
            val seconds = total % 60
            return if (hours > 0) {
                "%d:%02d:%02d".format(hours, minutes, seconds)
            } else {
                "%d:%02d".format(minutes, seconds)
            }
        }
    }
}

data class LocalAlbum(
    val id: Long,
    val name: String,
    val artist: String,
    val trackCount: Int,
    val artworkUri: String?
)

data class LocalArtist(
    val name: String,
    val trackCount: Int,
    val artworkUri: String?
)

data class Playlist(
    val id: String,
    val name: String,
    val trackKeys: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
) {
    val trackCount: Int get() = trackKeys.size
}
