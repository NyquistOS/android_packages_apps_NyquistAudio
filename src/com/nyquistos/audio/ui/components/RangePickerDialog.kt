/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nyquistos.audio.R
import com.nyquistos.audio.ui.range.RangeSpec
import com.nyquistos.audio.ui.text.markLabel
import kotlin.math.roundToInt

/**
 * Picks a value of a [RangeSpec]: a slider over the range with buttons to
 * step it, the marked values (default, off, ...) one tap away, and a field
 * for the exact value, which may lie between the slider's positions.
 */
@Composable
fun RangePickerDialog(
    title: String,
    spec: RangeSpec,
    initial: Int,
    describe: (Int) -> String,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    explanation: String? = null,
) {
    val locale = LocalConfiguration.current.locales[0]
    val resources = LocalResources.current
    var value by rememberSaveable { mutableIntStateOf(initial) }
    var text by rememberSaveable { mutableStateOf(spec.format(initial, locale)) }
    var valid by rememberSaveable { mutableStateOf(true) }

    fun show(v: Int) {
        value = v
        text = spec.format(v, locale)
        valid = true
    }

    // A step from a typed value goes to the next slider position past it.
    fun step(up: Boolean) {
        val position = spec.positionOf(value)
        val target = when {
            up && spec.valueAt(position) > value -> position
            up -> position + 1
            spec.valueAt(position) < value -> position
            else -> position - 1
        }
        show(spec.valueAt(target.coerceIn(0, spec.positions - 1)))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(describe(value), style = MaterialTheme.typography.titleMedium)
                explanation?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { step(up = false) }, enabled = value > spec.min) {
                        Icon(
                            painterResource(R.drawable.ic_remove),
                            contentDescription = stringResource(R.string.range_decrease),
                        )
                    }
                    // Continuous, so that a range of thousands of positions
                    // draws no ticks; a position is the value's.
                    Slider(
                        value = spec.positionOf(value).toFloat(),
                        onValueChange = { show(spec.valueAt(it.roundToInt())) },
                        valueRange = 0f..(spec.positions - 1).toFloat(),
                        modifier = Modifier
                            .weight(1f)
                            .semantics {
                                contentDescription = title
                                stateDescription = describe(value)
                            },
                    )
                    IconButton(onClick = { step(up = true) }, enabled = value < spec.max) {
                        Icon(
                            painterResource(R.drawable.ic_add),
                            contentDescription = stringResource(R.string.range_increase),
                        )
                    }
                }
                Text(
                    stringResource(R.string.range_bounds, describe(spec.min), describe(spec.max)),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (spec.marks.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        for (mark in spec.marks) {
                            TextButton(onClick = { show(mark.value) }) {
                                Text(stringResource(R.string.range_mark,
                                    resources.markLabel(mark.label), describe(mark.value)))
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        val parsed = spec.parse(it, locale)
                        valid = parsed != null
                        if (parsed != null) value = parsed
                    },
                    label = { Text(stringResource(R.string.range_exact_hint)) },
                    isError = !valid,
                    supportingText = if (valid) null else {
                        {
                            Text(stringResource(R.string.range_exact_error,
                                describe(spec.min), describe(spec.max)))
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (valid) onPick(value) }),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(value) }, enabled = valid) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
