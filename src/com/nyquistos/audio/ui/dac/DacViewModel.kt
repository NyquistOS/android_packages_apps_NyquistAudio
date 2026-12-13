/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.dac

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nyquistos.audio.domain.model.AudioServiceException
import com.nyquistos.audio.domain.model.CustomFilter
import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.DacState
import com.nyquistos.audio.domain.model.FileException
import com.nyquistos.audio.domain.model.FilterShape
import com.nyquistos.audio.domain.repository.DacRepository
import com.nyquistos.audio.domain.repository.FilterFileRepository
import com.nyquistos.audio.ui.text.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Every setting of the DACs. What the screen shows is read back from the
 * driver; a change applies at once and is stored by the HAL.
 */
@HiltViewModel
class DacViewModel @Inject constructor(
    private val dac: DacRepository,
    private val filterFiles: FilterFileRepository,
) : ViewModel() {
    data class UiState(
        /** In effect; null while the DACs cannot be reached. */
        val settings: DacConfig? = null,
        /** Coefficients read from a file, waiting for the user to load them. */
        val pendingFilter: CustomFilter? = null,
        val fileError: FileException? = null,
        val message: UserMessage? = null,
    )

    private val local = MutableStateFlow(UiState())

    val uiState: StateFlow<UiState> = combine(dac.state, local) { state, local ->
        local.copy(settings = (state as? DacState.Ready)?.settings)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState())

    private val settings: DacConfig?
        get() = (dac.state.value as? DacState.Ready)?.settings

    /** Applies a change of the settings in effect. */
    fun change(transform: (DacConfig) -> DacConfig) {
        val current = settings ?: return
        val next = transform(current)
        if (next == current) return
        viewModelScope.launch {
            try {
                dac.setSettings(next)
            } catch (e: AudioServiceException) {
                show(UserMessage.DacError(e))
            }
        }
    }

    fun importFilter(uri: String) {
        viewModelScope.launch {
            try {
                val filter = filterFiles.read(uri)
                local.update { it.copy(pendingFilter = filter) }
            } catch (e: FileException) {
                local.update { it.copy(fileError = e) }
            }
        }
    }

    /** Loads the coefficients read from a file; [use] selects them too. */
    fun loadPendingFilter(use: Boolean) {
        val filter = local.value.pendingFilter ?: return
        local.update { it.copy(pendingFilter = null) }
        // Replacing the coefficients in use is using them.
        change {
            if (use) it.copy(customFilter = filter, filterShape = FilterShape.CUSTOM)
            else it.copy(customFilter = filter)
        }
    }

    fun dismissPendingFilter() = local.update { it.copy(pendingFilter = null) }

    fun exportFilter(uri: String) {
        val filter = settings?.customFilter ?: return
        viewModelScope.launch {
            try {
                filterFiles.write(uri, filter)
                show(UserMessage.Exported)
            } catch (e: FileException) {
                local.update { it.copy(fileError = e) }
            }
        }
    }

    /** Unloads coefficients that are not in use. */
    fun unloadFilter() = change {
        if (it.filterShape == FilterShape.CUSTOM) it else it.copy(customFilter = null)
    }

    fun onFileErrorShown() = local.update { it.copy(fileError = null) }

    fun onMessageShown() = local.update { it.copy(message = null) }

    private fun show(message: UserMessage) = local.update { it.copy(message = message) }

    private companion object {
        const val STOP_TIMEOUT_MS = 5000L
    }
}
