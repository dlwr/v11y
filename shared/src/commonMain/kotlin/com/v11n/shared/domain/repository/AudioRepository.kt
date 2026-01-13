package com.v11n.shared.domain.repository

import com.v11n.shared.domain.model.AudioFormat
import com.v11n.shared.domain.model.Recording
import com.v11n.shared.domain.model.RecordingState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface AudioRepository {
    val recordingState: StateFlow<RecordingState>
    val audioAmplitude: Flow<Float>

    suspend fun startRecording(format: AudioFormat = AudioFormat()): Result<Unit>
    suspend fun stopRecording(): Result<Recording>
    suspend fun pauseRecording(): Result<Unit>
    suspend fun resumeRecording(): Result<Unit>

    suspend fun applyNoiseReduction(recording: Recording): Result<Recording>
    suspend fun applyVoiceSeparation(recording: Recording): Result<Recording>
    suspend fun applyNormalization(recording: Recording, targetLufs: Float = -16f): Result<Recording>

    suspend fun playAudio(filePath: String): Result<Unit>
    suspend fun pausePlayback(): Result<Unit>
    suspend fun stopPlayback(): Result<Unit>
    suspend fun seekTo(positionMs: Long): Result<Unit>

    val playbackPosition: StateFlow<Long>
    val isPlaying: StateFlow<Boolean>
}
