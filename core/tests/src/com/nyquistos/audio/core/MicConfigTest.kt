/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.core

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MicConfigTest {
    @Test
    fun defaultsAreTheCodecs() {
        val config = MicConfig()
        assertEquals(18, config.gainDb)
        assertEquals(HighPassFilter.HZ_35, config.highPassFilter)
        assertEquals(MicBiasVoltage.MV_1900, config.builtInMicBias)
        assertEquals(MicPreference.AUTOMATIC, config.preference)
        assertNull(config.problem())
        assertEquals(MicTuning.STANDARD, config.tuning)
    }

    @Test
    fun gainsMustBeSteps() {
        for (gain in listOf(0, 6, 12, 18, 24)) assertNull(MicConfig(gainDb = gain).problem())
        for (gain in listOf(-6, 3, 20, 30)) assertNotNull(MicConfig(gainDb = gain).problem())
    }

    @Test
    fun tuningsAreValidAndDistinct() {
        for (tuning in MicTuning.entries) {
            val config = MicConfig().withTuning(tuning)
            assertNull(config.problem())
            assertEquals(tuning, config.tuning)
        }
        assertNull(MicConfig(gainDb = 12).tuning)
    }

    @Test
    fun theFilterCornerScalesWithTheRate() {
        assertEquals(35.0, HighPassFilter.HZ_35.cornerAt(48000), 1e-9)
        assertEquals(12.5, HighPassFilter.HZ_75.cornerAt(8000), 1e-9)
        assertEquals(0.0, HighPassFilter.OFF.cornerAt(16000), 1e-9)
    }

    @Test
    fun theEnumsFollowIMic() {
        // vendor.nyquist.hardware.audio.mic: HighPassFilter, MicBiasVoltage,
        // MicPreference and MicInput, by ordinal.
        assertEquals(listOf(0, 5, 10, 25, 35, 50, 75), HighPassFilter.entries.map { it.cornerHz })
        assertEquals(listOf(1700, 1800, 1900, 2000, 2100, 2500, 2600),
            MicBiasVoltage.entries.map { it.millivolts })
        assertEquals(listOf("AUTOMATIC", "BUILT_IN"), MicPreference.entries.map { it.name })
        assertEquals(listOf("NONE", "BUILT_IN", "HEADSET"), MicInput.entries.map { it.name })
    }

    @Test
    fun theGainRangeTakesOnlySteps() {
        val spec = MicGainRangeSpec()
        assertEquals(5, spec.positions)
        assertEquals(0, spec.min)
        assertEquals(24, spec.max)
        assertEquals(12, spec.valueAt(2))
        assertEquals(12, spec.parse("12", Locale.US))
        assertNull(spec.parse("9", Locale.US))
        assertNull(spec.parse("30", Locale.US))
        assertEquals(listOf(RangeSpec.Mark(18, RangeSpec.MarkLabel.DEFAULT)), spec.marks)
    }
}
