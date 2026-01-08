package com.voithenticity.shared.presentation.screen.playback

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import com.voithenticity.shared.domain.model.Recording
import com.voithenticity.shared.domain.repository.AudioRepository
import com.voithenticity.shared.domain.repository.RecordingRepository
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
    val error: String? = null
)

class PlaybackScreenModel(
    private val audioRepository: AudioRepository,
    private val recordingRepository: RecordingRepository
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

    override fun onDispose() {
        screenModelScope.launch {
            audioRepository.stopPlayback()
        }
        super.onDispose()
    }
}
