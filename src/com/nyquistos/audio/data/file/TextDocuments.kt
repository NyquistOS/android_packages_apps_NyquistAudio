/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.data.file

import android.content.Context
import android.net.Uri
import com.nyquistos.audio.domain.model.FileException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** UTF-8 text files the user picks through the storage access framework. */
internal class TextDocuments @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** Reads a text file of at most [maxSize] bytes. */
    suspend fun read(uri: String, maxSize: Int): String = withContext(Dispatchers.IO) {
        val bytes = try {
            context.contentResolver.openInputStream(Uri.parse(uri))?.use { input ->
                // One byte more than allowed tells a file that is too large.
                val buffer = ByteArray(maxSize + 1)
                var length = 0
                while (length < buffer.size) {
                    val n = input.read(buffer, length, buffer.size - length)
                    if (n < 0) break
                    length += n
                }
                if (length > maxSize) throw FileException(FileException.Kind.TOO_LARGE)
                buffer.copyOf(length)
            } ?: throw FileException(FileException.Kind.UNREADABLE, "cannot open $uri")
        } catch (e: IOException) {
            throw FileException(FileException.Kind.UNREADABLE, e.message, cause = e)
        } catch (e: SecurityException) {
            throw FileException(FileException.Kind.UNREADABLE, e.message, cause = e)
        }
        try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
                .removePrefix(BYTE_ORDER_MARK)
        } catch (e: CharacterCodingException) {
            throw FileException(FileException.Kind.NOT_TEXT, cause = e)
        }
    }

    suspend fun write(uri: String, text: String) = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(Uri.parse(uri), "wt")?.use {
                it.write(text.toByteArray(Charsets.UTF_8))
            } ?: throw FileException(FileException.Kind.UNWRITABLE, "cannot open $uri")
        } catch (e: IOException) {
            throw FileException(FileException.Kind.UNWRITABLE, e.message, cause = e)
        } catch (e: SecurityException) {
            throw FileException(FileException.Kind.UNWRITABLE, e.message, cause = e)
        }
    }

    private companion object {
        const val BYTE_ORDER_MARK = "\uFEFF"
    }
}
