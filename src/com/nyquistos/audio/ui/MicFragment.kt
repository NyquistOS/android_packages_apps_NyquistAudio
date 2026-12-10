/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import com.android.settingslib.widget.FooterPreference
import com.nyquistos.audio.R
import com.nyquistos.audio.core.HighPassFilter
import com.nyquistos.audio.core.MicBiasVoltage
import com.nyquistos.audio.core.MicConfig
import com.nyquistos.audio.core.MicGainRangeSpec
import com.nyquistos.audio.core.MicInput
import com.nyquistos.audio.core.MicLimits
import com.nyquistos.audio.core.MicPreference
import com.nyquistos.audio.core.MicTuning
import com.nyquistos.audio.dac.DacException
import com.nyquistos.audio.mic.MicRepository
import com.nyquistos.audio.mic.MicRouting
import com.nyquistos.audio.micRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The microphones: which one records with a headset plugged in, the gain
 * and filter of processed recordings, the built-in microphone's bias, and
 * what the uplink does now (read every second).
 */
class MicFragment : PreferenceFragmentCompat() {
    private lateinit var formats: Formats
    private lateinit var input: Preference
    private lateinit var format: Preference
    private lateinit var preference: ListPreference
    private lateinit var tuning: ListPreference
    private lateinit var gain: RangePreference
    private lateinit var highPassFilter: ListPreference
    private lateinit var bias: ListPreference
    private lateinit var unavailable: FooterPreference

    private var config: MicConfig? = null

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = preferenceManager.context
        formats = Formats(context)
        val screen = preferenceManager.createPreferenceScreen(context)
        preferenceScreen = screen

        val status = PreferenceCategory(context).apply { setTitle(R.string.mic_status) }
        screen.addPreference(status)
        input = Preference(context).apply {
            setTitle(R.string.mic_input)
            isSelectable = false
        }
        format = Preference(context).apply {
            setTitle(R.string.mic_format)
            isSelectable = false
        }
        status.addPreference(input)
        status.addPreference(format)

        val routing = PreferenceCategory(context).apply { setTitle(R.string.mic_routing) }
        screen.addPreference(routing)
        preference = list(routing, R.string.mic_preference,
            MicPreference.entries.map { getString(preferenceName(it)) },
            MicPreference.entries.map { it.name }) { value ->
            change { it.copy(preference = MicPreference.valueOf(value)) }
        }

        val processed = PreferenceCategory(context).apply { setTitle(R.string.mic_processed) }
        screen.addPreference(processed)
        tuning = list(processed, R.string.mic_tuning,
            MicTuning.entries.map { getString(tuningName(it)) },
            MicTuning.entries.map { it.name }) { value ->
            change { it.withTuning(MicTuning.valueOf(value)) }
        }
        tuning.summaryProvider = Preference.SummaryProvider<ListPreference> { pref ->
            val t = config?.tuning
            if (t == null) getString(R.string.mic_tuning_custom)
            else getString(R.string.mic_tuning_summary, pref.entry, getString(tuningSummary(t)))
        }
        gain = RangePreference(context, MicGainRangeSpec(),
            describe = { getString(R.string.value_db, it.toString()) },
            explain = { getString(R.string.mic_gain_explain) },
        ) { db -> change { it.copy(gainDb = db) } }
        gain.setTitle(R.string.mic_gain)
        processed.addPreference(gain)
        highPassFilter = list(processed, R.string.mic_hpf,
            HighPassFilter.entries.map { filterName(it) },
            HighPassFilter.entries.map { it.name }) { value ->
            change { it.copy(highPassFilter = HighPassFilter.valueOf(value)) }
        }
        processed.addPreference(footer(getString(R.string.mic_processed_footer,
            MicLimits.UNPROCESSED_GAIN_DB)))

        val builtIn = PreferenceCategory(context).apply { setTitle(R.string.mic_built_in) }
        screen.addPreference(builtIn)
        bias = list(builtIn, R.string.mic_bias,
            MicBiasVoltage.entries.map { biasName(it) },
            MicBiasVoltage.entries.map { it.name }) { value ->
            change { it.copy(builtInMicBias = MicBiasVoltage.valueOf(value)) }
        }
        builtIn.addPreference(footer(getString(R.string.mic_bias_footer)))

