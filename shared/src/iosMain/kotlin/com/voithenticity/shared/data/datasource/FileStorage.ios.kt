@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.voithenticity.shared.data.datasource

import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

actual class FileStorage {
    actual fun getRecordingsDirectory(): String {
        val paths = NSSearchPathForDirectoriesInDomains(
            directory = NSDocumentDirectory,
            domainMask = NSUserDomainMask,
            expandTilde = true
        )
        val documentsPath = paths.firstOrNull() as? String ?: ""
        val recordingsPath = "$documentsPath/recordings"

        val fileManager = NSFileManager.defaultManager
        if (!fileManager.fileExistsAtPath(recordingsPath)) {
            fileManager.createDirectoryAtPath(
                path = recordingsPath,
                withIntermediateDirectories = true,
                attributes = null,
                error = null
            )
        }

        return recordingsPath
    }

    actual fun generateRecordingPath(fileName: String): String {
        return "${getRecordingsDirectory()}/$fileName"
    }

    actual fun deleteFile(path: String): Boolean {
        return try {
            NSFileManager.defaultManager.removeItemAtPath(path, null)
            true
        } catch (e: Exception) {
            false
        }
    }

    actual fun fileExists(path: String): Boolean {
        return NSFileManager.defaultManager.fileExistsAtPath(path)
    }

    actual fun getFileSize(path: String): Long {
        return try {
            val attributes = NSFileManager.defaultManager.attributesOfItemAtPath(path, null)
            (attributes?.get("NSFileSize") as? Number)?.toLong() ?: 0L
        } catch (e: Exception) {
            0L
        }
    }
}
