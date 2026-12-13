/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain

import com.nyquistos.audio.domain.model.Limits

/** Preset names as IDac takes them. */
object PresetNames {
    /** Why [name] cannot name a preset, or null if it can. */
    fun validate(name: String): String? {
        var codePoints = 0
        var printable = false
        var i = 0
        while (i < name.length) {
            val cp = name.codePointAt(i)
            if (Character.isSurrogate(name[i]) && Character.charCount(cp) == 1) {
                return "the name is not valid Unicode"
            }
            if (cp < 0x20 || cp in 0x7f until 0xa0 || cp == 0x2028 || cp == 0x2029) {
                return "the name has a control character"
            }
            if (cp != ' '.code) printable = true
            codePoints++
            i += Character.charCount(cp)
        }
        if (!printable) return "the name is empty"
        if (codePoints > Limits.MAX_PRESET_NAME_LENGTH) {
            return "the name is longer than ${Limits.MAX_PRESET_NAME_LENGTH} characters"
        }
        return null
    }

    /**
     * A name not in [taken]: [base], or [base] numbered by [numbered] (as
     * "My preset (2)", "My preset (3)" ...), [base] shortened to leave room
     * for the number within the longest name.
     */
    fun free(base: String, taken: Set<String>, numbered: (String, Int) -> String): String {
        if (base !in taken) return base
        val room = Limits.MAX_PRESET_NAME_LENGTH - NUMBER_ROOM
        val stem = if (base.codePointCount(0, base.length) <= room) base
            else base.substring(0, base.offsetByCodePoints(0, room))
        return generateSequence(2) { it + 1 }.map { numbered(stem, it) }.first { it !in taken }
    }

    /** Code points kept for " (n)" and its translations. */
    private const val NUMBER_ROOM = 8
}
