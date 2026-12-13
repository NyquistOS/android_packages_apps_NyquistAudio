/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.data.system

import android.os.SystemProperties
import android.util.Log
import com.nyquistos.audio.domain.model.DsdOption
import com.nyquistos.audio.domain.model.PlaybackSettings
import com.nyquistos.audio.domain.repository.PlaybackRepository
import javax.inject.Inject

/**
 * Playback options that live in system properties: implicit bit-perfect
 * playback (read by the audio policy manager at every routing decision)
 * and the DSD to PCM conversion (c2.android.dsd.decoder). The property
 * contexts of the device let this app set them, with only the values the
 * domain lists.
 */
internal class SystemPropertyPlaybackRepository @Inject constructor() : PlaybackRepository {
    override fun settings() = PlaybackSettings(
        implicitBitPerfect = SystemProperties.getBoolean(BIT_PERFECT,
            SystemProperties.getBoolean(BIT_PERFECT_DEFAULT, true)),
        // The default when unset or unknown, as the decoder does.
        dsd = DsdOption.entries.associateWith { option ->
            SystemProperties.get(option.property).takeIf { it in option.values } ?: option.default
        },
    )

    override fun setImplicitBitPerfect(enabled: Boolean): Boolean =
        set(BIT_PERFECT, enabled.toString())

    override fun setDsdOption(option: DsdOption, value: String): Boolean {
        require(value in option.values) { "$value is not a value of $option" }
        return set(option.property, value)
    }

    private fun set(property: String, value: String): Boolean = try {
        SystemProperties.set(property, value)
        true
    } catch (e: RuntimeException) {
        Log.e(TAG, "cannot set $property", e)
        false
    }

    private val DsdOption.property: String
        get() = when (this) {
            DsdOption.FILTER_PHASE -> "persist.nyquist.dsd.filter_phase"
            DsdOption.FILTER_BANDWIDTH -> "persist.nyquist.dsd.filter_bandwidth"
            DsdOption.OUTPUT_RATE -> "persist.nyquist.dsd.output_rate"
            DsdOption.GAIN -> "persist.nyquist.dsd.gain_db"
            DsdOption.CHANNELS -> "persist.nyquist.dsd.channels"
        }

    private companion object {
        const val TAG = "NyquistAudio"
        const val BIT_PERFECT = "persist.audio.bitperfect.implicit"
        const val BIT_PERFECT_DEFAULT = "ro.audio.bitperfect.implicit"
    }
}
