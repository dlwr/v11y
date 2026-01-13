package com.v11n.shared.presentation.screen.playback

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import com.v11n.shared.data.datasource.AudioExporter
import com.v11n.shared.domain.model.Recording
import com.v11n.shared.domain.repository.AudioRepository
import com.v11n.shared.domain.repository.RecordingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val recording: Recording? = null,
    val isPlaying: Boolean = false,
    val currentPosition: Long = 0L,
    val duration: Long = 0L,
    val playProcessed: Boolean = true,
    val isLoading: Boolean = true,
    val isExporting: Boolean = false,
    val exportSuccess: String? = null,
    val error: String? = null
)

class PlaybackScreenModel(
    private val audioRepository: AudioRepository,
    private val recordingRepository: RecordingRepository,
    private val audioExporter: AudioExporter
) : ScreenModel {

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    init {
        observePlaybackState()
    }

    private fun observePlaybackState() {
        screenModelScope.launch {
            audioRepository.isPlaying.collect { isPlaying ->
                _uiState.update { it.copy(isPlaying = isPlaying) }
            }
        }

        screenModelScope.launch {
            audioRepository.playbackPosition.collect { position ->
                _uiState.update { it.copy(currentPosition = position) }
            }
        }
    }

    fun loadRecording(recordingId: String) {
        screenModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val recording = recordingRepository.getRecordingById(recordingId)
            if (recording != null) {
                _uiState.update {
                    it.copy(
                        recording = recording,
                        duration = recording.duration,
                        isLoading = false,
                        playProcessed = recording.isNoiseReduced
                    )
                }
            } else {
                _uiState.update {
                    it.copy(error = "Recording not found", isLoading = false)
                }
            }
        }
    }

    fun togglePlayPause() {
        screenModelScope.launch {
            val recording = _uiState.value.recording ?: return@launch

            if (_uiState.value.isPlaying) {
                audioRepository.pausePlayback()
            } else {
                val filePath = if (_uiState.value.playProcessed && recording.processedFilePath != null) {
                    recording.processedFilePath
                } else {
                    recording.filePath
                }
                audioRepository.playAudio(filePath!!)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        screenModelScope.launch {
            audioRepository.seekTo(positionMs)
        }
    }

    fun toggleProcessedPlayback(playProcessed: Boolean) {
        screenModelScope.launch {
            _uiState.update { it.copy(playProcessed = playProcessed) }

            if (_uiState.value.isPlaying) {
                audioRepository.stopPlayback()
                togglePlayPause()
            }
        }
    }

    fun stop() {
        screenModelScope.launch {
            audioRepository.stopPlayback()
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun clearExportSuccess() {
        _uiState.update { it.copy(exportSuccess = null) }
    }

    fun saveToDownloads() {
        val recording = _uiState.value.recording ?: return
        screenModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            audioExporter.saveToDownloads(recording, _uiState.value.playProcessed)
                .onSuccess { fileName ->
                    _uiState.update {
                        it.copy(isExporting = false, exportSuccess = "Saved: $fileName")
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(isExporting = false, error = e.message ?: "Failed to save")
                    }
                }
        }
    }

    fun share() {
        val recording = _uiState.value.recording ?: return
        screenModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            audioExporter.share(recording, _uiState.value.playProcessed)
                .onSuccess {
                    _uiState.update { it.copy(isExporting = false) }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(isExporting = false, error = e.message ?: "Failed to share")
                    }
                }
        }
    }

    override fun onDispose() {
        screenModelScope.launch {
            audioRepository.stopPlayback()
        }
        super.onDispose()
    }
}
