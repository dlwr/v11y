package com.v11n.shared.fake

import com.v11n.shared.core.service.BackgroundRecordingService

class FakeBackgroundRecordingService : BackgroundRecordingService {
    var startBackgroundModeCalled = false
    var stopBackgroundModeCalled = false
    var lastUpdatedDuration: Long? = null
    var updateDurationCallCount = 0
    var lastProcessingStatus: String? = null

    override fun startBackgroundMode() {
        startBackgroundModeCalled = true
    }

    override fun stopBackgroundMode() {
        stopBackgroundModeCalled = true
    }

    override fun updateDuration(durationMs: Long) {
        lastUpdatedDuration = durationMs
        updateDurationCallCount++
    }

    override fun updateProcessingStatus(message: String) {
        lastProcessingStatus = message
    }

    fun reset() {
        startBackgroundModeCalled = false
        stopBackgroundModeCalled = false
        lastUpdatedDuration = null
        updateDurationCallCount = 0
        lastProcessingStatus = null
    }
}
