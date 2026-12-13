/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.repository

import com.nyquistos.audio.domain.model.DsdOption
import com.nyquistos.audio.domain.model.PlaybackSettings

/** The playback options, which other tools (adb) may also change. */
interface PlaybackRepository {
    fun settings(): PlaybackSettings

    /** Returns whether the option was set. */
    fun setImplicitBitPerfect(enabled: Boolean): Boolean

    /** Sets [option] to one of its values; returns whether it was set. */
    fun setDsdOption(option: DsdOption, value: String): Boolean
}
