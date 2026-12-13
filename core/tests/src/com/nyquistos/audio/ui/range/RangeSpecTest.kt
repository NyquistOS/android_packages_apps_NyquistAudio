/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.range

import com.nyquistos.audio.domain.DacUnits
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RangeSpecTest {
    private val us = Locale.US
    private val de = Locale.GERMANY

    @Test
    fun intRangesCoverTheirBoundsAndRejectTheRest() {
        val spec = IntRangeSpec(-127, 0)
        assertEquals(128, spec.positions)
        assertEquals(-127, spec.min)
        assertEquals(0, spec.max)
        assertEquals(-104, spec.valueAt(spec.positionOf(-104)))
        assertEquals(-104, spec.parse("-104", us))
        assertEquals(-104, spec.parse("\u2212104", us))
        assertEquals(0, spec.parse("+0", us))
        assertNull(spec.parse("-128", us))
        assertNull(spec.parse("1", us))
        assertNull(spec.parse("1.5", us))
        assertNull(spec.parse("ten", us))
        assertNull(spec.parse("", us))
        assertEquals("\u2212104", spec.format(-104, us))
        val stepped = IntRangeSpec(0, 60000, 100)
        assertEquals(601, stepped.positions)
        assertEquals(30000, stepped.valueAt(300))
    }

    @Test
    fun trimIsInDecibels() {
        val spec = TrimRangeSpec(-60.0)
        assertEquals(601, spec.positions)
        assertEquals(Int.MAX_VALUE, spec.max)
        assertEquals(600, spec.positionOf(Int.MAX_VALUE))
        assertEquals(0, spec.positionOf(1))  // below the slider: its floor
        assertEquals("0.00", spec.format(Int.MAX_VALUE, us))
        assertEquals("\u22126.02", spec.format(0x3fffffff, us))
        assertEquals("\u22126,02", spec.format(0x3fffffff, de))
        assertEquals("\u2212\u221e", spec.format(0, us))
        assertEquals(DacUnits.trimRaw(-6.02), spec.parse("-6.02", us))
        assertEquals(DacUnits.trimRaw(-6.02), spec.parse("-6,02", de))
        assertEquals(DacUnits.trimRaw(-100.0), spec.parse("-100", us))
        assertNull(spec.parse("0.5", us))
        assertNull(spec.parse("-400", us))  // silence: not a trim
    }

    @Test
    fun balanceIsInHalfDecibels() {
        val spec = BalanceRangeSpec()
        assertEquals(511, spec.positions)
        assertEquals(-255, spec.min)
        assertEquals(255, spec.max)
        assertEquals(255, spec.positionOf(0))
        assertEquals("3.0", spec.format(6, us))
        assertEquals("3.0", spec.format(-6, us))
        assertEquals(-7, spec.parse("-3.5", us))
        assertNull(spec.parse("0.25", us))
        assertNull(spec.parse("128", us))
    }

    @Test
    fun delaysAreInSeconds() {
        val spec = DelayRangeSpec(60000)
        assertEquals(601, spec.positions)
        assertEquals(60000, spec.max)
        assertEquals("5.0", spec.format(5000, us))
        assertEquals("0.250", spec.format(250, us))
        assertEquals(30000, spec.parse("30", us))
        assertEquals(1500, spec.parse("1,5", de))
        assertNull(spec.parse("61", us))
        assertNull(spec.parse("-1", us))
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
