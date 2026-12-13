/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.nyquistos.audio.ui.navigation.NyquistAudioNavigation
import com.nyquistos.audio.ui.theme.NyquistAudioTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * The app's one activity: in Settings > Sound, and the Quick Settings
 * tile's long press. Its screens are composables.
 */
@AndroidEntryPoint(ComponentActivity::class)
class MainActivity : Hilt_MainActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            NyquistAudioTheme {
                NyquistAudioNavigation(onExit = ::finish)
            }
        }
    }
}
