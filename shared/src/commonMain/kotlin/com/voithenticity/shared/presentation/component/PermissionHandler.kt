package com.voithenticity.shared.presentation.component

import androidx.compose.runtime.Composable

/**
 * Permission state for audio recording
 */
data class AudioPermissionState(
    val isGranted: Boolean,
    val shouldShowRationale: Boolean = false
)

/**
 * Composable that provides audio permission state and request functionality.
 * Platform-specific implementations handle the actual permission logic.
 */
@Composable
expect fun rememberAudioPermissionState(): AudioPermissionStateHolder

/**
 * Platform-specific implementation of permission state holder
 */
expect class AudioPermissionStateHolder {
    val isGranted: Boolean
    fun requestPermission()
    fun openSettings()
}
