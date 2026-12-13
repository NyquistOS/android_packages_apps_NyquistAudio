/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.model

/**
 * The settings of the ES9018K2M pair, as IDac's DacSettings holds them, in
 * the chips' own units.
 */
data class DacConfig(
    val masterTrim: Int = Limits.MASTER_TRIM_MAX,
    val leftLevel: Int = Limits.LEVEL_MAX,
    val rightLevel: Int = Limits.LEVEL_MAX,
    val filterShape: FilterShape = FilterShape.FAST_ROLL_OFF,
    val customFilter: CustomFilter? = null,
    val iirBandwidth: IirBandwidth = IirBandwidth.FS_1_0757,
    val deemphasis: Deemphasis = Deemphasis.OFF,
    val dpllBandwidth: Int = 5,
    val dpllLockSpeed: Int = 5,
    val muteOnUnlock: Boolean = true,
    val groundOnUnlock: Boolean = false,
    val thdCompensation: Boolean = false,
    val thdC2: Int = 0,
    val thdC3: Int = 0,
    val automuteTime: Int = 0,
    val automuteLevelDb: Int = -104,
    val automuteRamp: Boolean = false,
    val volumeRampRate: Int = 5,
    val softStartTime: Int = 10,
    val polarityInvert: Boolean = false,
    val oscillatorBias: OscillatorBias = OscillatorBias.FULL,
) {
    /** What a preset of these settings keeps: the custom filter only with CUSTOM. */
    fun forPreset(): DacConfig =
        if (filterShape == FilterShape.CUSTOM) this else copy(customFilter = null)

    /** Whether the DACs sound the same with these settings and [other]. */
    fun soundsLike(other: DacConfig): Boolean = forPreset() == other.forPreset()

    /** Why these settings cannot be applied, or null if they can (as the HAL checks). */
    fun validate(): String? {
        fun range(name: String, value: Int, min: Int, max: Int) =
            if (value in min..max) null else "$name must be in [$min, $max]"
        return range("masterTrim", masterTrim, 0, Limits.MASTER_TRIM_MAX)
            ?: range("leftLevel", leftLevel, 0, Limits.LEVEL_MAX)
            ?: range("rightLevel", rightLevel, 0, Limits.LEVEL_MAX)
            ?: customFilter?.validate()
            ?: (if (filterShape == FilterShape.CUSTOM && customFilter == null)
                "filterShape CUSTOM needs customFilter" else null)
            ?: range("dpllBandwidth", dpllBandwidth, 0, Limits.DPLL_BANDWIDTH_MAX)
            ?: range("dpllLockSpeed", dpllLockSpeed, 0, Limits.DPLL_LOCK_SPEED_MAX)
            ?: range("thdC2", thdC2, Limits.THD_COEFFICIENT_MIN, Limits.THD_COEFFICIENT_MAX)
            ?: range("thdC3", thdC3, Limits.THD_COEFFICIENT_MIN, Limits.THD_COEFFICIENT_MAX)
            ?: range("automuteTime", automuteTime, 0, Limits.AUTOMUTE_TIME_MAX)
            ?: range("automuteLevelDb", automuteLevelDb, Limits.AUTOMUTE_LEVEL_MIN_DB,
                Limits.AUTOMUTE_LEVEL_MAX_DB)
            ?: range("volumeRampRate", volumeRampRate, 0, Limits.VOLUME_RAMP_RATE_MAX)
            ?: range("softStartTime", softStartTime, 0, Limits.SOFT_START_TIME_MAX)
    }
}

/** Coefficients of the programmable filter: signed 24-bit values. */
data class CustomFilter(
    val stage1: List<Int>,
    val stage2: List<Int>,
    val stage2Symmetry: Stage2Symmetry = Stage2Symmetry.SINE,
) {
    fun validate(): String? {
        fun stage(name: String, values: List<Int>, length: Int): String? {
            if (values.size != length) {
                return "$name needs $length coefficients, not ${values.size}"
            }
            values.forEachIndexed { i, c ->
                if (c !in Limits.COEFFICIENT_MIN..Limits.COEFFICIENT_MAX) {
                    return "$name coefficient $i is not a signed 24-bit value"
                }
            }
            if (values.all { it == 0 }) return "$name is all zero: the filter would be silent"
            return null
        }
        return stage("stage1", stage1, Limits.STAGE1_LENGTH)
            ?: stage("stage2", stage2, Limits.STAGE2_LENGTH)
    }
}

