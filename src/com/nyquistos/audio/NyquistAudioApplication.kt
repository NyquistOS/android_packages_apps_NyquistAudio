/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio

import android.app.Application
import android.content.Context
import com.nyquistos.audio.dac.DacRepository
import com.nyquistos.audio.mic.MicRepository

class NyquistAudioApplication : Application() {
    /** The one connection of the process to IDac, shared by the screens and the tile. */
    val dac: DacRepository by lazy { DacRepository() }

    /** The one connection of the process to IMic. */
    val mic: MicRepository by lazy { MicRepository() }
}

val Context.dacRepository: DacRepository
    get() = (applicationContext as NyquistAudioApplication).dac

val Context.micRepository: MicRepository
    get() = (applicationContext as NyquistAudioApplication).mic
