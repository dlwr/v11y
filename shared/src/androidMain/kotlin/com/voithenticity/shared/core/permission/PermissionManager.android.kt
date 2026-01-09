package com.voithenticity.shared.core.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

actual class PermissionManager(
    private val context: Context
) {
    private val permissionStates = mutableMapOf<Permission, MutableStateFlow<PermissionStatus>>()

    // Pending permission request continuation
    private var pendingContinuation: Continuation<Boolean>? = null
    private var pendingPermission: Permission? = null

    actual fun isGranted(permission: Permission): Boolean {
        val androidPermission = permission.toAndroidPermission()
        return ContextCompat.checkSelfPermission(context, androidPermission) ==
            PackageManager.PERMISSION_GRANTED
    }

    actual fun getPermissionStatus(permission: Permission): StateFlow<PermissionStatus> {
        return permissionStates.getOrPut(permission) {
            MutableStateFlow(getCurrentStatus(permission))
        }.asStateFlow()
    }

    /**
     * Note: This suspend function relies on onPermissionResult being called
     * from the Activity's permission callback. Use with PermissionRequester composable.
     */
    actual suspend fun requestPermission(permission: Permission): Boolean {
        if (isGranted(permission)) {
            updateStatus(permission, PermissionStatus.GRANTED)
            return true
        }

        return suspendCoroutine { continuation ->
            pendingContinuation = continuation
            pendingPermission = permission
            // The actual permission request must be triggered by the UI layer
            // using Activity Result API (rememberLauncherForActivityResult)
        }
    }

    actual fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Called by the UI layer when permission result is received
     */
    fun onPermissionResult(permission: Permission, granted: Boolean) {
        val status = if (granted) PermissionStatus.GRANTED else PermissionStatus.DENIED
        updateStatus(permission, status)

        if (pendingPermission == permission) {
            pendingContinuation?.resume(granted)
            pendingContinuation = null
            pendingPermission = null
        }
    }

    /**
     * Refresh permission status (useful when returning from settings)
     */
    fun refreshStatus(permission: Permission) {
        updateStatus(permission, getCurrentStatus(permission))
    }

    private fun getCurrentStatus(permission: Permission): PermissionStatus {
        return if (isGranted(permission)) {
            PermissionStatus.GRANTED
        } else {
            PermissionStatus.DENIED
        }
    }

    private fun updateStatus(permission: Permission, status: PermissionStatus) {
        permissionStates.getOrPut(permission) {
            MutableStateFlow(status)
        }.value = status
    }

    private fun Permission.toAndroidPermission(): String {
        return when (this) {
            Permission.RECORD_AUDIO -> Manifest.permission.RECORD_AUDIO
        }
    }

    companion object {
        fun getAndroidPermission(permission: Permission): String {
            return when (permission) {
                Permission.RECORD_AUDIO -> Manifest.permission.RECORD_AUDIO
            }
        }
    }
}
