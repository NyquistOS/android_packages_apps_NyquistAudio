/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.playback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nyquistos.audio.domain.model.AudioServiceException
import com.nyquistos.audio.domain.model.DacState
import com.nyquistos.audio.domain.model.DsdOption
import com.nyquistos.audio.domain.model.PlaybackSettings
import com.nyquistos.audio.domain.repository.DacRepository
import com.nyquistos.audio.domain.repository.PlaybackRepository
import com.nyquistos.audio.ui.text.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * How playback reaches the DACs: implicit bit-perfect playback, the DACs'
 * idle power-down delay and the DSD to PCM conversion.
 */
@HiltViewModel
class PlaybackViewModel @Inject constructor(
    private val playback: PlaybackRepository,
    private val dac: DacRepository,
) : ViewModel() {
    data class UiState(
        val settings: PlaybackSettings,
        /** Null while the DACs cannot be reached. */
        val idlePowerDownMs: Int? = null,
        val message: UserMessage? = null,
    )

    private val settings = MutableStateFlow(playback.settings())
    private val message = MutableStateFlow<UserMessage?>(null)

    val uiState: StateFlow<UiState> = combine(settings, dac.state, message) { s, state, m ->
        UiState(s, (state as? DacState.Ready)?.idlePowerDownMs, m)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        UiState(settings.value),
    )

    /** Reads the options again: adb may set them too. */
    fun refresh() {
        settings.value = playback.settings()
    }

    fun setImplicitBitPerfect(enabled: Boolean) {
        if (!playback.setImplicitBitPerfect(enabled)) message.value = UserMessage.PropertyNotSet
        refresh()
    }

    fun setDsdOption(option: DsdOption, value: String) {
        if (!playback.setDsdOption(option, value)) message.value = UserMessage.PropertyNotSet
        refresh()
    }

    fun setIdlePowerDownMs(ms: Int) {
        viewModelScope.launch {
            try {
                dac.setIdlePowerDownMs(ms)
            } catch (e: AudioServiceException) {
                message.value = UserMessage.DacError(e)
            }
        }
    }

    fun onMessageShown() {
        message.value = null
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5000L
    }
}
