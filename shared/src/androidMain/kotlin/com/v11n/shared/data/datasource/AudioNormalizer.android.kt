package com.v11n.shared.data.datasource

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

private const val TAG = "AudioNormalizer"

/**
 * Android implementation of audio normalizer using LUFS measurement.
 * Implements simplified ITU-R BS.1770-4 loudness measurement.
 */
class AndroidAudioNormalizer : AudioNormalizer {

    private val sampleRate = 48000
    private val blockSize = (sampleRate * 0.4).toInt() // 400ms blocks
    private val hopSize = (sampleRate * 0.1).toInt() // 75% overlap (100ms hop)

    override suspend fun normalize(
        inputPath: String,
        outputPath: String,
        targetLufs: Float
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Normalizing audio: $inputPath -> $outputPath, target: $targetLufs LUFS")

            // Read audio file
            val inputFile = File(inputPath)
            val audioBytes = FileInputStream(inputFile).use { it.readBytes() }
            val numSamples = audioBytes.size / 2
            val samples = FloatArray(numSamples)

            // Convert bytes to float samples
            val byteBuffer = ByteBuffer.wrap(audioBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until numSamples) {
                samples[i] = byteBuffer.short.toFloat() / Short.MAX_VALUE
            }

            Log.d(TAG, "Loaded $numSamples samples")

            // Measure current loudness
            val currentLufs = measureLufs(samples)
            Log.d(TAG, "Current loudness: $currentLufs LUFS")

            if (currentLufs.isNaN() || currentLufs.isInfinite()) {
                Log.w(TAG, "Invalid loudness measurement, skipping normalization")
                // Copy input to output unchanged
                inputFile.copyTo(File(outputPath), overwrite = true)
                return@withContext Result.success(outputPath)
            }

            // Calculate gain needed
            val gainDb = targetLufs - currentLufs
            val gainLinear = 10f.pow(gainDb / 20f)

            Log.d(TAG, "Applying gain: $gainDb dB (linear: $gainLinear)")

            // Apply gain with soft limiting to prevent clipping
            val normalizedSamples = FloatArray(numSamples)
            for (i in 0 until numSamples) {
                val amplified = samples[i] * gainLinear
                // Soft limiting using tanh-like function
                normalizedSamples[i] = softLimit(amplified)
            }

            // Convert back to bytes
            val outputBuffer = ByteBuffer.allocate(numSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (sample in normalizedSamples) {
                val clampedSample = sample.coerceIn(-1f, 1f)
                outputBuffer.putShort((clampedSample * Short.MAX_VALUE).toInt().toShort())
            }

            // Write output file
            FileOutputStream(File(outputPath)).use { it.write(outputBuffer.array()) }

            // Verify output loudness
            val outputLufs = measureLufs(normalizedSamples)
            Log.d(TAG, "Output loudness: $outputLufs LUFS (target: $targetLufs)")

            Result.success(outputPath)
        } catch (e: Exception) {
            Log.e(TAG, "Error during normalization", e)
            Result.failure(e)
        }
    }

    override suspend fun measureLoudness(inputPath: String): Result<Float> = withContext(Dispatchers.IO) {
        try {
            val inputFile = File(inputPath)
            val audioBytes = FileInputStream(inputFile).use { it.readBytes() }
            val numSamples = audioBytes.size / 2
            val samples = FloatArray(numSamples)

            val byteBuffer = ByteBuffer.wrap(audioBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until numSamples) {
                samples[i] = byteBuffer.short.toFloat() / Short.MAX_VALUE
            }

            val lufs = measureLufs(samples)
            Result.success(lufs)
        } catch (e: Exception) {
            Log.e(TAG, "Error measuring loudness", e)
            Result.failure(e)
        }
    }

