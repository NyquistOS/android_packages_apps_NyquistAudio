/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain

import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.Limits
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToLong

/** The settings' units as the ES9018K2M datasheet defines them. */
object DacUnits {
    /** Master trim in dBFS; negative infinity for 0 (silence). */
    fun trimDb(raw: Int): Double =
        if (raw <= 0) Double.NEGATIVE_INFINITY
        else 20.0 * log10(raw.toDouble() / Limits.MASTER_TRIM_MAX)

    /** The master trim closest to [db] dBFS; 0 dB and above is full scale. */
    fun trimRaw(db: Double): Int {
        if (db.isNaN()) throw IllegalArgumentException("not a level")
        if (db >= 0.0) return Limits.MASTER_TRIM_MAX
        val raw = (Limits.MASTER_TRIM_MAX * 10.0.pow(db / 20.0)).roundToLong()
        return raw.coerceIn(0L, Limits.MASTER_TRIM_MAX.toLong()).toInt()
    }

    /** A channel level (0..255) in dB: 0.5 dB steps below 0 dB. */
    fun levelDb(level: Int): Double = (level - Limits.LEVEL_MAX) / 2.0

    /**
     * The balance of two channel levels in 0.5 dB steps: positive when the
     * right channel is the louder, negative when the left one is.
     */
    fun balanceSteps(left: Int, right: Int): Int = right - left

    /**
     * The levels with a balance of [steps], the louder channel kept at the
     * louder of the current two. A balance beyond what that level allows
     * mutes the other channel to the floor (-127.5 dB).
     */
    fun withBalance(config: DacConfig, steps: Int): DacConfig {
        val top = max(config.leftLevel, config.rightLevel)
        val left = if (steps > 0) (top - steps).coerceAtLeast(0) else top
        val right = if (steps < 0) (top + steps).coerceAtLeast(0) else top
        return config.copy(leftLevel = left, rightLevel = right)
    }

    /** How long input must stay below the automute level, in seconds; null when off. */
    fun automuteSeconds(time: Int, sampleRateHz: Int): Double? =
        if (time <= 0 || sampleRateHz <= 0) null
        else 2096896.0 / (time.toDouble() * 64.0 * sampleRateHz)

    /** Speed of the volume and mute ramps, in dB/s. */
    fun rampDbPerSecond(rate: Int, sampleRateHz: Int): Double =
        0.0078125 * sampleRateHz * 2.0.pow(rate - 2)

    /** How long a ramp over the attenuators' full range (127.5 dB) takes, in ms. */
    fun fullRampMs(rate: Int, sampleRateHz: Int): Double =
        127.5 / rampDbPerSecond(rate, sampleRateHz) * 1000.0

    /** Frame clock edges the DPLL counts before it reports lock. */
    fun lockEdges(lockSpeed: Int): Int = 16384 / (lockSpeed + 1)

    /** Length of the soft start ramp in periods of the oscillator on XI. */
    fun softStartPeriods(time: Int): Long = 4096L shl (time + 1)
}
