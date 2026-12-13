/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.model

/** An option of the DSD to PCM conversion; [values] in order, the default first. */
enum class DsdOption(val values: List<String>) {
    FILTER_PHASE(listOf("linear", "minimum")),
    FILTER_BANDWIDTH(listOf("standard", "narrow", "wide")),
    OUTPUT_RATE(listOf("176400", "88200")),
    GAIN(listOf("3", "6", "0")),
    CHANNELS(listOf("stereo", "source"));

    val default: String get() = values.first()
}

/** How playback reaches the DACs. */
data class PlaybackSettings(
    /**
     * Whether media streams go bit-perfect to an output that offers it
     * without the app asking for it; takes effect when playback next starts.
     */
    val implicitBitPerfect: Boolean,
    /** The value in effect of every DSD option. */
    val dsd: Map<DsdOption, String>,
)
