package com.v11n.shared.data.datasource

import com.v11n.shared.domain.model.Recording
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSMutableData
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.appendBytes
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication

class IOSAudioExporter : AudioExporter {

    companion object {
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun saveToDownloads(recording: Recording, useProcessed: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val sourcePath = if (useProcessed && recording.processedFilePath != null) {
                    recording.processedFilePath
                } else {
                    recording.filePath
                }

                val fileManager = NSFileManager.defaultManager
                val documentsDir = fileManager.URLsForDirectory(
                    NSDocumentDirectory,
                    NSUserDomainMask
                ).firstOrNull() as? NSURL
                    ?: return@withContext Result.failure(Exception("Could not find Documents directory"))

                val fileName = "${sanitizeFileName(recording.name)}.wav"
                val destUrl = documentsDir.URLByAppendingPathComponent(fileName)
                    ?: return@withContext Result.failure(Exception("Could not create destination URL"))

                // Read PCM data
                val pcmData = NSData.create(contentsOfFile = sourcePath)
                    ?: return@withContext Result.failure(Exception("Could not read source file"))

                // Create WAV file
                val wavData = createWavData(pcmData, recording.sampleRate)

                // Write to Documents
                val success = wavData.writeToFile(destUrl.path!!, atomically = true)
                if (!success) {
                    return@withContext Result.failure(Exception("Failed to write WAV file"))
                }

                Result.success(fileName)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun share(recording: Recording, useProcessed: Boolean): Result<Unit> =
        withContext(Dispatchers.Main) {
            try {
                val sourcePath = if (useProcessed && recording.processedFilePath != null) {
                    recording.processedFilePath
                } else {
                    recording.filePath
                }

                val fileManager = NSFileManager.defaultManager
                val cacheDir = fileManager.URLsForDirectory(
                    NSCachesDirectory,
                    NSUserDomainMask
                ).firstOrNull() as? NSURL
                    ?: return@withContext Result.failure(Exception("Could not find Cache directory"))

                val fileName = "${sanitizeFileName(recording.name)}.wav"
                val tempUrl = cacheDir.URLByAppendingPathComponent(fileName)
                    ?: return@withContext Result.failure(Exception("Could not create temp URL"))

                // Read PCM data
                val pcmData = NSData.create(contentsOfFile = sourcePath)
                    ?: return@withContext Result.failure(Exception("Could not read source file"))

                // Create WAV file
                val wavData = createWavData(pcmData, recording.sampleRate)

                // Write to temp location
                val success = wavData.writeToFile(tempUrl.path!!, atomically = true)
                if (!success) {
                    return@withContext Result.failure(Exception("Failed to write temp WAV file"))
                }

                // Show share sheet
                val activityController = UIActivityViewController(
                    activityItems = listOf(tempUrl),
                    applicationActivities = null
                )

                val rootViewController = UIApplication.sharedApplication.keyWindow?.rootViewController
                rootViewController?.presentViewController(
                    activityController,
                    animated = true,
                    completion = null
                )

                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    @OptIn(ExperimentalForeignApi::class)
    private fun createWavData(pcmData: NSData, sampleRate: Int): NSData {
        val dataSize = pcmData.length.toInt()
        val byteRate = sampleRate * CHANNELS * BITS_PER_SAMPLE / 8
        val blockAlign = CHANNELS * BITS_PER_SAMPLE / 8

        // Create WAV header (44 bytes)
        val header = ByteArray(44)
        var offset = 0

        // RIFF chunk descriptor
        "RIFF".encodeToByteArray().copyInto(header, offset); offset += 4
        writeLittleEndianInt(header, offset, 36 + dataSize); offset += 4
        "WAVE".encodeToByteArray().copyInto(header, offset); offset += 4

        // fmt sub-chunk
        "fmt ".encodeToByteArray().copyInto(header, offset); offset += 4
        writeLittleEndianInt(header, offset, 16); offset += 4  // Subchunk1Size
        writeLittleEndianShort(header, offset, 1); offset += 2  // AudioFormat (PCM)
        writeLittleEndianShort(header, offset, CHANNELS); offset += 2  // NumChannels
        writeLittleEndianInt(header, offset, sampleRate); offset += 4  // SampleRate
        writeLittleEndianInt(header, offset, byteRate); offset += 4  // ByteRate
        writeLittleEndianShort(header, offset, blockAlign); offset += 2  // BlockAlign
        writeLittleEndianShort(header, offset, BITS_PER_SAMPLE); offset += 2  // BitsPerSample

        // data sub-chunk
        "data".encodeToByteArray().copyInto(header, offset); offset += 4
        writeLittleEndianInt(header, offset, dataSize)

        // Create NSMutableData with header + PCM data
        val mutableData = NSMutableData()
        header.usePinned { pinned ->
            mutableData.appendBytes(pinned.addressOf(0), header.size.toULong())
        }
        mutableData.appendBytes(pcmData.bytes, pcmData.length)

        return mutableData
    }

    private fun writeLittleEndianInt(array: ByteArray, offset: Int, value: Int) {
        array[offset] = (value and 0xFF).toByte()
        array[offset + 1] = ((value shr 8) and 0xFF).toByte()
        array[offset + 2] = ((value shr 16) and 0xFF).toByte()
        array[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }

    private fun writeLittleEndianShort(array: ByteArray, offset: Int, value: Int) {
        array[offset] = (value and 0xFF).toByte()
        array[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[/\\\\:*?\"<>|]"), "_")
    }
}

actual fun createAudioExporter(): AudioExporter {
    return IOSAudioExporter()
}
