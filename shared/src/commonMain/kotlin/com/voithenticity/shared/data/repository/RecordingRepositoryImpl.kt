package com.voithenticity.shared.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.voithenticity.shared.data.datasource.FileStorage
import com.voithenticity.shared.db.AppDatabase
import com.voithenticity.shared.domain.model.Recording
import com.voithenticity.shared.domain.repository.RecordingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import com.voithenticity.shared.db.Recording as RecordingEntity

class RecordingRepositoryImpl(
    private val fileStorage: FileStorage,
    private val database: AppDatabase
) : RecordingRepository {

    private val queries = database.recordingQueries

    override fun getAllRecordings(): Flow<List<Recording>> {
        return queries.selectAll()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { entities -> entities.map { it.toDomain() } }
    }

    override suspend fun getRecordingById(id: String): Recording? = withContext(Dispatchers.IO) {
        queries.selectById(id).executeAsOneOrNull()?.toDomain()
    }

    override suspend fun saveRecording(recording: Recording): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            queries.insert(
                id = recording.id,
                name = recording.name,
                file_path = recording.filePath,
                processed_file_path = recording.processedFilePath,
                duration = recording.duration,
                created_at = recording.createdAt.toEpochMilliseconds(),
                file_size = recording.fileSize,
                is_noise_reduced = if (recording.isNoiseReduced) 1L else 0L,
                sample_rate = recording.sampleRate.toLong()
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteRecording(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val recording = queries.selectById(id).executeAsOneOrNull()?.toDomain()
            recording?.let {
                fileStorage.deleteFile(it.filePath)
                it.processedFilePath?.let { path -> fileStorage.deleteFile(path) }
            }
            queries.deleteById(id)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateRecording(recording: Recording): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            queries.update(
                name = recording.name,
                file_path = recording.filePath,
                processed_file_path = recording.processedFilePath,
                duration = recording.duration,
                created_at = recording.createdAt.toEpochMilliseconds(),
                file_size = recording.fileSize,
                is_noise_reduced = if (recording.isNoiseReduced) 1L else 0L,
                sample_rate = recording.sampleRate.toLong(),
                id = recording.id
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun exportRecording(id: String, destinationPath: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val recording = getRecordingById(id)
                ?: return@withContext Result.failure(Exception("Recording not found"))

            // For now, just return the file path
            // Full implementation would copy to the destination
            Result.success(recording.processedFilePath ?: recording.filePath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun RecordingEntity.toDomain(): Recording {
        return Recording(
            id = id,
            name = name,
            filePath = file_path,
            processedFilePath = processed_file_path,
            duration = duration,
            createdAt = Instant.fromEpochMilliseconds(created_at),
            fileSize = file_size,
            isNoiseReduced = is_noise_reduced == 1L,
            sampleRate = sample_rate.toInt()
        )
    }
}
