/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.data.system

import android.content.Context
import android.media.AudioDeviceAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder
import android.util.Log
import com.nyquistos.audio.domain.model.MicPreference
import com.nyquistos.audio.domain.repository.MicRouting
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The preferred capture device of AudioService's capture presets. */
internal class AudioManagerMicRouting @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : MicRouting {
    override fun apply(preference: MicPreference): Boolean {
        val audio = context.getSystemService(AudioManager::class.java) ?: return false
        val builtIn = AudioDeviceAttributes(
            AudioDeviceAttributes.ROLE_INPUT, AudioDeviceInfo.TYPE_BUILTIN_MIC, "")
        var ok = true
        for (preset in PRESETS) {
            val done = try {
                when (preference) {
                    MicPreference.BUILT_IN ->
                        audio.setPreferredDeviceForCapturePreset(preset, builtIn)
                    MicPreference.AUTOMATIC ->
                        audio.getPreferredDevicesForCapturePreset(preset).isEmpty() ||
                            audio.clearPreferredDevicesForCapturePreset(preset)
                }
            } catch (e: RuntimeException) {
                Log.e(TAG, "cannot set the preferred microphone of capture preset $preset", e)
                false
            }
            if (!done) {
                Log.e(TAG, "the framework refused $preference for capture preset $preset")
                ok = false
            }
        }
        return ok
    }

    private companion object {
        const val TAG = "NyquistAudio"

        val PRESETS = intArrayOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.CAMCORDER,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.UNPROCESSED,
            MediaRecorder.AudioSource.VOICE_PERFORMANCE,
            MediaRecorder.AudioSource.HOTWORD,
        )
    }
}
