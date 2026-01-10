package com.voithenticity.shared.core.di

import com.voithenticity.shared.core.permission.PermissionManager
import com.voithenticity.shared.core.service.BackgroundRecordingController
import com.voithenticity.shared.core.service.BackgroundRecordingService
import com.voithenticity.shared.data.datasource.AudioPlayer
import com.voithenticity.shared.data.datasource.AudioRecorder
import com.voithenticity.shared.data.datasource.FileStorage
import com.voithenticity.shared.data.datasource.NoiseReducer
import com.voithenticity.shared.data.datasource.createNoiseReducer
import com.voithenticity.shared.data.db.DriverFactory
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformModule: Module = module {
    single { PermissionManager() }
    single<BackgroundRecordingService> { BackgroundRecordingController() }
    single { AudioRecorder() }
    single { AudioPlayer() }
    single<NoiseReducer> { createNoiseReducer() }
    single { FileStorage() }
    single { DriverFactory() }
}