/** The order of every enum is that of the AIDL enum it mirrors. */
enum class FilterShape { FAST_ROLL_OFF, SLOW_ROLL_OFF, MINIMUM_PHASE, CUSTOM }

enum class Stage2Symmetry { SINE, COSINE }

enum class IirBandwidth { FS_1_0757, FS_1_1338, FS_1_3605, FS_1_5873, BYPASS }

enum class Deemphasis { OFF, KHZ_32, KHZ_44_1, KHZ_48 }

enum class OscillatorBias { FULL, THREE_QUARTERS, HALF, QUARTER }

/** The ranges of IDac, as its constants define them. */
object Limits {
    const val MASTER_TRIM_MAX = Int.MAX_VALUE
    const val LEVEL_MAX = 255
    const val DPLL_BANDWIDTH_MAX = 15
    const val DPLL_LOCK_SPEED_MAX = 15
    const val THD_COEFFICIENT_MIN = -32768
    const val THD_COEFFICIENT_MAX = 32767
    const val AUTOMUTE_TIME_MAX = 255
    const val AUTOMUTE_LEVEL_MIN_DB = -127
    const val AUTOMUTE_LEVEL_MAX_DB = 0
    const val VOLUME_RAMP_RATE_MAX = 7
    const val SOFT_START_TIME_MAX = 20
    const val STAGE1_LENGTH = 128
    const val STAGE2_LENGTH = 14
    const val COEFFICIENT_MIN = -8388608
    const val COEFFICIENT_MAX = 8388607
    const val MAX_PRESET_NAME_LENGTH = 64
    const val IDLE_POWER_DOWN_MAX_MS = 60000
    const val IDLE_POWER_DOWN_DEFAULT_MS = 5000
}

/** The presets the HAL ships; the app names them in the user's language. */
enum class BuiltInPreset { REFERENCE, LOW_GAIN, HIGH_GAIN }

data class DacPreset(
    val id: String,
    /** The user's name; for a built-in preset, the HAL's (English) one. */
    val name: String,
    val isBuiltIn: Boolean,
    /** Which built-in preset this is; null for the user's and for unknown ones. */
    val builtIn: BuiltInPreset? = null,
    val settings: DacConfig,
)

/** What the HAL reports about the DACs, as every screen and the tile see it. */
sealed interface DacState {
    /** Waiting for the HAL. */
    data object Connecting : DacState

    /** The device has no IDac. */
    data object Unavailable : DacState

    data class Ready(
        /** In effect, read back from the driver. */
        val settings: DacConfig,
        /** Built-in first, then the user's in the order created. */
        val presets: List<DacPreset>,
        /** The preset whose settings are in effect, if any. */
        val activePresetId: String?,
        val idlePowerDownMs: Int,
        val maxUserPresets: Int,
    ) : DacState {
        val activePreset: DacPreset?
            get() = presets.firstOrNull { it.id == activePresetId }

        val userPresetNames: Set<String>
            get() = presets.filterNot { it.isBuiltIn }.mapTo(mutableSetOf()) { it.name }

        val canCreatePreset: Boolean
            get() = presets.count { !it.isBuiltIn } < maxUserPresets

        /** The preset after the active one, in order; the first when none is active. */
        fun nextPreset(): DacPreset? {
            if (presets.isEmpty()) return null
            val index = presets.indexOfFirst { it.id == activePresetId }
            return presets[(index + 1) % presets.size]
        }
    }

    /** The HAL is there but cannot read the DACs' settings. */
    data class Failed(val error: AudioServiceException) : DacState
}

/** Lock and measured rate of the DACs, now. */
data class DacStatus(val leftLocked: Boolean, val rightLocked: Boolean, val sampleRateHz: Int)

/** A preset read from a file. */
data class PresetFileContents(val name: String, val settings: DacConfig)
