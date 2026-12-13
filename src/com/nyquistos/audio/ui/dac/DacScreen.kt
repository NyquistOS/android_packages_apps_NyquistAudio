/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.dac

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyquistos.audio.R
import com.nyquistos.audio.domain.DacUnits
import com.nyquistos.audio.domain.model.CustomFilter
import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.Deemphasis
import com.nyquistos.audio.domain.model.FilterShape
import com.nyquistos.audio.domain.model.IirBandwidth
import com.nyquistos.audio.domain.model.Limits
import com.nyquistos.audio.domain.model.OscillatorBias
import com.nyquistos.audio.domain.model.Stage2Symmetry
import com.nyquistos.audio.ui.components.ActionsDialog
import com.nyquistos.audio.ui.components.Footer
import com.nyquistos.audio.ui.components.ListPreference
import com.nyquistos.audio.ui.components.MessageDialog
import com.nyquistos.audio.ui.components.Preference
import com.nyquistos.audio.ui.components.PreferenceCategory
import com.nyquistos.audio.ui.components.RangePreference
import com.nyquistos.audio.ui.components.SettingsScaffold
import com.nyquistos.audio.ui.components.SwitchPreference
import com.nyquistos.audio.ui.range.BalanceRangeSpec
import com.nyquistos.audio.ui.range.IntRangeSpec
import com.nyquistos.audio.ui.range.RangeSpec.Mark
import com.nyquistos.audio.ui.range.RangeSpec.MarkLabel
import com.nyquistos.audio.ui.range.TrimRangeSpec
import com.nyquistos.audio.ui.text.UserMessageEffect
import com.nyquistos.audio.ui.text.fileErrorMessage
import com.nyquistos.audio.ui.text.rememberFormats

/**
 * Every setting of the ES9018K2M pair the user owns, grouped as the
 * datasheet groups them.
 */
