/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.data.file

import com.nyquistos.audio.domain.model.CustomFilter
import com.nyquistos.audio.domain.model.Limits
import com.nyquistos.audio.domain.model.Stage2Symmetry

/**
 * Coefficients of the DACs' programmable filter in a text file:
 *
 *     # Anything after '#' is a comment.
 *     symmetry = cosine          # or sine; sine if left out
 *     [stage1]
 *     -1234 5678 ...             # 128 coefficients
 *     [stage2]
 *     ...                        # 14 coefficients
 *
 * Coefficients are signed 24-bit integers (-8388608 to 8388607) as the
 * chips store them, in decimal or as 0x hexadecimal (two's complement
 * allowed, 0x800000 to 0xffffff being negative), separated by spaces,
 * commas or new lines. Stage 2 holds the first half of the symmetric
 * second stage; "symmetry" says whether that stage has 27 taps (sine) or
 * 28 (cosine). See "Programmable FIR filter" in the ES9018K2M datasheet.
 */
object CoefficientFileFormat {
    /** Bigger than any coefficient file: a guard against picking the wrong file. */
    const val MAX_SIZE = 64 * 1024

    /** What is wrong, and on which line (from 1; 0 when no line is at fault). */
    class FormatException(val line: Int, message: String) : Exception(message)

    fun read(text: String): CustomFilter {
        var symmetry: Stage2Symmetry? = null
        var section: MutableList<Int>? = null
        var stage1: MutableList<Int>? = null
        var stage2: MutableList<Int>? = null
        text.lines().forEachIndexed { index, rawLine ->
            val line = index + 1
            val content = rawLine.substringBefore('#').trim()
            if (content.isEmpty()) return@forEachIndexed
            when {
                content.equals("[stage1]", ignoreCase = true) -> {
                    if (stage1 != null) throw FormatException(line, "a second [stage1]")
                    stage1 = mutableListOf()
                    section = stage1
                }
                content.equals("[stage2]", ignoreCase = true) -> {
                    if (stage2 != null) throw FormatException(line, "a second [stage2]")
                    stage2 = mutableListOf()
                    section = stage2
                }
                content.contains('=') -> {
                    val key = content.substringBefore('=').trim().lowercase()
                    val value = content.substringAfter('=').trim().lowercase()
                    if (key != "symmetry") throw FormatException(line, "unknown setting \"$key\"")
                    if (symmetry != null) throw FormatException(line, "a second symmetry")
                    symmetry = when (value) {
                        "sine" -> Stage2Symmetry.SINE
                        "cosine" -> Stage2Symmetry.COSINE
                        else -> throw FormatException(line, "symmetry is sine or cosine")
                    }
                }
                else -> {
                    val target = section
                        ?: throw FormatException(line, "coefficients before [stage1] or [stage2]")
                    for (token in content.split(SEPARATORS)) {
                        if (token.isEmpty()) continue
                        target.add(parseCoefficient(token)
                            ?: throw FormatException(line, "\"$token\" is not a 24-bit coefficient"))
                    }
                }
            }
        }
        val s1 = stage1 ?: throw FormatException(0, "no [stage1]")
        val s2 = stage2 ?: throw FormatException(0, "no [stage2]")
        val filter = CustomFilter(s1, s2, symmetry ?: Stage2Symmetry.SINE)
        filter.validate()?.let { throw FormatException(0, it) }
        return filter
    }

    fun write(filter: CustomFilter): String = buildString {
        append("# ES9018K2M programmable filter coefficients (NyquistOS)\n")
        append("symmetry = ").append(filter.stage2Symmetry.name.lowercase()).append('\n')
        append("[stage1]\n")
        filter.stage1.chunked(8).forEach { append(it.joinToString(" ")).append('\n') }
        append("[stage2]\n")
        filter.stage2.chunked(8).forEach { append(it.joinToString(" ")).append('\n') }
    }

    private fun parseCoefficient(token: String): Int? {
        val hex = token.removePrefix("-").let { it.startsWith("0x") || it.startsWith("0X") }
        if (hex) {
            val negative = token.startsWith("-")
            val digits = token.removePrefix("-").substring(2)
            if (digits.isEmpty() || digits.length > 6) return null
            var value = digits.toLongOrNull(16) ?: return null
            // 0x800000..0xffffff: two's complement, without a sign.
            if (!negative && value > Limits.COEFFICIENT_MAX) value -= 0x1000000
            if (negative) value = -value
            return value.takeIf { it in Limits.COEFFICIENT_MIN..Limits.COEFFICIENT_MAX }?.toInt()
        }
        if (!DECIMAL.matches(token)) return null
        val value = token.toLongOrNull() ?: return null
        return value.takeIf { it in Limits.COEFFICIENT_MIN..Limits.COEFFICIENT_MAX }?.toInt()
    }

    private val SEPARATORS = Regex("[\\s,;]+")
    private val DECIMAL = Regex("[+-]?\\d{1,8}")
}
