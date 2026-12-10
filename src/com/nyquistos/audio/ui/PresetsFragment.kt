/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import com.android.settingslib.widget.FooterPreference
import com.android.settingslib.widget.SelectorWithWidgetPreference
import com.nyquistos.audio.R
import com.nyquistos.audio.core.PresetFile
import com.nyquistos.audio.dac.DacPreset
import com.nyquistos.audio.dac.DacRepository
import java.io.IOException
import kotlinx.coroutines.launch
import vendor.nyquist.hardware.audio.dac.IDac

/**
 * The presets: the built-in ones, then the user's. Tapping one applies it;
 * its gear holds what can be done with it (rename, export, delete). The
 * current settings can be saved as a new preset, and preset files
 * imported.
 */
class PresetsFragment : PreferenceFragmentCompat() {
    private lateinit var builtIn: PreferenceCategory
    private lateinit var user: PreferenceCategory
    private lateinit var save: Preference
    private lateinit var import: Preference
    private var state: DacRepository.State.Ready? = null
    /** The preset being exported while the file picker is up. */
    private var exporting: DacPreset? = null

    private val importPreset =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(::onImport)
        }
    private val exportPreset =
        registerForActivityResult(ActivityResultContracts.CreateDocument(PresetFile.MIME_TYPE)) {
            uri -> uri?.let(::onExport)
        }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = preferenceManager.context
        val screen = preferenceManager.createPreferenceScreen(context)
        preferenceScreen = screen
        builtIn = PreferenceCategory(context).apply { setTitle(R.string.presets_built_in) }
        screen.addPreference(builtIn)
        user = PreferenceCategory(context).apply { setTitle(R.string.presets_user) }
        screen.addPreference(user)
        val actions = PreferenceCategory(context)
        screen.addPreference(actions)
        save = Preference(context).apply {
            setTitle(R.string.presets_save)
            setIcon(R.drawable.ic_add)
            setOnPreferenceClickListener {
                saveCurrent()
                true
            }
        }
        import = Preference(context).apply {
            setTitle(R.string.presets_import)
            setSummary(R.string.presets_import_summary)
            setIcon(R.drawable.ic_import)
            setOnPreferenceClickListener {
                importPreset.launch(arrayOf(PresetFile.MIME_TYPE, "text/*",
                    "application/octet-stream"))
                true
            }
        }
        actions.addPreference(save)
        actions.addPreference(import)
        screen.addPreference(FooterPreference(context).apply {
            setTitle(R.string.presets_footer)
            isSelectable = false
        })
        screen.isEnabled = false
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        collectDacState(::bind)
    }

    private fun bind(state: DacRepository.State) {
        val ready = state as? DacRepository.State.Ready
        this.state = ready
        preferenceScreen.isEnabled = ready != null
        if (ready == null) return
        val context = requireContext()
        builtIn.removeAll()
        user.removeAll()
        for (preset in ready.presets) {
            val name = presetName(context, preset)
            val pref = SelectorWithWidgetPreference(preferenceManager.context).apply {
                title = name
                summary = presetDescription(context, preset)
                isPersistent = false
                isChecked = preset.id == ready.activePresetId
                setOnClickListener { dacCall { applyPreset(preset.id) } }
                setExtraWidgetOnClickListener { presetActions(preset) }
                setExtraWidgetContentDescription(getString(R.string.preset_actions, name))
            }
            (if (preset.builtIn) builtIn else user).addPreference(pref)
        }
        if (user.preferenceCount == 0) {
            user.addPreference(Preference(preferenceManager.context).apply {
                setSummary(R.string.presets_user_none)
                isSelectable = false
            })
        }
        save.summary = if (ready.activePresetId == null) getString(R.string.presets_save_unsaved)
            else null
        save.isEnabled = ready.presets.count { !it.builtIn } < IDac.MAX_USER_PRESETS
    }

    private fun userNames(): Set<String> =
        state?.presets?.filter { !it.builtIn }?.map { it.name }?.toSet() ?: emptySet()

    private fun saveCurrent() {
        val ready = state ?: return
        val context = requireContext()
        askPresetName(context, getString(R.string.presets_save),
            freeName(context, getString(R.string.preset_new_name), userNames()), userNames()) {
                name -> dacCall { createPreset(name, ready.settings) }
        }
    }

    private fun presetActions(preset: DacPreset) {
        val context = requireContext()
        val name = presetName(context, preset)
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        if (!preset.builtIn) {
            actions += getString(R.string.preset_rename) to {
                askPresetName(context, getString(R.string.preset_rename), preset.name,
                    userNames() - preset.name) { newName ->
                    dacCall { renamePreset(preset.id, newName) }
                }
            }
        }
        actions += getString(R.string.preset_export) to {
            exporting = preset
            exportPreset.launch(name + PresetFile.EXTENSION)
        }
        if (!preset.builtIn) {
            actions += getString(R.string.preset_delete) to { confirmDelete(preset) }
        }
        AlertDialog.Builder(context)
            .setTitle(name)
            .apply { presetDescription(context, preset)?.let { setMessage(it) } }
            .setItems(actions.map { it.first }.toTypedArray()) { _, which -> actions[which].second() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun confirmDelete(preset: DacPreset) {
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.preset_delete_title, preset.name))
            .setMessage(R.string.preset_delete_message)
            .setPositiveButton(R.string.preset_delete) { _, _ ->
                dacCall { deletePreset(preset.id) }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun onExport(uri: Uri) {
        val preset = exporting ?: return
        exporting = null
        val context = requireContext()
        lifecycleScope.launch {
            try {
                Files.writeText(context, uri,
                    PresetFile.write(presetName(context, preset), preset.settings))
                Toast.makeText(context, R.string.exported, Toast.LENGTH_SHORT).show()
            } catch (e: IOException) {
                error(getString(R.string.file_write_error))
            }
        }
    }

    private fun onImport(uri: Uri) {
        val context = requireContext()
        lifecycleScope.launch {
            val contents = try {
                PresetFile.read(Files.readText(context, uri, PresetFile.MAX_SIZE))
            } catch (e: PresetFile.FormatException) {
                error(getString(R.string.presets_import_error, e.message))
                return@launch
            } catch (e: IOException) {
                error(getString(when (e) {
                    is Files.TooLargeException -> R.string.file_too_large
                    is Files.NotTextException -> R.string.file_not_text
                    else -> R.string.file_read_error
                }))
                return@launch
            }
            if (userNames().size >= IDac.MAX_USER_PRESETS) {
                error(getString(R.string.error_too_many_presets))
                return@launch
            }
            // Asks for the name, with the file's (made unique) to start from.
            askPresetName(context, getString(R.string.presets_import),
                freeName(context, contents.name, userNames()), userNames()) { name ->
                dacCall { createPreset(name, contents.settings) }
            }
        }
    }

    private fun error(message: String) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.file_error_title)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }
}
