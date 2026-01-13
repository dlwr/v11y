package com.v11n.shared.data.datasource

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import com.v11n.shared.domain.model.Recording
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AndroidAudioExporter(
    private val context: Context
) : AudioExporter {

    companion object {
        private const val TAG = "AudioExporter"
        private const val SAMPLE_RATE = 48000
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
    }

    override suspend fun saveToDownloads(recording: Recording, useProcessed: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val sourcePath = if (useProcessed && recording.processedFilePath != null) {
                    recording.processedFilePath
                } else {
                    recording.filePath
                }

                val sourceFile = File(sourcePath)
                if (!sourceFile.exists()) {
                    return@withContext Result.failure(Exception("Source file not found"))
                }

                val fileName = "${sanitizeFileName(recording.name)}.wav"

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    // Use MediaStore for Android 10+
                    val contentValues = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                        put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }

                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                        ?: return@withContext Result.failure(Exception("Failed to create file in Downloads"))

                    resolver.openOutputStream(uri)?.use { outputStream ->
                        writeWavFile(sourcePath, outputStream, recording.sampleRate)
                    }

                    contentValues.clear()
                    contentValues.put(MediaStore.Audio.Media.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)

                    Log.d(TAG, "Saved to Downloads: $fileName")
                    Result.success(fileName)
                } else {
                    // Direct file access for older Android versions
                    @Suppress("DEPRECATION")
                    val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    val destFile = File(downloadsDir, fileName)

                    FileOutputStream(destFile).use { outputStream ->
                        writeWavFile(sourcePath, outputStream, recording.sampleRate)
                    }

                    Log.d(TAG, "Saved to Downloads: ${destFile.absolutePath}")
                    Result.success(destFile.absolutePath)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save to Downloads", e)
                Result.failure(e)
            }
        }

    override suspend fun share(recording: Recording, useProcessed: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val sourcePath = if (useProcessed && recording.processedFilePath != null) {
                    recording.processedFilePath
                } else {
                    recording.filePath
                }

                val sourceFile = File(sourcePath)
                if (!sourceFile.exists()) {
                    return@withContext Result.failure(Exception("Source file not found"))
                }

                // Create a temporary WAV file in cache directory
                val fileName = "${sanitizeFileName(recording.name)}.wav"
                val cacheDir = File(context.cacheDir, "share")
                cacheDir.mkdirs()
                val tempFile = File(cacheDir, fileName)

                FileOutputStream(tempFile).use { outputStream ->
                    writeWavFile(sourcePath, outputStream, recording.sampleRate)
                }

                // Get content URI via FileProvider
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    tempFile
                )

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "audio/wav"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, recording.name)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }

                val chooserIntent = Intent.createChooser(shareIntent, "Share recording").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }

                context.startActivity(chooserIntent)

                Log.d(TAG, "Sharing: $fileName")
                Result.success(Unit)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to share", e)
                Result.failure(e)
            }
        }

    private fun writeWavFile(pcmPath: String, outputStream: java.io.OutputStream, sampleRate: Int) {
        val pcmFile = File(pcmPath)
        val pcmData = pcmFile.readBytes()
        val dataSize = pcmData.size

        // WAV header
        val header = ByteBuffer.allocate(44).apply {
            order(ByteOrder.LITTLE_ENDIAN)

            // RIFF chunk
            put("RIFF".toByteArray())
            putInt(36 + dataSize) // File size - 8
            put("WAVE".toByteArray())

            // fmt chunk
            put("fmt ".toByteArray())
            putInt(16) // Subchunk1Size (16 for PCM)
            putShort(1) // AudioFormat (1 = PCM)
            putShort(CHANNELS.toShort()) // NumChannels
            putInt(sampleRate) // SampleRate
            putInt(sampleRate * CHANNELS * BITS_PER_SAMPLE / 8) // ByteRate
            putShort((CHANNELS * BITS_PER_SAMPLE / 8).toShort()) // BlockAlign
            putShort(BITS_PER_SAMPLE.toShort()) // BitsPerSample

            // data chunk
            put("data".toByteArray())
            putInt(dataSize) // Subchunk2Size
        }

        outputStream.write(header.array())
        outputStream.write(pcmData)
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[/\\\\:*?\"<>|]"), "_")
    }
}

actual fun createAudioExporter(): AudioExporter {
    throw IllegalStateException("Use createAudioExporter(context) instead on Android")
}

fun createAudioExporter(context: Context): AudioExporter {
    return AndroidAudioExporter(context)
}
