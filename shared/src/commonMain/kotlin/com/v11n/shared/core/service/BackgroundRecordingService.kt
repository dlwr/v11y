package com.v11n.shared.core.service

/**
 * Interface for background recording service.
 * This allows for easy testing by providing a fake implementation.
 */
interface BackgroundRecordingService {
    fun startBackgroundMode()
    fun stopBackgroundMode()
    fun updateDuration(durationMs: Long)
    fun updateProcessingStatus(message: String)
}
