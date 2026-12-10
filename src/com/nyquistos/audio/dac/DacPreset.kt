/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.dac

import com.nyquistos.audio.core.DacConfig

/** A preset of IDac. Built-in ones are named by the app, in the user's language. */
data class DacPreset(
    val id: String,
    val name: String,
    val builtIn: Boolean,
    val settings: DacConfig,
)
