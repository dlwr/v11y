package com.v11n.shared.data.datasource

/**
 * Interface for voice separation/isolation.
 * Extracts voice from audio, removing background sounds, music, etc.
 */
interface VoiceSeparator {
    suspend fun initialize(): Result<Unit>
    suspend fun separateVoice(inputPath: String, outputPath: String): Result<String>
    fun release()
}
