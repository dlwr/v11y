package com.voithenticity.shared.fake

import com.voithenticity.shared.domain.model.Recording
import com.voithenticity.shared.domain.repository.RecordingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeRecordingRepository : RecordingRepository {
    private val _recordings = MutableStateFlow<MutableList<Recording>>(mutableListOf())

    // Track method calls for verification
    var saveRecordingCalled = false
    var lastSavedRecording: Recording? = null
    var deleteRecordingCalled = false
    var lastDeletedId: String? = null

    // Control results
    var saveRecordingResult: Result<Unit> = Result.success(Unit)
    var deleteRecordingResult: Result<Unit> = Result.success(Unit)
    var updateRecordingResult: Result<Unit> = Result.success(Unit)
    var exportRecordingResult: Result<String> = Result.success("/exported/path.pcm")

    override fun getAllRecordings(): Flow<List<Recording>> {
        return _recordings.map { it.toList() }
    }

    override suspend fun getRecordingById(id: String): Recording? {
        return _recordings.value.find { it.id == id }
    }

    override suspend fun saveRecording(recording: Recording): Result<Unit> {
        saveRecordingCalled = true
        lastSavedRecording = recording
        return saveRecordingResult.also {
            if (it.isSuccess) {
                _recordings.value = (_recordings.value + recording).toMutableList()
            }
        }
    }

    override suspend fun deleteRecording(id: String): Result<Unit> {
        deleteRecordingCalled = true
        lastDeletedId = id
        return deleteRecordingResult.also {
            if (it.isSuccess) {
                _recordings.value = _recordings.value.filter { it.id != id }.toMutableList()
            }
        }
    }

    override suspend fun updateRecording(recording: Recording): Result<Unit> {
        return updateRecordingResult.also {
            if (it.isSuccess) {
                _recordings.value = _recordings.value.map {
                    if (it.id == recording.id) recording else it
                }.toMutableList()
            }
        }
    }

    override suspend fun exportRecording(id: String, destinationPath: String): Result<String> {
        return exportRecordingResult
    }

    // Test helper functions
    fun addRecording(recording: Recording) {
        _recordings.value = (_recordings.value + recording).toMutableList()
    }

    fun clearRecordings() {
        _recordings.value = mutableListOf()
    }

    fun getRecordingCount(): Int = _recordings.value.size
}
