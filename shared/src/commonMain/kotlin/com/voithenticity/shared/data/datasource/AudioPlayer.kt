package com.voithenticity.shared.data.datasource

import kotlinx.coroutines.flow.StateFlow

expect class AudioPlayer {
    val isPlaying: StateFlow<Boolean>
    val currentPosition: StateFlow<Long>
    val duration: StateFlow<Long>

    suspend fun play(filePath: String): Result<Unit>
    suspend fun pause(): Result<Unit>
    suspend fun stop(): Result<Unit>
    suspend fun seekTo(positionMs: Long): Result<Unit>
    fun release()
}