@Composable
fun DacScreen(onBack: () -> Unit, viewModel: DacViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    UserMessageEffect(state.message, snackbar, viewModel::onMessageShown)

    val importFilter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let { uri -> viewModel.importFilter(uri.toString()) }
    }
    val exportFilter =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(TEXT)) {
            it?.let { uri -> viewModel.exportFilter(uri.toString()) }
        }
    val filterFileName = stringResource(R.string.dac_custom_filter_file_name)

    SettingsScaffold(
        title = stringResource(R.string.dac_title),
        onBack = onBack,
        snackbarHostState = snackbar,
    ) {
        DacSettings(
            settings = state.settings ?: DacConfig(),
            enabled = state.settings != null,
            onChange = viewModel::change,
            onImportFilter = { importFilter.launch(arrayOf("text/*", "application/octet-stream")) },
            onExportFilter = { exportFilter.launch(filterFileName) },
            onUnloadFilter = viewModel::unloadFilter,
        )
    }

    state.pendingFilter?.let { filter ->
        AlertDialog(
            onDismissRequest = viewModel::dismissPendingFilter,
            title = { Text(stringResource(R.string.dac_custom_filter_confirm_title)) },
            text = { Text(customFilterSummary(filter)) },
            confirmButton = {
                Row {
                    TextButton(onClick = { viewModel.loadPendingFilter(use = false) }) {
                        Text(stringResource(R.string.dac_custom_filter_load_only))
                    }
                    TextButton(onClick = { viewModel.loadPendingFilter(use = true) }) {
                        Text(stringResource(R.string.dac_custom_filter_load_and_use))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPendingFilter) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    state.fileError?.let { error ->
        MessageDialog(
            title = stringResource(R.string.file_error_title),
            message = resources.fileErrorMessage(error) {
                if (it.line > 0) {
                    resources.getString(R.string.dac_custom_filter_error_line, it.line, it.message)
                } else {
                    resources.getString(R.string.dac_custom_filter_error, it.message)
                }
            },
            onDismiss = viewModel::onFileErrorShown,
        )
    }
}

@Composable
private fun DacSettings(
    settings: DacConfig,
    enabled: Boolean,
    onChange: ((DacConfig) -> DacConfig) -> Unit,
    onImportFilter: () -> Unit,
    onExportFilter: () -> Unit,
    onUnloadFilter: () -> Unit,
) {
    val resources = LocalResources.current
    val formats = rememberFormats()
    val locale = formats.locale

    // Level
    PreferenceCategory(stringResource(R.string.dac_level))
    val trimSpec = remember { TrimRangeSpec() }
    RangePreference(
        title = stringResource(R.string.dac_master_trim),
        spec = trimSpec,
        value = settings.masterTrim,
        describe = { resources.getString(R.string.value_dbfs, trimSpec.format(it, locale)) },
        explanation = stringResource(R.string.dac_master_trim_explain),
        enabled = enabled,
        onPick = { v -> onChange { it.copy(masterTrim = v) } },
    )
    RangePreference(
        title = stringResource(R.string.dac_balance),
        spec = remember { BalanceRangeSpec() },
        value = DacUnits.balanceSteps(settings.leftLevel, settings.rightLevel),
        describe = formats::balance,
        explanation = stringResource(R.string.dac_balance_explain),
        enabled = enabled,
        onPick = { v -> onChange { DacUnits.withBalance(it, v) } },
    )

    // Filters
    PreferenceCategory(stringResource(R.string.dac_filters))
    // CUSTOM is offered once coefficients are loaded.
    val shapes = FilterShape.entries.zip(stringArrayResource(R.array.filter_shapes)).toMap()
    ListPreference(
        title = stringResource(R.string.dac_filter_shape),
        entries = if (settings.customFilter != null) shapes else shapes - FilterShape.CUSTOM,
        selected = settings.filterShape,
        enabled = enabled,
        onSelect = { v -> onChange { it.copy(filterShape = v) } },
    )
    var filterActions by rememberSaveable { mutableStateOf(false) }
    Preference(
        title = stringResource(R.string.dac_custom_filter),
        summary = customFilterSummary(settings.customFilter),
        enabled = enabled,
        onClick = { filterActions = true },
    )
    if (filterActions) {
        val actions = buildList {
            add(stringResource(R.string.dac_custom_filter_import) to onImportFilter)
            if (settings.customFilter != null) {
                add(stringResource(R.string.dac_custom_filter_export) to onExportFilter)
                if (settings.filterShape != FilterShape.CUSTOM) {
                    add(stringResource(R.string.dac_custom_filter_unload) to onUnloadFilter)
                }
            }
        }
        ActionsDialog(
            title = stringResource(R.string.dac_custom_filter),
            actions = actions,
            onDismiss = { filterActions = false },
        )
    }
    ListPreference(
        title = stringResource(R.string.dac_iir_bandwidth),
        entries = IirBandwidth.entries.zip(stringArrayResource(R.array.iir_bandwidths)).toMap(),
        selected = settings.iirBandwidth,
        enabled = enabled,
        onSelect = { v -> onChange { it.copy(iirBandwidth = v) } },
    )
    ListPreference(
        title = stringResource(R.string.dac_deemphasis),
        entries = Deemphasis.entries.zip(stringArrayResource(R.array.deemphases)).toMap(),
        selected = settings.deemphasis,
        enabled = enabled,
        onSelect = { v -> onChange { it.copy(deemphasis = v) } },
    )
    Footer(stringResource(R.string.dac_filters_footer))

    // DPLL
    PreferenceCategory(stringResource(R.string.dac_dpll))
    RangePreference(
        title = stringResource(R.string.dac_dpll_bandwidth),
        spec = remember {
            IntRangeSpec(0, Limits.DPLL_BANDWIDTH_MAX,
                marks = listOf(Mark(0, MarkLabel.OFF), Mark(5, MarkLabel.DEFAULT)))
        },
        value = settings.dpllBandwidth,
        describe = {
            if (it == 0) resources.getString(R.string.dac_dpll_bandwidth_off)
            else resources.getString(R.string.dac_dpll_bandwidth_value, it)
        },
        explanation = stringResource(R.string.dac_dpll_bandwidth_explain),
        enabled = enabled,
        onPick = { v -> onChange { it.copy(dpllBandwidth = v) } },
    )
    RangePreference(
        title = stringResource(R.string.dac_dpll_lock_speed),
        spec = remember {
            IntRangeSpec(0, Limits.DPLL_LOCK_SPEED_MAX, marks = listOf(Mark(5, MarkLabel.DEFAULT)))
        },
        value = settings.dpllLockSpeed,
        describe = {
            resources.getString(R.string.dac_dpll_lock_speed_value, it,
                formats.count(DacUnits.lockEdges(it).toLong()))
        },
        explanation = stringResource(R.string.dac_dpll_lock_speed_explain),
        enabled = enabled,
        onPick = { v -> onChange { it.copy(dpllLockSpeed = v) } },
    )
    SwitchPreference(
        title = stringResource(R.string.dac_mute_on_unlock),
        summary = stringResource(R.string.dac_mute_on_unlock_summary),
        checked = settings.muteOnUnlock,
        enabled = enabled,
        onCheckedChange = { v -> onChange { it.copy(muteOnUnlock = v) } },
    )
    SwitchPreference(
        title = stringResource(R.string.dac_ground_on_unlock),
        summary = stringResource(R.string.dac_ground_on_unlock_summary),
        checked = settings.groundOnUnlock,
        enabled = enabled,
        onCheckedChange = { v -> onChange { it.copy(groundOnUnlock = v) } },
    )

    // THD compensation
    PreferenceCategory(stringResource(R.string.dac_thd))
    SwitchPreference(
        title = stringResource(R.string.dac_thd_compensation),
        summary = stringResource(R.string.dac_thd_compensation_summary),
        checked = settings.thdCompensation,
        enabled = enabled,
        onCheckedChange = { v -> onChange { it.copy(thdCompensation = v) } },
    )
    val thdSpec = remember {
        IntRangeSpec(Limits.THD_COEFFICIENT_MIN, Limits.THD_COEFFICIENT_MAX,
            marks = listOf(Mark(0, MarkLabel.DATASHEET)))
    }
    RangePreference(
        title = stringResource(R.string.dac_thd_c2),
        spec = thdSpec,
        value = settings.thdC2,
        describe = { thdSpec.format(it, locale) },
        explanation = stringResource(R.string.dac_thd_c2_explain),
        enabled = enabled,
        onPick = { v -> onChange { it.copy(thdC2 = v) } },
    )
    RangePreference(
        title = stringResource(R.string.dac_thd_c3),
        spec = thdSpec,
        value = settings.thdC3,
        describe = { thdSpec.format(it, locale) },
        explanation = stringResource(R.string.dac_thd_c3_explain),
        enabled = enabled,
        onPick = { v -> onChange { it.copy(thdC3 = v) } },
    )
    Footer(stringResource(R.string.dac_thd_footer))

    // Automute
    PreferenceCategory(stringResource(R.string.dac_automute))
    RangePreference(
        title = stringResource(R.string.dac_automute_time),
        spec = remember {
            IntRangeSpec(0, Limits.AUTOMUTE_TIME_MAX, marks = listOf(Mark(0, MarkLabel.OFF)))
        },
        value = settings.automuteTime,
        describe = { time ->
            if (time == 0) {
                resources.getString(R.string.dac_automute_off)
            } else {
                fun delay(rate: Int) =
                    formats.milliseconds(DacUnits.automuteSeconds(time, rate)!! * 1000)
                resources.getString(R.string.dac_automute_time_value, time,
                    delay(44100), delay(48000))
            }
        },
        explanation = stringResource(R.string.dac_automute_time_explain),
        enabled = enabled,
        onPick = { v -> onChange { it.copy(automuteTime = v) } },
    )
    val automuteLevelSpec = remember {
        IntRangeSpec(Limits.AUTOMUTE_LEVEL_MIN_DB, Limits.AUTOMUTE_LEVEL_MAX_DB,
            marks = listOf(Mark(-104, MarkLabel.DEFAULT)))
    }
    RangePreference(
        title = stringResource(R.string.dac_automute_level),
        spec = automuteLevelSpec,
        value = settings.automuteLevelDb,
        describe = {
            resources.getString(R.string.value_dbfs, automuteLevelSpec.format(it, locale))
        },
        explanation = stringResource(R.string.dac_automute_level_explain),
        enabled = enabled,
        onPick = { v -> onChange { it.copy(automuteLevelDb = v) } },
    )
    SwitchPreference(
        title = stringResource(R.string.dac_automute_ramp),
        summary = stringResource(R.string.dac_automute_ramp_summary),
        checked = settings.automuteRamp,
        enabled = enabled,
        onCheckedChange = { v -> onChange { it.copy(automuteRamp = v) } },
    )

    // Ramps
    PreferenceCategory(stringResource(R.string.dac_ramps))
    RangePreference(
        title = stringResource(R.string.dac_volume_ramp_rate),
        spec = remember {
            IntRangeSpec(0, Limits.VOLUME_RAMP_RATE_MAX, marks = listOf(Mark(5, MarkLabel.DEFAULT)))
        },
        value = settings.volumeRampRate,
        describe = {
            resources.getString(R.string.dac_volume_ramp_rate_value, it,
                formats.dbPerSecond(DacUnits.rampDbPerSecond(it, 48000)),
                formats.milliseconds(DacUnits.fullRampMs(it, 48000)))
        },
        explanation = stringResource(R.string.dac_volume_ramp_rate_explain),
        enabled = enabled,
        onPick = { v -> onChange { it.copy(volumeRampRate = v) } },
    )
    RangePreference(
        title = stringResource(R.string.dac_soft_start_time),
        spec = remember {
            IntRangeSpec(0, Limits.SOFT_START_TIME_MAX, marks = listOf(Mark(10, MarkLabel.DEFAULT)))
        },
        value = settings.softStartTime,
        describe = {
            resources.getString(R.string.dac_soft_start_time_value, it,
                formats.count(DacUnits.softStartPeriods(it)))
        },
        explanation = stringResource(R.string.dac_soft_start_time_explain),
        enabled = enabled,
        onPick = { v -> onChange { it.copy(softStartTime = v) } },
    )

    // Output
    PreferenceCategory(stringResource(R.string.dac_output))
    SwitchPreference(
        title = stringResource(R.string.dac_polarity_invert),
        summary = stringResource(R.string.dac_polarity_invert_summary),
        checked = settings.polarityInvert,
        enabled = enabled,
        onCheckedChange = { v -> onChange { it.copy(polarityInvert = v) } },
    )
    ListPreference(
        title = stringResource(R.string.dac_oscillator_bias),
        entries = OscillatorBias.entries.zip(stringArrayResource(R.array.oscillator_biases))
            .toMap(),
        selected = settings.oscillatorBias,
        enabled = enabled,
        onSelect = { v -> onChange { it.copy(oscillatorBias = v) } },
    )

    Footer(stringResource(R.string.dac_footer))
}

@Composable
private fun customFilterSummary(filter: CustomFilter?): String = stringResource(
    when {
        filter == null -> R.string.dac_custom_filter_none
        filter.stage2Symmetry == Stage2Symmetry.SINE -> R.string.dac_custom_filter_loaded_sine
        else -> R.string.dac_custom_filter_loaded_cosine
    })

private const val TEXT = "text/plain"
