/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.nyquistos.audio.ui.dac.DacScreen
import com.nyquistos.audio.ui.main.MainScreen
import com.nyquistos.audio.ui.mic.MicScreen
import com.nyquistos.audio.ui.playback.PlaybackScreen
import com.nyquistos.audio.ui.presets.PresetsScreen
import kotlinx.serialization.Serializable

/** The app's screens. */
@Serializable
sealed interface Destination : NavKey {
    @Serializable
    data object Main : Destination

    @Serializable
    data object Dac : Destination

    @Serializable
    data object Presets : Destination

    @Serializable
    data object Playback : Destination

    @Serializable
    data object Mic : Destination
}

/**
 * The app's screens and the way between them. The first screen's back
 * arrow leaves the app, as the Settings pages it opens from do.
 */
@Composable
fun NyquistAudioNavigation(onExit: () -> Unit) {
    val backStack = rememberNavBackStack(Destination.Main)
    val navigate: (Destination) -> Unit = { backStack.add(it) }
    val back: () -> Unit = {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) else onExit()
    }
    NavDisplay(
        backStack = backStack,
        onBack = back,
        entryProvider = entryProvider {
            entry<Destination.Main> { MainScreen(onNavigate = navigate, onBack = back) }
            entry<Destination.Dac> { DacScreen(onBack = back) }
            entry<Destination.Presets> { PresetsScreen(onBack = back) }
            entry<Destination.Playback> { PlaybackScreen(onBack = back) }
            entry<Destination.Mic> { MicScreen(onBack = back) }
        },
    )
}
