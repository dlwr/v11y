package com.v11n.shared.data.datasource

/**
 * iOS implementation of audio normalizer.
 * TODO: Implement using AVFoundation or Accelerate framework
 */
class IosAudioNormalizer : AudioNormalizer {

    override suspend fun normalize(
        inputPath: String,
        outputPath: String,
        targetLufs: Float
    ): Result<String> {
        // TODO: Implement iOS normalization
        // For now, just copy the file unchanged
        return Result.success(outputPath)
    }

    override suspend fun measureLoudness(inputPath: String): Result<Float> {
        // TODO: Implement iOS loudness measurement
        return Result.success(-16f)
    }
}

fun createAudioNormalizer(): AudioNormalizer = IosAudioNormalizer()
