package com.voithenticity.shared.presentation.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionRecordPermissionDenied
import platform.AVFAudio.AVAudioSessionRecordPermissionGranted
import platform.AVFAudio.AVAudioSessionRecordPermissionUndetermined
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString

@Composable
actual fun rememberAudioPermissionState(): AudioPermissionStateHolder {
    var isGranted by remember { mutableStateOf(checkAudioPermission()) }
    var needsRequest by remember { mutableStateOf(false) }

    // Handle permission request
    LaunchedEffect(needsRequest) {
        if (needsRequest) {
            needsRequest = false
            requestAudioPermission { granted ->
                isGranted = granted
            }
        }
    }

    return remember(isGranted) {
        AudioPermissionStateHolder(
            isGranted = isGranted,
            onRequestPermission = { needsRequest = true },
            onOpenSettings = { openAppSettings() }
        )
    }
}

private fun checkAudioPermission(): Boolean {
    return AVAudioSession.sharedInstance().recordPermission == AVAudioSessionRecordPermissionGranted
}

private fun requestAudioPermission(callback: (Boolean) -> Unit) {
    val session = AVAudioSession.sharedInstance()

    when (session.recordPermission) {
        AVAudioSessionRecordPermissionGranted -> {
            callback(true)
        }
        AVAudioSessionRecordPermissionDenied -> {
            callback(false)
        }
        AVAudioSessionRecordPermissionUndetermined -> {
            session.requestRecordPermission { granted ->
                callback(granted)
            }
        }
        else -> {
            callback(false)
        }
    }
}

private fun openAppSettings() {
    val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString)
    if (url != null) {
        UIApplication.sharedApplication.openURL(url)
    }
}

actual class AudioPermissionStateHolder(
    actual val isGranted: Boolean,
    private val onRequestPermission: () -> Unit,
    private val onOpenSettings: () -> Unit
) {
    actual fun requestPermission() {
        onRequestPermission()
    }

    actual fun openSettings() {
        onOpenSettings()
    }
}
