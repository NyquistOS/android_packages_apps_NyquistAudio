/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.mic

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.nyquistos.audio.micRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Applies the stored microphone preference (IMic) to the framework at
 * boot, before the user unlocks: AudioService does not keep the preferred
 * capture devices across reboots.
 */
class MicBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Sent at every boot, with or without a lock screen.
        if (intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        val result = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val state = withTimeoutOrNull(WAIT_MS) {
                    app.micRepository.state.filter {
                        it !is MicRepository.State.Connecting
                    }.first()
                }
                val preference = (state as? MicRepository.State.Ready)?.settings?.preference
                if (preference == null) {
                    Log.w(TAG, "no microphone settings ($state); the framework's routing stays")
                } else {
                    MicRouting.apply(app, preference)
                }
            } finally {
                result.finish()
            }
        }
    }

    private companion object {
        const val TAG = "NyquistAudio"
        // Within the time a receiver may run after goAsync().
        const val WAIT_MS = 8000L
    }
}
