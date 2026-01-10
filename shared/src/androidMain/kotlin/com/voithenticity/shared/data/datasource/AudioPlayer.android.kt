package com.voithenticity.shared.data.datasource

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

actual class AudioPlayer(
    private val context: Context
) {
    private var audioTrack: AudioTrack? = null
    private var playbackJob: Job? = null
    private var positionUpdateJob: Job? = null

    private val _isPlaying = MutableStateFlow(false)
    actual val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPosition = MutableStateFlow(0L)
    actual val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    actual val duration: StateFlow<Long> = _duration.asStateFlow()

    // PCM format settings (matching AudioRecorder)
    private val sampleRate = 48000
    private val channelConfig = AudioFormat.CHANNEL_OUT_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val bytesPerSample = 2 // 16-bit = 2 bytes
    private val bytesPerSecond = sampleRate * bytesPerSample

    @Volatile
    private var currentFilePath: String? = null

    @Volatile
    private var isPaused = false

    @Volatile
    private var pausePosition = 0L

    actual suspend fun play(filePath: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // If resuming the same file from pause
            if (isPaused && currentFilePath == filePath) {
                resumePlayback()
                return@withContext Result.success(Unit)
            }

            // Stop any existing playback
            stopInternal()

            currentFilePath = filePath
            isPaused = false
            pausePosition = 0L

            val file = File(filePath)
            if (!file.exists()) {
                return@withContext Result.failure(Exception("File not found: $filePath"))
            }

            val fileSize = file.length()
            _duration.value = (fileSize * 1000) / bytesPerSecond

            val bufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfig, audioFormat) * 2

            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelConfig)
                        .setEncoding(audioFormat)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack?.play()
            _isPlaying.value = true

            startPlaybackJob(filePath, bufferSize, 0L)
            startPositionUpdates()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun startPlaybackJob(filePath: String, bufferSize: Int, startPosition: Long) {
        playbackJob?.cancel()
        playbackJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                FileInputStream(filePath).use { inputStream ->
                    // Skip to start position if resuming
                    if (startPosition > 0) {
                        val bytesToSkip = (startPosition * bytesPerSecond) / 1000
                        inputStream.skip(bytesToSkip)
                    }

                    val buffer = ByteArray(bufferSize)
                    var bytesRead: Int
                    var totalBytesRead = (startPosition * bytesPerSecond) / 1000

                    while (isActive && _isPlaying.value && !isPaused) {
                        bytesRead = inputStream.read(buffer)
                        if (bytesRead == -1) {
                            // End of file
                            break
                        }

                        audioTrack?.write(buffer, 0, bytesRead)
                        totalBytesRead += bytesRead
                        _currentPosition.value = (totalBytesRead * 1000) / bytesPerSecond
                    }

                    // Playback completed
                    if (!isPaused && isActive) {
                        withContext(Dispatchers.Main) {
                            _isPlaying.value = false
                            _currentPosition.value = 0L
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _isPlaying.value = false
                }
            }
        }
    }

    private fun resumePlayback() {
        val filePath = currentFilePath ?: return
        isPaused = false
        _isPlaying.value = true

        audioTrack?.play()

        val bufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfig, audioFormat) * 2
        startPlaybackJob(filePath, bufferSize, pausePosition)
        startPositionUpdates()
    }

    actual suspend fun pause(): Result<Unit> = withContext(Dispatchers.Main) {
        try {
            isPaused = true
            pausePosition = _currentPosition.value
            audioTrack?.pause()
            _isPlaying.value = false
            playbackJob?.cancel()
            positionUpdateJob?.cancel()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun stop(): Result<Unit> = withContext(Dispatchers.Main) {
        try {
            stopInternal()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun stopInternal() {
        isPaused = false
        pausePosition = 0L
        playbackJob?.cancel()
        positionUpdateJob?.cancel()
        audioTrack?.stop()
        audioTrack?.release()
        audioTrack = null
        _isPlaying.value = false
        _currentPosition.value = 0L
    }

    actual suspend fun seekTo(positionMs: Long): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val wasPlaying = _isPlaying.value
            val filePath = currentFilePath ?: return@withContext Result.failure(Exception("No file loaded"))

            // Stop current playback
            playbackJob?.cancel()
            audioTrack?.pause()
            audioTrack?.flush()

            _currentPosition.value = positionMs

            if (wasPlaying) {
                audioTrack?.play()
                val bufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfig, audioFormat) * 2
                startPlaybackJob(filePath, bufferSize, positionMs)
            } else {
                pausePosition = positionMs
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun startPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = CoroutineScope(Dispatchers.Main).launch {
            while (isActive && _isPlaying.value) {
                delay(100)
            }
        }
    }

    actual fun release() {
        stopInternal()
        currentFilePath = null
        _duration.value = 0L
    }
}
