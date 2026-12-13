/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.usecase

import com.nyquistos.audio.domain.model.MicState
import com.nyquistos.audio.domain.repository.MicRepository
import com.nyquistos.audio.domain.repository.MicRouting
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Gives the framework the stored choice of microphone again, as after a boot. */
class RestoreMicRoutingUseCase @Inject constructor(
    private val mic: MicRepository,
    private val routing: MicRouting,
) {
    /**
     * Waits up to [timeoutMs] for IMic; returns false when it is not there,
     * cannot be read, or the framework refused the choice.
     */
    suspend operator fun invoke(timeoutMs: Long): Boolean {
        val state = withTimeoutOrNull(timeoutMs) {
            mic.state.first { it !is MicState.Connecting }
        }
        val ready = state as? MicState.Ready ?: return false
        return routing.apply(ready.settings.preference)
    }
}
