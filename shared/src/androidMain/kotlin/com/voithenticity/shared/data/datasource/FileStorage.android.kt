package com.voithenticity.shared.data.datasource

import android.content.Context
import java.io.File

actual class FileStorage(
    private val context: Context
) {
    actual fun getRecordingsDirectory(): String {
        val dir = File(context.filesDir, "recordings")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir.absolutePath
    }

    actual fun generateRecordingPath(fileName: String): String {
        return File(getRecordingsDirectory(), fileName).absolutePath
    }

    actual fun deleteFile(path: String): Boolean {
        return try {
            File(path).delete()
        } catch (e: Exception) {
            false
        }
    }

    actual fun fileExists(path: String): Boolean {
        return File(path).exists()
    }

    actual fun getFileSize(path: String): Long {
        return try {
            File(path).length()
        } catch (e: Exception) {
            0L
        }
    }
}
