/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.service

import android.app.AlertDialog
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.nyquistos.audio.R
import com.nyquistos.audio.domain.model.AudioServiceException
import com.nyquistos.audio.domain.model.DacPreset
import com.nyquistos.audio.domain.model.DacState
import com.nyquistos.audio.domain.repository.DacRepository
import com.nyquistos.audio.ui.text.errorMessage
import com.nyquistos.audio.ui.text.presetName
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick Settings tile of the DAC presets: shows the preset in effect, a tap
 * applies the next one in the presets' order, a long press opens the app
 * (its activity handles QS_TILE_PREFERENCES).
 */
@AndroidEntryPoint(TileService::class)
class PresetTileService : Hilt_PresetTileService() {
    @Inject
    lateinit var dac: DacRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listening: Job? = null

    override fun onStartListening() {
        listening?.cancel()
        listening = scope.launch { dac.state.collect(::update) }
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
        val ready = dac.state.value as? DacState.Ready ?: return
        val next = ready.nextPreset() ?: return
        if (ready.activePreset != null) {
            apply(next)
            return
        }
        // The settings in effect are no preset's: a tap would lose them.
        showDialog(AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.tile_unsaved_title)
            .setMessage(getString(R.string.tile_unsaved_message, resources.presetName(next)))
            .setPositiveButton(R.string.tile_unsaved_switch) { _, _ -> apply(next) }
            .setNegativeButton(android.R.string.cancel, null)
            .create())
    }

    private fun apply(preset: DacPreset) {
        scope.launch {
            try {
                dac.applyPreset(preset.id)
            } catch (e: AudioServiceException) {
                Toast.makeText(this@PresetTileService, resources.errorMessage(e),
                    Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun update(state: DacState) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.tile_label)
        tile.state = if (state is DacState.Ready) Tile.STATE_ACTIVE else Tile.STATE_UNAVAILABLE
        tile.subtitle = when (state) {
            is DacState.Ready -> state.activePreset?.let { resources.presetName(it) }
                ?: getString(R.string.tile_custom)
            DacState.Connecting -> getString(R.string.main_connecting)
            else -> getString(R.string.tile_unavailable)
        }
        tile.stateDescription = tile.subtitle
        tile.updateTile()
    }
}
