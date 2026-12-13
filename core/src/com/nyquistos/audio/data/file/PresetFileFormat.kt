/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.data.file

import com.nyquistos.audio.domain.PresetNames
import com.nyquistos.audio.domain.model.CustomFilter
import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.Deemphasis
import com.nyquistos.audio.domain.model.FilterShape
import com.nyquistos.audio.domain.model.IirBandwidth
import com.nyquistos.audio.domain.model.OscillatorBias
import com.nyquistos.audio.domain.model.PresetFileContents
import com.nyquistos.audio.domain.model.Stage2Symmetry
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A preset in a file of its own, to share or keep:
 *
 *     {
 *       "format": "nyquist-dac-preset",
 *       "version": 1,
 *       "name": "Late night",
 *       "settings": { "masterTrim": 1073741823, ... }
 *     }
 *
 * The settings use the field names of IDac's DacSettings and the names of
 * its enumerators, the same as the HAL's own store; a missing field takes
 * its default, and fields this version does not know are ignored, so that
 * files of later versions still import as far as they can.
 */
object PresetFileFormat {
    const val FORMAT = "nyquist-dac-preset"
    const val VERSION = 1
    const val MIME_TYPE = "application/json"
    const val EXTENSION = ".json"

    /** Bigger than any preset file: a guard against picking the wrong file. */
    const val MAX_SIZE = 256 * 1024

    class FormatException(message: String, cause: Throwable? = null) :
        Exception(message, cause)

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
    }

    fun write(name: String, settings: DacConfig): String = json.encodeToString(
        PresetFileDto.serializer(),
        PresetFileDto(FORMAT, VERSION, name, DacSettingsDto.from(settings.forPreset())),
    ) + "\n"

    fun read(text: String): PresetFileContents {
        val dto = try {
            // The format first, for a clear answer to the wrong kind of JSON.
            val element = json.parseToJsonElement(text)
            val format = ((element as? JsonObject)?.get("format") as? JsonPrimitive)
            if (format?.isString != true || format.content != FORMAT) {
                throw FormatException("not a NyquistOS DAC preset")
            }
            json.decodeFromJsonElement(PresetFileDto.serializer(), element)
        } catch (e: SerializationException) {
            throw FormatException(e.message ?: "not JSON", e)
        } catch (e: IllegalArgumentException) {
            // Values the settings' types cannot hold.
            throw FormatException(e.message ?: "a value is out of range", e)
        }
        if (dto.version < 1) throw FormatException("unknown version ${dto.version}")
        PresetNames.validate(dto.name)?.let { throw FormatException(it) }
        val settings = dto.settings.toConfig()
        settings.validate()?.let { throw FormatException("settings: $it") }
        return PresetFileContents(dto.name, settings.forPreset())
    }
}

@Serializable
private data class PresetFileDto(
    val format: String,
    val version: Int,
    val name: String,
    val settings: DacSettingsDto,
)

private val DEFAULTS = DacConfig()

/** DacConfig as the files hold it; the enums are written by name. */
@Serializable
private data class DacSettingsDto(
    val masterTrim: Int = DEFAULTS.masterTrim,
    val leftLevel: Int = DEFAULTS.leftLevel,
    val rightLevel: Int = DEFAULTS.rightLevel,
    val filterShape: FilterShape = DEFAULTS.filterShape,
    val customFilter: CustomFilterDto? = null,
    val iirBandwidth: IirBandwidth = DEFAULTS.iirBandwidth,
    val deemphasis: Deemphasis = DEFAULTS.deemphasis,
    val dpllBandwidth: Int = DEFAULTS.dpllBandwidth,
    val dpllLockSpeed: Int = DEFAULTS.dpllLockSpeed,
    val muteOnUnlock: Boolean = DEFAULTS.muteOnUnlock,
    val groundOnUnlock: Boolean = DEFAULTS.groundOnUnlock,
    val thdCompensation: Boolean = DEFAULTS.thdCompensation,
    val thdC2: Int = DEFAULTS.thdC2,
    val thdC3: Int = DEFAULTS.thdC3,
    val automuteTime: Int = DEFAULTS.automuteTime,
    val automuteLevelDb: Int = DEFAULTS.automuteLevelDb,
    val automuteRamp: Boolean = DEFAULTS.automuteRamp,
    val volumeRampRate: Int = DEFAULTS.volumeRampRate,
    val softStartTime: Int = DEFAULTS.softStartTime,
    val polarityInvert: Boolean = DEFAULTS.polarityInvert,
    val oscillatorBias: OscillatorBias = DEFAULTS.oscillatorBias,
) {
    fun toConfig() = DacConfig(
        masterTrim = masterTrim,
        leftLevel = leftLevel,
        rightLevel = rightLevel,
        filterShape = filterShape,
        customFilter = customFilter?.let { CustomFilter(it.stage1, it.stage2, it.stage2Symmetry) },
        iirBandwidth = iirBandwidth,
        deemphasis = deemphasis,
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
        oscillatorBias = oscillatorBias,
    )

    companion object {
        fun from(c: DacConfig) = DacSettingsDto(
            masterTrim = c.masterTrim,
            leftLevel = c.leftLevel,
            rightLevel = c.rightLevel,
            filterShape = c.filterShape,
            customFilter = c.customFilter?.let {
                CustomFilterDto(it.stage1, it.stage2, it.stage2Symmetry)
            },
            iirBandwidth = c.iirBandwidth,
            deemphasis = c.deemphasis,
            dpllBandwidth = c.dpllBandwidth,
            dpllLockSpeed = c.dpllLockSpeed,
            muteOnUnlock = c.muteOnUnlock,
            groundOnUnlock = c.groundOnUnlock,
            thdCompensation = c.thdCompensation,
            thdC2 = c.thdC2,
            thdC3 = c.thdC3,
            automuteTime = c.automuteTime,
            automuteLevelDb = c.automuteLevelDb,
            automuteRamp = c.automuteRamp,
            volumeRampRate = c.volumeRampRate,
            softStartTime = c.softStartTime,
            polarityInvert = c.polarityInvert,
            oscillatorBias = c.oscillatorBias,
        )
    }
}

@Serializable
private data class CustomFilterDto(
    val stage1: List<Int>,
    val stage2: List<Int>,
    val stage2Symmetry: Stage2Symmetry = Stage2Symmetry.SINE,
)
