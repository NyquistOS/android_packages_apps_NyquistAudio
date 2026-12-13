/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.presets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nyquistos.audio.domain.model.AudioServiceException
import com.nyquistos.audio.domain.model.DacPreset
import com.nyquistos.audio.domain.model.DacState
import com.nyquistos.audio.domain.model.FileException
import com.nyquistos.audio.domain.model.PresetFileContents
import com.nyquistos.audio.domain.repository.DacRepository
import com.nyquistos.audio.domain.repository.PresetFileRepository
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
 * The presets: applying one, saving the settings in effect as a new one,
 * renaming and deleting the user's, and preset files.
 */
@HiltViewModel
class PresetsViewModel @Inject constructor(
    private val dac: DacRepository,
    private val presetFiles: PresetFileRepository,
) : ViewModel() {
    data class UiState(
        /** The presets; null while the DACs cannot be reached. */
        val presets: DacState.Ready? = null,
        /** A preset read from a file, waiting for the user to name it. */
        val pendingImport: PresetFileContents? = null,
        val fileError: FileException? = null,
        val message: UserMessage? = null,
    )

    private val local = MutableStateFlow(UiState())

    val uiState: StateFlow<UiState> = combine(dac.state, local) { state, local ->
        local.copy(presets = state as? DacState.Ready)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState())

    private val ready: DacState.Ready?
        get() = dac.state.value as? DacState.Ready

    fun applyPreset(preset: DacPreset) = callDac { dac.applyPreset(preset.id) }

    /** Saves the settings in effect as a new preset. */
    fun saveCurrent(name: String) {
        val settings = ready?.settings ?: return
        callDac { dac.createPreset(name, settings) }
    }

    fun rename(preset: DacPreset, name: String) = callDac { dac.renamePreset(preset.id, name) }

    fun delete(preset: DacPreset) = callDac { dac.deletePreset(preset.id) }

    fun import(uri: String) {
        viewModelScope.launch {
            val contents = try {
                presetFiles.read(uri)
            } catch (e: FileException) {
                local.update { it.copy(fileError = e) }
                return@launch
            }
            if (ready?.canCreatePreset == false) {
                show(UserMessage.DacError(AudioServiceException(
                    AudioServiceException.Kind.TOO_MANY_PRESETS, "no room for a preset")))
                return@launch
            }
            local.update { it.copy(pendingImport = contents) }
        }
    }

    /** Creates the preset read from a file, under the [name] the user gave it. */
    fun completeImport(name: String) {
        val contents = local.value.pendingImport ?: return
        local.update { it.copy(pendingImport = null) }
        callDac { dac.createPreset(name, contents.settings) }
    }

    fun cancelImport() = local.update { it.copy(pendingImport = null) }

    /** Writes [preset] to a file, under the [name] it is shown with. */
    fun export(preset: DacPreset, name: String, uri: String) {
        viewModelScope.launch {
            try {
                presetFiles.write(uri, name, preset.settings)
                show(UserMessage.Exported)
            } catch (e: FileException) {
                local.update { it.copy(fileError = e) }
            }
        }
    }

    fun onFileErrorShown() = local.update { it.copy(fileError = null) }

    fun onMessageShown() = local.update { it.copy(message = null) }

    private fun show(message: UserMessage) = local.update { it.copy(message = message) }

    /** Runs a call of IDac, saying what went wrong if it fails. */
    private fun callDac(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: AudioServiceException) {
                show(UserMessage.DacError(e))
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5000L
    }
}
