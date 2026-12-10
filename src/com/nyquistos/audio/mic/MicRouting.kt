/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.mic

import android.content.Context
import android.media.AudioDeviceAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder
import android.util.Log
import com.nyquistos.audio.core.MicPreference

/**
 * Applies the user's microphone preference to the framework, which routes
 * recordings: BUILT_IN makes the built-in microphone the preferred device
 * of every capture preset an app records with, so that a plugged headset
 * does not take over; AUTOMATIC clears those preferences and the policy
 * manager picks the headset's microphone while there is one.
 *
 * AudioService keeps the preferences until the next boot only: the boot
 * receiver applies the stored preference again.
 */
object MicRouting {
    private const val TAG = "NyquistAudio"

    private val PRESETS = intArrayOf(
        MediaRecorder.AudioSource.MIC,
        MediaRecorder.AudioSource.CAMCORDER,
        MediaRecorder.AudioSource.VOICE_RECOGNITION,
        MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        MediaRecorder.AudioSource.UNPROCESSED,
        MediaRecorder.AudioSource.VOICE_PERFORMANCE,
        MediaRecorder.AudioSource.HOTWORD,
    )

    /** Returns whether the framework took the preference for every preset. */
    fun apply(context: Context, preference: MicPreference): Boolean {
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
}