    /**
     * Measure loudness in LUFS using simplified ITU-R BS.1770-4 algorithm.
     * Steps:
     * 1. Apply K-weighting filter (simplified as high-shelf + high-pass)
     * 2. Calculate mean square for 400ms blocks
     * 3. Apply gating (-70 LUFS absolute, -10 LU relative)
     * 4. Calculate integrated loudness
     */
    private fun measureLufs(samples: FloatArray): Float {
        if (samples.isEmpty()) return Float.NEGATIVE_INFINITY

        // Step 1: Apply K-weighting (simplified version)
        val kWeighted = applyKWeighting(samples)

        // Step 2: Calculate block loudness values
        val blockLoudness = mutableListOf<Float>()
        var position = 0

        while (position + blockSize <= kWeighted.size) {
            var sumSquares = 0.0
            for (i in 0 until blockSize) {
                val sample = kWeighted[position + i].toDouble()
                sumSquares += sample * sample
            }
            val meanSquare = sumSquares / blockSize
            val loudness = -0.691 + 10 * log10(meanSquare + 1e-10)
            blockLoudness.add(loudness.toFloat())
            position += hopSize
        }

        if (blockLoudness.isEmpty()) return Float.NEGATIVE_INFINITY

        // Step 3: Absolute gating at -70 LUFS
        val absoluteThreshold = -70f
        val gatedBlocks = blockLoudness.filter { it > absoluteThreshold }

        if (gatedBlocks.isEmpty()) return Float.NEGATIVE_INFINITY

        // Calculate average loudness of gated blocks
        val avgLoudness = gatedBlocks.average().toFloat()

        // Step 4: Relative gating at -10 LU below average
        val relativeThreshold = avgLoudness - 10f
        val finalBlocks = gatedBlocks.filter { it > relativeThreshold }

        if (finalBlocks.isEmpty()) return Float.NEGATIVE_INFINITY

        // Calculate final integrated loudness
        // Convert back to linear, average, then back to dB
        var sumLinear = 0.0
        for (block in finalBlocks) {
            sumLinear += 10.0.pow((block + 0.691) / 10.0)
        }
        val avgLinear = sumLinear / finalBlocks.size

        return (-0.691 + 10 * log10(avgLinear)).toFloat()
    }

    /**
     * Simplified K-weighting filter.
     * Combines high-shelf boost at 1.5kHz and high-pass at 60Hz.
     */
    private fun applyKWeighting(samples: FloatArray): FloatArray {
        val output = FloatArray(samples.size)

        // High-shelf filter coefficients (simplified, boost high frequencies)
        // This is a simplified version - full implementation would use biquad filters
        val highShelfGain = 1.5f // Boost high frequencies

        // Simple first-order high-pass filter at ~60Hz
        val rc = 1f / (2f * Math.PI.toFloat() * 60f)
        val dt = 1f / sampleRate
        val alpha = rc / (rc + dt)

        var prevInput = 0f
        var prevOutput = 0f

        for (i in samples.indices) {
            // High-pass filter
            val highPassed = alpha * (prevOutput + samples[i] - prevInput)
            prevInput = samples[i]
            prevOutput = highPassed

            // Simple high-frequency emphasis (approximation of K-weighting shelf)
            // Using a simple difference to emphasize high frequencies
            val highEmphasis = if (i > 0) {
                highPassed + (highPassed - output.getOrElse(i - 1) { 0f }) * 0.3f
            } else {
                highPassed
            }

            output[i] = highEmphasis * highShelfGain
        }

        return output
    }

    /**
     * Soft limiting function to prevent harsh clipping.
     * Uses a tanh-like curve for smooth saturation.
     */
    private fun softLimit(x: Float): Float {
        return when {
            x > 0.9f -> 0.9f + 0.1f * tanh((x - 0.9f) * 10f)
            x < -0.9f -> -0.9f + 0.1f * tanh((x + 0.9f) * 10f)
            else -> x
        }
    }

    private fun tanh(x: Float): Float {
        val e2x = kotlin.math.exp(2 * x)
        return (e2x - 1) / (e2x + 1)
    }
}

fun createAudioNormalizer(): AudioNormalizer = AndroidAudioNormalizer()
