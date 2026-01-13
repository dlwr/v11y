package com.v11n.shared.core.service

/**
 * Controller for platform-specific background recording functionality.
 * On Android, this manages the ForegroundService.
 * On iOS, this is a no-op as iOS handles background audio differently.
 */
expect class BackgroundRecordingController {
    /**
     * Start background recording mode (e.g., start ForegroundService on Android)
     */
    fun startBackgroundMode()

    /**
     * Stop background recording mode (e.g., stop ForegroundService on Android)
     */
    fun stopBackgroundMode()

    /**
     * Update recording duration for display (e.g., notification on Android)
     */
    fun updateDuration(durationMs: Long)

    /**
     * Update processing status for display (e.g., notification on Android)
     */
    fun updateProcessingStatus(message: String)
}
