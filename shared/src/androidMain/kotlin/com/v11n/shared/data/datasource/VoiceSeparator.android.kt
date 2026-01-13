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

private const val TAG = "VoiceSeparator"

/**
 * Android implementation of voice separation using UVR MDX-Net model.
 * MDX-Net extracts vocals from audio, removing background sounds.
 */
class AndroidVoiceSeparator(
    private val context: Context
) : VoiceSeparator {

    private var ortEnvironment: OrtEnvironment? = null
    private var ortSession: OrtSession? = null

    // MDX-Net parameters
    // Based on UVR_MDXNET_9482 model - expects input shape [batch, 4, 2048, 256]
    private val sampleRate = 44100  // MDX-Net models typically use 44.1kHz
    private val nFft = 4096
    private val hopLength = 1024
    private val dimF = 2048  // Model expects 2048 frequency bins
    private val dimT = 256   // Time frames per chunk
    private val numBins = nFft / 2 + 1  // 2049

    override suspend fun initialize(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Initializing ONNX Runtime for Voice Separation...")
            ortEnvironment = OrtEnvironment.getEnvironment()

            // Load model from assets
            Log.d(TAG, "Loading UVR MDX-Net model from assets...")
            val modelBytes = context.assets.open("models/UVR_MDXNET_9482.onnx").readBytes()
            Log.d(TAG, "Model loaded: ${modelBytes.size} bytes")

            val sessionOptions = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }

            ortSession = ortEnvironment?.createSession(modelBytes, sessionOptions)
            Log.d(TAG, "ONNX session created successfully")

            // Log input/output info
            ortSession?.let { session ->
                Log.d(TAG, "Model inputs: ${session.inputNames}")
                Log.d(TAG, "Model outputs: ${session.outputNames}")
                session.inputInfo.forEach { (name, info) ->
                    Log.d(TAG, "Input '$name': ${info.info}")
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize VoiceSeparator", e)
            Result.failure(e)
        }
    }

    override suspend fun separateVoice(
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
                        initResult.exceptionOrNull() ?: Exception("Failed to initialize VoiceSeparator")
                    )
                }
            }

            val inputFile = File(inputPath)
            val outputFile = File(outputPath)

            Log.d(TAG, "Separating voice: $inputPath -> $outputPath")
            Log.d(TAG, "Input file size: ${inputFile.length()} bytes")

            // Read entire audio file (assuming mono 16-bit PCM at 48kHz)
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

            // Resample from 48kHz to 44.1kHz if needed
            val resampledAudio = resampleAudio(audioSamples, 48000, sampleRate)
            Log.d(TAG, "Resampled to ${resampledAudio.size} samples at ${sampleRate}Hz")

            // Process audio through MDX-Net
            val processedSamples = processWithMDXNet(resampledAudio)

            Log.d(TAG, "Processed ${processedSamples.size} samples")

            // Resample back to 48kHz
            val outputSamples = resampleAudio(processedSamples, sampleRate, 48000)

            // Convert back to bytes
            val outputBuffer = ByteBuffer.allocate(outputSamples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (sample in outputSamples) {
                val clampedSample = sample.coerceIn(-1f, 1f)
                outputBuffer.putShort((clampedSample * Short.MAX_VALUE).toInt().toShort())
            }

            val outputStream = FileOutputStream(outputFile)
            outputStream.write(outputBuffer.array())
            outputStream.close()

            Log.d(TAG, "Voice separation complete")
            Log.d(TAG, "Output file size: ${outputFile.length()} bytes")

            Result.success(outputPath)
        } catch (e: Exception) {
            Log.e(TAG, "Error during voice separation", e)
            Result.failure(e)
        }
    }

    private fun processWithMDXNet(audioSamples: FloatArray): FloatArray {
        val session = ortSession
        val env = ortEnvironment

        if (session == null || env == null) {
            Log.w(TAG, "processWithMDXNet called but session not initialized")
            return audioSamples
        }

        try {
            // Calculate chunk size in samples
            // Each chunk processes dimT frames
            val chunkSamples = hopLength * (dimT - 1) + nFft
            val overlap = chunkSamples / 2

            Log.d(TAG, "Chunk size: $chunkSamples samples, overlap: $overlap")

            // Pad audio for processing
            val numChunks = if (audioSamples.size <= chunkSamples) 1
                           else (audioSamples.size - overlap) / (chunkSamples - overlap) + 1
            val paddedLength = numChunks * (chunkSamples - overlap) + overlap
            val paddedAudio = FloatArray(paddedLength.coerceAtLeast(chunkSamples))
            audioSamples.copyInto(paddedAudio)

            Log.d(TAG, "Audio: ${audioSamples.size} samples, padded to ${paddedAudio.size}, numChunks=$numChunks")

            val outputAudio = FloatArray(paddedAudio.size)
            val outputWeight = FloatArray(paddedAudio.size)

            // Process in chunks
            var chunkStart = 0
            var chunkCount = 0
            Log.d(TAG, "Starting chunk processing loop...")
            while (chunkStart + chunkSamples <= paddedAudio.size) {
                Log.d(TAG, "Processing chunk ${chunkCount + 1}: start=$chunkStart")
                val chunk = paddedAudio.sliceArray(chunkStart until chunkStart + chunkSamples)
                val processedChunk = processChunk(chunk, session, env)
                Log.d(TAG, "Chunk ${chunkCount + 1} processed")

                // Overlap-add
                val fadeLen = overlap
                for (i in processedChunk.indices) {
                    val idx = chunkStart + i
                    if (idx < outputAudio.size) {
                        // Apply triangular window for smooth blending
                        val weight = if (i < fadeLen) {
                            i.toFloat() / fadeLen
                        } else if (i >= processedChunk.size - fadeLen) {
                            (processedChunk.size - i).toFloat() / fadeLen
                        } else {
                            1f
                        }
                        outputAudio[idx] += processedChunk[i] * weight
                        outputWeight[idx] += weight
                    }
                }

                chunkStart += chunkSamples - overlap
                chunkCount++

                if (chunkCount % 10 == 0) {
                    Log.d(TAG, "Processed $chunkCount chunks...")
                }
            }

            // Normalize by weights
            for (i in outputAudio.indices) {
                if (outputWeight[i] > 0.01f) {
                    outputAudio[i] /= outputWeight[i]
                }
            }

            Log.d(TAG, "Total chunks processed: $chunkCount")

            return outputAudio.copyOf(audioSamples.size)
        } catch (e: Exception) {
            Log.e(TAG, "Error in processWithMDXNet", e)
            return audioSamples
        }
    }

    // Debug flag: set to true to bypass model and test STFT/ISTFT only
    private val debugBypassModel = false

    private fun processChunk(
        chunk: FloatArray,
        session: OrtSession,
        env: OrtEnvironment
    ): FloatArray {
        // Compute STFT
        val window = createHannWindow(nFft)
        val numFrames = (chunk.size - nFft) / hopLength + 1

        // STFT output: complex spectrogram [frames, bins]
        val stftReal = Array(numFrames) { FloatArray(numBins) }
        val stftImag = Array(numFrames) { FloatArray(numBins) }

        for (frameIdx in 0 until numFrames) {
            val startIdx = frameIdx * hopLength
            val frame = FloatArray(nFft)

            // Apply window
            for (i in 0 until nFft) {
                if (startIdx + i < chunk.size) {
                    frame[i] = chunk[startIdx + i] * window[i]
                }
            }

            // Compute FFT
            val (real, imag) = computeFFT(frame)

            // Store positive frequencies
            for (k in 0 until numBins) {
                stftReal[frameIdx][k] = real[k]
                stftImag[frameIdx][k] = imag[k]
            }
        }

        // Debug: bypass model to test STFT/ISTFT roundtrip
        if (debugBypassModel) {
            Log.d(TAG, "DEBUG: Bypassing model, testing STFT/ISTFT only")
            return reconstructFromSTFT(stftReal, stftImag, numFrames, chunk.size, window)
        }

        // Prepare input tensor for MDX-Net
        // Input shape: [batch=1, channels=4, freq=dimF, time=dimT]
        // Channels: [left_real, left_imag, right_real, right_imag] for stereo
        // For mono: we duplicate channels or use [real, imag, real, imag]

        val useDimT = minOf(dimT, numFrames)
        val useDimF = minOf(dimF, numBins)

        // Create input tensor - 4 channels (treating mono as stereo)
        // Model expects shape [batch, channel, freq, time]
        val inputData = FloatArray(1 * 4 * useDimF * useDimT)

        Log.d(TAG, "Creating input tensor: shape=[1, 4, $useDimF, $useDimT], numFrames=$numFrames")

        for (f in 0 until useDimF) {
            for (t in 0 until useDimT) {
                val idx = f * useDimT + t  // Layout: [freq, time] within each channel
                // Channel 0 & 2: real (left & right same for mono)
                inputData[0 * useDimF * useDimT + idx] = stftReal[t][f]
                inputData[2 * useDimF * useDimT + idx] = stftReal[t][f]
                // Channel 1 & 3: imag (left & right same for mono)
                inputData[1 * useDimF * useDimT + idx] = stftImag[t][f]
                inputData[3 * useDimF * useDimT + idx] = stftImag[t][f]
            }
        }

        val inputShape = longArrayOf(1, 4, useDimF.toLong(), useDimT.toLong())
        val inputTensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(inputData),
            inputShape
        )

        // Run inference
        Log.d(TAG, "Running model inference...")
        val outputs = session.run(mapOf("input" to inputTensor))
        Log.d(TAG, "Model inference complete")

        // Get output - shape should be [1, 4, dimF, dimT] (vocal spectrogram)
        val outputTensor = outputs.get(0)
        Log.d(TAG, "Output tensor info: ${outputTensor.info}")

        @Suppress("UNCHECKED_CAST")
        val outputArray = outputTensor.value as Array<Array<Array<FloatArray>>>
        val output = outputArray[0]
        Log.d(TAG, "Output shape: [${outputArray.size}, ${output.size}, ${output[0].size}, ${output[0][0].size}]")

        outputs.close()
        inputTensor.close()

        // Extract vocal spectrogram using model output as complex ratio mask
        // Output layout: [channel, freq, time]
        // MDX-Net outputs separated spectrogram - apply as mask to original
        val vocalReal = Array(useDimT) { FloatArray(numBins) }
        val vocalImag = Array(useDimT) { FloatArray(numBins) }

        Log.d(TAG, "Applying model output as mask...")

        // First, find the max magnitude in model output for normalization check
        var maxOutMag = 0f
        var maxInMag = 0f
        for (t in 0 until minOf(10, useDimT)) {
            for (f in 0 until minOf(100, useDimF)) {
                val outReal = (output[0][f][t] + output[2][f][t]) / 2f
                val outImag = (output[1][f][t] + output[3][f][t]) / 2f
                val outMag = sqrt(outReal * outReal + outImag * outImag)
                if (outMag > maxOutMag) maxOutMag = outMag

                val inMag = sqrt(stftReal[t][f] * stftReal[t][f] + stftImag[t][f] * stftImag[t][f])
                if (inMag > maxInMag) maxInMag = inMag
            }
        }
        Log.d(TAG, "Max input magnitude: $maxInMag, max output magnitude: $maxOutMag")

        for (t in 0 until useDimT) {
            for (f in 0 until useDimF) {
                // output[channel][freq][time]
                // Get model output (average left and right channels)
                val outReal = (output[0][f][t] + output[2][f][t]) / 2f
                val outImag = (output[1][f][t] + output[3][f][t]) / 2f

                // Use model output directly
                vocalReal[t][f] = outReal
                vocalImag[t][f] = outImag
            }
            // Fill remaining frequencies with zeros (high frequencies not in model)
            for (f in useDimF until numBins) {
                vocalReal[t][f] = 0f
                vocalImag[t][f] = 0f
            }
        }
        Log.d(TAG, "Vocal spectrogram extracted")

        // Inverse STFT to reconstruct audio
        return reconstructFromSTFT(vocalReal, vocalImag, useDimT, chunk.size, window)
    }

    private fun reconstructFromSTFT(
        stftReal: Array<FloatArray>,
        stftImag: Array<FloatArray>,
        numFrames: Int,
        outputSize: Int,
        window: FloatArray
    ): FloatArray {
        val outputChunk = FloatArray(outputSize)
        val outputWindow = FloatArray(outputSize)

        for (frameIdx in 0 until numFrames) {
            // Prepare full spectrum for IFFT (mirror for negative frequencies)
            val fullReal = FloatArray(nFft)
            val fullImag = FloatArray(nFft)

            for (k in 0 until numBins) {
                fullReal[k] = stftReal[frameIdx][k]
                fullImag[k] = stftImag[frameIdx][k]

                // Mirror for negative frequencies (except DC and Nyquist)
                if (k > 0 && k < numBins - 1) {
                    fullReal[nFft - k] = fullReal[k]
                    fullImag[nFft - k] = -fullImag[k]
                }
            }

            // Compute inverse FFT
            val timeFrame = computeIFFT(fullReal, fullImag)

            // Overlap-add with window
            val startIdx = frameIdx * hopLength
            for (i in 0 until nFft) {
                if (startIdx + i < outputChunk.size) {
                    outputChunk[startIdx + i] += timeFrame[i] * window[i]
                    outputWindow[startIdx + i] += window[i] * window[i]
                }
            }
        }

        // Normalize by window
        for (i in outputChunk.indices) {
            if (outputWindow[i] > 1e-8f) {
                outputChunk[i] /= outputWindow[i]
            }
        }

        return outputChunk
    }

    private fun resampleAudio(input: FloatArray, fromRate: Int, toRate: Int): FloatArray {
        if (fromRate == toRate) return input

        val ratio = toRate.toFloat() / fromRate
        val outputLength = (input.size * ratio).toInt()
        val output = FloatArray(outputLength)

        for (i in output.indices) {
            val srcIdx = i / ratio
            val srcIdxInt = srcIdx.toInt()
            val frac = srcIdx - srcIdxInt

            if (srcIdxInt + 1 < input.size) {
                // Linear interpolation
                output[i] = input[srcIdxInt] * (1 - frac) + input[srcIdxInt + 1] * frac
            } else if (srcIdxInt < input.size) {
                output[i] = input[srcIdxInt]
            }
        }

        return output
    }

    private fun createHannWindow(size: Int): FloatArray {
        return FloatArray(size) { n ->
            (0.5f * (1 - cos(2 * PI.toFloat() * n / (size - 1)))).toFloat()
        }
    }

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

        // Scale and return real part
        return FloatArray(n) { inputReal[it] / n }
    }

    override fun release() {
        ortSession?.close()
        ortEnvironment?.close()
        ortSession = null
        ortEnvironment = null
    }
}

fun createVoiceSeparator(context: Context): VoiceSeparator = AndroidVoiceSeparator(context)
