package com.voithenticity.shared.presentation.screen.home

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import com.voithenticity.shared.domain.model.Recording
import com.voithenticity.shared.domain.repository.RecordingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val recordings: List<Recording> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)

class HomeScreenModel(
    private val recordingRepository: RecordingRepository
) : ScreenModel {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        loadRecordings()
    }

    private fun loadRecordings() {
        screenModelScope.launch {
            recordingRepository.getAllRecordings()
                .onStart { _uiState.update { it.copy(isLoading = true) } }
                .catch { e -> _uiState.update { it.copy(error = e.message, isLoading = false) } }
                .collect { recordings ->
                    _uiState.update { it.copy(recordings = recordings, isLoading = false) }
                }
        }
    }

    fun deleteRecording(id: String) {
        screenModelScope.launch {
            recordingRepository.deleteRecording(id)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}
