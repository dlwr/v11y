package com.voithenticity.shared.data.datasource

expect class FileStorage {
    fun getRecordingsDirectory(): String
    fun generateRecordingPath(fileName: String): String
    fun deleteFile(path: String): Boolean
    fun fileExists(path: String): Boolean
    fun getFileSize(path: String): Long
}
