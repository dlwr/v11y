package com.voithenticity.shared.core.permission

import kotlinx.coroutines.flow.StateFlow

/**
 * Permission types that the app needs
 */
enum class Permission {
    RECORD_AUDIO
}

/**
 * Permission status
 */
enum class PermissionStatus {
    GRANTED,
    DENIED,
    NOT_DETERMINED
}

/**
 * Platform-specific permission manager interface
 */
expect class PermissionManager {
    /**
     * Check if permission is granted
     */
    fun isGranted(permission: Permission): Boolean

    /**
     * Get permission status flow for reactive updates
     */
    fun getPermissionStatus(permission: Permission): StateFlow<PermissionStatus>

    /**
     * Request permission. Returns true if granted.
     * Note: On Android, this should be called from a Composable context
     * that can handle the activity result.
     */
    suspend fun requestPermission(permission: Permission): Boolean

    /**
     * Open app settings for manual permission grant
     */
    fun openAppSettings()
}
