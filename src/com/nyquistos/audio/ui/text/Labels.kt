/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.text

import android.content.res.Resources
import com.nyquistos.audio.R
import com.nyquistos.audio.domain.model.AudioServiceException
import com.nyquistos.audio.domain.model.BuiltInPreset
import com.nyquistos.audio.domain.model.DacPreset
import com.nyquistos.audio.domain.model.FileException
import com.nyquistos.audio.ui.range.RangeSpec

/** The name a preset is shown with: the app's own for the built-in ones. */
fun Resources.presetName(preset: DacPreset): String = when (preset.builtIn) {
    BuiltInPreset.REFERENCE -> getString(R.string.preset_reference)
    BuiltInPreset.LOW_GAIN -> getString(R.string.preset_low_gain)
    BuiltInPreset.HIGH_GAIN -> getString(R.string.preset_high_gain)
    null -> preset.name
}

/** What a built-in preset is, and where its values come from; null for the user's. */
fun Resources.presetDescription(preset: DacPreset): String? = when (preset.builtIn) {
    BuiltInPreset.REFERENCE -> getString(R.string.preset_reference_summary)
    BuiltInPreset.LOW_GAIN -> getString(R.string.preset_low_gain_summary)
    BuiltInPreset.HIGH_GAIN -> getString(R.string.preset_high_gain_summary)
    null -> null
}

/** Why a call of the DAC service failed. */
fun Resources.errorMessage(e: AudioServiceException): String = getString(
    when (e.kind) {
        AudioServiceException.Kind.UNAVAILABLE -> R.string.error_unavailable
        AudioServiceException.Kind.DRIVER -> R.string.error_driver
        AudioServiceException.Kind.STORAGE -> R.string.error_storage
        AudioServiceException.Kind.NO_SUCH_PRESET -> R.string.error_no_such_preset
        AudioServiceException.Kind.BUILT_IN_PRESET -> R.string.error_built_in_preset
        AudioServiceException.Kind.NAME_TAKEN -> R.string.error_name_taken
        AudioServiceException.Kind.TOO_MANY_PRESETS -> R.string.error_too_many_presets
        AudioServiceException.Kind.INVALID -> R.string.error_invalid
    })

/** Why a call of the microphone service failed: the driver is the codec's. */
fun Resources.micErrorMessage(e: AudioServiceException): String =
    if (e.kind == AudioServiceException.Kind.DRIVER) getString(R.string.error_mic_driver)
    else errorMessage(e)

/** Why a file cannot be used; [invalid] says what is wrong with its content. */
fun Resources.fileErrorMessage(e: FileException, invalid: (FileException) -> String): String =
    when (e.kind) {
        FileException.Kind.UNREADABLE -> getString(R.string.file_read_error)
        FileException.Kind.UNWRITABLE -> getString(R.string.file_write_error)
        FileException.Kind.TOO_LARGE -> getString(R.string.file_too_large)
        FileException.Kind.NOT_TEXT -> getString(R.string.file_not_text)
        FileException.Kind.INVALID -> invalid(e)
    }

fun Resources.markLabel(label: RangeSpec.MarkLabel): String = getString(
    when (label) {
        RangeSpec.MarkLabel.DEFAULT -> R.string.range_mark_default
        RangeSpec.MarkLabel.OFF -> R.string.range_mark_off
        RangeSpec.MarkLabel.CENTER -> R.string.range_mark_center
        RangeSpec.MarkLabel.IMMEDIATE -> R.string.range_mark_immediate
        RangeSpec.MarkLabel.HOLD_OFF -> R.string.range_mark_hold_off
        RangeSpec.MarkLabel.DATASHEET -> R.string.range_mark_datasheet
    })
