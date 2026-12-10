/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.lifecycle.lifecycleScope
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import androidx.preference.SwitchPreferenceCompat
import com.android.settingslib.widget.FooterPreference
import com.nyquistos.audio.R
import com.nyquistos.audio.core.BalanceRangeSpec
import com.nyquistos.audio.core.CoefficientFile
import com.nyquistos.audio.core.CustomFilter
import com.nyquistos.audio.core.DacConfig
import com.nyquistos.audio.core.DacUnits
import com.nyquistos.audio.core.Deemphasis
import com.nyquistos.audio.core.FilterShape
import com.nyquistos.audio.core.IirBandwidth
import com.nyquistos.audio.core.IntRangeSpec
import com.nyquistos.audio.core.Limits
import com.nyquistos.audio.core.OscillatorBias
import com.nyquistos.audio.core.RangeSpec
import com.nyquistos.audio.core.RangeSpec.Mark
import com.nyquistos.audio.core.RangeSpec.MarkLabel
import com.nyquistos.audio.core.Stage2Symmetry
import com.nyquistos.audio.core.TrimRangeSpec
import com.nyquistos.audio.dac.DacRepository
import com.nyquistos.audio.dacRepository
import java.io.IOException
import kotlinx.coroutines.launch

/**
 * Every setting of the ES9018K2M pair the user owns, grouped as the
 * datasheet groups them. What the screen shows is read back from the
 * driver; a change applies at once and is stored by the HAL.
 */
class DacFragment : PreferenceFragmentCompat() {
    private var settings: DacConfig? = null
    private lateinit var formats: Formats
    private val bound = mutableListOf<(DacConfig) -> Unit>()

    private lateinit var filterShape: ListPreference
    private lateinit var customFilter: Preference

