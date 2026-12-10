/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio

import android.os.SystemProperties

/**
 * Playback options that live in system properties: implicit bit-perfect
 * playback (the audio policy manager) and the DSD to PCM conversion
 * (c2.android.dsd.decoder). The property contexts of the device let this
 * app (platform_app) set them, with only the values listed here.
 */
object PlaybackSettings {
    private const val BIT_PERFECT = "persist.audio.bitperfect.implicit"
    private const val BIT_PERFECT_DEFAULT = "ro.audio.bitperfect.implicit"

    /**
     * Whether media streams go bit-perfect to an output that offers it
     * without the app asking for it. Read by the audio policy manager at
     * every routing decision: it takes effect when playback next starts.
     */
    var implicitBitPerfect: Boolean
        get() = SystemProperties.getBoolean(BIT_PERFECT,
            SystemProperties.getBoolean(BIT_PERFECT_DEFAULT, true))
        set(value) = SystemProperties.set(BIT_PERFECT, value.toString())

    /** An option of the DSD conversion; [values] in order, the default first. */
    enum class DsdOption(val property: String, val values: List<String>) {
        FILTER_PHASE("persist.nyquist.dsd.filter_phase", listOf("linear", "minimum")),
        FILTER_BANDWIDTH("persist.nyquist.dsd.filter_bandwidth",
            listOf("standard", "narrow", "wide")),
        OUTPUT_RATE("persist.nyquist.dsd.output_rate", listOf("176400", "88200")),
        GAIN("persist.nyquist.dsd.gain_db", listOf("3", "6", "0")),
        CHANNELS("persist.nyquist.dsd.channels", listOf("stereo", "source"));

        /** The value in effect: the default when unset or unknown (as the decoder does). */
        var value: String
            get() = SystemProperties.get(property).takeIf { it in values } ?: values.first()
            set(v) {
                require(v in values)
                SystemProperties.set(property, v)
            }
    }
}
