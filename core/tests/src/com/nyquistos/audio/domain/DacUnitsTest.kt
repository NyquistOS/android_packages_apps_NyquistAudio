/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain

import com.nyquistos.audio.domain.model.DacConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DacUnitsTest {
    @Test
    fun convertsTheMasterTrim() {
        assertEquals(0.0, DacUnits.trimDb(Int.MAX_VALUE), 1e-12)
        assertEquals(-6.02, DacUnits.trimDb(0x3fffffff), 0.005)
        assertEquals(-0.42, DacUnits.trimDb(0x79ffffff), 0.005)
        assertEquals(Double.NEGATIVE_INFINITY, DacUnits.trimDb(0), 0.0)
        assertEquals(Int.MAX_VALUE, DacUnits.trimRaw(0.0))
        assertEquals(Int.MAX_VALUE, DacUnits.trimRaw(3.0))
        assertEquals(0x40000000.toDouble(), DacUnits.trimRaw(20 * Math.log10(0.5)).toDouble(), 1.0)
        // Round trip within the resolution of the trim.
        for (raw in listOf(1, 1000, 0x3fffffff, 0x79ffffff, Int.MAX_VALUE - 1)) {
            assertEquals(raw.toDouble(), DacUnits.trimRaw(DacUnits.trimDb(raw)).toDouble(),
                maxOf(1.0, raw * 1e-12))
        }
    }

    @Test
    fun convertsLevelsAndBalance() {
        assertEquals(0.0, DacUnits.levelDb(255), 0.0)
        assertEquals(-127.5, DacUnits.levelDb(0), 0.0)
        assertEquals(6, DacUnits.balanceSteps(249, 255))
        val config = DacConfig(leftLevel = 250, rightLevel = 255)
        val right = DacUnits.withBalance(config, 10)
        assertEquals(245, right.leftLevel)
        assertEquals(255, right.rightLevel)
        val left = DacUnits.withBalance(config, -20)
        assertEquals(255, left.leftLevel)
        assertEquals(235, left.rightLevel)
        // The louder channel's level is kept.
        val quiet = DacUnits.withBalance(DacConfig(leftLevel = 200, rightLevel = 100), 0)
        assertEquals(200, quiet.leftLevel)
        assertEquals(200, quiet.rightLevel)
        // Beyond the louder level: the floor.
        assertEquals(0, DacUnits.withBalance(quiet, 255).leftLevel)
    }

    @Test
    fun followsTheDatasheetFormulas() {
        assertNull(DacUnits.automuteSeconds(0, 48000))
        assertEquals(2096896.0 / (4 * 64 * 48000.0), DacUnits.automuteSeconds(4, 48000)!!, 1e-12)
        // Default ramp rate at 48 kHz: 3000 dB/s, the full range in 42.5 ms.
        assertEquals(3000.0, DacUnits.rampDbPerSecond(5, 48000), 1e-9)
        assertEquals(42.5, DacUnits.fullRampMs(5, 48000), 1e-9)
        assertEquals(16384, DacUnits.lockEdges(0))
        assertEquals(2730, DacUnits.lockEdges(5))
        assertEquals(1024, DacUnits.lockEdges(15))
        assertEquals(8192L, DacUnits.softStartPeriods(0))
        assertEquals(4096L shl 21, DacUnits.softStartPeriods(20))
    }
}