        unavailable = FooterPreference(context).apply {
            setTitle(R.string.mic_unavailable)
            isVisible = false
        }
        screen.addPreference(unavailable)
        setSettingsEnabled(false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val owner = viewLifecycleOwner
        owner.lifecycleScope.launch {
            owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                requireContext().micRepository.state.collect(::bind)
            }
        }
        owner.lifecycleScope.launch {
            owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    showStatus(requireContext().micRepository.status())
                    delay(STATUS_INTERVAL_MS)
                }
            }
        }
    }

    private fun bind(state: MicRepository.State) {
        val ready = state as? MicRepository.State.Ready
        config = ready?.settings
        setSettingsEnabled(ready != null)
        unavailable.isVisible = state is MicRepository.State.Unavailable
        if (state is MicRepository.State.Failed) {
            input.summary = errorMessage(requireContext(), state.error)
        }
        val c = ready?.settings ?: return
        preference.value = c.preference.name
        tuning.value = c.tuning?.name
        gain.value = c.gainDb
        highPassFilter.value = c.highPassFilter.name
        bias.value = c.builtInMicBias.name
        // The tuning's summary depends on the gain and the filter.
        tuning.summaryProvider = tuning.summaryProvider
    }

    private fun showStatus(status: MicRepository.Status?) {
        if (status == null) {
            input.summary = getString(R.string.main_status_unknown)
            format.summary = getString(R.string.main_status_unknown)
            return
        }
        input.summary = getString(when (status.input) {
            MicInput.NONE -> R.string.mic_input_none
            MicInput.BUILT_IN -> R.string.mic_input_built_in
            MicInput.HEADSET -> R.string.mic_input_headset
        }).let { if (status.muted) getString(R.string.mic_input_muted, it) else it }
        format.summary = if (status.input == MicInput.NONE) {
            getString(R.string.main_rate_none)
        } else {
            val rate = formats.rate(status.sampleRateHz)
            val processing = if (status.unprocessed) {
                getString(R.string.mic_format_unprocessed)
            } else {
                getString(R.string.mic_format_processed,
                    getString(R.string.value_db, status.gainDb.toString()),
                    filterAt(status.highPassFilter, status.sampleRateHz))
            }
            getString(R.string.mic_format_summary, rate, processing)
        }
    }

    private fun change(edit: (MicConfig) -> MicConfig) {
        val current = config ?: return
        val target = edit(current)
        if (target == current) return
        val app = requireContext().applicationContext
        lifecycleScope.launch {
            try {
                val applied = app.micRepository.setSettings(target)
                if (applied.preference != current.preference &&
                    !MicRouting.apply(app, applied.preference)) {
                    Toast.makeText(app, R.string.error_mic_routing, Toast.LENGTH_LONG).show()
                }
            } catch (e: DacException) {
                Toast.makeText(app, micErrorMessage(app, e), Toast.LENGTH_LONG).show()
                // Applied but not stored: in effect until the HAL restarts.
                if (e.kind == DacException.Kind.STORAGE && target.preference != current.preference) {
                    MicRouting.apply(app, target.preference)
                }
            }
        }
    }

    private fun micErrorMessage(context: Context, e: DacException): String =
        if (e.kind == DacException.Kind.DRIVER) context.getString(R.string.error_mic_driver)
        else errorMessage(context, e)

    private fun setSettingsEnabled(enabled: Boolean) {
        for (pref in listOf(preference, tuning, gain, highPassFilter, bias)) pref.isEnabled = enabled
    }

    private fun list(
        group: PreferenceCategory,
        @StringRes title: Int,
        entries: List<String>,
        values: List<String>,
        onPick: (String) -> Unit,
    ): ListPreference {
        val pref = ListPreference(preferenceManager.context).apply {
            setTitle(title)
            setDialogTitle(title)
            this.entries = entries.toTypedArray<CharSequence>()
            entryValues = values.toTypedArray<CharSequence>()
            isPersistent = false
            summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
            setOnPreferenceChangeListener { _, value ->
                onPick(value as String)
                false
            }
        }
        group.addPreference(pref)
        return pref
    }

    private fun footer(text: CharSequence) = FooterPreference(preferenceManager.context).apply {
        title = text
        isSelectable = false
    }

    private fun filterName(filter: HighPassFilter): String = when (filter) {
        HighPassFilter.OFF -> getString(R.string.mic_hpf_off)
        HighPassFilter.HZ_35 -> getString(R.string.mic_hpf_default,
            getString(R.string.value_hz, filter.cornerHz.toString()))
        else -> getString(R.string.value_hz, filter.cornerHz.toString())
    }

    /** The filter's corner at the rate the uplink runs at. */
    private fun filterAt(filter: HighPassFilter, sampleRateHz: Int): String =
        if (filter == HighPassFilter.OFF) getString(R.string.mic_hpf_off)
        else getString(R.string.value_hz, formatCorner(filter.cornerAt(sampleRateHz)))

    private fun formatCorner(hz: Double): String {
        val locale = resources.configuration.locales[0]
        return android.icu.text.DecimalFormat("0.#",
            android.icu.text.DecimalFormatSymbols.getInstance(locale)).format(hz)
    }

    private fun biasName(voltage: MicBiasVoltage): String {
        val locale = resources.configuration.locales[0]
        val volts = android.icu.text.DecimalFormat("0.0",
            android.icu.text.DecimalFormatSymbols.getInstance(locale))
            .format(voltage.millivolts / 1000.0)
        val name = getString(R.string.value_volts, volts)
        return if (voltage == MicBiasVoltage.MV_1900) getString(R.string.mic_bias_default, name)
        else name
    }

    private companion object {
        const val STATUS_INTERVAL_MS = 1000L

        @StringRes
        fun preferenceName(p: MicPreference): Int = when (p) {
            MicPreference.AUTOMATIC -> R.string.mic_preference_automatic
            MicPreference.BUILT_IN -> R.string.mic_preference_built_in
        }

        @StringRes
        fun tuningName(t: MicTuning): Int = when (t) {
            MicTuning.STANDARD -> R.string.mic_tuning_standard
            MicTuning.LOUD -> R.string.mic_tuning_loud
            MicTuning.QUIET -> R.string.mic_tuning_quiet
            MicTuning.FULL_RANGE -> R.string.mic_tuning_full_range
        }

        @StringRes
        fun tuningSummary(t: MicTuning): Int = when (t) {
            MicTuning.STANDARD -> R.string.mic_tuning_standard_summary
            MicTuning.LOUD -> R.string.mic_tuning_loud_summary
            MicTuning.QUIET -> R.string.mic_tuning_quiet_summary
            MicTuning.FULL_RANGE -> R.string.mic_tuning_full_range_summary
        }
    }
}
