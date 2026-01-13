package com.v11n.shared.core.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder

/**
 * Android implementation of BackgroundRecordingController.
 * Manages the RecordingService for background audio recording.
 */
actual class BackgroundRecordingController(
    private val context: Context
) : BackgroundRecordingService {
    private var service: RecordingServiceBridge? = null
    private var isBound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = RecordingServiceBridge(binder)
            isBound = true
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            isBound = false
        }
    }

    actual override fun startBackgroundMode() {
        val intent = Intent().apply {
            setClassName(context.packageName, "com.v11n.service.RecordingService")
            action = ACTION_START_RECORDING
        }
        context.startForegroundService(intent)

        // Bind for communication
        context.bindService(
            Intent().apply {
                setClassName(context.packageName, "com.v11n.service.RecordingService")
            },
            connection,
            Context.BIND_AUTO_CREATE
        )
    }

    actual override fun stopBackgroundMode() {
        val intent = Intent().apply {
            setClassName(context.packageName, "com.v11n.service.RecordingService")
            action = ACTION_STOP_RECORDING
        }
        context.startService(intent)

        if (isBound) {
            context.unbindService(connection)
            isBound = false
        }
    }

    actual override fun updateDuration(durationMs: Long) {
        service?.updateDuration(durationMs)
    }

    actual override fun updateProcessingStatus(message: String) {
        service?.updateProcessingStatus(message)
    }

    companion object {
        const val ACTION_START_RECORDING = "com.v11n.action.START_RECORDING"
        const val ACTION_STOP_RECORDING = "com.v11n.action.STOP_RECORDING"
    }
}

/**
 * Bridge class to communicate with RecordingService via reflection
 * to avoid circular dependency between shared and composeApp modules.
 */
private class RecordingServiceBridge(private val binder: IBinder?) {
    private val service: Any? by lazy {
        try {
            val binderClass = binder?.javaClass
            val getServiceMethod = binderClass?.getMethod("getService")
            getServiceMethod?.invoke(binder)
        } catch (e: Exception) {
            null
        }
    }

    fun updateDuration(durationMs: Long) {
        try {
            val updateMethod = service?.javaClass?.getMethod("updateDuration", Long::class.java)
            updateMethod?.invoke(service, durationMs)
        } catch (e: Exception) {
            // Silently ignore if service communication fails
        }
    }

    fun updateProcessingStatus(message: String) {
        try {
            val updateMethod = service?.javaClass?.getMethod("updateProcessingStatus", String::class.java)
            updateMethod?.invoke(service, message)
        } catch (e: Exception) {
            // Silently ignore if service communication fails
        }
    }
}
