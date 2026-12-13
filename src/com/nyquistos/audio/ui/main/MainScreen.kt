/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyquistos.audio.R
import com.nyquistos.audio.domain.model.DacState
import com.nyquistos.audio.domain.model.DacStatus
import com.nyquistos.audio.ui.components.Footer
import com.nyquistos.audio.ui.components.Preference
import com.nyquistos.audio.ui.components.PreferenceCategory
import com.nyquistos.audio.ui.components.SettingsScaffold
import com.nyquistos.audio.ui.navigation.Destination
import com.nyquistos.audio.ui.text.errorMessage
import com.nyquistos.audio.ui.text.presetName
import com.nyquistos.audio.ui.text.rememberFormats

/**
 * The app's first screen: what the DACs are doing (the preset in effect,
 * their lock and rate) and the way to the other screens.
 */
@Composable
fun MainScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: MainViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MainContent(state, onNavigate, onBack)
}

@Composable
private fun MainContent(
    state: MainViewModel.UiState,
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
) {
    val resources = LocalResources.current
    val dac = state.dac
    val ready = dac is DacState.Ready
    SettingsScaffold(title = stringResource(R.string.app_name), onBack = onBack) {
        PreferenceCategory(stringResource(R.string.main_status))
        Preference(
            title = stringResource(R.string.main_active_preset),
            summary = when (dac) {
                is DacState.Ready -> dac.activePreset?.let { resources.presetName(it) }
                    ?: stringResource(R.string.main_no_preset)
                DacState.Connecting -> stringResource(R.string.main_connecting)
                DacState.Unavailable -> stringResource(R.string.main_unavailable_short)
                is DacState.Failed -> resources.errorMessage(dac.error)
            },
            enabled = ready,
            onClick = { onNavigate(Destination.Presets) },
        )
        Preference(title = stringResource(R.string.main_lock), summary = lockSummary(state.status))
        Preference(title = stringResource(R.string.main_rate), summary = rateSummary(state.status))

        PreferenceCategory(stringResource(R.string.main_settings))
        Preference(
            title = stringResource(R.string.dac_title),
            summary = stringResource(R.string.dac_summary),
            icon = painterResource(R.drawable.ic_dac),
            enabled = ready,
            onClick = { onNavigate(Destination.Dac) },
        )
        Preference(
            title = stringResource(R.string.presets_title),
            summary = stringResource(R.string.presets_summary),
            icon = painterResource(R.drawable.ic_presets),
            enabled = ready,
            onClick = { onNavigate(Destination.Presets) },
        )
        Preference(
            title = stringResource(R.string.playback_title),
            summary = stringResource(R.string.playback_summary),
            icon = painterResource(R.drawable.ic_playback),
            onClick = { onNavigate(Destination.Playback) },
        )
        Preference(
            title = stringResource(R.string.mic_title),
            summary = stringResource(R.string.mic_summary),
            icon = painterResource(R.drawable.ic_mic),
            onClick = { onNavigate(Destination.Mic) },
        )
        if (dac is DacState.Unavailable) Footer(stringResource(R.string.main_unavailable))
    }
}

@Composable
private fun lockSummary(status: DacStatus?): String = stringResource(
    when {
        status == null -> R.string.main_status_unknown
        status.leftLocked && status.rightLocked -> R.string.main_lock_both
        status.leftLocked -> R.string.main_lock_left_only
        status.rightLocked -> R.string.main_lock_right_only
        else -> R.string.main_lock_none
    })

@Composable
private fun rateSummary(status: DacStatus?): String {
    val formats = rememberFormats()
    return when {
        status == null -> stringResource(R.string.main_status_unknown)
        status.sampleRateHz > 0 -> formats.rate(status.sampleRateHz)
        status.leftLocked || status.rightLocked -> stringResource(R.string.main_rate_unknown)
        else -> stringResource(R.string.main_rate_none)
    }
}
