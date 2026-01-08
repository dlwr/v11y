package com.voithenticity.shared.data.repository

import com.voithenticity.shared.data.datasource.FileStorage
import com.voithenticity.shared.domain.model.Recording
import com.voithenticity.shared.domain.repository.RecordingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class RecordingRepositoryImpl(
    private val fileStorage: FileStorage
) : RecordingRepository {

    // In-memory storage for now, can be replaced with database later
    private val _recordings = MutableStateFlow<List<Recording>>(emptyList())

    override fun getAllRecordings(): Flow<List<Recording>> {
        return _recordings.asStateFlow().map { recordings ->
            recordings.sortedByDescending { it.createdAt }
        }
    }

    override suspend fun getRecordingById(id: String): Recording? {
        return _recordings.value.find { it.id == id }
    }

    override suspend fun saveRecording(recording: Recording): Result<Unit> {
        return try {
            _recordings.value = _recordings.value + recording
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteRecording(id: String): Result<Unit> {
        return try {
            val recording = _recordings.value.find { it.id == id }
            recording?.let {
                fileStorage.deleteFile(it.filePath)
                it.processedFilePath?.let { path -> fileStorage.deleteFile(path) }
            }
            _recordings.value = _recordings.value.filter { it.id != id }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateRecording(recording: Recording): Result<Unit> {
        return try {
            _recordings.value = _recordings.value.map {
                if (it.id == recording.id) recording else it
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun exportRecording(id: String, destinationPath: String): Result<String> {
        return try {
            val recording = getRecordingById(id)
                ?: return Result.failure(Exception("Recording not found"))

            // For now, just return the file path
            // Full implementation would copy to the destination
            Result.success(recording.processedFilePath ?: recording.filePath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
