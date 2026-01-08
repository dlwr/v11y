package com.voithenticity.shared.domain.repository

import com.voithenticity.shared.domain.model.Recording
import kotlinx.coroutines.flow.Flow

interface RecordingRepository {
    fun getAllRecordings(): Flow<List<Recording>>
    suspend fun getRecordingById(id: String): Recording?
    suspend fun saveRecording(recording: Recording): Result<Unit>
    suspend fun deleteRecording(id: String): Result<Unit>
    suspend fun updateRecording(recording: Recording): Result<Unit>
    suspend fun exportRecording(id: String, destinationPath: String): Result<String>
}
