/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.model

/** Why a call of IDac or IMic failed; the screens say it in the user's language. */
class AudioServiceException(val kind: Kind, message: String?, cause: Throwable? = null) :
    Exception(message, cause) {

    enum class Kind {
        /** No such service on this device, or the audio HAL is restarting. */
        UNAVAILABLE,
        /** The driver refused a setting or cannot be reached. */
        DRIVER,
        /** Applied, but not stored: lost at the next restart. */
        STORAGE,
        NO_SUCH_PRESET,
        BUILT_IN_PRESET,
        NAME_TAKEN,
        TOO_MANY_PRESETS,
        /** A value the service does not take; the app checks first, so this is a bug. */
        INVALID,
    }
}

/** Why a file the user picked cannot be read or written. */
class FileException(
    val kind: Kind,
    message: String? = null,
    /** For [Kind.INVALID]: the line at fault, from 1; 0 when no line is. */
    val line: Int = 0,
    cause: Throwable? = null,
) : Exception(message, cause) {

    enum class Kind {
        UNREADABLE,
        UNWRITABLE,
        /** Bigger than any file of its kind. */
        TOO_LARGE,
        /** Not UTF-8 text. */
        NOT_TEXT,
        /** Text, but not of the expected format; the message says why. */
        INVALID,
    }
}
