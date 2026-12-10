/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.core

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
object PresetFile {
    const val FORMAT = "nyquist-dac-preset"
    const val VERSION = 1
    const val MIME_TYPE = "application/json"
    const val EXTENSION = ".json"

    /** Bigger than any preset file: a guard against picking the wrong file. */
    const val MAX_SIZE = 256 * 1024

    class FormatException(message: String) : Exception(message)

    data class Contents(val name: String, val settings: DacConfig)

    fun write(name: String, settings: DacConfig): String = Json.write(
        linkedMapOf(
            "format" to FORMAT,
            "version" to VERSION,
            "name" to name,
            "settings" to DacConfigJson.toJson(settings.forPreset()),
        )
    )

    fun read(text: String): Contents {
        val json = try {
            Json.parse(text)
        } catch (e: Json.ParseException) {
            throw FormatException("not JSON: ${e.message}")
        }
        if (json !is Map<*, *> || json["format"] != FORMAT) {
            throw FormatException("not a NyquistOS DAC preset")
        }
        val version = json["version"] as? Long ?: throw FormatException("no version")
        if (version < 1) throw FormatException("unknown version $version")
        val name = json["name"] as? String ?: throw FormatException("no name")
        PresetNames.validate(name)?.let { throw FormatException(it) }
        val settings = DacConfigJson.fromJson(json["settings"], "settings")
        return Contents(name, settings.forPreset())
    }
}

/** DacConfig in the JSON of the HAL's store and of preset files. */
object DacConfigJson {
    fun toJson(c: DacConfig): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>(
            "masterTrim" to c.masterTrim,
            "leftLevel" to c.leftLevel,
            "rightLevel" to c.rightLevel,
            "filterShape" to c.filterShape.name,
        )
        c.customFilter?.let {
            map["customFilter"] = linkedMapOf(
                "stage1" to it.stage1,
                "stage2" to it.stage2,
                "stage2Symmetry" to it.stage2Symmetry.name,
            )
        }
        map += linkedMapOf(
            "iirBandwidth" to c.iirBandwidth.name,
            "deemphasis" to c.deemphasis.name,
            "dpllBandwidth" to c.dpllBandwidth,
            "dpllLockSpeed" to c.dpllLockSpeed,
            "muteOnUnlock" to c.muteOnUnlock,
            "groundOnUnlock" to c.groundOnUnlock,
            "thdCompensation" to c.thdCompensation,
            "thdC2" to c.thdC2,
            "thdC3" to c.thdC3,
            "automuteTime" to c.automuteTime,
            "automuteLevelDb" to c.automuteLevelDb,
            "automuteRamp" to c.automuteRamp,
            "volumeRampRate" to c.volumeRampRate,
            "softStartTime" to c.softStartTime,
            "polarityInvert" to c.polarityInvert,
            "oscillatorBias" to c.oscillatorBias.name,
        )
        return map
    }

    fun fromJson(json: Any?, where: String): DacConfig {
        val o = json as? Map<*, *> ?: throw PresetFile.FormatException("$where is not an object")
        val r = Reader(o, where)
        val d = DacConfig()
        val filterJson = o["customFilter"]
        val filter = if (filterJson == null) null else {
            val f = filterJson as? Map<*, *>
                ?: throw PresetFile.FormatException("$where.customFilter is not an object")
            val fr = Reader(f, "$where.customFilter")
            CustomFilter(
                stage1 = fr.ints("stage1"),
                stage2 = fr.ints("stage2"),
                stage2Symmetry = fr.enumValue("stage2Symmetry", Stage2Symmetry.SINE),
            )
        }
        val config = DacConfig(
            masterTrim = r.int("masterTrim", d.masterTrim),
            leftLevel = r.int("leftLevel", d.leftLevel),
            rightLevel = r.int("rightLevel", d.rightLevel),
            filterShape = r.enumValue("filterShape", d.filterShape),
            customFilter = filter,
            iirBandwidth = r.enumValue("iirBandwidth", d.iirBandwidth),
            deemphasis = r.enumValue("deemphasis", d.deemphasis),
            dpllBandwidth = r.int("dpllBandwidth", d.dpllBandwidth),
            dpllLockSpeed = r.int("dpllLockSpeed", d.dpllLockSpeed),
            muteOnUnlock = r.bool("muteOnUnlock", d.muteOnUnlock),
            groundOnUnlock = r.bool("groundOnUnlock", d.groundOnUnlock),
            thdCompensation = r.bool("thdCompensation", d.thdCompensation),
            thdC2 = r.int("thdC2", d.thdC2),
            thdC3 = r.int("thdC3", d.thdC3),
            automuteTime = r.int("automuteTime", d.automuteTime),
            automuteLevelDb = r.int("automuteLevelDb", d.automuteLevelDb),
            automuteRamp = r.bool("automuteRamp", d.automuteRamp),
            volumeRampRate = r.int("volumeRampRate", d.volumeRampRate),
            softStartTime = r.int("softStartTime", d.softStartTime),
            polarityInvert = r.bool("polarityInvert", d.polarityInvert),
            oscillatorBias = r.enumValue("oscillatorBias", d.oscillatorBias),
        )
        config.validate()?.let { throw PresetFile.FormatException("$where: $it") }
        return config
    }

    private class Reader(private val o: Map<*, *>, private val where: String) {
        private fun fail(key: String, what: String): Nothing =
            throw PresetFile.FormatException("$where.$key $what")

        fun int(key: String, default: Int): Int {
            val v = o[key] ?: return default
            val n = v as? Long ?: fail(key, "is not an integer")
            if (n < Int.MIN_VALUE || n > Int.MAX_VALUE) fail(key, "is out of range")
            return n.toInt()
        }

        fun bool(key: String, default: Boolean): Boolean {
            val v = o[key] ?: return default
            return v as? Boolean ?: fail(key, "is not a boolean")
        }

        inline fun <reified E : Enum<E>> enumValue(key: String, default: E): E {
            val v = o[key] ?: return default
            val name = v as? String ?: fail(key, "is not a string")
            return enumValues<E>().firstOrNull { it.name == name } ?: fail(key, "is unknown: $name")
        }

        fun ints(key: String): List<Int> {
            val v = o[key] as? List<*> ?: fail(key, "is not an array")
            return v.map {
                val n = it as? Long ?: fail(key, "has an element that is not an integer")
                if (n < Int.MIN_VALUE || n > Int.MAX_VALUE) fail(key, "has an element out of range")
                n.toInt()
            }
        }
    }
}
