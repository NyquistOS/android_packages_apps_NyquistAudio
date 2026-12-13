/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.repository

import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.DacPreset
import com.nyquistos.audio.domain.model.DacState
import com.nyquistos.audio.domain.model.DacStatus
import kotlinx.coroutines.flow.StateFlow

/**
 * The DACs' settings and presets (IDac). A call that fails throws an
 * AudioServiceException; [state] follows every change, by any client.
 */
interface DacRepository {
    val state: StateFlow<DacState>

    /** The DACs' lock and rate now, or null while the service is out of reach. */
    suspend fun status(): DacStatus?

    suspend fun setSettings(settings: DacConfig)

    suspend fun applyPreset(id: String)

    suspend fun createPreset(name: String, settings: DacConfig): DacPreset

    suspend fun renamePreset(id: String, name: String)

    suspend fun deletePreset(id: String)

    suspend fun setIdlePowerDownMs(ms: Int)
}
