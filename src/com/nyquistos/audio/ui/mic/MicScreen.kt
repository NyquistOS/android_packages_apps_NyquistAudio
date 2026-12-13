/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.mic

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyquistos.audio.R
import com.nyquistos.audio.domain.model.HighPassFilter
import com.nyquistos.audio.domain.model.MicBiasVoltage
import com.nyquistos.audio.domain.model.MicConfig
import com.nyquistos.audio.domain.model.MicInput
import com.nyquistos.audio.domain.model.MicLimits
import com.nyquistos.audio.domain.model.MicPreference
import com.nyquistos.audio.domain.model.MicState
import com.nyquistos.audio.domain.model.MicStatus
import com.nyquistos.audio.domain.model.MicTuning
import com.nyquistos.audio.ui.components.Footer
import com.nyquistos.audio.ui.components.ListPreference
import com.nyquistos.audio.ui.components.Preference
import com.nyquistos.audio.ui.components.PreferenceCategory
import com.nyquistos.audio.ui.components.RangePreference
import com.nyquistos.audio.ui.components.SettingsScaffold
import com.nyquistos.audio.ui.range.MicGainRangeSpec
import com.nyquistos.audio.ui.text.UserMessageEffect
import com.nyquistos.audio.ui.text.micErrorMessage
import com.nyquistos.audio.ui.text.rememberFormats

@Composable
fun MicScreen(onBack: () -> Unit, viewModel: MicViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val formats = rememberFormats()
    val snackbar = remember { SnackbarHostState() }
    UserMessageEffect(state.message, snackbar, viewModel::onMessageShown)

    val ready = state.mic as? MicState.Ready
    val config = ready?.settings ?: MicConfig()
    val enabled = ready != null
    val onChange = viewModel::change

    SettingsScaffold(
        title = stringResource(R.string.mic_title),
        onBack = onBack,
        snackbarHostState = snackbar,
    ) {
        PreferenceCategory(stringResource(R.string.mic_status))
        val failed = state.mic as? MicState.Failed
        Preference(
            title = stringResource(R.string.mic_input),
            summary = failed?.let { resources.micErrorMessage(it.error) }
                ?: inputSummary(state.status),
        )
        Preference(title = stringResource(R.string.mic_format), summary = formatSummary(state.status))

        PreferenceCategory(stringResource(R.string.mic_routing))
        ListPreference(
            title = stringResource(R.string.mic_preference),
            entries = mapOf(
                MicPreference.AUTOMATIC to stringResource(R.string.mic_preference_automatic),
                MicPreference.BUILT_IN to stringResource(R.string.mic_preference_built_in),
            ),
            selected = config.preference,
            enabled = enabled,
            onSelect = { v -> onChange { it.copy(preference = v) } },
        )

        PreferenceCategory(stringResource(R.string.mic_processed))
        val tunings = MicTuning.entries.associateWith { stringResource(tuningName(it)) }
        val tuning = config.tuning
        ListPreference(
            title = stringResource(R.string.mic_tuning),
            entries = tunings,
            selected = tuning,
            summary = if (tuning == null) {
                stringResource(R.string.mic_tuning_custom)
            } else {
                stringResource(R.string.mic_tuning_summary, tunings.getValue(tuning),
                    stringResource(tuningSummary(tuning)))
            },
            enabled = enabled,
            onSelect = { v -> onChange { it.withTuning(v) } },
        )
        RangePreference(
            title = stringResource(R.string.mic_gain),
            spec = remember { MicGainRangeSpec() },
            value = config.gainDb,
            describe = { resources.getString(R.string.value_db, it.toString()) },
            explanation = stringResource(R.string.mic_gain_explain),
            enabled = enabled,
            onPick = { v -> onChange { it.copy(gainDb = v) } },
        )
        ListPreference(
            title = stringResource(R.string.mic_hpf),
            entries = HighPassFilter.entries.associateWith { filterName(it) },
            selected = config.highPassFilter,
            enabled = enabled,
            onSelect = { v -> onChange { it.copy(highPassFilter = v) } },
        )
        Footer(stringResource(R.string.mic_processed_footer, MicLimits.UNPROCESSED_GAIN_DB))

        PreferenceCategory(stringResource(R.string.mic_built_in))
        ListPreference(
            title = stringResource(R.string.mic_bias),
            entries = MicBiasVoltage.entries.associateWith {
                val volts = formats.volts(it.millivolts)
                if (it == DEFAULT_BIAS) stringResource(R.string.mic_bias_default, volts) else volts
            },
            selected = config.builtInMicBias,
            enabled = enabled,
            onSelect = { v -> onChange { it.copy(builtInMicBias = v) } },
        )
        Footer(stringResource(R.string.mic_bias_footer))

        if (state.mic is MicState.Unavailable) Footer(stringResource(R.string.mic_unavailable))
    }
}

@Composable
private fun inputSummary(status: MicStatus?): String {
    if (status == null) return stringResource(R.string.main_status_unknown)
    val input = stringResource(
        when (status.input) {
            MicInput.NONE -> R.string.mic_input_none
            MicInput.BUILT_IN -> R.string.mic_input_built_in
            MicInput.HEADSET -> R.string.mic_input_headset
        })
    return if (status.muted) stringResource(R.string.mic_input_muted, input) else input
}

@Composable
private fun formatSummary(status: MicStatus?): String {
    val formats = rememberFormats()
    return when {
        status == null -> stringResource(R.string.main_status_unknown)
        status.input == MicInput.NONE -> stringResource(R.string.main_rate_none)
        else -> {
            val processing = if (status.unprocessed) {
                stringResource(R.string.mic_format_unprocessed)
            } else {
                // The filter's corner at the rate the uplink runs at.
                val corner = if (status.highPassFilter == HighPassFilter.OFF) {
                    stringResource(R.string.mic_hpf_off)
                } else {
                    formats.hz(status.highPassFilter.cornerAt(status.sampleRateHz))
                }
                stringResource(R.string.mic_format_processed,
                    stringResource(R.string.value_db, status.gainDb.toString()), corner)
            }
            stringResource(R.string.mic_format_summary, formats.rate(status.sampleRateHz),
                processing)
        }
    }
}

@Composable
private fun filterName(filter: HighPassFilter): String {
    val hz = stringResource(R.string.value_hz, filter.cornerHz.toString())
    return when (filter) {
        HighPassFilter.OFF -> stringResource(R.string.mic_hpf_off)
        DEFAULT_FILTER -> stringResource(R.string.mic_hpf_default, hz)
        else -> hz
    }
}

private fun tuningName(tuning: MicTuning): Int = when (tuning) {
    MicTuning.STANDARD -> R.string.mic_tuning_standard
    MicTuning.LOUD -> R.string.mic_tuning_loud
    MicTuning.QUIET -> R.string.mic_tuning_quiet
    MicTuning.FULL_RANGE -> R.string.mic_tuning_full_range
}

private fun tuningSummary(tuning: MicTuning): Int = when (tuning) {
    MicTuning.STANDARD -> R.string.mic_tuning_standard_summary
    MicTuning.LOUD -> R.string.mic_tuning_loud_summary
    MicTuning.QUIET -> R.string.mic_tuning_quiet_summary
    MicTuning.FULL_RANGE -> R.string.mic_tuning_full_range_summary
}

private val DEFAULT_BIAS = MicConfig().builtInMicBias
private val DEFAULT_FILTER = MicConfig().highPassFilter
