package com.tinoxd.musicpersona.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.tinoxd.musicpersona.data.Prefs
import com.tinoxd.musicpersona.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Immutable snapshot of everything the UI needs to render the player. */
data class PlayerUiState(
    val connected: Boolean = false,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = Prefs.REPEAT_ALL,
    val error: String? = null
) {
    val currentTrack: Track? get() = queue.getOrNull(currentIndex)
    val hasNext: Boolean get() = queue.isNotEmpty()
    val hasPrevious: Boolean get() = currentIndex > 0
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/**
 * Owns the connection to [PlaybackService] and exposes a single [PlayerUiState] stream.
 *
 * Every ExoPlayer mutation happens on the main thread, the MediaController future is released in
 * [release] and the internal scope is cancelled there too — nothing leaks past the activity.
 */
@UnstableApi
class PlayerController(
    private val context: Context,
    private val prefs: Prefs
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(
        PlayerUiState(shuffle = prefs.shuffle.value, repeatMode = prefs.repeatMode.value)
    )
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var progressJob: Job? = null
    private var pendingQueue: Pair<List<Track>, Int>? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(error = friendlyError(error), isBuffering = false) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            persistQueue()
        }
    }

    fun connect() {
        if (controller != null || controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val built = future.get()
                controller = built
                built.addListener(listener)
                built.shuffleModeEnabled = prefs.shuffle.value
                built.repeatMode = prefs.repeatMode.value
                _state.update { it.copy(connected = true, error = null) }
                syncFromPlayer(built)
                startProgressUpdates()
                restoreQueueIntoPlayer(built)
                pendingQueue?.let { (tracks, index) ->
                    pendingQueue = null
                    playQueue(tracks, index)
                }
            }.onFailure { error ->
                controllerFuture = null
                _state.update {
                    it.copy(connected = false, error = "Pemutar tidak dapat dimulai: ${error.message}")
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun release() {
        progressJob?.cancel()
        progressJob = null
        controller?.removeListener(listener)
        controller = null
        controllerFuture?.let { future -> runCatching { MediaController.releaseFuture(future) } }
        controllerFuture = null
        pendingQueue = null
        scope.cancel()
        _state.update { it.copy(connected = false, isPlaying = false) }
    }

    /**
     * Rebuilds the previous session's queue without starting playback, so reopening the app
     * shows the last track paused at the last position.
     */
    fun restoreQueue() = controller?.let { restoreQueueIntoPlayer(it) }

    private fun restoreQueueIntoPlayer(player: MediaController) {
        if (player.mediaItemCount > 0) return
        val (tracks, index, position) = prefs.loadQueue()
        if (tracks.isEmpty()) return
        val playable = tracks.filter { it.isPlayable }
        if (playable.isEmpty()) return
        val target = index.coerceIn(0, playable.lastIndex)
        _state.update { it.copy(queue = playable, currentIndex = target, positionMs = position) }
        runCatching {
            player.setMediaItems(playable.map { it.toMediaItem() }, target, position.coerceAtLeast(0L))
            player.prepare()
            player.pause()
        }
    }

    // -------------------------------------------------------------- queue API

    /** Replace the queue and start playing [startIndex]. */
    fun playQueue(tracks: List<Track>, startIndex: Int) {
        val playable = tracks.filter { it.isPlayable }
        if (playable.isEmpty()) {
            _state.update { it.copy(error = "Tidak ada trek yang bisa diputar di antrean ini.") }
            return
        }
        val requested = tracks.getOrNull(startIndex.coerceIn(0, tracks.lastIndex))
        val target = playable.indexOfFirst { it.mediaId == requested?.mediaId }.takeIf { it >= 0 } ?: 0
        val items = playable.map { it.toMediaItem() }

        val player = controller
        if (player == null) {
            pendingQueue = playable to target
            connect()
            return
        }
        player.setMediaItems(items, target, C.TIME_UNSET)
        player.prepare()
        player.play()
        _state.update { it.copy(queue = playable, currentIndex = target, error = null) }
        persistQueue()
    }

    fun playNext(track: Track) {
        val player = controller ?: return
        if (!track.isPlayable) return
        val insertAt = (player.currentMediaItemIndex + 1).coerceIn(0, player.mediaItemCount)
        player.addMediaItem(insertAt, track.toMediaItem())
        syncFromPlayer(player)
    }

    fun addToQueue(track: Track) {
        val player = controller ?: return
        if (!track.isPlayable) return
        player.addMediaItem(track.toMediaItem())
        syncFromPlayer(player)
    }

    fun togglePlayPause() {
        val player = controller ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            val pending = pendingQueue
            when {
                pending != null -> playQueue(pending.first, pending.second)
                player.mediaItemCount == 0 && _state.value.queue.isNotEmpty() ->
                    playQueue(_state.value.queue, _state.value.currentIndex.coerceAtLeast(0))
                player.playbackState == Player.STATE_IDLE -> {
                    player.prepare()
                    player.play()
                }
                else -> player.play()
            }
        }
    }

    fun next() {
        val player = controller ?: return
        when {
            player.hasNextMediaItem() -> player.seekToNextMediaItem()
            player.mediaItemCount > 0 -> player.seekTo(0, 0L)
        }
    }

    fun previous() {
        val player = controller ?: return
        when {
            player.currentPosition > 4_000L -> player.seekTo(0L)
            player.hasPreviousMediaItem() -> player.seekToPreviousMediaItem()
            else -> player.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun playAt(index: Int) {
        controller?.let { player ->
            if (index in 0 until player.mediaItemCount) {
                player.seekTo(index, 0L)
                player.play()
            }
        }
    }

    fun removeAt(index: Int) {
        controller?.let { player ->
            if (index in 0 until player.mediaItemCount) {
                player.removeMediaItem(index)
                syncFromPlayer(player)
                persistQueue()
            }
        }
    }

    fun moveItem(from: Int, to: Int) {
        controller?.let { player ->
            if (from in 0 until player.mediaItemCount && to in 0 until player.mediaItemCount) {
                player.moveMediaItem(from, to)
                syncFromPlayer(player)
                persistQueue()
            }
        }
    }

    fun toggleShuffle() {
        val enabled = !_state.value.shuffle
        controller?.shuffleModeEnabled = enabled
        prefs.setShuffle(enabled)
        _state.update { it.copy(shuffle = enabled) }
    }

    fun cycleRepeat(): Int {
        val next = when (_state.value.repeatMode) {
            Prefs.REPEAT_ALL -> Prefs.REPEAT_ONE
            Prefs.REPEAT_ONE -> Prefs.REPEAT_OFF
            else -> Prefs.REPEAT_ALL
        }
        val exoMode = when (next) {
            Prefs.REPEAT_ONE -> Player.REPEAT_MODE_ONE
            Prefs.REPEAT_OFF -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
        controller?.repeatMode = exoMode
        prefs.setRepeatMode(next)
        _state.update { it.copy(repeatMode = next) }
        return next
    }

    fun clearError() = _state.update { it.copy(error = null) }

    // -------------------------------------------------------------- internals

    private fun syncFromPlayer(player: Player) {
        val queue = ArrayList<Track>(player.mediaItemCount)
        for (index in 0 until player.mediaItemCount) {
            queue += player.getMediaItemAt(index).toTrack()
        }
        _state.update {
            it.copy(
                connected = true,
                queue = queue,
                currentIndex = player.currentMediaItemIndex.coerceAtLeast(0),
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.takeIf { value -> value > 0L } ?: it.durationMs,
                shuffle = player.shuffleModeEnabled,
                repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_ONE -> Prefs.REPEAT_ONE
                    Player.REPEAT_MODE_OFF -> Prefs.REPEAT_OFF
                    else -> Prefs.REPEAT_ALL
                }
            )
        }
    }

    private fun persistQueue() {
        val snapshot = _state.value
        prefs.saveQueue(snapshot.queue, snapshot.currentIndex, snapshot.positionMs)
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val player = controller
                if (player != null && player.isPlaying) {
                    _state.update {
                        it.copy(
                            positionMs = player.currentPosition.coerceAtLeast(0L),
                            durationMs = player.duration.takeIf { value -> value > 0L } ?: it.durationMs
                        )
                    }
                }
                delay(500)
            }
        }
    }

    private fun friendlyError(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            "Jaringan bermasalah saat memuat audio."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ->
            "Format audio ini tidak didukung perangkat."
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            "Berkas audio tidak ditemukan (mungkin sudah dipindahkan)."
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
            "Server menolak permintaan audio (HTTP error)."
        else -> "Tidak dapat memutar trek ini (${error.errorCodeName})."
    }

    private fun Track.toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setDurationMs(durationMs)
            .setArtworkUri(artworkUri?.let { android.net.Uri.parse(it) })
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .build()
        return MediaItem.Builder()
            .setUri(uri)
            .setMediaId(mediaId)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun MediaItem.toTrack(): Track {
        val meta = mediaMetadata
        val uri = localConfiguration?.uri
        return Track(
            mediaId = mediaId ?: uri?.toString().orEmpty(),
            title = meta.title?.toString() ?: "Unknown title",
            artist = meta.artist?.toString() ?: "Unknown artist",
            album = meta.albumTitle?.toString().orEmpty(),
            durationMs = (meta.durationMs ?: 0L).takeIf { it > 0L } ?: 0L,
            uri = uri?.toString().orEmpty(),
            artworkUri = meta.artworkUri?.toString(),
            isLocal = uri?.scheme == "content",
            source = when {
                uri?.scheme == "content" -> Track.Source.LOCAL
                mediaId?.startsWith("audius:") == true -> Track.Source.AUDIUS
                else -> Track.Source.ARCHIVE
            }
        )
    }
}
