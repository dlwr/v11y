package com.voithenticity.shared.core.permission

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionRecordPermissionDenied
import platform.AVFAudio.AVAudioSessionRecordPermissionGranted
import platform.AVFAudio.AVAudioSessionRecordPermissionUndetermined
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

actual class PermissionManager {
    private val permissionStates = mutableMapOf<Permission, MutableStateFlow<PermissionStatus>>()

    actual fun isGranted(permission: Permission): Boolean {
        return when (permission) {
            Permission.RECORD_AUDIO -> {
                AVAudioSession.sharedInstance().recordPermission == AVAudioSessionRecordPermissionGranted
            }
        }
    }

    actual fun getPermissionStatus(permission: Permission): StateFlow<PermissionStatus> {
        return permissionStates.getOrPut(permission) {
            MutableStateFlow(getCurrentStatus(permission))
        }.asStateFlow()
    }

    actual suspend fun requestPermission(permission: Permission): Boolean {
        return when (permission) {
            Permission.RECORD_AUDIO -> requestAudioPermission()
        }
    }

    private suspend fun requestAudioPermission(): Boolean {
        val session = AVAudioSession.sharedInstance()

        return when (session.recordPermission) {
            AVAudioSessionRecordPermissionGranted -> {
                updateStatus(Permission.RECORD_AUDIO, PermissionStatus.GRANTED)
                true
            }
            AVAudioSessionRecordPermissionDenied -> {
                updateStatus(Permission.RECORD_AUDIO, PermissionStatus.DENIED)
                false
            }
            AVAudioSessionRecordPermissionUndetermined -> {
                suspendCoroutine { continuation ->
                    session.requestRecordPermission { granted ->
                        val status = if (granted) PermissionStatus.GRANTED else PermissionStatus.DENIED
                        updateStatus(Permission.RECORD_AUDIO, status)
                        continuation.resume(granted)
                    }
                }
            }
            else -> {
                updateStatus(Permission.RECORD_AUDIO, PermissionStatus.DENIED)
                false
            }
        }
    }

    actual fun openAppSettings() {
        val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString)
        if (url != null) {
            UIApplication.sharedApplication.openURL(url)
        }
    }

    private fun getCurrentStatus(permission: Permission): PermissionStatus {
        return when (permission) {
            Permission.RECORD_AUDIO -> {
                when (AVAudioSession.sharedInstance().recordPermission) {
                    AVAudioSessionRecordPermissionGranted -> PermissionStatus.GRANTED
                    AVAudioSessionRecordPermissionDenied -> PermissionStatus.DENIED
                    AVAudioSessionRecordPermissionUndetermined -> PermissionStatus.NOT_DETERMINED
                    else -> PermissionStatus.DENIED
                }
            }
        }
    }

    private fun updateStatus(permission: Permission, status: PermissionStatus) {
        permissionStates.getOrPut(permission) {
            MutableStateFlow(status)
        }.value = status
    }
}
