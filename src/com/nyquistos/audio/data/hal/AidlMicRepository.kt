/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.data.hal

import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import com.nyquistos.audio.di.ApplicationScope
import com.nyquistos.audio.domain.model.AudioServiceException
import com.nyquistos.audio.domain.model.MicConfig
import com.nyquistos.audio.domain.model.MicState
import com.nyquistos.audio.domain.model.MicStatus
import com.nyquistos.audio.domain.repository.MicRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import vendor.nyquist.hardware.audio.mic.IMic
import vendor.nyquist.hardware.audio.mic.IMicCallback

/** The microphones' settings, served by the audio HAL (IMic). */
@Singleton
internal class AidlMicRepository @Inject constructor(
    @ApplicationScope scope: CoroutineScope,
) : HalClient<IMic>(SERVICE, scope), MicRepository {

    private val mutableState = MutableStateFlow<MicState>(MicState.Connecting)
    override val state: StateFlow<MicState> = mutableState.asStateFlow()

    private val callback = object : IMicCallback.Stub() {
        override fun onChanged() = refresh()

        override fun getInterfaceVersion(): Int = IMicCallback.VERSION

        override fun getInterfaceHash(): String = IMicCallback.HASH
    }

    init {
        start()
    }

    override suspend fun status(): MicStatus? = query { it.status.toDomain() }

    override suspend fun setSettings(settings: MicConfig): MicConfig =
        call { it.setSettings(settings.toAidl()).toDomain() }

    override fun attach(binder: IBinder): IMic =
        IMic.Stub.asInterface(binder).also { it.registerCallback(callback) }

    override fun read(service: IMic) {
        mutableState.value = try {
            MicState.Ready(service.settings.toDomain())
        } catch (e: RemoteException) {
            MicState.Connecting
        } catch (e: Exception) {
            Log.e(TAG, "cannot read the microphone settings", e)
            MicState.Failed(micError(e))
        }
    }

    override fun onConnecting() {
        mutableState.value = MicState.Connecting
    }

    override fun onUnavailable() {
        mutableState.value = MicState.Unavailable
    }

    override fun errorOf(e: Exception): AudioServiceException = micError(e)

    private companion object {
        const val TAG = "NyquistAudio"
        const val SERVICE = "vendor.nyquist.hardware.audio.mic.IMic/default"
    }
}
