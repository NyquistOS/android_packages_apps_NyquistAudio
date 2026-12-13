/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.model

/** The uplink's DC-removal high-pass filter, by its corner at a 48 kHz uplink. */
enum class HighPassFilter(val cornerHz: Int) {
    OFF(0),
    HZ_5(5),
    HZ_10(10),
    HZ_25(25),
    HZ_35(35),
    HZ_50(50),
    HZ_75(75);

    /** The corner when the uplink runs at [sampleRateHz]: it scales with the rate. */
    fun cornerAt(sampleRateHz: Int): Double = cornerHz * sampleRateHz / 48000.0
}

/** The built-in microphone's bias (MT6357 MICBIAS0). */
enum class MicBiasVoltage(val millivolts: Int) {
    MV_1700(1700),
    MV_1800(1800),
    MV_1900(1900),
    MV_2000(2000),
    MV_2100(2100),
    MV_2500(2500),
    MV_2600(2600),
}

/** Which microphone records while a headset with one is plugged in. */
enum class MicPreference { AUTOMATIC, BUILT_IN }

/** The microphone a recording uses. */
enum class MicInput { NONE, BUILT_IN, HEADSET }

object MicLimits {
    const val GAIN_MIN_DB = 0
    const val GAIN_MAX_DB = 24
    const val GAIN_STEP_DB = 6
    const val GAIN_DEFAULT_DB = 18
    /** The fixed gain of unprocessed and voice recognition recordings. */
    const val UNPROCESSED_GAIN_DB = 18
}

/**
 * The microphone settings of IMic (vendor.nyquist.hardware.audio.mic
 * .MicSettings) as plain Kotlin; the enums share IMic's order.
 */
data class MicConfig(
    val gainDb: Int = MicLimits.GAIN_DEFAULT_DB,
    val highPassFilter: HighPassFilter = HighPassFilter.HZ_35,
    val builtInMicBias: MicBiasVoltage = MicBiasVoltage.MV_1900,
    val preference: MicPreference = MicPreference.AUTOMATIC,
) {
    /** Why IMic would refuse these settings; null if it takes them. */
    fun problem(): String? = when {
        gainDb < MicLimits.GAIN_MIN_DB || gainDb > MicLimits.GAIN_MAX_DB ->
            "gain $gainDb dB is out of range"
        (gainDb - MicLimits.GAIN_MIN_DB) % MicLimits.GAIN_STEP_DB != 0 ->
            "gain $gainDb dB is not a step of ${MicLimits.GAIN_STEP_DB} dB"
        else -> null
    }

    /** The tuning preset these settings match, or null for a custom tuning. */
    val tuning: MicTuning?
        get() = MicTuning.entries.firstOrNull {
            it.gainDb == gainDb && it.highPassFilter == highPassFilter
        }

    fun withTuning(tuning: MicTuning): MicConfig =
        copy(gainDb = tuning.gainDb, highPassFilter = tuning.highPassFilter)
}

/**
 * Gains and filters for common uses of processed recordings. The gain sets
 * the headroom: the louder the source, the less gain before the ADC clips.
 * The filter removes DC and, the higher its corner, wind and handling
 * rumble, at the cost of the lowest notes.
 */
enum class MicTuning(val gainDb: Int, val highPassFilter: HighPassFilter) {
    /** The codec's defaults: speech at arm's length. */
    STANDARD(18, HighPassFilter.HZ_35),
    /** Loud sources (concerts, rehearsals, close speech): headroom first. */
    LOUD(6, HighPassFilter.HZ_35),
    /** Quiet or distant sources: all the gain, and rumble cut. */
    QUIET(24, HighPassFilter.HZ_75),
    /** Music: the low end kept, the filter only removing DC. */
    FULL_RANGE(18, HighPassFilter.HZ_5),
}

/** What IMic reports about the microphones' settings. */
sealed interface MicState {
    data object Connecting : MicState

    /** The device has no IMic. */
    data object Unavailable : MicState

    data class Ready(val settings: MicConfig) : MicState

    data class Failed(val error: AudioServiceException) : MicState
}

/** What the uplink does, now. */
data class MicStatus(
    val input: MicInput,
    val sampleRateHz: Int,
    val unprocessed: Boolean,
    val muted: Boolean,
    val gainDb: Int,
    val highPassFilter: HighPassFilter,
    val builtInMicBias: MicBiasVoltage,
)
