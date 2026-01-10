package com.voithenticity.shared.fake

import com.voithenticity.shared.core.service.BackgroundRecordingService

class FakeBackgroundRecordingService : BackgroundRecordingService {
    var startBackgroundModeCalled = false
    var stopBackgroundModeCalled = false
    var lastUpdatedDuration: Long? = null
    var updateDurationCallCount = 0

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

    fun reset() {
        startBackgroundModeCalled = false
        stopBackgroundModeCalled = false
        lastUpdatedDuration = null
        updateDurationCallCount = 0
    }
}
