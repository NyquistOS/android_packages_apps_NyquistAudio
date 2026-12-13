/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.repository

import com.nyquistos.audio.domain.model.CustomFilter
import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.PresetFileContents

/*
 * Files the user picks, named by their content URI. Failures throw
 * FileException.
 */

interface PresetFileRepository {
    suspend fun read(uri: String): PresetFileContents

    suspend fun write(uri: String, name: String, settings: DacConfig)
}

interface FilterFileRepository {
    suspend fun read(uri: String): CustomFilter

    suspend fun write(uri: String, filter: CustomFilter)
}
