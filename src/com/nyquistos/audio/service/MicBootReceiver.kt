/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.nyquistos.audio.di.ApplicationScope
import com.nyquistos.audio.domain.usecase.RestoreMicRoutingUseCase
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Gives the framework the stored choice of microphone (IMic) at boot,
 * before the user unlocks: AudioService does not keep the preferred
 * capture devices across reboots.
 */
@AndroidEntryPoint(BroadcastReceiver::class)
class MicBootReceiver : Hilt_MicBootReceiver() {
    @Inject
    lateinit var restoreMicRouting: RestoreMicRoutingUseCase

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        // Injects the fields.
        super.onReceive(context, intent)
        // Sent at every boot, with or without a lock screen.
        if (intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        val result = goAsync()
        scope.launch {
            try {
                if (!restoreMicRouting(WAIT_MS)) {
                    Log.w(TAG, "the stored microphone choice was not restored")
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
