/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nyquistos.audio.domain.model.DacState
import com.nyquistos.audio.domain.model.DacStatus
import com.nyquistos.audio.domain.repository.DacRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class MainViewModel @Inject constructor(dac: DacRepository) : ViewModel() {
    data class UiState(
        val dac: DacState = DacState.Connecting,
        /** Read from the chips every second while the screen shows; null when unknown. */
        val status: DacStatus? = null,
    )

    private val status = flow {
        while (true) {
            emit(dac.status())
            delay(STATUS_INTERVAL_MS)
        }
    }

    val uiState: StateFlow<UiState> = combine(dac.state, status, ::UiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState())

    private companion object {
        const val STATUS_INTERVAL_MS = 1000L
        const val STOP_TIMEOUT_MS = 5000L
    }
}
