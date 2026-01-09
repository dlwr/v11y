package com.voithenticity.shared.presentation.screen.recording

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import com.voithenticity.shared.core.service.BackgroundRecordingController
import com.voithenticity.shared.domain.model.RecordingState
import com.voithenticity.shared.domain.repository.AudioRepository
import com.voithenticity.shared.domain.repository.RecordingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock

data class RecordingUiState(
    val recordingState: RecordingState = RecordingState.Idle,
    val amplitude: Float = 0f,
    val duration: Long = 0L,
    val applyNoiseReduction: Boolean = true,
    val isSaving: Boolean = false,
    val savedSuccessfully: Boolean = false,
    val error: String? = null
)

class RecordingScreenModel(
    private val audioRepository: AudioRepository,
    private val recordingRepository: RecordingRepository,
    private val backgroundRecordingController: BackgroundRecordingController
) : ScreenModel {

    private val _uiState = MutableStateFlow(RecordingUiState())
    val uiState: StateFlow<RecordingUiState> = _uiState.asStateFlow()

    private var recordingStartTime: Long = 0L

    init {
        observeRecordingState()
        observeAmplitude()
    }

    private fun observeRecordingState() {
        screenModelScope.launch {
            audioRepository.recordingState.collect { state ->
                _uiState.update { it.copy(recordingState = state) }
            }
        }
    }

    private fun observeAmplitude() {
        screenModelScope.launch {
            audioRepository.audioAmplitude.collect { amplitude ->
                _uiState.update { it.copy(amplitude = amplitude) }
                updateDuration()
            }
        }
    }

    private fun updateDuration() {
        if (_uiState.value.recordingState == RecordingState.Recording) {
            val elapsed = Clock.System.now().toEpochMilliseconds() - recordingStartTime
            _uiState.update { it.copy(duration = elapsed) }
            backgroundRecordingController.updateDuration(elapsed)
        }
    }

    fun startRecording() {
        screenModelScope.launch {
            recordingStartTime = Clock.System.now().toEpochMilliseconds()
            backgroundRecordingController.startBackgroundMode()
            audioRepository.startRecording()
                .onFailure { e ->
                    backgroundRecordingController.stopBackgroundMode()
                    _uiState.update {
                        it.copy(error = e.message ?: "Failed to start recording")
                    }
                }
        }
    }

    fun stopRecording() {
        screenModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            backgroundRecordingController.stopBackgroundMode()

            audioRepository.stopRecording()
                .onSuccess { recording ->
                    val finalRecording = if (_uiState.value.applyNoiseReduction) {
                        _uiState.update {
                            it.copy(recordingState = RecordingState.Processing(0f))
                        }
                        audioRepository.applyNoiseReduction(recording).getOrDefault(recording)
                    } else {
                        recording
                    }

                    recordingRepository.saveRecording(finalRecording)
                    _uiState.update {
                        it.copy(isSaving = false, savedSuccessfully = true)
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            error = e.message ?: "Failed to save recording"
                        )
                    }
                }
        }
    }

    fun toggleNoiseReduction(enabled: Boolean) {
        _uiState.update { it.copy(applyNoiseReduction = enabled) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun resetSavedState() {
        _uiState.update { it.copy(savedSuccessfully = false) }
    }
}
