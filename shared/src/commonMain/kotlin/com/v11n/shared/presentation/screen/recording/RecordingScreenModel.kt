package com.v11n.shared.presentation.screen.recording

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import com.v11n.shared.core.service.BackgroundRecordingService
import com.v11n.shared.domain.model.RecordingState
import com.v11n.shared.domain.repository.AudioRepository
import com.v11n.shared.domain.repository.RecordingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

data class RecordingUiState(
    val recordingState: RecordingState = RecordingState.Idle,
    val amplitude: Float = 0f,
    val duration: Long = 0L,
    val recordingName: String = "",
    val applyAIVoiceClarity: Boolean = true,
    val applyNormalization: Boolean = true,
    val isSaving: Boolean = false,
    val savedSuccessfully: Boolean = false,
    val error: String? = null
)

class RecordingScreenModel(
    private val audioRepository: AudioRepository,
    private val recordingRepository: RecordingRepository,
    private val backgroundRecordingService: BackgroundRecordingService
) : ScreenModel {

    private val _uiState = MutableStateFlow(RecordingUiState())
    val uiState: StateFlow<RecordingUiState> = _uiState.asStateFlow()

    private var recordingStartTime: Long = 0L
    private var accumulatedDuration: Long = 0L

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
        val state = _uiState.value.recordingState
        if (state == RecordingState.Recording) {
            val currentElapsed = Clock.System.now().toEpochMilliseconds() - recordingStartTime
            val totalDuration = accumulatedDuration + currentElapsed
            _uiState.update { it.copy(duration = totalDuration) }
            backgroundRecordingService.updateDuration(totalDuration)
        }
        // When paused, duration stays at the accumulated value (already set in pauseRecording)
    }

    fun startRecording() {
        screenModelScope.launch {
            recordingStartTime = Clock.System.now().toEpochMilliseconds()
            accumulatedDuration = 0L

            // Generate default recording name with date/time
            val defaultName = generateDefaultRecordingName()
            _uiState.update { it.copy(recordingName = defaultName) }

            backgroundRecordingService.startBackgroundMode()
            audioRepository.startRecording()
                .onFailure { e ->
                    backgroundRecordingService.stopBackgroundMode()
                    _uiState.update {
                        it.copy(error = e.message ?: "Failed to start recording")
                    }
                }
        }
    }

    private fun generateDefaultRecordingName(): String {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val month = now.monthNumber.toString().padStart(2, '0')
        val day = now.dayOfMonth.toString().padStart(2, '0')
        val hour = now.hour.toString().padStart(2, '0')
        val minute = now.minute.toString().padStart(2, '0')
        return "Recording ${now.year}/$month/$day $hour:$minute"
    }

    fun stopRecording() {
        screenModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }

            audioRepository.stopRecording()
                .onSuccess { recording ->
                    // Apply custom recording name from user
                    var processedRecording = recording.copy(
                        name = _uiState.value.recordingName.ifBlank { recording.name }
                    )

                    // Apply AI Voice Clarity (voice separation)
                    if (_uiState.value.applyAIVoiceClarity) {
                        _uiState.update {
                            it.copy(recordingState = RecordingState.Processing(0.33f))
                        }
                        backgroundRecordingService.updateProcessingStatus("Applying AI Voice Clarity...")
                        processedRecording = audioRepository.applyVoiceSeparation(processedRecording)
                            .getOrDefault(processedRecording)
                    }

                    // Apply normalization if enabled (after voice separation)
                    if (_uiState.value.applyNormalization) {
                        _uiState.update {
                            it.copy(recordingState = RecordingState.Processing(0.66f))
                        }
                        backgroundRecordingService.updateProcessingStatus("Normalizing loudness...")
                        processedRecording = audioRepository.applyNormalization(processedRecording)
                            .getOrDefault(processedRecording)
                    }

                    recordingRepository.saveRecording(processedRecording)

                    // Stop background service after all processing is complete
                    backgroundRecordingService.stopBackgroundMode()

                    _uiState.update {
                        it.copy(isSaving = false, savedSuccessfully = true)
                    }
                }
                .onFailure { e ->
                    // Stop background service even on failure
                    backgroundRecordingService.stopBackgroundMode()

                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            error = e.message ?: "Failed to save recording"
                        )
                    }
                }
        }
    }

    fun pauseRecording() {
        screenModelScope.launch {
            // Save accumulated duration before pausing
            val currentElapsed = Clock.System.now().toEpochMilliseconds() - recordingStartTime
            accumulatedDuration += currentElapsed

            audioRepository.pauseRecording()
                .onFailure { e ->
                    _uiState.update {
                        it.copy(error = e.message ?: "Failed to pause recording")
                    }
                }
        }
    }

    fun resumeRecording() {
        screenModelScope.launch {
            // Reset start time for next recording segment
            recordingStartTime = Clock.System.now().toEpochMilliseconds()

            audioRepository.resumeRecording()
                .onFailure { e ->
                    _uiState.update {
                        it.copy(error = e.message ?: "Failed to resume recording")
                    }
                }
        }
    }

    fun updateRecordingName(name: String) {
        _uiState.update { it.copy(recordingName = name) }
    }

    fun toggleAIVoiceClarity(enabled: Boolean) {
        _uiState.update { it.copy(applyAIVoiceClarity = enabled) }
    }

    fun toggleNormalization(enabled: Boolean) {
        _uiState.update { it.copy(applyNormalization = enabled) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun resetSavedState() {
        _uiState.update { it.copy(savedSuccessfully = false) }
    }
}
