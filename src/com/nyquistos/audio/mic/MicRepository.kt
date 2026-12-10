/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.mic

import android.os.IBinder
import android.os.RemoteException
import android.os.ServiceManager
import android.os.ServiceSpecificException
import android.util.Log
import com.nyquistos.audio.core.HighPassFilter
import com.nyquistos.audio.core.MicBiasVoltage
import com.nyquistos.audio.core.MicConfig
import com.nyquistos.audio.core.MicInput
import com.nyquistos.audio.core.MicPreference
import com.nyquistos.audio.dac.DacException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vendor.nyquist.hardware.audio.mic.IMic
import vendor.nyquist.hardware.audio.mic.IMicCallback
import vendor.nyquist.hardware.audio.mic.MicSettings

/**
 * The app's connection to IMic, as DacRepository is to IDac: the settings
 * as a state the screen observes, and the call that changes them. Errors
 * are DacExceptions of the same kinds (the services share their error
 * codes).
 */
class MicRepository {
    sealed interface State {
        data object Connecting : State

        /** The device has no IMic. */
        data object Unavailable : State

        data class Ready(val settings: MicConfig) : State

        data class Failed(val error: DacException) : State
    }

    /** What the uplink does, now. */
    data class Status(
        val input: MicInput,
        val sampleRateHz: Int,
        val unprocessed: Boolean,
        val muted: Boolean,
        val gainDb: Int,
        val highPassFilter: HighPassFilter,
        val builtInMicBias: MicBiasVoltage,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val calls = Dispatchers.IO.limitedParallelism(1)

    private val mutableState = MutableStateFlow<State>(State.Connecting)
    val state: StateFlow<State> = mutableState.asStateFlow()

    // Only touched on 'calls'.
    private var mic: IMic? = null
    private var binder: IBinder? = null

    private val deathRecipient = IBinder.DeathRecipient {
        scope.launch(calls) {
            Log.w(TAG, "the audio HAL died; waiting for it")
            disconnect()
            connect()
        }
    }

    private val callback = object : IMicCallback.Stub() {
        override fun onChanged() {
            scope.launch(calls) { refresh() }
        }

        override fun getInterfaceVersion(): Int = IMicCallback.VERSION

        override fun getInterfaceHash(): String = IMicCallback.HASH
    }

    init {
        scope.launch(calls) { connect() }
    }

    /** Applies and stores [settings]; returns them as they are in effect. */
    suspend fun setSettings(settings: MicConfig): MicConfig = withContext(calls) {
        val m = mic ?: throw DacException(DacException.Kind.UNAVAILABLE, "not connected")
        try {
            toConfig(m.setSettings(toSettings(settings)))
        } catch (e: Exception) {
            throw from(e)
        } finally {
            refresh()
        }
    }

    /** The uplink's status, or null while IMic is out of reach. */
    suspend fun status(): Status? = withContext(calls) {
        val m = mic ?: return@withContext null
        try {
            val s = m.status
            Status(
                input = enumOf(s.input),
                sampleRateHz = s.sampleRateHz,
                unprocessed = s.unprocessed,
                muted = s.muted,
                gainDb = s.gainDb,
                highPassFilter = enumOf(s.highPassFilter),
                builtInMicBias = enumOf(s.builtInMicBias),
            )
        } catch (e: RemoteException) {
            null
        } catch (e: RuntimeException) {
            null
        }
    }

    private suspend fun connect() {
        if (!ServiceManager.isDeclared(SERVICE)) {
            Log.i(TAG, "$SERVICE is not declared on this device")
            mutableState.value = State.Unavailable
            return
        }
        mutableState.value = State.Connecting
        while (mic == null) {
            val b = ServiceManager.waitForDeclaredService(SERVICE)
            if (b == null) {
                delay(RETRY_MS)
                continue
            }
            val m = IMic.Stub.asInterface(b)
            try {
                b.linkToDeath(deathRecipient, 0)
                m.registerCallback(callback)
                binder = b
                mic = m
            } catch (e: RemoteException) {
                Log.w(TAG, "the audio HAL died while connecting", e)
                try {
                    b.unlinkToDeath(deathRecipient, 0)
                } catch (_: RuntimeException) {
                }
                delay(RETRY_MS)
            }
        }
        refresh()
    }

    private fun disconnect() {
        try {
            binder?.unlinkToDeath(deathRecipient, 0)
        } catch (_: RuntimeException) {
        }
        binder = null
        mic = null
        mutableState.value = State.Connecting
    }

    private fun refresh() {
        val m = mic ?: return
        mutableState.value = try {
            State.Ready(toConfig(m.settings))
        } catch (e: RemoteException) {
            State.Connecting
        } catch (e: Exception) {
            Log.e(TAG, "cannot read the microphone settings", e)
            State.Failed(from(e))
        }
    }

    companion object {
        private const val TAG = "NyquistAudio"
        const val SERVICE = "vendor.nyquist.hardware.audio.mic.IMic/default"
        private const val RETRY_MS = 1000L

        private inline fun <reified E : Enum<E>> enumOf(value: Int): E =
            enumValues<E>().getOrNull(value)
                ?: throw IllegalStateException("the HAL sent ${E::class.simpleName} $value")

        fun toConfig(s: MicSettings): MicConfig = MicConfig(
            gainDb = s.gainDb,
            highPassFilter = enumOf<HighPassFilter>(s.highPassFilter),
            builtInMicBias = enumOf<MicBiasVoltage>(s.builtInMicBias),
            preference = enumOf<MicPreference>(s.preference),
        )

        fun toSettings(c: MicConfig): MicSettings = MicSettings().apply {
            gainDb = c.gainDb
            highPassFilter = c.highPassFilter.ordinal
            builtInMicBias = c.builtInMicBias.ordinal
            preference = c.preference.ordinal
        }

        private fun from(e: Throwable): DacException = when (e) {
            is DacException -> e
            is ServiceSpecificException -> DacException(
                when (e.errorCode) {
                    IMic.ERROR_STORAGE -> DacException.Kind.STORAGE
                    else -> DacException.Kind.DRIVER
                },
                e.message, e)
            is IllegalArgumentException -> DacException(DacException.Kind.INVALID, e.message, e)
            is RemoteException -> DacException(DacException.Kind.UNAVAILABLE, e.message, e)
            else -> DacException(DacException.Kind.DRIVER, e.message, e)
        }
    }
}
