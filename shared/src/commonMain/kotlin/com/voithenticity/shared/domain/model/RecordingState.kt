package com.voithenticity.shared.domain.model

sealed class RecordingState {
    data object Idle : RecordingState()
    data object Recording : RecordingState()
    data object Paused : RecordingState()
    data class Processing(val progress: Float) : RecordingState()
    data class Error(val message: String) : RecordingState()
}
