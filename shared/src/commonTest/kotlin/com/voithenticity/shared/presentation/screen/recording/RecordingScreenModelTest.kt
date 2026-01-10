package com.voithenticity.shared.presentation.screen.recording

import app.cash.turbine.test
import com.voithenticity.shared.domain.model.Recording
import com.voithenticity.shared.domain.model.RecordingState
import com.voithenticity.shared.fake.FakeAudioRepository
import com.voithenticity.shared.fake.FakeBackgroundRecordingService
import com.voithenticity.shared.fake.FakeRecordingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.Clock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RecordingScreenModelTest {

    private lateinit var fakeAudioRepository: FakeAudioRepository
    private lateinit var fakeRecordingRepository: FakeRecordingRepository
    private lateinit var fakeBackgroundService: FakeBackgroundRecordingService
    private lateinit var screenModel: RecordingScreenModel

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeAudioRepository = FakeAudioRepository()
        fakeRecordingRepository = FakeRecordingRepository()
        fakeBackgroundService = FakeBackgroundRecordingService()
        screenModel = RecordingScreenModel(
            audioRepository = fakeAudioRepository,
            recordingRepository = fakeRecordingRepository,
            backgroundRecordingService = fakeBackgroundService
        )
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialStateIsCorrect() = runTest {
        val state = screenModel.uiState.value

        assertEquals(RecordingState.Idle, state.recordingState)
        assertEquals(0f, state.amplitude)
        assertEquals(0L, state.duration)
        assertTrue(state.applyNoiseReduction)
        assertFalse(state.isSaving)
        assertFalse(state.savedSuccessfully)
        assertEquals(null, state.error)
    }

    @Test
    fun startRecordingUpdatesState() = runTest {
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(fakeAudioRepository.startRecordingCalled)
        assertTrue(fakeBackgroundService.startBackgroundModeCalled)
    }

    @Test
    fun startRecordingFailureShowsError() = runTest {
        val errorMessage = "Microphone not available"
        fakeAudioRepository.startRecordingResult = Result.failure(Exception(errorMessage))

        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        screenModel.uiState.test {
            val state = awaitItem()
            assertEquals(errorMessage, state.error)
        }
        assertTrue(fakeBackgroundService.stopBackgroundModeCalled)
    }

    @Test
    fun stopRecordingSavesRecordingAndUpdatesState() = runTest {
        val testRecording = createTestRecording()
        fakeAudioRepository.stopRecordingResult = Result.success(testRecording)

        // Start recording first
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        // Stop recording
        screenModel.stopRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(fakeAudioRepository.stopRecordingCalled)
        assertTrue(fakeBackgroundService.stopBackgroundModeCalled)
        assertTrue(fakeRecordingRepository.saveRecordingCalled)
        assertNotNull(fakeRecordingRepository.lastSavedRecording)

        screenModel.uiState.test {
            val state = awaitItem()
            assertTrue(state.savedSuccessfully)
            assertFalse(state.isSaving)
        }
    }

    @Test
    fun stopRecordingWithNoiseReductionAppliesProcessing() = runTest {
        val testRecording = createTestRecording()
        fakeAudioRepository.stopRecordingResult = Result.success(testRecording)
        fakeAudioRepository.applyNoiseReductionResult = { recording ->
            Result.success(recording.copy(isNoiseReduced = true, processedFilePath = "/processed.pcm"))
        }

        // Start and stop with noise reduction enabled (default)
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        screenModel.stopRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        val savedRecording = fakeRecordingRepository.lastSavedRecording
        assertNotNull(savedRecording)
        assertTrue(savedRecording.isNoiseReduced)
        assertEquals("/processed.pcm", savedRecording.processedFilePath)
    }

    @Test
    fun stopRecordingWithoutNoiseReductionSkipsProcessing() = runTest {
        val testRecording = createTestRecording()
        fakeAudioRepository.stopRecordingResult = Result.success(testRecording)

        // Disable noise reduction
        screenModel.toggleNoiseReduction(false)

        // Start and stop
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        screenModel.stopRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        val savedRecording = fakeRecordingRepository.lastSavedRecording
        assertNotNull(savedRecording)
        assertFalse(savedRecording.isNoiseReduced)
    }

    @Test
    fun stopRecordingFailureShowsError() = runTest {
        val errorMessage = "Failed to save"
        fakeAudioRepository.stopRecordingResult = Result.failure(Exception(errorMessage))

        // Start and stop
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        screenModel.stopRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        screenModel.uiState.test {
            val state = awaitItem()
            assertEquals(errorMessage, state.error)
            assertFalse(state.isSaving)
        }
    }

    @Test
    fun pauseRecordingUpdatesState() = runTest {
        // Start recording
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        // Pause
        screenModel.pauseRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(fakeAudioRepository.pauseRecordingCalled)

        screenModel.uiState.test {
            val state = awaitItem()
            assertEquals(RecordingState.Paused, state.recordingState)
        }
    }

    @Test
    fun resumeRecordingUpdatesState() = runTest {
        // Start recording
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        // Pause
        screenModel.pauseRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        // Resume
        screenModel.resumeRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(fakeAudioRepository.resumeRecordingCalled)

        screenModel.uiState.test {
            val state = awaitItem()
            assertEquals(RecordingState.Recording, state.recordingState)
        }
    }

    @Test
    fun pauseRecordingFailureShowsError() = runTest {
        val errorMessage = "Failed to pause"
        fakeAudioRepository.pauseRecordingResult = Result.failure(Exception(errorMessage))

        // Start recording
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        // Pause
        screenModel.pauseRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        screenModel.uiState.test {
            val state = awaitItem()
            assertEquals(errorMessage, state.error)
        }
    }

    @Test
    fun resumeRecordingFailureShowsError() = runTest {
        val errorMessage = "Failed to resume"
        fakeAudioRepository.resumeRecordingResult = Result.failure(Exception(errorMessage))

        // Start and pause first
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()
        screenModel.pauseRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        // Resume
        screenModel.resumeRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        screenModel.uiState.test {
            val state = awaitItem()
            assertEquals(errorMessage, state.error)
        }
    }

    @Test
    fun toggleNoiseReductionUpdatesState() = runTest {
        screenModel.uiState.test {
            val initial = awaitItem()
            assertTrue(initial.applyNoiseReduction)

            screenModel.toggleNoiseReduction(false)
            val updated = awaitItem()
            assertFalse(updated.applyNoiseReduction)

            screenModel.toggleNoiseReduction(true)
            val restored = awaitItem()
            assertTrue(restored.applyNoiseReduction)
        }
    }

    @Test
    fun clearErrorRemovesError() = runTest {
        // Cause an error
        fakeAudioRepository.startRecordingResult = Result.failure(Exception("Test error"))
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        screenModel.uiState.test {
            val stateWithError = awaitItem()
            assertNotNull(stateWithError.error)

            screenModel.clearError()
            val clearedState = awaitItem()
            assertEquals(null, clearedState.error)
        }
    }

    @Test
    fun resetSavedStateClearsSavedSuccessfully() = runTest {
        val testRecording = createTestRecording()
        fakeAudioRepository.stopRecordingResult = Result.success(testRecording)

        // Complete a recording
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()
        screenModel.toggleNoiseReduction(false) // Skip noise reduction for faster test
        screenModel.stopRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        screenModel.uiState.test {
            val saved = awaitItem()
            assertTrue(saved.savedSuccessfully)

            screenModel.resetSavedState()
            val reset = awaitItem()
            assertFalse(reset.savedSuccessfully)
        }
    }

    @Test
    fun amplitudeUpdatesAreReflectedInState() = runTest {
        // Start recording
        screenModel.startRecording()
        testDispatcher.scheduler.advanceUntilIdle()

        screenModel.uiState.test {
            skipItems(1) // Skip initial state

            fakeAudioRepository.emitAmplitude(0.5f)
            testDispatcher.scheduler.advanceUntilIdle()

            val state = awaitItem()
            assertEquals(0.5f, state.amplitude)

            cancelAndConsumeRemainingEvents() // Clean up any remaining events
        }
    }

    @Test
    fun recordingStateChangesAreObserved() = runTest {
        screenModel.uiState.test {
            val initial = awaitItem()
            assertEquals(RecordingState.Idle, initial.recordingState)

            // Change state through the fake repository
            fakeAudioRepository.setRecordingState(RecordingState.Recording)
            testDispatcher.scheduler.advanceUntilIdle()

            val recording = awaitItem()
            assertEquals(RecordingState.Recording, recording.recordingState)

            fakeAudioRepository.setRecordingState(RecordingState.Paused)
            testDispatcher.scheduler.advanceUntilIdle()

            val paused = awaitItem()
            assertEquals(RecordingState.Paused, paused.recordingState)
        }
    }

    private fun createTestRecording(): Recording {
        val now = Clock.System.now()
        return Recording(
            id = now.toEpochMilliseconds().toString(),
            name = "Test Recording",
            filePath = "/test/recording.pcm",
            duration = 5000L,
            createdAt = now,
            fileSize = 1024L
        )
    }
}
