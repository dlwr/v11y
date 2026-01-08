package com.voithenticity.shared.data.datasource

import kotlinx.cinterop.ExperimentalForeignApi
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
import platform.AVFAudio.AVAudioPlayer
import platform.Foundation.NSError
import platform.Foundation.NSURL

@OptIn(ExperimentalForeignApi::class)
actual class AudioPlayer {
    private var player: AVAudioPlayer? = null
    private var positionUpdateJob: Job? = null

    private val _isPlaying = MutableStateFlow(false)
    actual val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPosition = MutableStateFlow(0L)
    actual val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    actual val duration: StateFlow<Long> = _duration.asStateFlow()

    actual suspend fun play(filePath: String): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            release()

            val url = NSURL.fileURLWithPath(filePath)
            var error: NSError? = null

            player = AVAudioPlayer(contentsOfURL = url, error = null)
            player?.prepareToPlay()
            player?.play()

            _duration.value = ((player?.duration ?: 0.0) * 1000).toLong()
            _isPlaying.value = true

            startPositionUpdates()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun pause(): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            player?.pause()
            _isPlaying.value = false
            positionUpdateJob?.cancel()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun stop(): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            player?.stop()
            player?.currentTime = 0.0
            _isPlaying.value = false
            _currentPosition.value = 0L
            positionUpdateJob?.cancel()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    actual suspend fun seekTo(positionMs: Long): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            player?.currentTime = positionMs / 1000.0
            _currentPosition.value = positionMs
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun startPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = CoroutineScope(Dispatchers.Default).launch {
            while (isActive && _isPlaying.value) {
                _currentPosition.value = ((player?.currentTime ?: 0.0) * 1000).toLong()

                // Check if playback completed
                if (player?.isPlaying() == false && _isPlaying.value) {
                    _isPlaying.value = false
                    _currentPosition.value = 0L
                }

                delay(100)
            }
        }
    }

    actual fun release() {
        positionUpdateJob?.cancel()
        player?.stop()
        player = null
        _isPlaying.value = false
        _currentPosition.value = 0L
        _duration.value = 0L
    }
}
