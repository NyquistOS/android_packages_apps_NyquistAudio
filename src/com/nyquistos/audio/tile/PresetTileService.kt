/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.tile

import android.app.AlertDialog
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.nyquistos.audio.R
import com.nyquistos.audio.dac.DacException
import com.nyquistos.audio.dac.DacPreset
import com.nyquistos.audio.dac.DacRepository
import com.nyquistos.audio.dacRepository
import com.nyquistos.audio.ui.errorMessage
import com.nyquistos.audio.ui.presetName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick Settings tile of the DAC presets: shows the preset in effect, a tap
 * applies the next one in the presets' order, a long press opens the app
 * (its main activity handles QS_TILE_PREFERENCES).
 */
class PresetTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listening: Job? = null

    override fun onStartListening() {
        listening?.cancel()
        listening = scope.launch { dacRepository.state.collect { update(it) } }
    }

    override fun onStopListening() {
        listening?.cancel()
        listening = null
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        val ready = dacRepository.state.value as? DacRepository.State.Ready ?: return
        if (ready.presets.isEmpty()) return
        val index = ready.presets.indexOfFirst { it.id == ready.activePresetId }
        val next = ready.presets[(index + 1) % ready.presets.size]
        if (index >= 0) {
            apply(next)
            return
        }
        // The settings in effect are no preset's: a tap would lose them.
        showDialog(AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.tile_unsaved_title)
            .setMessage(getString(R.string.tile_unsaved_message, presetName(this, next)))
            .setPositiveButton(R.string.tile_unsaved_switch) { _, _ -> apply(next) }
            .setNegativeButton(android.R.string.cancel, null)
            .create())
    }

    private fun apply(preset: DacPreset) {
        scope.launch {
            try {
                dacRepository.applyPreset(preset.id)
            } catch (e: DacException) {
                Toast.makeText(this@PresetTileService, errorMessage(this@PresetTileService, e),
                    Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun update(state: DacRepository.State) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.tile_label)
        when (state) {
            is DacRepository.State.Ready -> {
                val preset = state.activePreset
                tile.state = Tile.STATE_ACTIVE
                tile.subtitle = preset?.let { presetName(this, it) }
                    ?: getString(R.string.tile_custom)
                tile.stateDescription = tile.subtitle
            }
            is DacRepository.State.Connecting -> {
                tile.state = Tile.STATE_UNAVAILABLE
                tile.subtitle = getString(R.string.main_connecting)
                tile.stateDescription = tile.subtitle
            }
            else -> {
                tile.state = Tile.STATE_UNAVAILABLE
                tile.subtitle = getString(R.string.tile_unavailable)
                tile.stateDescription = tile.subtitle
            }
        }
        tile.updateTile()
    }
}
