package com.voithenticity.shared.data.repository

import com.voithenticity.shared.data.datasource.AudioPlayer
import com.voithenticity.shared.data.datasource.AudioRecorder
import com.voithenticity.shared.data.datasource.FileStorage
import com.voithenticity.shared.data.datasource.NoiseReducer
import com.voithenticity.shared.domain.model.AudioFormat
import com.voithenticity.shared.domain.model.Recording
import com.voithenticity.shared.domain.model.RecordingState
import com.voithenticity.shared.domain.repository.AudioRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.Clock

class AudioRepositoryImpl(
    private val audioRecorder: AudioRecorder,
    private val audioPlayer: AudioPlayer,
    private val noiseReducer: NoiseReducer,
    private val fileStorage: FileStorage
) : AudioRepository {

    private val _recordingState = MutableStateFlow<RecordingState>(RecordingState.Idle)
    override val recordingState: StateFlow<RecordingState> = _recordingState.asStateFlow()

    override val audioAmplitude: Flow<Float> = audioRecorder.amplitude

    private var currentRecordingPath: String? = null
    private var recordingStartTime: Long = 0L

    override suspend fun startRecording(format: AudioFormat): Result<Unit> {
        val timestamp = Clock.System.now().toEpochMilliseconds()
        val fileName = "recording_$timestamp.pcm"
        currentRecordingPath = fileStorage.generateRecordingPath(fileName)
        recordingStartTime = timestamp

        return audioRecorder.startRecording(format, currentRecordingPath!!).also {
            if (it.isSuccess) {
                _recordingState.value = RecordingState.Recording
            } else {
                _recordingState.value = RecordingState.Error(it.exceptionOrNull()?.message ?: "Unknown error")
            }
        }
    }

    override suspend fun stopRecording(): Result<Recording> {
        return audioRecorder.stopRecording().mapCatching { filePath ->
            _recordingState.value = RecordingState.Idle
            val duration = Clock.System.now().toEpochMilliseconds() - recordingStartTime
            val fileSize = fileStorage.getFileSize(filePath)

            Recording(
                id = recordingStartTime.toString(),
                name = "Recording ${formatTimestamp(recordingStartTime)}",
                filePath = filePath,
                duration = duration,
                createdAt = Clock.System.now(),
                fileSize = fileSize
            )
        }
    }

    override suspend fun pauseRecording(): Result<Unit> {
        return audioRecorder.pauseRecording().also {
            if (it.isSuccess) {
                _recordingState.value = RecordingState.Paused
            }
        }
    }

    override suspend fun resumeRecording(): Result<Unit> {
        return audioRecorder.resumeRecording().also {
            if (it.isSuccess) {
                _recordingState.value = RecordingState.Recording
            }
        }
    }

    override suspend fun applyNoiseReduction(recording: Recording): Result<Recording> {
        _recordingState.value = RecordingState.Processing(0f)

        val processedFileName = "processed_${recording.id}.pcm"
        val processedPath = fileStorage.generateRecordingPath(processedFileName)

        return noiseReducer.processAudio(recording.filePath, processedPath).map { outputPath ->
            _recordingState.value = RecordingState.Idle
            recording.copy(
                processedFilePath = outputPath,
                isNoiseReduced = true
            )
        }.onFailure {
            _recordingState.value = RecordingState.Error(it.message ?: "Noise reduction failed")
        }
    }

    override suspend fun playAudio(filePath: String): Result<Unit> {
        return audioPlayer.play(filePath)
    }

    override suspend fun pausePlayback(): Result<Unit> {
        return audioPlayer.pause()
    }

    override suspend fun stopPlayback(): Result<Unit> {
        return audioPlayer.stop()
    }

    override suspend fun seekTo(positionMs: Long): Result<Unit> {
        return audioPlayer.seekTo(positionMs)
    }

    override val playbackPosition: StateFlow<Long> = audioPlayer.currentPosition
    override val isPlaying: StateFlow<Boolean> = audioPlayer.isPlaying

    private fun formatTimestamp(timestamp: Long): String {
        // Simple formatting for recording name
        return timestamp.toString().takeLast(8)
    }
}
