package com.voithenticity.shared.core.service

/**
 * iOS implementation of BackgroundRecordingController.
 * iOS handles background audio through AVAudioSession configuration,
 * so this is mostly a no-op implementation.
 *
 * Note: For iOS background audio to work properly, you need to:
 * 1. Add "audio" to UIBackgroundModes in Info.plist
 * 2. Configure AVAudioSession with appropriate category (.playAndRecord)
 */
actual class BackgroundRecordingController : BackgroundRecordingService {
    actual override fun startBackgroundMode() {
        // iOS handles background audio through AVAudioSession configuration.
        // The AudioRecorder.ios.kt already sets up the session with
        // AVAudioSessionCategoryPlayAndRecord which enables background audio.
        // No additional action needed here.
    }

    actual override fun stopBackgroundMode() {
        // No-op on iOS
    }

    actual override fun updateDuration(durationMs: Long) {
        // iOS doesn't have a notification-based foreground service like Android.
        // Duration updates are handled by the UI directly.
    }
}
