package com.v11n.shared.data.datasource

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "NoiseReducer"

/**
 * Android implementation of noise reduction using NSNet2 model.
 * NSNet2 operates in the frequency domain using STFT.
 */
class AndroidNoiseReducer(
    private val context: Context
) : NoiseReducer {

    private var ortEnvironment: OrtEnvironment? = null
    private var ortSession: OrtSession? = null

    // NSNet2 parameters for 48kHz
    // Frame size: 20ms at 48kHz = 960 samples
    // FFT size: 1024 (gives 513 frequency bins)
    // Hop size: 480 samples (10ms, 50% overlap)
    private val sampleRate = 48000
    private val frameSizeMs = 20
    private val hopSizeMs = 10
    private val fftSize = 1024
    private val numBins = fftSize / 2 + 1 // 513
    private val frameSize = sampleRate * frameSizeMs / 1000 // 960
    private val hopSize = sampleRate * hopSizeMs / 1000 // 480

    override suspend fun initialize(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Initializing ONNX Runtime...")
            ortEnvironment = OrtEnvironment.getEnvironment()

            // Load model from assets
            Log.d(TAG, "Loading NSNet2 model from assets...")
            val modelBytes = context.assets.open("models/nsnet2-48k.onnx").readBytes()
            Log.d(TAG, "Model loaded: ${modelBytes.size} bytes")

            val sessionOptions = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }

            ortSession = ortEnvironment?.createSession(modelBytes, sessionOptions)
            Log.d(TAG, "ONNX session created successfully")

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize NoiseReducer", e)
            Result.failure(e)
        }
    }

    override suspend fun processAudio(
        inputPath: String,
        outputPath: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            // Auto-initialize if not already initialized
            if (ortSession == null) {
                Log.d(TAG, "Auto-initializing...")
                val initResult = initialize()
                if (initResult.isFailure) {
                    return@withContext Result.failure(
                        initResult.exceptionOrNull() ?: Exception("Failed to initialize NoiseReducer")
                    )
                }
            }

            val inputFile = File(inputPath)
            val outputFile = File(outputPath)

            Log.d(TAG, "Processing audio: $inputPath -> $outputPath")
            Log.d(TAG, "Input file size: ${inputFile.length()} bytes")

            // Read entire audio file
            val inputStream = FileInputStream(inputFile)
            val audioBytes = inputStream.readBytes()
            inputStream.close()

            val numSamples = audioBytes.size / 2
            val audioSamples = FloatArray(numSamples)

            // Convert bytes to float samples
            val byteBuffer = ByteBuffer.wrap(audioBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until numSamples) {
                audioSamples[i] = byteBuffer.short.toFloat() / Short.MAX_VALUE
            }

            Log.d(TAG, "Loaded $numSamples samples")

            // Process audio through NSNet2
            val processedSamples = processWithNSNet2(audioSamples)

            Log.d(TAG, "Processed ${processedSamples.size} samples")

            // Convert back to bytes
            val outputBuffer = ByteBuffer.allocate(processedSamples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (sample in processedSamples) {
                val clampedSample = sample.coerceIn(-1f, 1f)
                outputBuffer.putShort((clampedSample * Short.MAX_VALUE).toInt().toShort())
            }

            val outputStream = FileOutputStream(outputFile)
            outputStream.write(outputBuffer.array())
            outputStream.close()

            Log.d(TAG, "Noise reduction complete")
            Log.d(TAG, "Output file size: ${outputFile.length()} bytes")

            Result.success(outputPath)
        } catch (e: Exception) {
            Log.e(TAG, "Error during noise reduction", e)
            Result.failure(e)
        }
    }

    private fun processWithNSNet2(audioSamples: FloatArray): FloatArray {
        val session = ortSession
        val env = ortEnvironment

        if (session == null || env == null) {
            Log.w(TAG, "processWithNSNet2 called but session not initialized")
            return audioSamples
        }

        try {
            // Pad audio to ensure we can process complete frames
            val paddedLength = ((audioSamples.size - frameSize) / hopSize + 1) * hopSize + frameSize
            val paddedAudio = FloatArray(paddedLength)
            audioSamples.copyInto(paddedAudio)

            // Calculate number of frames
            val numFrames = (paddedLength - frameSize) / hopSize + 1
            Log.d(TAG, "Processing $numFrames frames")

            // STFT analysis - compute magnitude and phase for all frames
            val magnitudes = Array(numFrames) { FloatArray(numBins) }
            val phases = Array(numFrames) { FloatArray(numBins) }

            val window = createHannWindow(frameSize)

            for (frameIdx in 0 until numFrames) {
                val startIdx = frameIdx * hopSize
                val frame = FloatArray(fftSize)

                // Apply window to frame
                for (i in 0 until frameSize) {
                    if (startIdx + i < paddedAudio.size) {
                        frame[i] = paddedAudio[startIdx + i] * window[i]
                    }
                }

                // Compute FFT
                val (real, imag) = computeFFT(frame)

                // Extract magnitude and phase for positive frequencies
                for (k in 0 until numBins) {
                    val mag = sqrt(real[k] * real[k] + imag[k] * imag[k])
                    val phase = atan2(imag[k], real[k])
                    magnitudes[frameIdx][k] = mag
                    phases[frameIdx][k] = phase
                }
            }

            // Prepare input for NSNet2: log-power spectrum [1, numFrames, 513]
            // NSNet2 expects log(magnitude^2 + eps) = log-power spectrum
            val eps = 1e-8f
            val inputData = FloatArray(numFrames * numBins)
            for (f in 0 until numFrames) {
                for (b in 0 until numBins) {
                    val power = magnitudes[f][b] * magnitudes[f][b]
                    inputData[f * numBins + b] = kotlin.math.ln(power + eps)
                }
            }

            val inputShape = longArrayOf(1, numFrames.toLong(), numBins.toLong())
            val inputTensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(inputData),
                inputShape
            )

            Log.d(TAG, "Running NSNet2 inference...")
            val outputs = session.run(mapOf("input" to inputTensor))

            // Get output - NSNet2 outputs a mask (values 0-1)
            @Suppress("UNCHECKED_CAST")
            val outputArray = outputs.get(0).value as Array<Array<FloatArray>>
            val outputMask = outputArray[0]

            Log.d(TAG, "NSNet2 output: ${outputMask.size} frames, ${outputMask[0].size} bins")

            outputs.close()
            inputTensor.close()

            // Apply mask to original magnitudes and reconstruct with original phase
            val outputAudio = FloatArray(paddedLength)
            val outputWindow = FloatArray(paddedLength) // For overlap-add normalization

            for (frameIdx in 0 until numFrames) {
                // Apply mask to original magnitude (not log-power)
                val mask = outputMask[frameIdx]
                val real = FloatArray(fftSize)
                val imag = FloatArray(fftSize)

                for (k in 0 until numBins) {
                    // Clamp mask with minimum floor to preserve voice naturalness
                    // minMask prevents complete suppression which causes robotic artifacts
                    val minMask = 0.15f
                    val clampedMask = mask[k].coerceIn(minMask, 1f)
                    val enhancedMag = magnitudes[frameIdx][k] * clampedMask
                    val phase = phases[frameIdx][k]
                    real[k] = enhancedMag * cos(phase)
                    imag[k] = enhancedMag * sin(phase)

                    // Mirror for negative frequencies (except DC and Nyquist)
                    if (k > 0 && k < numBins - 1) {
                        real[fftSize - k] = real[k]
                        imag[fftSize - k] = -imag[k]
                    }
                }

                // Compute inverse FFT
                val timeFrame = computeIFFT(real, imag)

                // Overlap-add with window
                val startIdx = frameIdx * hopSize
                for (i in 0 until frameSize) {
                    if (startIdx + i < paddedLength) {
                        outputAudio[startIdx + i] += timeFrame[i] * window[i]
                        outputWindow[startIdx + i] += window[i] * window[i]
                    }
                }
            }

            // Normalize by overlap-add window
            for (i in outputAudio.indices) {
                if (outputWindow[i] > 1e-8f) {
                    outputAudio[i] /= outputWindow[i]
                }
            }

            // Return only the original length
            return outputAudio.copyOf(audioSamples.size)

        } catch (e: Exception) {
            Log.e(TAG, "Error in processWithNSNet2", e)
            return audioSamples
        }
    }

    private fun createHannWindow(size: Int): FloatArray {
        return FloatArray(size) { n ->
            (0.5f * (1 - cos(2 * PI.toFloat() * n / (size - 1)))).toFloat()
        }
    }

    /**
     * Cooley-Tukey FFT implementation (radix-2)
     * Expects input size to be a power of 2
     */
    private fun computeFFT(input: FloatArray): Pair<FloatArray, FloatArray> {
        val n = input.size
        val real = input.copyOf()
        val imag = FloatArray(n)

        // Bit-reversal permutation
        var j = 0
        for (i in 0 until n - 1) {
            if (i < j) {
                var temp = real[i]
                real[i] = real[j]
                real[j] = temp
                temp = imag[i]
                imag[i] = imag[j]
                imag[j] = temp
            }
            var k = n / 2
            while (k <= j) {
                j -= k
                k /= 2
            }
            j += k
        }

        // Cooley-Tukey iterative FFT
        var m = 2
        while (m <= n) {
            val wm = -2.0 * PI / m
            for (k in 0 until n step m) {
                var w = 0.0
                for (jj in 0 until m / 2) {
                    val cosW = cos(w).toFloat()
                    val sinW = sin(w).toFloat()
                    val tReal = cosW * real[k + jj + m / 2] - sinW * imag[k + jj + m / 2]
                    val tImag = sinW * real[k + jj + m / 2] + cosW * imag[k + jj + m / 2]
                    val uReal = real[k + jj]
                    val uImag = imag[k + jj]
                    real[k + jj] = uReal + tReal
                    imag[k + jj] = uImag + tImag
                    real[k + jj + m / 2] = uReal - tReal
                    imag[k + jj + m / 2] = uImag - tImag
                    w += wm
                }
            }
            m *= 2
        }

        return Pair(real, imag)
    }

    /**
     * Inverse FFT - conjugate, forward FFT, conjugate, scale
     */
    private fun computeIFFT(real: FloatArray, imag: FloatArray): FloatArray {
        val n = real.size
        val inputReal = real.copyOf()
        val inputImag = FloatArray(n) { -imag[it] } // Conjugate

        // Bit-reversal permutation
        var j = 0
        for (i in 0 until n - 1) {
            if (i < j) {
                var temp = inputReal[i]
                inputReal[i] = inputReal[j]
                inputReal[j] = temp
                temp = inputImag[i]
                inputImag[i] = inputImag[j]
                inputImag[j] = temp
            }
            var k = n / 2
            while (k <= j) {
                j -= k
                k /= 2
            }
            j += k
        }

        // Cooley-Tukey iterative FFT
        var m = 2
        while (m <= n) {
            val wm = -2.0 * PI / m
            for (k in 0 until n step m) {
                var w = 0.0
                for (jj in 0 until m / 2) {
                    val cosW = cos(w).toFloat()
                    val sinW = sin(w).toFloat()
                    val tReal = cosW * inputReal[k + jj + m / 2] - sinW * inputImag[k + jj + m / 2]
                    val tImag = sinW * inputReal[k + jj + m / 2] + cosW * inputImag[k + jj + m / 2]
                    val uReal = inputReal[k + jj]
                    val uImag = inputImag[k + jj]
                    inputReal[k + jj] = uReal + tReal
                    inputImag[k + jj] = uImag + tImag
                    inputReal[k + jj + m / 2] = uReal - tReal
                    inputImag[k + jj + m / 2] = uImag - tImag
                    w += wm
                }
            }
            m *= 2
        }

        // Scale and return real part (the imaginary part should be ~0 for real signals)
        return FloatArray(n) { inputReal[it] / n }
    }

    override suspend fun processChunk(audioData: FloatArray): FloatArray {
        // For streaming, we would need a different approach
        // This is a simplified implementation that returns the input unchanged
        // Real-time processing would require proper buffering and overlap-add
        Log.w(TAG, "processChunk not fully implemented for NSNet2")
        return audioData
    }

    override fun release() {
        ortSession?.close()
        ortEnvironment?.close()
        ortSession = null
        ortEnvironment = null
    }
}

fun createNoiseReducer(context: Context): NoiseReducer = AndroidNoiseReducer(context)
