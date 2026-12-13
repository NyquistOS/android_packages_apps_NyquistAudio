/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.usecase

import com.nyquistos.audio.domain.model.AudioServiceException
import com.nyquistos.audio.domain.model.MicConfig
import com.nyquistos.audio.domain.repository.MicRepository
import com.nyquistos.audio.domain.repository.MicRouting
import javax.inject.Inject

/**
 * Changes the microphones' settings: IMic stores them, and the framework is
 * told of a new choice of microphone, which IMic cannot route itself.
 */
class ChangeMicSettingsUseCase @Inject constructor(
    private val mic: MicRepository,
    private val routing: MicRouting,
) {
    enum class Result {
        APPLIED,
        /** IMic stored the settings, but the framework refused the microphone. */
        ROUTING_REFUSED,
    }

    /** Changes [current] to [target]; throws AudioServiceException when IMic refuses. */
    suspend operator fun invoke(current: MicConfig, target: MicConfig): Result {
        val applied = try {
            mic.setSettings(target)
        } catch (e: AudioServiceException) {
            // Applied but not stored: in effect until the HAL restarts.
            if (e.kind == AudioServiceException.Kind.STORAGE &&
                target.preference != current.preference) {
                routing.apply(target.preference)
            }
            throw e
        }
        if (applied.preference != current.preference && !routing.apply(applied.preference)) {
            return Result.ROUTING_REFUSED
        }
        return Result.APPLIED
    }
}
