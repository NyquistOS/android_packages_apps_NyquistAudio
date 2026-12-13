/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.presets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyquistos.audio.R
import com.nyquistos.audio.data.file.PresetFileFormat
import com.nyquistos.audio.domain.PresetNames
import com.nyquistos.audio.domain.model.DacPreset
import com.nyquistos.audio.domain.model.DacState
import com.nyquistos.audio.ui.components.ActionsDialog
import com.nyquistos.audio.ui.components.ConfirmDialog
import com.nyquistos.audio.ui.components.Footer
import com.nyquistos.audio.ui.components.MessageDialog
import com.nyquistos.audio.ui.components.Preference
import com.nyquistos.audio.ui.components.PreferenceCategory
import com.nyquistos.audio.ui.components.PresetNameDialog
import com.nyquistos.audio.ui.components.SettingsScaffold
import com.nyquistos.audio.ui.text.UserMessageEffect
import com.nyquistos.audio.ui.text.fileErrorMessage
import com.nyquistos.audio.ui.text.presetDescription
import com.nyquistos.audio.ui.text.presetName

/**
 * The presets: the built-in ones, then the user's. Tapping one applies it;
 * its gear holds what can be done with it (rename, export, delete). The
 * settings in effect can be saved as a new preset, and preset files
 * imported.
 */
@Composable
fun PresetsScreen(onBack: () -> Unit, viewModel: PresetsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    UserMessageEffect(state.message, snackbar, viewModel::onMessageShown)

    val ready = state.presets
    val taken = ready?.userPresetNames.orEmpty()
    fun freeName(base: String) = PresetNames.free(base, taken) { stem, n ->
        resources.getString(R.string.preset_name_copy, stem, n)
    }
    fun find(id: String?) = ready?.presets?.firstOrNull { it.id == id }

    // Ids of the presets dialogs are open for, kept across a configuration change.
    var actionsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var exporting by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by rememberSaveable { mutableStateOf(false) }

    val importPreset = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let { uri -> viewModel.import(uri.toString()) }
    }
    val exportPreset = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(PresetFileFormat.MIME_TYPE),
    ) { uri ->
        val preset = find(exporting)
        exporting = null
        if (uri != null && preset != null) {
            viewModel.export(preset, resources.presetName(preset), uri.toString())
        }
    }

    SettingsScaffold(
        title = stringResource(R.string.presets_title),
        onBack = onBack,
        snackbarHostState = snackbar,
    ) {
        val presets = ready?.presets.orEmpty()
        PreferenceCategory(stringResource(R.string.presets_built_in))
        for (preset in presets.filter { it.isBuiltIn }) {
            PresetRow(preset, ready, viewModel::applyPreset) { actionsFor = it.id }
        }
        PreferenceCategory(stringResource(R.string.presets_user))
        val userPresets = presets.filterNot { it.isBuiltIn }
        if (userPresets.isEmpty()) {
            Preference(title = stringResource(R.string.presets_user_none))
        }
        for (preset in userPresets) {
            PresetRow(preset, ready, viewModel::applyPreset) { actionsFor = it.id }
        }

        HorizontalDivider()
        Preference(
            title = stringResource(R.string.presets_save),
            summary = if (ready != null && ready.activePresetId == null) {
                stringResource(R.string.presets_save_unsaved)
            } else {
                null
            },
            icon = painterResource(R.drawable.ic_add),
            enabled = ready?.canCreatePreset == true,
            onClick = { saving = true },
        )
        Preference(
            title = stringResource(R.string.presets_import),
            summary = stringResource(R.string.presets_import_summary),
            icon = painterResource(R.drawable.ic_import),
            enabled = ready != null,
            onClick = {
                importPreset.launch(arrayOf(PresetFileFormat.MIME_TYPE, "text/*",
                    "application/octet-stream"))
            },
        )
        Footer(stringResource(R.string.presets_footer))
    }

    find(actionsFor)?.let { preset ->
        val name = resources.presetName(preset)
        ActionsDialog(
            title = name,
            message = resources.presetDescription(preset),
            actions = buildList {
                if (!preset.isBuiltIn) {
                    add(stringResource(R.string.preset_rename) to { renaming = preset.id })
                }
                add(stringResource(R.string.preset_export) to {
                    exporting = preset.id
                    exportPreset.launch(name + PresetFileFormat.EXTENSION)
                })
                if (!preset.isBuiltIn) {
                    add(stringResource(R.string.preset_delete) to { deleting = preset.id })
                }
            },
            onDismiss = { actionsFor = null },
        )
    }

    find(renaming)?.let { preset ->
        PresetNameDialog(
            title = stringResource(R.string.preset_rename),
            initial = preset.name,
            taken = taken - preset.name,
            onConfirm = {
                renaming = null
                viewModel.rename(preset, it)
            },
            onDismiss = { renaming = null },
        )
    }

    find(deleting)?.let { preset ->
        ConfirmDialog(
            title = stringResource(R.string.preset_delete_title, preset.name),
            message = stringResource(R.string.preset_delete_message),
            confirm = stringResource(R.string.preset_delete),
            onConfirm = { viewModel.delete(preset) },
            onDismiss = { deleting = null },
        )
    }

    if (saving && ready != null) {
        PresetNameDialog(
            title = stringResource(R.string.presets_save),
            initial = freeName(stringResource(R.string.preset_new_name)),
            taken = taken,
            onConfirm = {
                saving = false
                viewModel.saveCurrent(it)
            },
            onDismiss = { saving = false },
        )
    }

    // Asks for the name, with the file's (made unique) to start from.
    state.pendingImport?.let { contents ->
        PresetNameDialog(
            title = stringResource(R.string.presets_import),
            initial = freeName(contents.name),
            taken = taken,
            onConfirm = viewModel::completeImport,
            onDismiss = viewModel::cancelImport,
        )
    }

    state.fileError?.let { error ->
        MessageDialog(
            title = stringResource(R.string.file_error_title),
            message = resources.fileErrorMessage(error) {
                resources.getString(R.string.presets_import_error, it.message)
            },
            onDismiss = viewModel::onFileErrorShown,
        )
    }
}

@Composable
private fun PresetRow(
    preset: DacPreset,
    state: DacState.Ready?,
    onApply: (DacPreset) -> Unit,
    onActions: (DacPreset) -> Unit,
) {
    val resources = LocalResources.current
    val name = resources.presetName(preset)
    val active = preset.id == state?.activePresetId
    Preference(
        title = name,
        summary = resources.presetDescription(preset),
        onClick = { onApply(preset) },
        modifier = Modifier.semantics {
            role = Role.RadioButton
            selected = active
        },
        leading = { RadioButton(selected = active, onClick = null) },
        trailing = {
            IconButton(onClick = { onActions(preset) }) {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.preset_actions, name),
                )
            }
        },
    )
}
