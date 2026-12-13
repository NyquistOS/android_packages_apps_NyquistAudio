/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.data.file

import com.nyquistos.audio.domain.model.CustomFilter
import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.FileException
import com.nyquistos.audio.domain.model.PresetFileContents
import com.nyquistos.audio.domain.repository.FilterFileRepository
import com.nyquistos.audio.domain.repository.PresetFileRepository
import javax.inject.Inject

internal class DocumentPresetFileRepository @Inject constructor(
    private val documents: TextDocuments,
) : PresetFileRepository {
    override suspend fun read(uri: String): PresetFileContents {
        val text = documents.read(uri, PresetFileFormat.MAX_SIZE)
        return try {
            PresetFileFormat.read(text)
        } catch (e: PresetFileFormat.FormatException) {
            throw FileException(FileException.Kind.INVALID, e.message, cause = e)
        }
    }

    override suspend fun write(uri: String, name: String, settings: DacConfig) =
        documents.write(uri, PresetFileFormat.write(name, settings))
}

internal class DocumentFilterFileRepository @Inject constructor(
    private val documents: TextDocuments,
) : FilterFileRepository {
    override suspend fun read(uri: String): CustomFilter {
        val text = documents.read(uri, CoefficientFileFormat.MAX_SIZE)
        return try {
            CoefficientFileFormat.read(text)
        } catch (e: CoefficientFileFormat.FormatException) {
            throw FileException(FileException.Kind.INVALID, e.message, e.line, e)
        }
    }

    override suspend fun write(uri: String, filter: CustomFilter) =
        documents.write(uri, CoefficientFileFormat.write(filter))
}
