/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui.text

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalResources
import com.nyquistos.audio.R
import com.nyquistos.audio.domain.model.AudioServiceException

/** Something a screen tells the user once, in a snackbar. */
sealed interface UserMessage {
    data class DacError(val error: AudioServiceException) : UserMessage

    data class MicError(val error: AudioServiceException) : UserMessage

    /** IMic stored the choice of microphone, but the framework refused it. */
    data object MicRoutingRefused : UserMessage

    /** A playback option could not be set. */
    data object PropertyNotSet : UserMessage

    data object Exported : UserMessage
}

fun Resources.text(message: UserMessage): String = when (message) {
    is UserMessage.DacError -> errorMessage(message.error)
    is UserMessage.MicError -> micErrorMessage(message.error)
    UserMessage.MicRoutingRefused -> getString(R.string.error_mic_routing)
    UserMessage.PropertyNotSet -> getString(R.string.error_property)
    UserMessage.Exported -> getString(R.string.exported)
}

/** Shows [message] in [host], then tells the view model it was shown. */
@Composable
fun UserMessageEffect(message: UserMessage?, host: SnackbarHostState, onShown: () -> Unit) {
    val resources = LocalResources.current
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        try {
            host.showSnackbar(resources.text(message))
        } finally {
            // Also when the screen goes away while it shows: once is enough.
            onShown()
        }
    }
}
