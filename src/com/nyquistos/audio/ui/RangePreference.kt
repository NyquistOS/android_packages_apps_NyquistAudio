/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.content.Context
import androidx.preference.Preference
import com.nyquistos.audio.core.RangeSpec

/**
 * A setting picked from a range ([RangeSpec]): its summary shows the value,
 * a tap opens [RangeDialog] to move it along the range or type it exactly.
 */
class RangePreference(
    context: Context,
    val spec: RangeSpec,
    /** The value as the user reads it, with its unit. */
    private val describe: (Int) -> CharSequence,
    /** Says what the value does, under it in the dialog; null for nothing. */
    private val explain: ((Int) -> CharSequence?)? = null,
    private val onPick: (Int) -> Unit,
) : Preference(context) {
    var value: Int = spec.min
        set(v) {
            field = v
            summary = describe(v)
        }

    init {
        isPersistent = false
    }

    override fun onClick() {
        RangeDialog.show(context, title ?: "", spec, value, describe, explain) { picked ->
            if (picked != value) onPick(picked)
        }
    }
}
