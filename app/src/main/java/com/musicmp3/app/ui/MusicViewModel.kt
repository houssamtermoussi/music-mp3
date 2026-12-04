package com.musicmp3.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.musicmp3.app.MusicMp3App
import com.musicmp3.app.data.db.TrackEntity
import com.musicmp3.app.download.DownloadResult
import com.musicmp3.app.player.PlayerController
import com.musicmp3.app.player.PlayerUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class UiMessage(val text: String, val isError: Boolean = false)

data class ImportUiState(
    val urlInput: String = "",
    val isDownloading: Boolean = false,
    val message: UiMessage? = null
)

class MusicViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MusicMp3App
    private val repository = app.container.trackRepository
    private val downloader = app.container.musicDownloader

    val tracks: StateFlow<List<TrackEntity>> = repository.observeTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playerController = PlayerController(application)
    val playerState: StateFlow<PlayerUiState> = playerController.state

    private val _importState = MutableStateFlow(ImportUiState())
    val importState: StateFlow<ImportUiState> = _importState.asStateFlow()

    private var positionJob: Job? = null

    init {
        playerController.connect()
        startPositionPolling()
    }

    fun onUrlChange(value: String) {
        _importState.update { it.copy(urlInput = value, message = null) }
    }

    fun clearMessage() {
        _importState.update { it.copy(message = null) }
    }

    fun downloadFromInput() {
        val url = _importState.value.urlInput.trim()
        if (url.isBlank()) {
            _importState.update {
                it.copy(message = UiMessage("Collez un lien YouTube ou audio.", isError = true))
            }
            return
        }
        viewModelScope.launch {
            _importState.update { it.copy(isDownloading = true, message = null) }
            when (val result = downloader.downloadFromUrl(url)) {
                is DownloadResult.Success -> {
                    _importState.update {
                        it.copy(
                            isDownloading = false,
                            urlInput = "",
                            message = UiMessage("« ${result.track.title} » ajouté — visible aussi dans Samsung Music")
                        )
                    }
                }
                is DownloadResult.Error -> {
                    _importState.update {
                        it.copy(
                            isDownloading = false,
                            message = UiMessage(result.message, isError = true)
                        )
                    }
                }
            }
        }
    }

    fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val type = intent.type.orEmpty()
                if (type.startsWith("text/")) {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                    if (text.isNotBlank()) {
                        _importState.update { it.copy(urlInput = text) }
                        downloadSharedText(text)
                    }
                } else if (type.startsWith("audio/")) {
                    val uri = intent.getParcelableExtraCompat(Intent.EXTRA_STREAM)
                    if (uri != null) importSharedAudio(uri)
                }
            }
            Intent.ACTION_VIEW -> {
                intent.dataString?.let { url ->
                    _importState.update { it.copy(urlInput = url) }
                    downloadSharedText(url)
                }
            }
        }
    }

    private fun downloadSharedText(text: String) {
        viewModelScope.launch {
            _importState.update { it.copy(isDownloading = true, message = null) }
            when (val result = downloader.downloadFromSharedText(text)) {
                is DownloadResult.Success -> {
                    _importState.update {
                        it.copy(
                            isDownloading = false,
                            urlInput = "",
                            message = UiMessage("« ${result.track.title} » ajouté — visible aussi dans Samsung Music")
                        )
                    }
                }
                is DownloadResult.Error -> {
                    _importState.update {
                        it.copy(
                            isDownloading = false,
                            message = UiMessage(result.message, isError = true)
                        )
                    }
                }
            }
        }
    }

    private fun importSharedAudio(uri: Uri) {
        viewModelScope.launch {
            _importState.update { it.copy(isDownloading = true, message = null) }
            val name = uri.lastPathSegment
            when (val result = downloader.importFromContentUri(uri, name)) {
                is DownloadResult.Success -> {
                    _importState.update {
                        it.copy(
                            isDownloading = false,
                            message = UiMessage("« ${result.track.title} » ajouté — visible aussi dans Samsung Music")
                        )
                    }
                }
                is DownloadResult.Error -> {
                    _importState.update {
                        it.copy(
                            isDownloading = false,
                            message = UiMessage(result.message, isError = true)
                        )
                    }
                }
            }
        }
    }

    fun play(track: TrackEntity) {
        playerController.playTrack(track, tracks.value)
    }

    fun togglePlayPause() = playerController.togglePlayPause()

    fun skipNext() = playerController.skipNext()

    fun skipPrevious() = playerController.skipPrevious()

    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)

    fun deleteTrack(track: TrackEntity) {
        viewModelScope.launch {
            repository.delete(track)
        }
    }

    private fun startPositionPolling() {
        positionJob?.cancel()
        positionJob = viewModelScope.launch {
            while (isActive) {
                playerController.pollPosition()
                delay(500)
            }
        }
    }

    override fun onCleared() {
        positionJob?.cancel()
        playerController.disconnect()
        super.onCleared()
    }

    @Suppress("DEPRECATION")
    private fun Intent.getParcelableExtraCompat(key: String): Uri? {
        return if (android.os.Build.VERSION.SDK_INT >= 33) {
            getParcelableExtra(key, Uri::class.java)
        } else {
            getParcelableExtra(key) as? Uri
        }
    }
}
