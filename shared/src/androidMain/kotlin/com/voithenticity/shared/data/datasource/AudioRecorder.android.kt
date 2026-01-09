package com.voithenticity.shared.data.datasource

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.voithenticity.shared.domain.model.AudioFormat as AppAudioFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

actual class AudioRecorder(
    private val context: Context
) {
    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var outputFile: File? = null

    private val _isRecording = MutableStateFlow(false)
    actual val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _amplitude = MutableSharedFlow<Float>(replay = 1)
    actual val amplitude: Flow<Float> = _amplitude

    // Permission is checked in RecordingScreen before calling this method
    @SuppressLint("MissingPermission")
    actual suspend fun startRecording(
        format: AppAudioFormat,
        outputPath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val channelConfig = AudioFormat.CHANNEL_IN_MONO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT

            val bufferSize = AudioRecord.getMinBufferSize(
                format.sampleRate,
                channelConfig,
                audioFormat
            ) * 2

            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                format.sampleRate,
                channelConfig,
                audioFormat,
                bufferSize
            )

            outputFile = File(outputPath)
            val outputStream = FileOutputStream(outputFile)

            audioRecord?.startRecording()
            _isRecording.value = true
            _isPaused.value = false

            recordingJob = CoroutineScope(Dispatchers.IO).launch {
                val buffer = ShortArray(bufferSize / 2)
                while (isActive && _isRecording.value) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (read > 0) {
                        // Only write to file and emit amplitude when not paused
                        if (!_isPaused.value) {
                            // Write PCM data
                            val byteBuffer = ByteArray(read * 2)
                            for (i in 0 until read) {
                                byteBuffer[i * 2] = (buffer[i].toInt() and 0xFF).toByte()
                                byteBuffer[i * 2 + 1] = (buffer[i].toInt() shr 8).toByte()
                            }
                            outputStream.write(byteBuffer)

                            // Calculate amplitude for visualization
                            val maxAmplitude = buffer.take(read).maxOfOrNull { abs(it.toInt()) } ?: 0
                            _amplitude.emit(maxAmplitude.toFloat() / Short.MAX_VALUE)
                        } else {
                            // Emit zero amplitude when paused
                            _amplitude.emit(0f)
                        }
                    }
                }
                outputStream.close()
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun stopRecording(): Result<String> = withContext(Dispatchers.IO) {
        try {
            _isRecording.value = false
            _isPaused.value = false
            recordingJob?.cancelAndJoin()
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null

            Result.success(outputFile?.absolutePath ?: "")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun pauseRecording(): Result<Unit> {
        return try {
            _isPaused.value = true
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun resumeRecording(): Result<Unit> {
        return try {
            _isPaused.value = false
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual fun release() {
        _isRecording.value = false
        _isPaused.value = false
        audioRecord?.release()
        audioRecord = null
    }
}
