/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain

import com.nyquistos.audio.domain.model.CustomFilter
import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.FilterShape
import com.nyquistos.audio.domain.model.Stage2Symmetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DacConfigTest {
    private val filter = CustomFilter(
        stage1 = List(128) { if (it == 0) 1000 else 0 },
        stage2 = List(14) { if (it == 13) -5 else 0 },
        stage2Symmetry = Stage2Symmetry.COSINE,
    )

    @Test
    fun defaultsAreTheDatasheetsAndValid() {
        val d = DacConfig()
        assertNull(d.validate())
        assertEquals(Int.MAX_VALUE, d.masterTrim)
        assertEquals(5, d.dpllBandwidth)
        assertEquals(-104, d.automuteLevelDb)
        assertTrue(d.muteOnUnlock)
        assertFalse(d.thdCompensation)
        assertEquals(0, d.thdC2)
        assertEquals(0, d.thdC3)
    }

    @Test
    fun rejectsEveryValueOutOfRange() {
        val invalid = listOf(
            DacConfig(masterTrim = -1),
            DacConfig(leftLevel = 256),
            DacConfig(rightLevel = -1),
            DacConfig(filterShape = FilterShape.CUSTOM),
            DacConfig(dpllBandwidth = 16),
            DacConfig(dpllLockSpeed = -1),
            DacConfig(thdC2 = 32768),
            DacConfig(thdC3 = -32769),
            DacConfig(automuteTime = 256),
            DacConfig(automuteLevelDb = 1),
            DacConfig(automuteLevelDb = -128),
            DacConfig(volumeRampRate = 8),
            DacConfig(softStartTime = 21),
            DacConfig(customFilter = filter.copy(stage1 = filter.stage1.drop(1))),
            DacConfig(customFilter = filter.copy(stage2 = filter.stage2 + 0)),
            DacConfig(customFilter = filter.copy(stage1 = List(128) { 0 })),
            DacConfig(customFilter = filter.copy(stage2 = List(14) { 8388608 })),
        )
        for (config in invalid) assertNotNull(config.toString(), config.validate())
        assertNull(DacConfig(filterShape = FilterShape.CUSTOM, customFilter = filter).validate())
    }

    @Test
    fun comparesTheFilterOnlyWhenSelected() {
        assertTrue(DacConfig().soundsLike(DacConfig(customFilter = filter)))
        val custom = DacConfig(filterShape = FilterShape.CUSTOM, customFilter = filter)
        assertFalse(custom.soundsLike(custom.copy(customFilter = filter.copy(
            stage2Symmetry = Stage2Symmetry.SINE))))
        assertNull(DacConfig(customFilter = filter).forPreset().customFilter)
        assertEquals(filter, custom.forPreset().customFilter)
    }

    @Test
    fun validatesPresetNames() {
        assertNull(PresetNames.validate("Late night"))
        assertNull(PresetNames.validate("\u00c9coute \uD83C\uDFA7"))
        assertNull(PresetNames.validate("x".repeat(64)))
        // 64 code points outside the BMP are 128 chars.
        assertNull(PresetNames.validate("\uD83C\uDFA7".repeat(64)))
        assertNotNull(PresetNames.validate("\uD83C\uDFA7".repeat(65)))
        assertNotNull(PresetNames.validate(""))
        assertNotNull(PresetNames.validate("   "))
        assertNotNull(PresetNames.validate("x".repeat(65)))
        assertNotNull(PresetNames.validate("a\nb"))
        assertNotNull(PresetNames.validate("a\u0085"))
        assertNotNull(PresetNames.validate("a\u2029"))
        assertNotNull(PresetNames.validate("a\uD83C"))  // lone surrogate
    }
}
