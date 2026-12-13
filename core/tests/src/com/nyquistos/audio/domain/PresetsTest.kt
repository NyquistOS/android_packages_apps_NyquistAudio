/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain

import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.DacPreset
import com.nyquistos.audio.domain.model.DacState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetsTest {
    private fun numbered(name: String, n: Int) = "$name ($n)"

    @Test
    fun freeNamesAreNumberedAndFitTheLimit() {
        assertEquals("A", PresetNames.free("A", emptySet(), ::numbered))
        assertEquals("A (2)", PresetNames.free("A", setOf("A"), ::numbered))
        assertEquals("A (3)", PresetNames.free("A", setOf("A", "A (2)"), ::numbered))
        val long = "x".repeat(64)
        val free = PresetNames.free(long, setOf(long), ::numbered)
        assertEquals("x".repeat(56) + " (2)", free)
        assertNull(PresetNames.validate(free))
    }

    private fun preset(id: String, builtIn: Boolean = false) =
        DacPreset(id = id, name = id, isBuiltIn = builtIn, settings = DacConfig())

    private fun ready(active: String?, vararg presets: DacPreset) = DacState.Ready(
        settings = DacConfig(), presets = presets.toList(), activePresetId = active,
        idlePowerDownMs = 0, maxUserPresets = 2)

    @Test
    fun theNextPresetFollowsTheActiveOneAndWraps() {
        val a = preset("a", builtIn = true)
        val b = preset("b")
        assertEquals(b, ready("a", a, b).nextPreset())
        assertEquals(a, ready("b", a, b).nextPreset())
        assertEquals(a, ready(null, a, b).nextPreset())
        assertNull(ready(null).nextPreset())
    }

    @Test
    fun onlyTheUsersPresetsCountTowardsTheLimit() {
        val builtIn = preset("r", builtIn = true)
        assertTrue(ready(null, builtIn, preset("a")).canCreatePreset)
        assertFalse(ready(null, builtIn, preset("a"), preset("b")).canCreatePreset)
        assertEquals(setOf("a"), ready(null, builtIn, preset("a")).userPresetNames)
    }
}
