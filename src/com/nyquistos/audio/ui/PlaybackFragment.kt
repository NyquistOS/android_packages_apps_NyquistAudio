/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.preference.ListPreference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import com.android.settingslib.widget.FooterPreference
import com.nyquistos.audio.PlaybackSettings
import com.nyquistos.audio.PlaybackSettings.DsdOption
import com.nyquistos.audio.R
import com.nyquistos.audio.core.DelayRangeSpec
import com.nyquistos.audio.core.Limits
import com.nyquistos.audio.core.RangeSpec.Mark
import com.nyquistos.audio.core.RangeSpec.MarkLabel
import com.nyquistos.audio.dac.DacRepository

/**
 * How playback reaches the DACs: implicit bit-perfect playback, the DACs'
 * idle power-down delay and the DSD to PCM conversion.
 */
class PlaybackFragment : PreferenceFragmentCompat() {
    private lateinit var bitPerfect: SwitchPreferenceCompat
    private lateinit var idleDelay: RangePreference
    private val dsd = mutableMapOf<DsdOption, ListPreference>()

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = preferenceManager.context
        val screen = preferenceManager.createPreferenceScreen(context)
        preferenceScreen = screen

        val output = PreferenceCategory(context).apply { setTitle(R.string.playback_output) }
        screen.addPreference(output)
        bitPerfect = SwitchPreferenceCompat(context).apply {
            setTitle(R.string.playback_bit_perfect)
            setSummary(R.string.playback_bit_perfect_summary)
            isPersistent = false
            setOnPreferenceChangeListener { _, value ->
                setProperty { PlaybackSettings.implicitBitPerfect = value as Boolean }
                isChecked = PlaybackSettings.implicitBitPerfect
                false
            }
        }
        output.addPreference(bitPerfect)

        val locale = resources.configuration.locales[0]
        val delaySpec = DelayRangeSpec(Limits.IDLE_POWER_DOWN_MAX_MS, listOf(
            Mark(0, MarkLabel.IMMEDIATE),
            Mark(Limits.IDLE_POWER_DOWN_DEFAULT_MS, MarkLabel.DEFAULT),
            Mark(HOLD_OFF_MS, MarkLabel.HOLD_OFF)))
        idleDelay = RangePreference(context, delaySpec,
            describe = {
                if (it == 0) getString(R.string.playback_idle_immediately)
                else getString(R.string.playback_idle_after, delaySpec.format(it, locale))
            },
            explain = { getString(R.string.playback_idle_explain) },
        ) { ms -> dacCall { setIdlePowerDownMs(ms) } }
        idleDelay.setTitle(R.string.playback_idle)
        idleDelay.isEnabled = false
        output.addPreference(idleDelay)
        output.addPreference(footer(R.string.playback_output_footer))

        val conversion = PreferenceCategory(context).apply { setTitle(R.string.playback_dsd) }
        screen.addPreference(conversion)
        dsdList(conversion, DsdOption.FILTER_PHASE, R.string.playback_dsd_filter_phase,
            R.array.dsd_filter_phases)
        dsdList(conversion, DsdOption.FILTER_BANDWIDTH, R.string.playback_dsd_filter_bandwidth,
            R.array.dsd_filter_bandwidths)
        dsdList(conversion, DsdOption.OUTPUT_RATE, R.string.playback_dsd_output_rate,
            R.array.dsd_output_rates)
        dsdList(conversion, DsdOption.GAIN, R.string.playback_dsd_gain, R.array.dsd_gains)
        dsdList(conversion, DsdOption.CHANNELS, R.string.playback_dsd_channels,
            R.array.dsd_channels)
        conversion.addPreference(footer(R.string.playback_dsd_footer))
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        collectDacState { state ->
            val ready = state as? DacRepository.State.Ready
            idleDelay.isEnabled = ready != null
            ready?.let { idleDelay.value = it.idlePowerDownMs }
        }
    }

    override fun onResume() {
        super.onResume()
        // Also set from adb: read them again.
        bitPerfect.isChecked = PlaybackSettings.implicitBitPerfect
        dsd.forEach { (option, pref) -> pref.value = option.value }
    }

    private fun dsdList(
        group: PreferenceCategory,
        option: DsdOption,
        @StringRes title: Int,
        @ArrayRes entries: Int,
    ) {
        val pref = ListPreference(preferenceManager.context).apply {
            setTitle(title)
            setDialogTitle(title)
            setEntries(entries)
            entryValues = option.values.toTypedArray()
            isPersistent = false
            summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
            setOnPreferenceChangeListener { _, value ->
                setProperty { option.value = value as String }
                this.value = option.value
                false
            }
        }
        group.addPreference(pref)
        dsd[option] = pref
    }

    private fun footer(@StringRes text: Int) = FooterPreference(preferenceManager.context).apply {
        setTitle(text)
        isSelectable = false
    }

    private fun setProperty(block: () -> Unit) {
        try {
            block()
        } catch (e: RuntimeException) {
            Log.e(TAG, "cannot set a property", e)
            Toast.makeText(requireContext(), R.string.error_property, Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val TAG = "NyquistAudio"
        const val HOLD_OFF_MS = 30000
    }
}
