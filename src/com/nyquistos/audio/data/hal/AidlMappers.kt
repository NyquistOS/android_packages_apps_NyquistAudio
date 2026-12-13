/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.data.hal

import android.os.RemoteException
import android.os.ServiceSpecificException
import com.nyquistos.audio.domain.model.AudioServiceException
import com.nyquistos.audio.domain.model.BuiltInPreset
import com.nyquistos.audio.domain.model.CustomFilter
import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.DacPreset
import com.nyquistos.audio.domain.model.DacStatus
import com.nyquistos.audio.domain.model.MicConfig
import com.nyquistos.audio.domain.model.MicStatus
import vendor.nyquist.hardware.audio.dac.CustomFilter as AidlCustomFilter
import vendor.nyquist.hardware.audio.dac.DacSettings
import vendor.nyquist.hardware.audio.dac.IDac
import vendor.nyquist.hardware.audio.dac.Preset
import vendor.nyquist.hardware.audio.dac.DacStatus as AidlDacStatus
import vendor.nyquist.hardware.audio.mic.IMic
import vendor.nyquist.hardware.audio.mic.MicSettings
import vendor.nyquist.hardware.audio.mic.MicStatus as AidlMicStatus

/*
 * The HAL's parcelables as the app's model and back. The app's enums share
 * the order of the AIDL enums they mirror.
 */

private inline fun <reified E : Enum<E>> enumOf(value: Int): E =
    enumValues<E>().getOrNull(value)
        ?: throw IllegalStateException("the HAL sent ${E::class.simpleName} $value")

internal fun DacSettings.toDomain() = DacConfig(
    masterTrim = masterTrim,
    leftLevel = leftLevel,
    rightLevel = rightLevel,
    filterShape = enumOf(filterShape),
    customFilter = customFilter?.let {
        CustomFilter(
            stage1 = it.stage1?.toList().orEmpty(),
            stage2 = it.stage2?.toList().orEmpty(),
            stage2Symmetry = enumOf(it.stage2Symmetry),
        )
    },
    iirBandwidth = enumOf(iirBandwidth),
    deemphasis = enumOf(deemphasis),
    dpllBandwidth = dpllBandwidth,
    dpllLockSpeed = dpllLockSpeed,
    muteOnUnlock = muteOnUnlock,
    groundOnUnlock = groundOnUnlock,
    thdCompensation = thdCompensation,
    thdC2 = thdC2,
    thdC3 = thdC3,
    automuteTime = automuteTime,
    automuteLevelDb = automuteLevelDb,
    automuteRamp = automuteRamp,
    volumeRampRate = volumeRampRate,
    softStartTime = softStartTime,
    polarityInvert = polarityInvert,
    oscillatorBias = enumOf(oscillatorBias),
)

internal fun DacConfig.toAidl() = DacSettings().also { s ->
    s.masterTrim = masterTrim
    s.leftLevel = leftLevel
    s.rightLevel = rightLevel
    s.filterShape = filterShape.ordinal
    s.customFilter = customFilter?.let {
        AidlCustomFilter().apply {
            stage1 = it.stage1.toIntArray()
            stage2 = it.stage2.toIntArray()
            stage2Symmetry = it.stage2Symmetry.ordinal
        }
    }
    s.iirBandwidth = iirBandwidth.ordinal
    s.deemphasis = deemphasis.ordinal
    s.dpllBandwidth = dpllBandwidth
    s.dpllLockSpeed = dpllLockSpeed
    s.muteOnUnlock = muteOnUnlock
    s.groundOnUnlock = groundOnUnlock
    s.thdCompensation = thdCompensation
    s.thdC2 = thdC2
    s.thdC3 = thdC3
    s.automuteTime = automuteTime
    s.automuteLevelDb = automuteLevelDb
    s.automuteRamp = automuteRamp
    s.volumeRampRate = volumeRampRate
    s.softStartTime = softStartTime
    s.polarityInvert = polarityInvert
    s.oscillatorBias = oscillatorBias.ordinal
}

internal fun Preset.toDomain() = DacPreset(
    id = id,
    name = name,
    isBuiltIn = builtIn,
    builtIn = when {
        !builtIn -> null
        id == IDac.PRESET_REFERENCE -> BuiltInPreset.REFERENCE
        id == IDac.PRESET_LOW_GAIN -> BuiltInPreset.LOW_GAIN
        id == IDac.PRESET_HIGH_GAIN -> BuiltInPreset.HIGH_GAIN
        else -> null
    },
    settings = settings.toDomain(),
)

internal fun AidlDacStatus.toDomain() = DacStatus(leftLocked, rightLocked, sampleRateHz)

internal fun MicSettings.toDomain() = MicConfig(
    gainDb = gainDb,
    highPassFilter = enumOf(highPassFilter),
    builtInMicBias = enumOf(builtInMicBias),
    preference = enumOf(preference),
)

internal fun MicConfig.toAidl() = MicSettings().also { s ->
    s.gainDb = gainDb
    s.highPassFilter = highPassFilter.ordinal
    s.builtInMicBias = builtInMicBias.ordinal
    s.preference = preference.ordinal
}

internal fun AidlMicStatus.toDomain() = MicStatus(
    input = enumOf(input),
    sampleRateHz = sampleRateHz,
    unprocessed = unprocessed,
    muted = muted,
    gainDb = gainDb,
    highPassFilter = enumOf(highPassFilter),
    builtInMicBias = enumOf(builtInMicBias),
)

/** A failed call of IDac as the app's error. */
internal fun dacError(e: Exception): AudioServiceException = audioServiceError(e) { code ->
    when (code) {
        IDac.ERROR_STORAGE -> AudioServiceException.Kind.STORAGE
        IDac.ERROR_NO_SUCH_PRESET -> AudioServiceException.Kind.NO_SUCH_PRESET
        IDac.ERROR_BUILT_IN_PRESET -> AudioServiceException.Kind.BUILT_IN_PRESET
        IDac.ERROR_NAME_TAKEN -> AudioServiceException.Kind.NAME_TAKEN
        IDac.ERROR_TOO_MANY_PRESETS -> AudioServiceException.Kind.TOO_MANY_PRESETS
        else -> AudioServiceException.Kind.DRIVER
    }
}

/** A failed call of IMic as the app's error. */
internal fun micError(e: Exception): AudioServiceException = audioServiceError(e) { code ->
    if (code == IMic.ERROR_STORAGE) AudioServiceException.Kind.STORAGE
    else AudioServiceException.Kind.DRIVER
}

private inline fun audioServiceError(
    e: Exception,
    kindOfCode: (Int) -> AudioServiceException.Kind,
): AudioServiceException {
    val kind = when (e) {
        is AudioServiceException -> return e
        is ServiceSpecificException -> kindOfCode(e.errorCode)
        is IllegalArgumentException -> AudioServiceException.Kind.INVALID
        is RemoteException -> AudioServiceException.Kind.UNAVAILABLE
        else -> AudioServiceException.Kind.DRIVER
    }
    return AudioServiceException(kind, e.message, e)
}
