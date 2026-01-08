package com.voithenticity.shared.data.datasource

import android.content.Context
import android.media.MediaPlayer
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

actual class AudioPlayer(
    private val context: Context
) {
    private var mediaPlayer: MediaPlayer? = null
    private var positionUpdateJob: Job? = null

    private val _isPlaying = MutableStateFlow(false)
    actual val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPosition = MutableStateFlow(0L)
    actual val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    actual val duration: StateFlow<Long> = _duration.asStateFlow()

    actual suspend fun play(filePath: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            release()

            mediaPlayer = MediaPlayer().apply {
                setDataSource(filePath)
                prepare()
                start()
            }

            _duration.value = mediaPlayer?.duration?.toLong() ?: 0L
            _isPlaying.value = true

            mediaPlayer?.setOnCompletionListener {
                _isPlaying.value = false
                _currentPosition.value = 0L
            }

            startPositionUpdates()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun pause(): Result<Unit> = withContext(Dispatchers.Main) {
        try {
            mediaPlayer?.pause()
            _isPlaying.value = false
            positionUpdateJob?.cancel()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun stop(): Result<Unit> = withContext(Dispatchers.Main) {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.prepare()
            mediaPlayer?.seekTo(0)
            _isPlaying.value = false
            _currentPosition.value = 0L
            positionUpdateJob?.cancel()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun seekTo(positionMs: Long): Result<Unit> = withContext(Dispatchers.Main) {
        try {
            mediaPlayer?.seekTo(positionMs.toInt())
            _currentPosition.value = positionMs
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun startPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = CoroutineScope(Dispatchers.Main).launch {
            while (isActive && _isPlaying.value) {
                _currentPosition.value = mediaPlayer?.currentPosition?.toLong() ?: 0L
                delay(100)
            }
        }
    }

    actual fun release() {
        positionUpdateJob?.cancel()
        mediaPlayer?.release()
        mediaPlayer = null
        _isPlaying.value = false
        _currentPosition.value = 0L
        _duration.value = 0L
    }
}
