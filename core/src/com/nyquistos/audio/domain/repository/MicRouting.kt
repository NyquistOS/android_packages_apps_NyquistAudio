/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.repository

import com.nyquistos.audio.domain.model.MicPreference

/**
 * The framework's choice of microphone for recordings: BUILT_IN makes the
 * built-in microphone the preferred one of every capture preset, so that a
 * plugged headset does not take over; AUTOMATIC leaves the choice to the
 * audio policy. The framework forgets it at every boot.
 */
interface MicRouting {
    /** Returns whether the framework took [preference] for every capture preset. */
    fun apply(preference: MicPreference): Boolean
}
