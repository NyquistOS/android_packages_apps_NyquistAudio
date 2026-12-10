/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import com.android.settingslib.widget.FooterPreference
import com.nyquistos.audio.R
import com.nyquistos.audio.dac.DacRepository
import com.nyquistos.audio.dacRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The app's first screen: what the DACs are doing (the preset in effect,
 * their lock and rate, read from the chips every second) and the way to
 * the other screens, the microphones' included.
 */
class MainFragment : PreferenceFragmentCompat() {
    private lateinit var activePreset: Preference
    private lateinit var lock: Preference
    private lateinit var rate: Preference
    private lateinit var dac: Preference
    private lateinit var presets: Preference
    private lateinit var unavailable: FooterPreference

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = preferenceManager.context
        val screen = preferenceManager.createPreferenceScreen(context)
        preferenceScreen = screen

        val status = PreferenceCategory(context).apply { setTitle(R.string.main_status) }
        screen.addPreference(status)
        activePreset = Preference(context).apply {
            setTitle(R.string.main_active_preset)
            intent = Intent(context, PresetsActivity::class.java)
        }
        lock = Preference(context).apply {
            setTitle(R.string.main_lock)
            isSelectable = false
        }
        rate = Preference(context).apply {
            setTitle(R.string.main_rate)
            isSelectable = false
        }
        status.addPreference(activePreset)
        status.addPreference(lock)
        status.addPreference(rate)

        val settings = PreferenceCategory(context).apply { setTitle(R.string.main_settings) }
        screen.addPreference(settings)
        dac = Preference(context).apply {
            setTitle(R.string.dac_title)
            setSummary(R.string.dac_summary)
            setIcon(R.drawable.ic_dac)
            intent = Intent(context, DacActivity::class.java)
        }
        presets = Preference(context).apply {
            setTitle(R.string.presets_title)
            setSummary(R.string.presets_summary)
            setIcon(R.drawable.ic_presets)
            intent = Intent(context, PresetsActivity::class.java)
        }
        val playback = Preference(context).apply {
            setTitle(R.string.playback_title)
            setSummary(R.string.playback_summary)
            setIcon(R.drawable.ic_playback)
            intent = Intent(context, PlaybackActivity::class.java)
        }
        val mic = Preference(context).apply {
            setTitle(R.string.mic_title)
            setSummary(R.string.mic_summary)
            setIcon(R.drawable.ic_mic)
            intent = Intent(context, MicActivity::class.java)
        }
        settings.addPreference(dac)
        settings.addPreference(presets)
        settings.addPreference(playback)
        settings.addPreference(mic)

        unavailable = FooterPreference(context).apply {
            setTitle(R.string.main_unavailable)
            isVisible = false
        }
        screen.addPreference(unavailable)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        collectDacState(::bind)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    showStatus(requireContext().dacRepository.status())
                    delay(STATUS_INTERVAL_MS)
                }
            }
        }
    }

    private fun bind(state: DacRepository.State) {
        val context = requireContext()
        val ready = state as? DacRepository.State.Ready
        activePreset.summary = when (state) {
            is DacRepository.State.Ready -> state.activePreset?.let { presetName(context, it) }
                ?: getString(R.string.main_no_preset)
            is DacRepository.State.Connecting -> getString(R.string.main_connecting)
            is DacRepository.State.Unavailable -> getString(R.string.main_unavailable_short)
            is DacRepository.State.Failed -> errorMessage(context, state.error)
        }
        activePreset.isEnabled = ready != null
        dac.isEnabled = ready != null
        presets.isEnabled = ready != null
        unavailable.isVisible = state is DacRepository.State.Unavailable
    }

    private fun showStatus(status: DacRepository.Status?) {
        val formats = Formats(requireContext())
        lock.summary = getString(when {
            status == null -> R.string.main_status_unknown
            status.leftLocked && status.rightLocked -> R.string.main_lock_both
            status.leftLocked -> R.string.main_lock_left_only
            status.rightLocked -> R.string.main_lock_right_only
            else -> R.string.main_lock_none
        })
        rate.summary = when {
            status == null -> getString(R.string.main_status_unknown)
            status.sampleRateHz > 0 -> formats.rate(status.sampleRateHz)
            status.leftLocked || status.rightLocked -> getString(R.string.main_rate_unknown)
            else -> getString(R.string.main_rate_none)
        }
    }

    private companion object {
        const val STATUS_INTERVAL_MS = 1000L
    }
}
