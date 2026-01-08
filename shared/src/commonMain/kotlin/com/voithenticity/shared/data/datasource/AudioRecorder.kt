package com.voithenticity.shared.data.datasource

import com.voithenticity.shared.domain.model.AudioFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

expect class AudioRecorder {
    val isRecording: StateFlow<Boolean>
    val amplitude: Flow<Float>

    suspend fun startRecording(format: AudioFormat, outputPath: String): Result<Unit>
    suspend fun stopRecording(): Result<String>
    suspend fun pauseRecording(): Result<Unit>
    suspend fun resumeRecording(): Result<Unit>
    fun release()
}
