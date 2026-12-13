/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.range

import com.nyquistos.audio.domain.DacUnits
import com.nyquistos.audio.domain.model.Limits
import com.nyquistos.audio.domain.model.MicLimits
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * A setting picked from a range: the positions of a slider over it, the
 * value at each (in the setting's own unit, as IDac takes it) and the
 * number shown for a value, in the unit the user sees. The user may also
 * type a number, which need not sit on a slider position.
 */
abstract class RangeSpec {
    /** A value the slider marks, with what it means. */
    data class Mark(val value: Int, val label: MarkLabel)

    /** Why a value is marked; the app names each in the user's language. */
    enum class MarkLabel { DEFAULT, OFF, CENTER, IMMEDIATE, HOLD_OFF, DATASHEET }

    /** Number of slider positions: 0 until positions - 1. */
    abstract val positions: Int

    abstract fun valueAt(position: Int): Int

    /** The position closest to [value]. */
    abstract fun positionOf(value: Int): Int

    /** [value] as the number the user sees, without unit. */
    abstract fun format(value: Int, locale: Locale): String

    /** The value of a number the user typed, or null if it is none in range. */
    abstract fun parse(text: String, locale: Locale): Int?

    open val marks: List<Mark> = emptyList()

    /** The minimum and maximum values. */
    val min: Int get() = valueAt(0)
    val max: Int get() = valueAt(positions - 1)

    protected fun parseNumber(text: String, locale: Locale): Double? {
        val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        val normalized = text.trim()
            .replace('−', '-')
            .replace(separator, '.')
            .removePrefix("+")
        if (normalized.isEmpty() || !NUMBER.matches(normalized)) return null
        return normalized.toDoubleOrNull()
    }

    protected fun formatNumber(value: Double, decimals: Int, locale: Locale): String {
        val format = DecimalFormat("0", DecimalFormatSymbols.getInstance(locale))
        format.minimumFractionDigits = decimals
        format.maximumFractionDigits = decimals
        // No "-0.0".
        val shown = if (abs(value) < 0.5 * Math.pow(10.0, -decimals.toDouble())) 0.0 else value
        return format.format(shown).replace('-', '−')
    }

    private companion object {
        val NUMBER = Regex("-?(\\d+(\\.\\d*)?|\\.\\d+)")
    }
}

/** Whole numbers from [first] to [last], every [step]. */
open class IntRangeSpec(
    private val first: Int,
    private val last: Int,
    private val step: Int = 1,
    override val marks: List<Mark> = emptyList(),
) : RangeSpec() {
    init {
        require(step > 0 && last >= first && (last - first) % step == 0)
    }

    override val positions: Int get() = (last - first) / step + 1

    override fun valueAt(position: Int): Int = first + position.coerceIn(0, positions - 1) * step

    override fun positionOf(value: Int): Int =
        ((value.coerceIn(first, last) - first).toDouble() / step).roundToInt()

    override fun format(value: Int, locale: Locale): String =
        formatNumber(value.toDouble(), 0, locale)

    override fun parse(text: String, locale: Locale): Int? {
        val number = parseNumber(text, locale) ?: return null
        if (number != Math.rint(number)) return null
        val value = number.toLong()
        if (value < first || value > last) return null
        return value.toInt()
    }
}

/**
 * Master trim: the slider in 0.1 dB steps from [floorDb] to 0 dBFS; a typed
 * level may go below the floor, down to the smallest trim above silence.
 */
class TrimRangeSpec(private val floorDb: Double = -60.0) : RangeSpec() {
    private val tenths = (-floorDb * 10).roundToInt()

    override val positions: Int get() = tenths + 1

    override fun valueAt(position: Int): Int =
        DacUnits.trimRaw((position.coerceIn(0, tenths) - tenths) / 10.0)

    override fun positionOf(value: Int): Int {
        val db = DacUnits.trimDb(value)
        if (db.isInfinite()) return 0
        return (db * 10).roundToInt().coerceIn(-tenths, 0) + tenths
    }

    /** dBFS to two decimals; "−∞" for silence. */
    override fun format(value: Int, locale: Locale): String {
        val db = DacUnits.trimDb(value)
        return if (db.isInfinite()) "−∞" else formatNumber(db, 2, locale)
    }

    override fun parse(text: String, locale: Locale): Int? {
        val db = parseNumber(text, locale) ?: return null
        if (db > 0.0) return null
        val raw = DacUnits.trimRaw(db)
        return if (raw == 0) null else raw
    }

    override val marks: List<Mark> = listOf(Mark(Limits.MASTER_TRIM_MAX, MarkLabel.DEFAULT))
}

/**
 * Balance in 0.5 dB steps (the value), shown in dB: negative to the left,
 * positive to the right.
 */
class BalanceRangeSpec : RangeSpec() {
    override val positions: Int get() = 2 * Limits.LEVEL_MAX + 1

    override fun valueAt(position: Int): Int =
        position.coerceIn(0, positions - 1) - Limits.LEVEL_MAX

    override fun positionOf(value: Int): Int =
        value.coerceIn(-Limits.LEVEL_MAX, Limits.LEVEL_MAX) + Limits.LEVEL_MAX

    override fun format(value: Int, locale: Locale): String =
        formatNumber(abs(value) / 2.0, 1, locale)

    override fun parse(text: String, locale: Locale): Int? {
        val db = parseNumber(text, locale) ?: return null
        val steps = db * 2
        if (steps != Math.rint(steps)) return null
        if (abs(steps) > Limits.LEVEL_MAX) return null
        return steps.toInt()
    }

    override val marks: List<Mark> = listOf(Mark(0, MarkLabel.CENTER))
}

/** A delay in ms, shown in seconds, the slider in 0.1 s steps. */
class DelayRangeSpec(
    private val maxMs: Int,
    override val marks: List<Mark> = emptyList(),
) : RangeSpec() {
    override val positions: Int get() = maxMs / 100 + 1

    override fun valueAt(position: Int): Int = (position.coerceIn(0, positions - 1) * 100)
        .coerceAtMost(maxMs)

    override fun positionOf(value: Int): Int =
        (value.coerceIn(0, maxMs) / 100.0).roundToInt().coerceAtMost(positions - 1)

    override fun format(value: Int, locale: Locale): String =
        formatNumber(value / 1000.0, if (value % 100 == 0) 1 else 3, locale)

    override fun parse(text: String, locale: Locale): Int? {
        val seconds = parseNumber(text, locale) ?: return null
        val ms = (seconds * 1000).roundToLong()
        if (ms < 0 || ms > maxMs) return null
        return ms.toInt()
    }
}

/** The preamplifier gain: 0 to 24 dB in its 6 dB steps; a typed gain must be one. */
class MicGainRangeSpec : IntRangeSpec(
    MicLimits.GAIN_MIN_DB,
    MicLimits.GAIN_MAX_DB,
    MicLimits.GAIN_STEP_DB,
    listOf(Mark(MicLimits.GAIN_DEFAULT_DB, MarkLabel.DEFAULT)),
) {
    override fun parse(text: String, locale: Locale): Int? =
        super.parse(text, locale)?.takeIf {
            (it - MicLimits.GAIN_MIN_DB) % MicLimits.GAIN_STEP_DB == 0
        }
}
