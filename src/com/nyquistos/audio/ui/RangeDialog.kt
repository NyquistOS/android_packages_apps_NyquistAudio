/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.text.Editable
import android.text.TextWatcher
import android.text.method.DigitsKeyListener
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.nyquistos.audio.R
import com.nyquistos.audio.core.RangeSpec

/**
 * Picks a value of a [RangeSpec]: a slider over the range with buttons to
 * step it, the marked values (default, off, ...) one tap away, and a field
 * for the exact value, which may lie between the slider's positions.
 */
object RangeDialog {
    fun show(
        context: Context,
        title: CharSequence,
        spec: RangeSpec,
        initial: Int,
        describe: (Int) -> CharSequence,
        explain: ((Int) -> CharSequence?)?,
        onPick: (Int) -> Unit,
    ) {
        val locale = context.resources.configuration.locales[0]
        val view = LayoutInflater.from(context).inflate(R.layout.range_dialog, null)
        val valueView = view.findViewById<TextView>(R.id.value)
        val explanation = view.findViewById<TextView>(R.id.explanation)
        val seekBar = view.findViewById<SeekBar>(R.id.seekbar)
        val decrease = view.findViewById<ImageButton>(R.id.decrease)
        val increase = view.findViewById<ImageButton>(R.id.increase)
        val bounds = view.findViewById<TextView>(R.id.bounds)
        val marks = view.findViewById<LinearLayout>(R.id.marks)
        val exact = view.findViewById<EditText>(R.id.exact)

        var current = initial
        var okButton: Button? = null
        // Set while the code itself writes into the field.
        var updatingField = false

        fun display(value: Int, fromField: Boolean) {
            current = value
            val text = describe(value)
            valueView.text = text
            seekBar.stateDescription = text
            val note = explain?.invoke(value)
            explanation.text = note
            explanation.visibility = if (note.isNullOrEmpty()) View.GONE else View.VISIBLE
            seekBar.progress = spec.positionOf(value)
            decrease.isEnabled = value > spec.min
            increase.isEnabled = value < spec.max
            if (!fromField) {
                updatingField = true
                exact.setText(spec.format(value, locale))
                exact.error = null
                updatingField = false
            }
            okButton?.isEnabled = true
        }

        seekBar.max = spec.positions - 1
        seekBar.contentDescription = title
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) display(spec.valueAt(progress), fromField = false)
            }

            override fun onStartTrackingTouch(bar: SeekBar) {}

            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
        // A step from a typed value goes to the next slider position past it.
        decrease.setOnClickListener {
            val position = spec.positionOf(current)
            val target = if (spec.valueAt(position) < current) position else position - 1
            display(spec.valueAt(target.coerceAtLeast(0)), fromField = false)
        }
        increase.setOnClickListener {
            val position = spec.positionOf(current)
            val target = if (spec.valueAt(position) > current) position else position + 1
            display(spec.valueAt(target.coerceAtMost(spec.positions - 1)), fromField = false)
        }

        bounds.text = context.getString(R.string.range_bounds, describe(spec.min), describe(spec.max))

        for (mark in spec.marks) {
            val button = Button(context, null, android.R.attr.borderlessButtonStyle)
            button.text = context.getString(R.string.range_mark, markLabel(context, mark.label),
                describe(mark.value))
            button.isAllCaps = false
            button.setOnClickListener { display(mark.value, fromField = false) }
            marks.addView(button)
        }
        view.findViewById<View>(R.id.marks_scroll).visibility =
            if (spec.marks.isEmpty()) View.GONE else View.VISIBLE

        exact.keyListener = DigitsKeyListener.getInstance(locale, true, true)
        exact.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

            override fun afterTextChanged(s: Editable) {
                if (updatingField) return
                val parsed = spec.parse(s.toString(), locale)
                if (parsed == null) {
                    exact.error = context.getString(R.string.range_exact_error,
                        describe(spec.min), describe(spec.max))
                    okButton?.isEnabled = false
                } else {
                    exact.error = null
                    display(parsed, fromField = true)
                }
            }
        })

        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setView(view)
            .setPositiveButton(android.R.string.ok) { _, _ -> onPick(current) }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        exact.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE && okButton?.isEnabled == true) {
                onPick(current)
                dialog.dismiss()
                true
            } else {
                false
            }
        }
        dialog.setOnShowListener {
            okButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
        }
        display(initial, fromField = false)
        dialog.show()
    }

    private fun markLabel(context: Context, label: RangeSpec.MarkLabel): String =
        context.getString(when (label) {
            RangeSpec.MarkLabel.DEFAULT -> R.string.range_mark_default
            RangeSpec.MarkLabel.OFF -> R.string.range_mark_off
            RangeSpec.MarkLabel.CENTER -> R.string.range_mark_center
            RangeSpec.MarkLabel.IMMEDIATE -> R.string.range_mark_immediate
            RangeSpec.MarkLabel.HOLD_OFF -> R.string.range_mark_hold_off
            RangeSpec.MarkLabel.DATASHEET -> R.string.range_mark_datasheet
        })
}
