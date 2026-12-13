/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.di

import com.nyquistos.audio.data.file.DocumentFilterFileRepository
import com.nyquistos.audio.data.file.DocumentPresetFileRepository
import com.nyquistos.audio.data.hal.AidlDacRepository
import com.nyquistos.audio.data.hal.AidlMicRepository
import com.nyquistos.audio.data.system.AudioManagerMicRouting
import com.nyquistos.audio.data.system.SystemPropertyPlaybackRepository
import com.nyquistos.audio.domain.repository.DacRepository
import com.nyquistos.audio.domain.repository.FilterFileRepository
import com.nyquistos.audio.domain.repository.MicRepository
import com.nyquistos.audio.domain.repository.MicRouting
import com.nyquistos.audio.domain.repository.PlaybackRepository
import com.nyquistos.audio.domain.repository.PresetFileRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The scope of work that outlives any screen: the HAL connections, the boot receiver. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
internal object CoroutinesModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds
    abstract fun dacRepository(impl: AidlDacRepository): DacRepository

    @Binds
    abstract fun micRepository(impl: AidlMicRepository): MicRepository

    @Binds
    abstract fun micRouting(impl: AudioManagerMicRouting): MicRouting

    @Binds
    abstract fun playbackRepository(impl: SystemPropertyPlaybackRepository): PlaybackRepository

    @Binds
    abstract fun presetFileRepository(impl: DocumentPresetFileRepository): PresetFileRepository

    @Binds
    abstract fun filterFileRepository(impl: DocumentFilterFileRepository): FilterFileRepository
}
