/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.dac

import com.nyquistos.audio.core.CustomFilter
import com.nyquistos.audio.core.DacConfig
import com.nyquistos.audio.core.Deemphasis
import com.nyquistos.audio.core.FilterShape
import com.nyquistos.audio.core.IirBandwidth
import com.nyquistos.audio.core.OscillatorBias
import com.nyquistos.audio.core.Stage2Symmetry
import vendor.nyquist.hardware.audio.dac.CustomFilter as AidlCustomFilter
import vendor.nyquist.hardware.audio.dac.DacSettings
import vendor.nyquist.hardware.audio.dac.Preset

/** IDac's parcelables to the app's model and back; the enums share their order. */
internal object Aidl {
    private inline fun <reified E : Enum<E>> enumOf(value: Int): E =
        enumValues<E>().getOrNull(value)
            ?: throw IllegalStateException("the HAL sent ${E::class.simpleName} $value")

    fun toConfig(s: DacSettings): DacConfig = DacConfig(
        masterTrim = s.masterTrim,
        leftLevel = s.leftLevel,
        rightLevel = s.rightLevel,
        filterShape = enumOf<FilterShape>(s.filterShape),
        customFilter = s.customFilter?.let {
            CustomFilter(
                stage1 = it.stage1?.toList() ?: emptyList(),
                stage2 = it.stage2?.toList() ?: emptyList(),
                stage2Symmetry = enumOf<Stage2Symmetry>(it.stage2Symmetry),
            )
        },
        iirBandwidth = enumOf<IirBandwidth>(s.iirBandwidth),
        deemphasis = enumOf<Deemphasis>(s.deemphasis),
        dpllBandwidth = s.dpllBandwidth,
        dpllLockSpeed = s.dpllLockSpeed,
        muteOnUnlock = s.muteOnUnlock,
        groundOnUnlock = s.groundOnUnlock,
        thdCompensation = s.thdCompensation,
        thdC2 = s.thdC2,
        thdC3 = s.thdC3,
        automuteTime = s.automuteTime,
        automuteLevelDb = s.automuteLevelDb,
        automuteRamp = s.automuteRamp,
        volumeRampRate = s.volumeRampRate,
        softStartTime = s.softStartTime,
        polarityInvert = s.polarityInvert,
        oscillatorBias = enumOf<OscillatorBias>(s.oscillatorBias),
    )

    fun toSettings(c: DacConfig): DacSettings = DacSettings().apply {
        masterTrim = c.masterTrim
        leftLevel = c.leftLevel
        rightLevel = c.rightLevel
        filterShape = c.filterShape.ordinal
        customFilter = c.customFilter?.let {
            AidlCustomFilter().apply {
                stage1 = it.stage1.toIntArray()
                stage2 = it.stage2.toIntArray()
                stage2Symmetry = it.stage2Symmetry.ordinal
            }
        }
        iirBandwidth = c.iirBandwidth.ordinal
        deemphasis = c.deemphasis.ordinal
        dpllBandwidth = c.dpllBandwidth
        dpllLockSpeed = c.dpllLockSpeed
        muteOnUnlock = c.muteOnUnlock
        groundOnUnlock = c.groundOnUnlock
        thdCompensation = c.thdCompensation
        thdC2 = c.thdC2
        thdC3 = c.thdC3
        automuteTime = c.automuteTime
        automuteLevelDb = c.automuteLevelDb
        automuteRamp = c.automuteRamp
        volumeRampRate = c.volumeRampRate
        softStartTime = c.softStartTime
        polarityInvert = c.polarityInvert
        oscillatorBias = c.oscillatorBias.ordinal
    }

    fun toPreset(p: Preset): DacPreset =
        DacPreset(id = p.id, name = p.name, builtIn = p.builtIn, settings = toConfig(p.settings))
}
