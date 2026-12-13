/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.mic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nyquistos.audio.domain.model.AudioServiceException
import com.nyquistos.audio.domain.model.MicConfig
import com.nyquistos.audio.domain.model.MicState
import com.nyquistos.audio.domain.model.MicStatus
import com.nyquistos.audio.domain.repository.MicRepository
import com.nyquistos.audio.domain.usecase.ChangeMicSettingsUseCase
import com.nyquistos.audio.ui.text.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The microphones: which one records with a headset plugged in, the gain
 * and filter of processed recordings, the built-in microphone's bias, and
 * what the uplink does now (read every second while the screen shows).
 */
@HiltViewModel
class MicViewModel @Inject constructor(
    private val mic: MicRepository,
    private val changeMicSettings: ChangeMicSettingsUseCase,
) : ViewModel() {
    data class UiState(
        val mic: MicState = MicState.Connecting,
        /** Null when unknown. */
        val status: MicStatus? = null,
        val message: UserMessage? = null,
    )

    private val status = flow {
        while (true) {
            emit(mic.status())
            delay(STATUS_INTERVAL_MS)
        }
    }
    private val message = MutableStateFlow<UserMessage?>(null)

    val uiState: StateFlow<UiState> = combine(mic.state, status, message, ::UiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState())

    fun change(edit: (MicConfig) -> MicConfig) {
        val current = (mic.state.value as? MicState.Ready)?.settings ?: return
        val target = edit(current)
        if (target == current) return
        viewModelScope.launch {
            try {
                if (changeMicSettings(current, target) ==
                    ChangeMicSettingsUseCase.Result.ROUTING_REFUSED) {
                    message.value = UserMessage.MicRoutingRefused
                }
            } catch (e: AudioServiceException) {
                message.value = UserMessage.MicError(e)
            }
        }
    }

    fun onMessageShown() {
        message.value = null
    }

    private companion object {
        const val STATUS_INTERVAL_MS = 1000L
        const val STOP_TIMEOUT_MS = 5000L
    }
}
