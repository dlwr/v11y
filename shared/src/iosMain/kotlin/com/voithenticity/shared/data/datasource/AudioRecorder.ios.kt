package com.voithenticity.shared.data.datasource

import com.voithenticity.shared.domain.model.AudioFormat as AppAudioFormat
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFile
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVLinearPCMBitDepthKey
import platform.AVFAudio.AVLinearPCMIsBigEndianKey
import platform.AVFAudio.AVLinearPCMIsFloatKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFAudio.setActive
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.Foundation.NSURL
import kotlin.math.abs

@OptIn(ExperimentalForeignApi::class)
actual class AudioRecorder {
    private var audioEngine: AVAudioEngine? = null
    private var outputFileURL: NSURL? = null
    private var audioFile: AVAudioFile? = null

    private val _isRecording = MutableStateFlow(false)
    actual val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isPaused = MutableStateFlow(false)

    private val _amplitude = MutableSharedFlow<Float>(replay = 1)
    actual val amplitude: Flow<Float> = _amplitude

    actual suspend fun startRecording(
        format: AppAudioFormat,
        outputPath: String
    ): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            val session = AVAudioSession.sharedInstance()
            session.setCategory(AVAudioSessionCategoryPlayAndRecord, null)
            session.setActive(true, null)

            audioEngine = AVAudioEngine()
            val inputNode = audioEngine?.inputNode
                ?: return@withContext Result.failure(Exception("Failed to get input node"))

            val recordingFormat = inputNode.outputFormatForBus(0u)

            outputFileURL = NSURL.fileURLWithPath(outputPath)

            // Create audio file settings
            val settings = mapOf<Any?, Any?>(
                AVFormatIDKey to kAudioFormatLinearPCM,
                AVSampleRateKey to format.sampleRate.toDouble(),
                AVNumberOfChannelsKey to format.channels,
                AVLinearPCMBitDepthKey to format.bitDepth,
                AVLinearPCMIsFloatKey to false,
                AVLinearPCMIsBigEndianKey to false
            )

            audioFile = AVAudioFile(
                forWriting = outputFileURL!!,
                settings = settings,
                error = null
            )

            inputNode.installTapOnBus(
                bus = 0u,
                bufferSize = 4096u,
                format = recordingFormat
            ) { buffer: AVAudioPCMBuffer?, _ ->
                buffer?.let { pcmBuffer ->
                    // Skip processing when paused
                    if (_isPaused.value) {
                        CoroutineScope(Dispatchers.Default).launch {
                            _amplitude.emit(0f)
                        }
                        return@let
                    }

                    // Write to file
                    audioFile?.writeFromBuffer(pcmBuffer, null)

                    // Calculate amplitude from float channel data
                    val channelData = pcmBuffer.floatChannelData
                    if (channelData != null) {
                        val frameLength = pcmBuffer.frameLength.toInt()
                        if (frameLength > 0) {
                            // Get first channel data pointer
                            val samples = channelData[0]
                            if (samples != null) {
                                // Calculate max amplitude from samples
                                var maxAmplitude = 0f
                                val sampleCount = minOf(frameLength, 1024) // Limit for performance
                                for (i in 0 until sampleCount) {
                                    val sample = abs(samples[i])
                                    if (sample > maxAmplitude) {
                                        maxAmplitude = sample
                                    }
                                }
                                // Float audio samples are typically in range -1.0 to 1.0
                                val normalizedAmplitude = maxAmplitude.coerceIn(0f, 1f)
                                CoroutineScope(Dispatchers.Default).launch {
                                    _amplitude.emit(normalizedAmplitude)
                                }
                            }
                        }
                    }
                }
            }

            audioEngine?.prepare()
            audioEngine?.startAndReturnError(null)
            _isRecording.value = true
            _isPaused.value = false

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun stopRecording(): Result<String> = withContext(Dispatchers.Default) {
        try {
            audioEngine?.inputNode?.removeTapOnBus(0u)
            audioEngine?.stop()
            _isRecording.value = false
            _isPaused.value = false

            Result.success(outputFileURL?.path ?: "")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun pauseRecording(): Result<Unit> {
        _isPaused.value = true
        return Result.success(Unit)
    }

    actual suspend fun resumeRecording(): Result<Unit> {
        _isPaused.value = false
        return Result.success(Unit)
    }

    actual fun release() {
        audioEngine?.stop()
        audioEngine = null
        _isRecording.value = false
        _isPaused.value = false
    }
}
