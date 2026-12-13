/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.text

import android.content.res.Resources
import android.icu.text.DecimalFormat
import android.icu.text.DecimalFormatSymbols
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import com.nyquistos.audio.R
import com.nyquistos.audio.domain.DacUnits
import com.nyquistos.audio.domain.model.Limits
import java.util.Locale
import kotlin.math.abs

/** Numbers and units of the screens, in the user's locale. */
class Formats(private val resources: Resources) {
    val locale: Locale = resources.configuration.locales[0]

    private fun format(value: Double, pattern: String): String =
        DecimalFormat(pattern, DecimalFormatSymbols.getInstance(locale)).format(value)
            .replace('-', '−')

    /** 44100 as "44.1 kHz". */
    fun rate(hz: Int): String =
        resources.getString(R.string.value_khz, format(hz / 1000.0, "0.###"))

    fun milliseconds(ms: Double): String =
        resources.getString(R.string.value_ms, format(ms, if (ms < 10) "0.##" else "0.#"))

    fun count(n: Long): String = format(n.toDouble(), "#,##0")

    fun dbPerSecond(value: Double): String =
        resources.getString(R.string.value_db_per_second, format(value, "#,##0.##"))

    /** A channel's attenuation below 0 dB, as a positive "3.5 dB". */
    fun db(value: Double): String =
        resources.getString(R.string.value_db, format(abs(value), "0.0"))

    fun hz(value: Double): String = resources.getString(R.string.value_hz, format(value, "0.#"))

    fun volts(millivolts: Int): String =
        resources.getString(R.string.value_volts, format(millivolts / 1000.0, "0.0"))

    fun balance(steps: Int): String {
        fun attenuation(louder: Int) = db(DacUnits.levelDb(Limits.LEVEL_MAX - louder))
        return when {
            steps == 0 -> resources.getString(R.string.balance_centered)
            steps > 0 -> resources.getString(R.string.balance_right, attenuation(steps))
            else -> resources.getString(R.string.balance_left, attenuation(-steps))
        }
    }
}

@Composable
fun rememberFormats(): Formats {
    val resources = LocalResources.current
    return remember(resources, resources.configuration) { Formats(resources) }
}
