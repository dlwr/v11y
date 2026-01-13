package com.v11n.shared.presentation.screen.recording

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.v11n.shared.domain.model.RecordingState
import com.v11n.shared.presentation.component.rememberAudioPermissionState

class RecordingScreen : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val screenModel = koinScreenModel<RecordingScreenModel>()
        val uiState by screenModel.uiState.collectAsState()
        val permissionState = rememberAudioPermissionState()

        LaunchedEffect(uiState.savedSuccessfully) {
            if (uiState.savedSuccessfully) {
                screenModel.resetSavedState()
                navigator.pop()
            }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Recording") },
                    navigationIcon = {
                        IconButton(
                            onClick = { navigator.pop() },
                            enabled = uiState.recordingState == RecordingState.Idle
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                )
            }
        ) { paddingValues ->
            if (!permissionState.isGranted) {
                // Permission required UI
                PermissionRequiredContent(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(16.dp),
                    onRequestPermission = { permissionState.requestPermission() },
                    onOpenSettings = { permissionState.openSettings() }
                )
            } else {
                // Recording UI
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Timer and amplitude display
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = formatDuration(uiState.duration),
                            style = MaterialTheme.typography.displayLarge
                        )

                        Spacer(modifier = Modifier.height(32.dp))

                        // Amplitude indicator
                        AmplitudeIndicator(
                            amplitude = uiState.amplitude,
                            isRecording = uiState.recordingState == RecordingState.Recording,
                            isPaused = uiState.recordingState == RecordingState.Paused
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        when (uiState.recordingState) {
                            is RecordingState.Recording -> {
                                Text(
                                    text = "Recording...",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            is RecordingState.Paused -> {
                                Text(
                                    text = "Paused",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            is RecordingState.Processing -> {
                                val progress = (uiState.recordingState as RecordingState.Processing).progress
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = when {
                                        progress < 0.66f -> "Applying AI Voice Clarity..."
                                        else -> "Normalizing loudness..."
                                    },
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                            else -> {}
                        }
                    }

                    // Controls
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Recording name input
                        val isRecordingActive = uiState.recordingState == RecordingState.Recording ||
                                uiState.recordingState == RecordingState.Paused
                        if (isRecordingActive || uiState.recordingName.isNotBlank()) {
                            OutlinedTextField(
                                value = uiState.recordingName,
                                onValueChange = { screenModel.updateRecordingName(it) },
                                label = { Text("Recording name") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp),
                                enabled = uiState.recordingState != RecordingState.Processing(0f) &&
                                        !uiState.isSaving
                            )
                        }

                        // AI Voice Clarity toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "AI Voice Clarity",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = "Remove background sounds with AI",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.applyAIVoiceClarity,
                                onCheckedChange = { screenModel.toggleAIVoiceClarity(it) },
                                enabled = uiState.recordingState == RecordingState.Idle
                            )
                        }

                        // Normalization toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Normalize loudness",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = "-16 LUFS (Podcast standard)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.applyNormalization,
                                onCheckedChange = { screenModel.toggleNormalization(it) },
                                enabled = uiState.recordingState == RecordingState.Idle
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Record/Pause/Stop buttons
                        RecordingControls(
                            recordingState = uiState.recordingState,
                            isProcessing = uiState.recordingState is RecordingState.Processing || uiState.isSaving,
                            onStartClick = { screenModel.startRecording() },
                            onPauseClick = { screenModel.pauseRecording() },
                            onResumeClick = { screenModel.resumeRecording() },
                            onStopClick = { screenModel.stopRecording() }
                        )

                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRequiredContent(
    modifier: Modifier = Modifier,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Mic,
            contentDescription = null,
            modifier = Modifier.size(80.dp),
            tint = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Microphone Permission Required",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "To record audio, this app needs access to your microphone. " +
                "Please grant the permission to continue.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onRequestPermission,
            modifier = Modifier.fillMaxWidth(0.7f)
        ) {
            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text("Grant Permission")
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier.fillMaxWidth(0.7f)
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text("Open Settings")
        }
    }
}

@Composable
private fun AmplitudeIndicator(
    amplitude: Float,
    isRecording: Boolean,
    isPaused: Boolean = false,
    modifier: Modifier = Modifier
) {
    val animatedScale by animateFloatAsState(
        targetValue = if (isRecording) 1f + (amplitude * 0.5f) else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "amplitude"
    )

    val indicatorColor = when {
        isRecording -> MaterialTheme.colorScheme.error
        isPaused -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val innerColor = when {
        isRecording -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f + (amplitude * 0.4f))
        isPaused -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
    }

    Box(
        modifier = modifier
            .size(120.dp)
            .scale(animatedScale)
            .background(
                color = if (isRecording) {
                    indicatorColor.copy(alpha = 0.2f + (amplitude * 0.3f))
                } else if (isPaused) {
                    indicatorColor.copy(alpha = 0.3f)
                } else {
                    indicatorColor
                },
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .background(
                    color = innerColor,
                    shape = CircleShape
                )
        )
    }
}

@Composable
private fun RecordingControls(
    recordingState: RecordingState,
    isProcessing: Boolean,
    onStartClick: () -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRecording = recordingState == RecordingState.Recording
    val isPaused = recordingState == RecordingState.Paused
    val isActive = isRecording || isPaused

    if (isActive) {
        // Show pause/resume and stop buttons when recording
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Pause/Resume button
            LargeFloatingActionButton(
                onClick = {
                    if (!isProcessing) {
                        if (isPaused) onResumeClick() else onPauseClick()
                    }
                },
                modifier = Modifier.size(64.dp),
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.secondary
            ) {
                Icon(
                    imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = if (isPaused) "Resume" else "Pause",
                    modifier = Modifier.size(28.dp)
                )
            }

            // Stop button
            LargeFloatingActionButton(
                onClick = {
                    if (!isProcessing) {
                        onStopClick()
                    }
                },
                modifier = Modifier.size(80.dp),
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.error
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = MaterialTheme.colorScheme.onError,
                        strokeWidth = 3.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Stop",
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }
    } else {
        // Show record button when idle
        LargeFloatingActionButton(
            onClick = {
                if (!isProcessing) {
                    onStartClick()
                }
            },
            modifier = modifier.size(80.dp),
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary
        ) {
            if (isProcessing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 3.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.FiberManualRecord,
                    contentDescription = "Record",
                    modifier = Modifier.size(36.dp)
                )
            }
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
}
