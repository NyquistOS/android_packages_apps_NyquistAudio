/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.repository

import com.nyquistos.audio.domain.model.MicConfig
import com.nyquistos.audio.domain.model.MicState
import com.nyquistos.audio.domain.model.MicStatus
import kotlinx.coroutines.flow.StateFlow

/** The microphones' settings (IMic); failures throw AudioServiceException. */
interface MicRepository {
    val state: StateFlow<MicState>

    /** What the uplink does now, or null while the service is out of reach. */
    suspend fun status(): MicStatus?

    /** Applies and stores [settings]; returns them as they are in effect. */
    suspend fun setSettings(settings: MicConfig): MicConfig
}
