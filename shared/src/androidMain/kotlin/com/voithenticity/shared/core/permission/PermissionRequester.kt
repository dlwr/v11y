package com.voithenticity.shared.core.permission

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.koin.compose.koinInject

/**
 * State holder for permission handling
 */
data class PermissionState(
    val permission: Permission,
    val status: PermissionStatus,
    val shouldShowRationale: Boolean = false
)

/**
 * Composable function to handle permission requests.
 * Use this in Android-specific screens.
 */
@Composable
fun rememberPermissionState(
    permission: Permission,
    onPermissionResult: (Boolean) -> Unit = {}
): PermissionStateHolder {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissionManager = koinInject<PermissionManager>()

    var permissionStatus by remember {
        mutableStateOf(
            if (permissionManager.isGranted(permission)) {
                PermissionStatus.GRANTED
            } else {
                PermissionStatus.NOT_DETERMINED
            }
        )
    }

    val androidPermission = PermissionManager.getAndroidPermission(permission)

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionStatus = if (granted) PermissionStatus.GRANTED else PermissionStatus.DENIED
        permissionManager.onPermissionResult(permission, granted)
        onPermissionResult(granted)
    }

    // Refresh permission status when app returns from background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val currentStatus = ContextCompat.checkSelfPermission(
                    context,
                    androidPermission
                ) == PackageManager.PERMISSION_GRANTED

                permissionStatus = if (currentStatus) {
                    PermissionStatus.GRANTED
                } else {
                    PermissionStatus.DENIED
                }
                permissionManager.refreshStatus(permission)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    return remember(permissionStatus) {
        PermissionStateHolder(
            permission = permission,
            status = permissionStatus,
            launchPermissionRequest = { launcher.launch(androidPermission) },
            openSettings = { permissionManager.openAppSettings() }
        )
    }
}

/**
 * Holder class for permission state and actions
 */
class PermissionStateHolder(
    val permission: Permission,
    val status: PermissionStatus,
    private val launchPermissionRequest: () -> Unit,
    private val openSettings: () -> Unit
) {
    val isGranted: Boolean get() = status == PermissionStatus.GRANTED

    fun requestPermission() {
        launchPermissionRequest()
    }

    fun openAppSettings() {
        openSettings()
    }
}

/**
 * Request permission on composition if not already granted
 */
@Composable
fun RequestPermissionOnMount(
    permission: Permission,
    onResult: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val permissionManager = koinInject<PermissionManager>()
    val androidPermission = PermissionManager.getAndroidPermission(permission)

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionManager.onPermissionResult(permission, granted)
        onResult(granted)
    }

    LaunchedEffect(Unit) {
        val isGranted = ContextCompat.checkSelfPermission(
            context,
            androidPermission
        ) == PackageManager.PERMISSION_GRANTED

        if (!isGranted) {
            launcher.launch(androidPermission)
        } else {
            onResult(true)
        }
    }
}
