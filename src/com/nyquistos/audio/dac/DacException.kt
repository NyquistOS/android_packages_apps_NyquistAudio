/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.dac

import android.os.RemoteException
import android.os.ServiceSpecificException
import vendor.nyquist.hardware.audio.dac.IDac

/** Why a call of IDac failed; the screens say it in the user's language. */
class DacException(val kind: Kind, message: String?, cause: Throwable? = null) :
    Exception(message, cause) {

    enum class Kind {
        /** No IDac on this device, or the audio HAL is restarting. */
        UNAVAILABLE,
        /** The driver refused a setting or cannot be reached. */
        DRIVER,
        /** Applied, but not stored: lost at the next restart. */
        STORAGE,
        NO_SUCH_PRESET,
        BUILT_IN_PRESET,
        NAME_TAKEN,
        TOO_MANY_PRESETS,
        /** A value IDac does not take; the app checks first, so this is a bug. */
        INVALID,
    }

    companion object {
        fun from(e: Throwable): DacException = when (e) {
            is DacException -> e
            is ServiceSpecificException -> DacException(
                when (e.errorCode) {
                    IDac.ERROR_DRIVER -> Kind.DRIVER
                    IDac.ERROR_STORAGE -> Kind.STORAGE
                    IDac.ERROR_NO_SUCH_PRESET -> Kind.NO_SUCH_PRESET
                    IDac.ERROR_BUILT_IN_PRESET -> Kind.BUILT_IN_PRESET
                    IDac.ERROR_NAME_TAKEN -> Kind.NAME_TAKEN
                    IDac.ERROR_TOO_MANY_PRESETS -> Kind.TOO_MANY_PRESETS
                    else -> Kind.DRIVER
                },
                e.message, e)
            is IllegalArgumentException -> DacException(Kind.INVALID, e.message, e)
            is RemoteException -> DacException(Kind.UNAVAILABLE, e.message, e)
            else -> DacException(Kind.DRIVER, e.message, e)
        }
    }
}