    private val importFilter =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(::onFilterFile)
        }
    private val exportFilter =
        registerForActivityResult(ActivityResultContracts.CreateDocument(TEXT)) { uri ->
            uri?.let(::onFilterExport)
        }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = preferenceManager.context
        formats = Formats(context)
        val screen = preferenceManager.createPreferenceScreen(context)
        preferenceScreen = screen

        // Level
        val level = category(screen, R.string.dac_level)
        range(level, R.string.dac_master_trim, TrimRangeSpec(),
            describe = { getString(R.string.value_dbfs, TrimRangeSpec().format(it, locale())) },
            explain = { getString(R.string.dac_master_trim_explain) },
            get = { it.masterTrim }, set = { c, v -> c.copy(masterTrim = v) })
        range(level, R.string.dac_balance, BalanceRangeSpec(),
            describe = formats::balance,
            explain = { getString(R.string.dac_balance_explain) },
            get = { DacUnits.balanceSteps(it.leftLevel, it.rightLevel) },
            set = { c, v -> DacUnits.withBalance(c, v) })

        // Filters
        val filters = category(screen, R.string.dac_filters)
        filterShape = list(filters, R.string.dac_filter_shape, R.array.filter_shapes,
            FilterShape.entries.map { it.name }, get = { it.filterShape.name },
            set = { c, v -> c.copy(filterShape = FilterShape.valueOf(v)) })
        customFilter = Preference(context).apply {
            setTitle(R.string.dac_custom_filter)
            setOnPreferenceClickListener {
                customFilterActions()
                true
            }
        }
        filters.addPreference(customFilter)
        bound += { c -> customFilter.summary = customFilterSummary(c.customFilter) }
        list(filters, R.string.dac_iir_bandwidth, R.array.iir_bandwidths,
            IirBandwidth.entries.map { it.name }, get = { it.iirBandwidth.name },
            set = { c, v -> c.copy(iirBandwidth = IirBandwidth.valueOf(v)) })
        list(filters, R.string.dac_deemphasis, R.array.deemphases,
            Deemphasis.entries.map { it.name }, get = { it.deemphasis.name },
            set = { c, v -> c.copy(deemphasis = Deemphasis.valueOf(v)) })
        footer(filters, R.string.dac_filters_footer)

        // DPLL
        val dpll = category(screen, R.string.dac_dpll)
        range(dpll, R.string.dac_dpll_bandwidth,
            IntRangeSpec(0, Limits.DPLL_BANDWIDTH_MAX,
                marks = listOf(Mark(0, MarkLabel.OFF), Mark(5, MarkLabel.DEFAULT))),
            describe = { if (it == 0) getString(R.string.dac_dpll_bandwidth_off)
                else getString(R.string.dac_dpll_bandwidth_value, it) },
            explain = { getString(R.string.dac_dpll_bandwidth_explain) },
            get = { it.dpllBandwidth }, set = { c, v -> c.copy(dpllBandwidth = v) })
        range(dpll, R.string.dac_dpll_lock_speed,
            IntRangeSpec(0, Limits.DPLL_LOCK_SPEED_MAX,
                marks = listOf(Mark(5, MarkLabel.DEFAULT))),
            describe = { getString(R.string.dac_dpll_lock_speed_value, it,
                formats.count(DacUnits.lockEdges(it).toLong())) },
            explain = { getString(R.string.dac_dpll_lock_speed_explain) },
            get = { it.dpllLockSpeed }, set = { c, v -> c.copy(dpllLockSpeed = v) })
        switch(dpll, R.string.dac_mute_on_unlock, R.string.dac_mute_on_unlock_summary,
            get = { it.muteOnUnlock }, set = { c, v -> c.copy(muteOnUnlock = v) })
        switch(dpll, R.string.dac_ground_on_unlock, R.string.dac_ground_on_unlock_summary,
            get = { it.groundOnUnlock }, set = { c, v -> c.copy(groundOnUnlock = v) })

        // THD compensation
        val thd = category(screen, R.string.dac_thd)
        switch(thd, R.string.dac_thd_compensation, R.string.dac_thd_compensation_summary,
            get = { it.thdCompensation }, set = { c, v -> c.copy(thdCompensation = v) })
        val thdSpec = IntRangeSpec(Limits.THD_COEFFICIENT_MIN, Limits.THD_COEFFICIENT_MAX,
            marks = listOf(Mark(0, MarkLabel.DATASHEET)))
        range(thd, R.string.dac_thd_c2, thdSpec,
            describe = { thdSpec.format(it, locale()) },
            explain = { getString(R.string.dac_thd_c2_explain) },
            get = { it.thdC2 }, set = { c, v -> c.copy(thdC2 = v) })
        range(thd, R.string.dac_thd_c3, thdSpec,
            describe = { thdSpec.format(it, locale()) },
            explain = { getString(R.string.dac_thd_c3_explain) },
            get = { it.thdC3 }, set = { c, v -> c.copy(thdC3 = v) })
        footer(thd, R.string.dac_thd_footer)

        // Automute
        val automute = category(screen, R.string.dac_automute)
        range(automute, R.string.dac_automute_time,
            IntRangeSpec(0, Limits.AUTOMUTE_TIME_MAX, marks = listOf(Mark(0, MarkLabel.OFF))),
            describe = { automuteTime(it) },
            explain = { getString(R.string.dac_automute_time_explain) },
            get = { it.automuteTime }, set = { c, v -> c.copy(automuteTime = v) })
        val levelSpec = IntRangeSpec(Limits.AUTOMUTE_LEVEL_MIN_DB, Limits.AUTOMUTE_LEVEL_MAX_DB,
            marks = listOf(Mark(-104, MarkLabel.DEFAULT)))
        range(automute, R.string.dac_automute_level, levelSpec,
            describe = { getString(R.string.value_dbfs, levelSpec.format(it, locale())) },
            explain = { getString(R.string.dac_automute_level_explain) },
            get = { it.automuteLevelDb }, set = { c, v -> c.copy(automuteLevelDb = v) })
        switch(automute, R.string.dac_automute_ramp, R.string.dac_automute_ramp_summary,
            get = { it.automuteRamp }, set = { c, v -> c.copy(automuteRamp = v) })

        // Ramps
        val ramps = category(screen, R.string.dac_ramps)
        range(ramps, R.string.dac_volume_ramp_rate,
            IntRangeSpec(0, Limits.VOLUME_RAMP_RATE_MAX, marks = listOf(Mark(5, MarkLabel.DEFAULT))),
            describe = { rampRate(it) },
            explain = { getString(R.string.dac_volume_ramp_rate_explain) },
            get = { it.volumeRampRate }, set = { c, v -> c.copy(volumeRampRate = v) })
        range(ramps, R.string.dac_soft_start_time,
            IntRangeSpec(0, Limits.SOFT_START_TIME_MAX, marks = listOf(Mark(10, MarkLabel.DEFAULT))),
            describe = { getString(R.string.dac_soft_start_time_value, it,
                formats.count(DacUnits.softStartPeriods(it))) },
            explain = { getString(R.string.dac_soft_start_time_explain) },
            get = { it.softStartTime }, set = { c, v -> c.copy(softStartTime = v) })

        // Output
        val output = category(screen, R.string.dac_output)
        switch(output, R.string.dac_polarity_invert, R.string.dac_polarity_invert_summary,
            get = { it.polarityInvert }, set = { c, v -> c.copy(polarityInvert = v) })
        list(output, R.string.dac_oscillator_bias, R.array.oscillator_biases,
            OscillatorBias.entries.map { it.name }, get = { it.oscillatorBias.name },
            set = { c, v -> c.copy(oscillatorBias = OscillatorBias.valueOf(v)) })

        footer(screen, R.string.dac_footer)
        screen.isEnabled = false
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        collectDacState(::bind)
    }

    private fun bind(state: DacRepository.State) {
        val ready = state as? DacRepository.State.Ready
        preferenceScreen.isEnabled = ready != null
        val c = ready?.settings ?: return
        settings = c
        // CUSTOM is offered once coefficients are loaded.
        val shapes = resources.getStringArray(R.array.filter_shapes)
        val count = if (c.customFilter != null) shapes.size else shapes.size - 1
        filterShape.entries = shapes.take(count).toTypedArray<CharSequence>()
        filterShape.entryValues = FilterShape.entries.take(count).map { it.name }.toTypedArray()
        bound.forEach { it(c) }
    }

    /** Applies a change of the settings in effect. */
    private fun change(transform: (DacConfig) -> DacConfig) {
        val current = settings ?: return
        val next = transform(current)
        if (next == current) return
        dacCall { setSettings(next) }
    }

    private fun locale() = resources.configuration.locales[0]

    private fun category(screen: PreferenceGroup, @StringRes title: Int): PreferenceCategory =
        PreferenceCategory(preferenceManager.context).also {
            it.setTitle(title)
            screen.addPreference(it)
        }

    private fun footer(group: PreferenceGroup, @StringRes text: Int) {
        group.addPreference(FooterPreference(preferenceManager.context).apply {
            setTitle(text)
            isSelectable = false
        })
    }

    private fun range(
        group: PreferenceGroup,
        @StringRes title: Int,
        spec: RangeSpec,
        describe: (Int) -> CharSequence,
        explain: ((Int) -> CharSequence?)?,
        get: (DacConfig) -> Int,
        set: (DacConfig, Int) -> DacConfig,
    ) {
        val pref = RangePreference(preferenceManager.context, spec, describe, explain) { v ->
            change { set(it, v) }
        }
        pref.setTitle(title)
        group.addPreference(pref)
        bound += { pref.value = get(it) }
    }

    private fun switch(
        group: PreferenceGroup,
        @StringRes title: Int,
        @StringRes summary: Int,
        get: (DacConfig) -> Boolean,
        set: (DacConfig, Boolean) -> DacConfig,
    ) {
        val pref = SwitchPreferenceCompat(preferenceManager.context).apply {
            setTitle(title)
            setSummary(summary)
            isPersistent = false
            setOnPreferenceChangeListener { _, value ->
                change { set(it, value as Boolean) }
                // Shown once read back.
                false
            }
        }
        group.addPreference(pref)
        bound += { pref.isChecked = get(it) }
    }

    private fun list(
        group: PreferenceGroup,
        @StringRes title: Int,
        @ArrayRes entries: Int,
        values: List<String>,
        get: (DacConfig) -> String,
        set: (DacConfig, String) -> DacConfig,
    ): ListPreference {
        val pref = ListPreference(preferenceManager.context).apply {
            setTitle(title)
            setDialogTitle(title)
            setEntries(entries)
            entryValues = values.toTypedArray()
            isPersistent = false
            summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
            setOnPreferenceChangeListener { _, value ->
                change { set(it, value as String) }
                false
            }
        }
        group.addPreference(pref)
        bound += { pref.value = get(it) }
        return pref
    }

    private fun automuteTime(time: Int): String {
        if (time == 0) return getString(R.string.dac_automute_off)
        return getString(R.string.dac_automute_time_value, time,
            formats.milliseconds(DacUnits.automuteSeconds(time, 44100)!! * 1000),
            formats.milliseconds(DacUnits.automuteSeconds(time, 48000)!! * 1000))
    }

    private fun rampRate(rate: Int): String = getString(R.string.dac_volume_ramp_rate_value, rate,
        formats.dbPerSecond(DacUnits.rampDbPerSecond(rate, 48000)),
        formats.milliseconds(DacUnits.fullRampMs(rate, 48000)))

    private fun customFilterSummary(filter: CustomFilter?): String = when {
        filter == null -> getString(R.string.dac_custom_filter_none)
        filter.stage2Symmetry == Stage2Symmetry.SINE ->
            getString(R.string.dac_custom_filter_loaded_sine)
        else -> getString(R.string.dac_custom_filter_loaded_cosine)
    }

    private fun customFilterActions() {
        val c = settings ?: return
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        actions += getString(R.string.dac_custom_filter_import) to {
            importFilter.launch(arrayOf("text/*", "application/octet-stream"))
        }
        if (c.customFilter != null) {
            actions += getString(R.string.dac_custom_filter_export) to {
                exportFilter.launch(getString(R.string.dac_custom_filter_file_name))
            }
            if (c.filterShape != FilterShape.CUSTOM) {
                actions += getString(R.string.dac_custom_filter_unload) to {
                    change { it.copy(customFilter = null) }
                }
            }
        }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.dac_custom_filter)
            .setItems(actions.map { it.first }.toTypedArray()) { _, which -> actions[which].second() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun onFilterFile(uri: Uri) {
        val context = requireContext()
        lifecycleScope.launch {
            val filter = try {
                CoefficientFile.read(Files.readText(context, uri, CoefficientFile.MAX_SIZE))
            } catch (e: CoefficientFile.FormatException) {
                fileError(if (e.line > 0) {
                    getString(R.string.dac_custom_filter_error_line, e.line, e.message)
                } else {
                    getString(R.string.dac_custom_filter_error, e.message)
                })
                return@launch
            } catch (e: IOException) {
                fileError(fileProblem(e))
                return@launch
            }
            AlertDialog.Builder(context)
                .setTitle(R.string.dac_custom_filter_confirm_title)
                .setMessage(customFilterSummary(filter))
                .setPositiveButton(R.string.dac_custom_filter_load_and_use) { _, _ ->
                    change { it.copy(customFilter = filter, filterShape = FilterShape.CUSTOM) }
                }
                .setNeutralButton(R.string.dac_custom_filter_load_only) { _, _ ->
                    // Replacing the coefficients in use is using them.
                    change { it.copy(customFilter = filter) }
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private fun onFilterExport(uri: Uri) {
        val filter = settings?.customFilter ?: return
        val context = requireContext()
        lifecycleScope.launch {
            try {
                Files.writeText(context, uri, CoefficientFile.write(filter))
                Toast.makeText(context, R.string.exported, Toast.LENGTH_SHORT).show()
            } catch (e: IOException) {
                fileError(getString(R.string.file_write_error))
            }
        }
    }

    private fun fileError(message: String) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.file_error_title)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun fileProblem(e: IOException): String = getString(when (e) {
        is Files.TooLargeException -> R.string.file_too_large
        is Files.NotTextException -> R.string.file_not_text
        else -> R.string.file_read_error
    })

    private companion object {
        const val TEXT = "text/plain"
    }
}
