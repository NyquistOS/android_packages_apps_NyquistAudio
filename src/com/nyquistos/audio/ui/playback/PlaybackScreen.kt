/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.playback

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyquistos.audio.R
import com.nyquistos.audio.domain.model.DsdOption
import com.nyquistos.audio.domain.model.Limits
import com.nyquistos.audio.ui.components.Footer
import com.nyquistos.audio.ui.components.ListPreference
import com.nyquistos.audio.ui.components.PreferenceCategory
import com.nyquistos.audio.ui.components.RangePreference
import com.nyquistos.audio.ui.components.SettingsScaffold
import com.nyquistos.audio.ui.components.SwitchPreference
import com.nyquistos.audio.ui.range.DelayRangeSpec
import com.nyquistos.audio.ui.range.RangeSpec.Mark
import com.nyquistos.audio.ui.range.RangeSpec.MarkLabel
import com.nyquistos.audio.ui.text.UserMessageEffect
import com.nyquistos.audio.ui.text.rememberFormats

@Composable
fun PlaybackScreen(onBack: () -> Unit, viewModel: PlaybackViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    UserMessageEffect(state.message, snackbar, viewModel::onMessageShown)
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val resources = LocalResources.current
    val locale = rememberFormats().locale

    SettingsScaffold(
        title = stringResource(R.string.playback_title),
        onBack = onBack,
        snackbarHostState = snackbar,
    ) {
        PreferenceCategory(stringResource(R.string.playback_output))
        SwitchPreference(
            title = stringResource(R.string.playback_bit_perfect),
            summary = stringResource(R.string.playback_bit_perfect_summary),
            checked = state.settings.implicitBitPerfect,
            onCheckedChange = viewModel::setImplicitBitPerfect,
        )
        val delaySpec = remember {
            DelayRangeSpec(Limits.IDLE_POWER_DOWN_MAX_MS, listOf(
                Mark(0, MarkLabel.IMMEDIATE),
                Mark(Limits.IDLE_POWER_DOWN_DEFAULT_MS, MarkLabel.DEFAULT),
                Mark(HOLD_OFF_MS, MarkLabel.HOLD_OFF)))
        }
        RangePreference(
            title = stringResource(R.string.playback_idle),
            spec = delaySpec,
            value = state.idlePowerDownMs ?: Limits.IDLE_POWER_DOWN_DEFAULT_MS,
            describe = {
                if (it == 0) resources.getString(R.string.playback_idle_immediately)
                else resources.getString(R.string.playback_idle_after, delaySpec.format(it, locale))
            },
            explanation = stringResource(R.string.playback_idle_explain),
            enabled = state.idlePowerDownMs != null,
            onPick = viewModel::setIdlePowerDownMs,
        )
        Footer(stringResource(R.string.playback_output_footer))

        PreferenceCategory(stringResource(R.string.playback_dsd))
        for ((option, title, entries) in DSD_OPTIONS) {
            ListPreference(
                title = stringResource(title),
                entries = option.values.zip(stringArrayResource(entries)).toMap(),
                selected = state.settings.dsd[option],
                onSelect = { viewModel.setDsdOption(option, it) },
            )
        }
        Footer(stringResource(R.string.playback_dsd_footer))
    }
}

private data class DsdOptionLabels(
    val option: DsdOption,
    @param:StringRes val title: Int,
    @param:ArrayRes val entries: Int,
)

/** The DSD options in the order shown; each string array follows its option's values. */
private val DSD_OPTIONS = listOf(
    DsdOptionLabels(DsdOption.FILTER_PHASE, R.string.playback_dsd_filter_phase,
        R.array.dsd_filter_phases),
    DsdOptionLabels(DsdOption.FILTER_BANDWIDTH, R.string.playback_dsd_filter_bandwidth,
        R.array.dsd_filter_bandwidths),
    DsdOptionLabels(DsdOption.OUTPUT_RATE, R.string.playback_dsd_output_rate,
        R.array.dsd_output_rates),
    DsdOptionLabels(DsdOption.GAIN, R.string.playback_dsd_gain, R.array.dsd_gains),
    DsdOptionLabels(DsdOption.CHANNELS, R.string.playback_dsd_channels, R.array.dsd_channels),
)

private const val HOLD_OFF_MS = 30000
