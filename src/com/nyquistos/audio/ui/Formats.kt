/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.content.Context
import android.icu.text.DecimalFormat
import android.icu.text.DecimalFormatSymbols
import com.nyquistos.audio.R
import com.nyquistos.audio.core.DacUnits
import kotlin.math.abs

/** Numbers and units of the screens, in the user's locale. */
class Formats(private val context: Context) {
    private val locale = context.resources.configuration.locales[0]

    private fun format(value: Double, pattern: String): String =
        DecimalFormat(pattern, DecimalFormatSymbols.getInstance(locale)).format(value)
            .replace('-', '−')

    /** 44100 as "44.1 kHz". */
    fun rate(hz: Int): String =
        context.getString(R.string.value_khz, format(hz / 1000.0, "0.###"))

    fun milliseconds(ms: Double): String =
        context.getString(R.string.value_ms, format(ms, if (ms < 10) "0.##" else "0.#"))

    fun count(n: Long): String = format(n.toDouble(), "#,##0")

    fun dbPerSecond(value: Double): String =
        context.getString(R.string.value_db_per_second, format(value, "#,##0.##"))

    /** A channel's attenuation below 0 dB, as a positive "3.5 dB". */
    fun db(value: Double): String = context.getString(R.string.value_db, format(abs(value), "0.0"))

    fun balance(steps: Int): String = when {
        steps == 0 -> context.getString(R.string.balance_centered)
        steps > 0 -> context.getString(R.string.balance_right, db(DacUnits.levelDb(255 - steps)))
        else -> context.getString(R.string.balance_left, db(DacUnits.levelDb(255 + steps)))
    }
}
