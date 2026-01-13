package com.v11n.shared.core.di

import com.v11n.shared.core.permission.PermissionManager
import com.v11n.shared.core.service.BackgroundRecordingController
import com.v11n.shared.core.service.BackgroundRecordingService
import com.v11n.shared.data.datasource.AudioExporter
import com.v11n.shared.data.datasource.AudioNormalizer
import com.v11n.shared.data.datasource.AudioPlayer
import com.v11n.shared.data.datasource.AudioRecorder
import com.v11n.shared.data.datasource.FileStorage
import com.v11n.shared.data.datasource.NoiseReducer
import com.v11n.shared.data.datasource.VoiceSeparator
import com.v11n.shared.data.datasource.createAudioExporter
import com.v11n.shared.data.datasource.createAudioNormalizer
import com.v11n.shared.data.datasource.createNoiseReducer
import com.v11n.shared.data.datasource.createVoiceSeparator
import com.v11n.shared.data.db.DriverFactory
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformModule: Module = module {
    single { PermissionManager(androidContext()) }
    single<BackgroundRecordingService> { BackgroundRecordingController(androidContext()) }
    single { AudioRecorder(androidContext()) }
    single { AudioPlayer(androidContext()) }
    single<NoiseReducer> { createNoiseReducer(androidContext()) }
    single<VoiceSeparator> { createVoiceSeparator(androidContext()) }
    single<AudioNormalizer> { createAudioNormalizer() }
    single<AudioExporter> { createAudioExporter(androidContext()) }
    single { FileStorage(androidContext()) }
    single { DriverFactory(androidContext()) }
}
