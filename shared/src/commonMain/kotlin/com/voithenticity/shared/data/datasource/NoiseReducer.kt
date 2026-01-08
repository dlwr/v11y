package com.voithenticity.shared.data.datasource

interface NoiseReducer {
    suspend fun initialize(): Result<Unit>
    suspend fun processAudio(inputPath: String, outputPath: String): Result<String>
    suspend fun processChunk(audioData: FloatArray): FloatArray
    fun release()
}
