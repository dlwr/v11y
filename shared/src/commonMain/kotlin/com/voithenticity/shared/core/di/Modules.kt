package com.voithenticity.shared.core.di

import com.voithenticity.shared.data.db.DriverFactory
import com.voithenticity.shared.data.repository.AudioRepositoryImpl
import com.voithenticity.shared.data.repository.RecordingRepositoryImpl
import com.voithenticity.shared.db.AppDatabase
import com.voithenticity.shared.domain.repository.AudioRepository
import com.voithenticity.shared.domain.repository.RecordingRepository
import com.voithenticity.shared.presentation.screen.home.HomeScreenModel
import com.voithenticity.shared.presentation.screen.recording.RecordingScreenModel
import com.voithenticity.shared.presentation.screen.playback.PlaybackScreenModel
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.bind
import org.koin.dsl.module

val commonModule = module {
    // Database
    single { get<DriverFactory>().createDriver() }
    single { AppDatabase(get()) }

    // Repositories
    singleOf(::AudioRepositoryImpl) bind AudioRepository::class
    single<RecordingRepository> { RecordingRepositoryImpl(get(), get()) }

    // ScreenModels
    factoryOf(::HomeScreenModel)
    factoryOf(::RecordingScreenModel)
    factoryOf(::PlaybackScreenModel)
}

expect val platformModule: org.koin.core.module.Module

fun appModules() = listOf(commonModule, platformModule)

fun initKoin(appDeclaration: KoinAppDeclaration = {}) = startKoin {
    appDeclaration()
    modules(appModules())
}
