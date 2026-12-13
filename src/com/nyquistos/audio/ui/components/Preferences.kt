/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nyquistos.audio.ui.range.RangeSpec

/*
 * The rows of a settings screen. Each shows what the app last read back
 * from the service and asks for a change through a callback: the row
 * follows once the change is read back.
 */

private const val DISABLED_ALPHA = 0.38f

@Composable
fun PreferenceCategory(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@Composable
fun Preference(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: Painter? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    leading: @Composable (() -> Unit)? = icon?.let { { Icon(it, contentDescription = null) } },
    trailing: @Composable (() -> Unit)? = null,
) {
    val clickable = if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick)
        else Modifier
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        leadingContent = leading,
        trailingContent = trailing,
        modifier = modifier
            .then(clickable)
            .alpha(if (enabled) 1f else DISABLED_ALPHA),
    )
}

@Composable
fun SwitchPreference(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
    enabled: Boolean = true,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        modifier = Modifier
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .alpha(if (enabled) 1f else DISABLED_ALPHA),
    )
}

/** One of [entries] (value to label, in order); a tap opens the choice. */
@Composable
fun <T> ListPreference(
    title: String,
    entries: Map<T, String>,
    selected: T?,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
    summary: String? = selected?.let(entries::get),
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Preference(title = title, summary = summary, enabled = enabled, onClick = { choosing = true })
    if (choosing) {
        ChoiceDialog(
            title = title,
            entries = entries,
            selected = selected,
            onSelect = {
                choosing = false
                if (it != selected) onSelect(it)
            },
            onDismiss = { choosing = false },
        )
    }
}

/**
 * A value of a [RangeSpec]: the row shows it as [describe] puts it, a tap
 * opens a picker to move it along the range or type it exactly.
 */
@Composable
fun RangePreference(
    title: String,
    spec: RangeSpec,
    value: Int,
    describe: (Int) -> String,
    onPick: (Int) -> Unit,
    explanation: String? = null,
    enabled: Boolean = true,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Preference(
        title = title,
        summary = describe(value),
        enabled = enabled,
        onClick = { picking = true },
    )
    if (picking) {
        RangePickerDialog(
            title = title,
            spec = spec,
            initial = value,
            describe = describe,
            explanation = explanation,
            onPick = {
                picking = false
                if (it != value) onPick(it)
            },
            onDismiss = { picking = false },
        )
    }
}

/** Explains the screen or the category above it. */
@Composable
fun Footer(text: String) {
    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(end = 16.dp)
                .size(20.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
