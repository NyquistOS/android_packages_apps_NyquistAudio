/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nyquistos.audio.R
import com.nyquistos.audio.core.Limits
import com.nyquistos.audio.core.PresetNames
import com.nyquistos.audio.dac.DacException
import com.nyquistos.audio.dac.DacPreset
import com.nyquistos.audio.dac.DacRepository
import com.nyquistos.audio.dacRepository
import kotlinx.coroutines.launch
import vendor.nyquist.hardware.audio.dac.IDac

/** Runs [block] with every state of IDac while the fragment's view is started. */
fun Fragment.collectDacState(block: (DacRepository.State) -> Unit) {
    viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            requireContext().dacRepository.state.collect { block(it) }
        }
    }
}

/** Runs a call of IDac for the fragment, saying what went wrong if it fails. */
fun Fragment.dacCall(block: suspend DacRepository.() -> Unit) {
    val context = requireContext().applicationContext
    lifecycleScope.launch {
        try {
            context.dacRepository.block()
        } catch (e: DacException) {
            showError(context, e)
        }
    }
}

fun showError(context: Context, e: DacException) {
    Toast.makeText(context, errorMessage(context, e), Toast.LENGTH_LONG).show()
}

fun errorMessage(context: Context, e: DacException): String = context.getString(
    when (e.kind) {
        DacException.Kind.UNAVAILABLE -> R.string.error_unavailable
        DacException.Kind.DRIVER -> R.string.error_driver
        DacException.Kind.STORAGE -> R.string.error_storage
        DacException.Kind.NO_SUCH_PRESET -> R.string.error_no_such_preset
        DacException.Kind.BUILT_IN_PRESET -> R.string.error_built_in_preset
        DacException.Kind.NAME_TAKEN -> R.string.error_name_taken
        DacException.Kind.TOO_MANY_PRESETS -> R.string.error_too_many_presets
        DacException.Kind.INVALID -> R.string.error_invalid
    })

/** The name a preset is shown with: the app's own for the built-in ones. */
fun presetName(context: Context, preset: DacPreset): String = when {
    !preset.builtIn -> preset.name
    preset.id == IDac.PRESET_REFERENCE -> context.getString(R.string.preset_reference)
    preset.id == IDac.PRESET_LOW_GAIN -> context.getString(R.string.preset_low_gain)
    preset.id == IDac.PRESET_HIGH_GAIN -> context.getString(R.string.preset_high_gain)
    else -> preset.name
}

/** What a built-in preset is, and where its values come from; null for the user's. */
fun presetDescription(context: Context, preset: DacPreset): String? = when {
    !preset.builtIn -> null
    preset.id == IDac.PRESET_REFERENCE -> context.getString(R.string.preset_reference_summary)
    preset.id == IDac.PRESET_LOW_GAIN -> context.getString(R.string.preset_low_gain_summary)
    preset.id == IDac.PRESET_HIGH_GAIN -> context.getString(R.string.preset_high_gain_summary)
    else -> null
}

/**
 * Asks for a preset name: valid for IDac and not one of [taken]. The OK
 * button is enabled only for such a name, and the field says why not.
 */
fun askPresetName(
    context: Context,
    title: CharSequence,
    initial: String,
    taken: Set<String>,
    onName: (String) -> Unit,
) {
    val field = EditText(context).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        setSingleLine(true)
        setText(initial)
        setSelection(initial.length)
        hint = context.getString(R.string.preset_name_hint)
        minHeight = (48 * context.resources.displayMetrics.density).toInt()
    }
    val padding = (24 * context.resources.displayMetrics.density).toInt()
    val frame = FrameLayout(context).apply {
        setPadding(padding, 0, padding, 0)
        addView(field)
    }
    val dialog = AlertDialog.Builder(context)
        .setTitle(title)
        .setView(frame)
        .setPositiveButton(android.R.string.ok) { _, _ -> onName(field.text.toString()) }
        .setNegativeButton(android.R.string.cancel, null)
        .create()
    fun check() {
        val name = field.text.toString()
        val problem = when {
            PresetNames.validate(name) != null ->
                if (name.isBlank()) context.getString(R.string.preset_name_empty)
                else context.getString(R.string.preset_name_invalid)
            name in taken -> context.getString(R.string.error_name_taken)
            else -> null
        }
        // No complaint before the user has typed anything.
        field.error = if (name.isEmpty()) null else problem
        dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.isEnabled = problem == null
    }
    field.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

        override fun afterTextChanged(s: Editable?) = check()
    })
    dialog.setOnShowListener { check() }
    dialog.show()
}

/** A name not in [taken]: [base], or [base] with " (2)", " (3)" ... */
fun freeName(context: Context, base: String, taken: Set<String>): String {
    if (base !in taken) return base
    // Room for the number within the longest name.
    val room = Limits.MAX_PRESET_NAME_LENGTH - 8
    val stem = if (base.codePointCount(0, base.length) <= room) base
        else base.substring(0, base.offsetByCodePoints(0, room))
    var n = 2
    while (true) {
        val candidate = context.getString(R.string.preset_name_copy, stem, n)
        if (candidate !in taken) return candidate
        n++
    }
}
