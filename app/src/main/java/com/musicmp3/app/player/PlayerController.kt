package com.musicmp3.app.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.musicmp3.app.data.db.TrackEntity
import com.musicmp3.app.download.PublicMusicStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

data class PlayerUiState(
    val isConnected: Boolean = false,
    val isPlaying: Boolean = false,
    val currentTrackId: Long? = null,
    val currentTitle: String = "",
    val currentArtist: String = "",
    val artworkPath: String? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0
)

class PlayerController(context: Context) {
    private val appContext = context.applicationContext
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncFromController()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromController()
        }
    }

    fun connect() {
        if (controller != null || controllerFuture != null) return
        val token = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val mediaController = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = mediaController
            mediaController.addListener(listener)
            _state.update { it.copy(isConnected = true) }
            syncFromController()
        }, MoreExecutors.directExecutor())
    }

    fun disconnect() {
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        controllerFuture = null
        _state.value = PlayerUiState()
    }

    fun playTrack(track: TrackEntity, queue: List<TrackEntity>) {
        val mediaController = controller ?: return
        val items = queue.map { it.toMediaItem() }
        val index = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        mediaController.setMediaItems(items, index, 0L)
        mediaController.prepare()
        mediaController.play()
        _state.update {
            it.copy(
                currentTrackId = track.id,
                currentTitle = track.title,
                currentArtist = track.artist,
                artworkPath = track.artworkPath,
                durationMs = track.durationMs,
                isPlaying = true
            )
        }
    }

    fun togglePlayPause() {
        val mediaController = controller ?: return
        if (mediaController.isPlaying) mediaController.pause() else mediaController.play()
    }

    fun skipNext() {
        controller?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        controller?.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
    }

    fun pollPosition() {
        val mediaController = controller ?: return
        _state.update {
            it.copy(
                positionMs = mediaController.currentPosition.coerceAtLeast(0),
                durationMs = mediaController.duration.coerceAtLeast(0),
                isPlaying = mediaController.isPlaying
            )
        }
    }

    private fun syncFromController() {
        val mediaController = controller ?: return
        val meta = mediaController.mediaMetadata
        val id = mediaController.currentMediaItem?.mediaId?.toLongOrNull()
        _state.update {
            it.copy(
                currentTrackId = id,
                currentTitle = meta.title?.toString().orEmpty(),
                currentArtist = meta.artist?.toString().orEmpty(),
                artworkPath = meta.artworkUri?.path,
                positionMs = mediaController.currentPosition.coerceAtLeast(0),
                durationMs = mediaController.duration.coerceAtLeast(0),
                isPlaying = mediaController.isPlaying
            )
        }
    }

    private fun TrackEntity.toMediaItem(): MediaItem {
        val artworkUri = artworkPath?.let { path ->
            if (File(path).exists()) android.net.Uri.fromFile(File(path)) else null
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(artworkUri)
            .build()
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(PublicMusicStore.toPlaybackUri(filePath))
            .setMediaMetadata(metadata)
            .build()
    }
}
