package com.voithenticity.shared.data.datasource

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

class AndroidNoiseReducer(
    private val context: Context
) : NoiseReducer {

    private var ortEnvironment: OrtEnvironment? = null
    private var ortSession: OrtSession? = null

    // RNNoise frame size: 480 samples at 48kHz = 10ms
    private val frameSize = 480

    // GRU hidden states
    private var vadGruState = FloatArray(24)
    private var noiseGruState = FloatArray(48)
    private var denoiseGruState = FloatArray(96)

    override suspend fun initialize(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            ortEnvironment = OrtEnvironment.getEnvironment()

            // Load model from assets
            val modelBytes = context.assets.open("models/rnnoise.onnx").readBytes()

            val sessionOptions = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }

            ortSession = ortEnvironment?.createSession(modelBytes, sessionOptions)

            resetStates()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resetStates() {
        vadGruState = FloatArray(24)
        noiseGruState = FloatArray(48)
        denoiseGruState = FloatArray(96)
    }

    override suspend fun processAudio(
        inputPath: String,
        outputPath: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            resetStates()

            val inputFile = File(inputPath)
            val outputFile = File(outputPath)

            val inputStream = FileInputStream(inputFile)
            val outputStream = FileOutputStream(outputFile)

            val buffer = ByteArray(frameSize * 2) // 16-bit samples
            var bytesRead: Int

            while (inputStream.read(buffer).also { bytesRead = it } > 0) {
                // Convert bytes to float
                val shortBuffer = ByteBuffer.wrap(buffer)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .asShortBuffer()

                val floatData = FloatArray(frameSize)
                for (i in 0 until minOf(bytesRead / 2, frameSize)) {
                    floatData[i] = shortBuffer.get(i).toFloat() / Short.MAX_VALUE
                }

                // Process through RNNoise
                val processedData = processChunk(floatData)

                // Convert back to bytes
                val outputBuffer = ByteBuffer.allocate(frameSize * 2)
                    .order(ByteOrder.LITTLE_ENDIAN)

                for (sample in processedData) {
                    val clampedSample = sample.coerceIn(-1f, 1f)
                    outputBuffer.putShort((clampedSample * Short.MAX_VALUE).toInt().toShort())
                }

                outputStream.write(outputBuffer.array(), 0, bytesRead)
            }

            inputStream.close()
            outputStream.close()

            Result.success(outputPath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @Suppress("UNCHECKED_CAST")
    override suspend fun processChunk(audioData: FloatArray): FloatArray {
        val session = ortSession ?: return audioData
        val env = ortEnvironment ?: return audioData

        try {
            // Prepare input tensors
            val inputShape = longArrayOf(1, frameSize.toLong())
            val inputTensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(audioData),
                inputShape
            )

            // Create GRU state tensors
            val vadStateShape = longArrayOf(1, 24)
            val noiseStateShape = longArrayOf(1, 48)
            val denoiseStateShape = longArrayOf(1, 96)

            val vadStateTensor = OnnxTensor.createTensor(
                env, FloatBuffer.wrap(vadGruState), vadStateShape
            )
            val noiseStateTensor = OnnxTensor.createTensor(
                env, FloatBuffer.wrap(noiseGruState), noiseStateShape
            )
            val denoiseStateTensor = OnnxTensor.createTensor(
                env, FloatBuffer.wrap(denoiseGruState), denoiseStateShape
            )

            val inputs = mapOf(
                "input" to inputTensor,
                "vad_gru_state" to vadStateTensor,
                "noise_gru_state" to noiseStateTensor,
                "denoise_gru_state" to denoiseStateTensor
            )

            val outputs = session.run(inputs)

            // Extract outputs
            val outputTensor = outputs.get(0).value as Array<FloatArray>
            val outputAudio = outputTensor[0]

            // Update GRU states for next iteration
            (outputs.get(1).value as? Array<FloatArray>)?.get(0)?.copyInto(vadGruState)
            (outputs.get(2).value as? Array<FloatArray>)?.get(0)?.copyInto(noiseGruState)
            (outputs.get(3).value as? Array<FloatArray>)?.get(0)?.copyInto(denoiseGruState)

            outputs.close()
            inputTensor.close()
            vadStateTensor.close()
            noiseStateTensor.close()
            denoiseStateTensor.close()

            return outputAudio
        } catch (e: Exception) {
            return audioData
        }
    }

    override fun release() {
        ortSession?.close()
        ortEnvironment?.close()
        ortSession = null
        ortEnvironment = null
    }
}

fun createNoiseReducer(context: Context): NoiseReducer = AndroidNoiseReducer(context)
