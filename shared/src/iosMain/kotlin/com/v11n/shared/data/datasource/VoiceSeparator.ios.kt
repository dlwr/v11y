@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.v11n.shared.data.datasource

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * iOS stub implementation of voice separation.
 * Passes through audio unchanged. Full implementation would require ONNX Runtime for iOS.
 */
class IOSVoiceSeparator : VoiceSeparator {

    override suspend fun initialize(): Result<Unit> = withContext(Dispatchers.Default) {
        // Stub - iOS implementation not yet available
        Result.success(Unit)
    }

    override suspend fun separateVoice(
        inputPath: String,
        outputPath: String
    ): Result<String> = withContext(Dispatchers.Default) {
        try {
            // Placeholder - copy input to output unchanged
            platform.Foundation.NSFileManager.defaultManager.copyItemAtPath(
                srcPath = inputPath,
                toPath = outputPath,
                error = null
            )
            Result.success(outputPath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun release() {
        // No-op for stub
    }
}

fun createVoiceSeparator(): VoiceSeparator = IOSVoiceSeparator()
