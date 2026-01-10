package com.voithenticity.shared.fake

import com.voithenticity.shared.domain.model.AudioFormat
import com.voithenticity.shared.domain.model.Recording
import com.voithenticity.shared.domain.model.RecordingState
import com.voithenticity.shared.domain.repository.AudioRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.Clock

class FakeAudioRepository : AudioRepository {
    private val _recordingState = MutableStateFlow<RecordingState>(RecordingState.Idle)
    override val recordingState: StateFlow<RecordingState> = _recordingState.asStateFlow()

    private val _audioAmplitude = MutableSharedFlow<Float>(replay = 1)
    override val audioAmplitude: Flow<Float> = _audioAmplitude

    private val _playbackPosition = MutableStateFlow(0L)
    override val playbackPosition: StateFlow<Long> = _playbackPosition.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    // Test control properties
    var startRecordingResult: Result<Unit> = Result.success(Unit)
    var stopRecordingResult: Result<Recording>? = null
    var pauseRecordingResult: Result<Unit> = Result.success(Unit)
    var resumeRecordingResult: Result<Unit> = Result.success(Unit)
    var applyNoiseReductionResult: ((Recording) -> Result<Recording>)? = null

    var startRecordingCalled = false
    var stopRecordingCalled = false
    var pauseRecordingCalled = false
    var resumeRecordingCalled = false

    override suspend fun startRecording(format: AudioFormat): Result<Unit> {
        startRecordingCalled = true
        return startRecordingResult.also {
            if (it.isSuccess) {
                _recordingState.value = RecordingState.Recording
            } else {
                _recordingState.value = RecordingState.Error(it.exceptionOrNull()?.message ?: "Unknown error")
            }
        }
    }

    override suspend fun stopRecording(): Result<Recording> {
        stopRecordingCalled = true
        val result = stopRecordingResult ?: Result.success(createTestRecording())
        if (result.isSuccess) {
            _recordingState.value = RecordingState.Idle
        }
        return result
    }

    override suspend fun pauseRecording(): Result<Unit> {
        pauseRecordingCalled = true
        return pauseRecordingResult.also {
            if (it.isSuccess) {
                _recordingState.value = RecordingState.Paused
            }
        }
    }

    override suspend fun resumeRecording(): Result<Unit> {
        resumeRecordingCalled = true
        return resumeRecordingResult.also {
            if (it.isSuccess) {
                _recordingState.value = RecordingState.Recording
            }
        }
    }

    override suspend fun applyNoiseReduction(recording: Recording): Result<Recording> {
        _recordingState.value = RecordingState.Processing(0f)
        val result = applyNoiseReductionResult?.invoke(recording)
            ?: Result.success(recording.copy(isNoiseReduced = true, processedFilePath = "/processed_${recording.id}.pcm"))
        _recordingState.value = RecordingState.Idle
        return result
    }

    override suspend fun playAudio(filePath: String): Result<Unit> {
        _isPlaying.value = true
        return Result.success(Unit)
    }

    override suspend fun pausePlayback(): Result<Unit> {
        _isPlaying.value = false
        return Result.success(Unit)
    }

    override suspend fun stopPlayback(): Result<Unit> {
        _isPlaying.value = false
        _playbackPosition.value = 0L
        return Result.success(Unit)
    }

    override suspend fun seekTo(positionMs: Long): Result<Unit> {
        _playbackPosition.value = positionMs
        return Result.success(Unit)
    }

    // Test helper functions
    suspend fun emitAmplitude(amplitude: Float) {
        _audioAmplitude.emit(amplitude)
    }

    fun setRecordingState(state: RecordingState) {
        _recordingState.value = state
    }

    private fun createTestRecording(): Recording {
        val now = Clock.System.now()
        return Recording(
            id = now.toEpochMilliseconds().toString(),
            name = "Test Recording",
            filePath = "/test/recording.pcm",
            duration = 5000L,
            createdAt = now,
            fileSize = 1024L
        )
    }
}
