/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.content.Context
import android.net.Uri
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Text files the user picks through the storage access framework. */
object Files {
    class TooLargeException : IOException("the file is too large")

    class NotTextException : IOException("the file is not UTF-8 text")

    /** Reads a UTF-8 text file of at most [maxSize] bytes. */
    suspend fun readText(context: Context, uri: Uri, maxSize: Int): String =
        withContext(Dispatchers.IO) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(maxSize + 1)
                var length = 0
                while (length < buffer.size) {
                    val n = input.read(buffer, length, buffer.size - length)
                    if (n < 0) break
                    length += n
                }
                if (length > maxSize) throw TooLargeException()
                buffer.copyOf(length)
            } ?: throw IOException("cannot open $uri")
            try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString()
                    .removePrefix("﻿")
            } catch (e: CharacterCodingException) {
                throw NotTextException()
            }
        }

    suspend fun writeText(context: Context, uri: Uri, text: String) =
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri, "wt")?.use {
                it.write(text.toByteArray(Charsets.UTF_8))
            } ?: throw IOException("cannot open $uri")
        }
}
