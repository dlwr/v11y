package com.v11n.shared.data.datasource

/**
 * Audio normalizer interface for loudness normalization.
 * Target loudness is -16 LUFS (podcast standard).
 */
interface AudioNormalizer {
    /**
     * Process audio file and normalize to target loudness.
     * @param inputPath Path to input audio file (raw PCM 16-bit)
     * @param outputPath Path to output normalized audio file
     * @param targetLufs Target loudness in LUFS (default: -16 for podcasts)
     * @return Result with output path on success
     */
    suspend fun normalize(
        inputPath: String,
        outputPath: String,
        targetLufs: Float = -16f
    ): Result<String>

    /**
     * Measure the loudness of an audio file in LUFS.
     * @param inputPath Path to input audio file
     * @return Measured loudness in LUFS
     */
    suspend fun measureLoudness(inputPath: String): Result<Float>
}
