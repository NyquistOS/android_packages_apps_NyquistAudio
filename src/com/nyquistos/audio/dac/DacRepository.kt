/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.dac

import android.os.IBinder
import android.os.RemoteException
import android.os.ServiceManager
import android.util.Log
import com.nyquistos.audio.core.DacConfig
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
import vendor.nyquist.hardware.audio.dac.IDac
import vendor.nyquist.hardware.audio.dac.IDacCallback

/**
 * The app's connection to IDac: what the HAL reports, as a state every
 * screen and the tile observe, and the calls that change it. Calls run one
 * at a time off the main thread; the HAL's onChanged() (a change by any
 * client) and the end of every call read the state again. When the audio
 * HAL dies (and init restarts it), the repository waits for it and
 * connects again.
 */
class DacRepository {
    sealed interface State {
        /** Waiting for the HAL. */
        data object Connecting : State

        /** The device has no IDac. */
        data object Unavailable : State

        data class Ready(
            /** In effect, read back from the driver. */
            val settings: DacConfig,
            /** Built-in first, then the user's in the order created. */
            val presets: List<DacPreset>,
            /** The preset whose settings are in effect, if any. */
            val activePresetId: String?,
            val idlePowerDownMs: Int,
        ) : State {
            val activePreset: DacPreset?
                get() = presets.firstOrNull { it.id == activePresetId }
        }

        /** The HAL is there but cannot read the DACs' settings. */
        data class Failed(val error: DacException) : State
    }

    /** Lock and measured rate of the DACs, now. */
    data class Status(val leftLocked: Boolean, val rightLocked: Boolean, val sampleRateHz: Int)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val calls = Dispatchers.IO.limitedParallelism(1)

    private val mutableState = MutableStateFlow<State>(State.Connecting)
    val state: StateFlow<State> = mutableState.asStateFlow()

    // Only touched on 'calls'.
    private var dac: IDac? = null
    private var binder: IBinder? = null

    private val deathRecipient = IBinder.DeathRecipient {
        scope.launch(calls) {
            Log.w(TAG, "the audio HAL died; waiting for it")
            disconnect()
            connect()
        }
    }

    private val callback = object : IDacCallback.Stub() {
        override fun onChanged() {
            scope.launch(calls) { refresh() }
        }

        override fun getInterfaceVersion(): Int = IDacCallback.VERSION

        override fun getInterfaceHash(): String = IDacCallback.HASH
    }

    init {
        scope.launch(calls) { connect() }
    }

    /** Reads everything again, as after a change. */
    fun reload() {
        scope.launch(calls) {
            if (dac == null) connect() else refresh()
        }
    }

    suspend fun setSettings(settings: DacConfig) = call { it.setSettings(Aidl.toSettings(settings)) }

    suspend fun applyPreset(id: String) = call { it.applyPreset(id) }

    suspend fun createPreset(name: String, settings: DacConfig): DacPreset =
        call { Aidl.toPreset(it.createPreset(name, Aidl.toSettings(settings))) }

    suspend fun renamePreset(id: String, name: String) = call { it.renamePreset(id, name) }

    suspend fun deletePreset(id: String) = call { it.deletePreset(id) }

    suspend fun setIdlePowerDownMs(ms: Int) = call { it.setIdlePowerDownMs(ms) }

    /** The DACs' status, or null while IDac is out of reach. */
    suspend fun status(): Status? = withContext(calls) {
        val d = dac ?: return@withContext null
        try {
            val s = d.status
            Status(s.leftLocked, s.rightLocked, s.sampleRateHz)
        } catch (e: RemoteException) {
            null
        } catch (e: RuntimeException) {
            null
        }
    }

    /** Runs a call of IDac, then reads the state again whatever the outcome. */
    private suspend fun <T> call(block: (IDac) -> T): T = withContext(calls) {
        val d = dac ?: throw DacException(DacException.Kind.UNAVAILABLE, "not connected")
        try {
            block(d)
        } catch (e: Exception) {
            throw DacException.from(e)
        } finally {
            refresh()
        }
    }

    private suspend fun connect() {
        if (!ServiceManager.isDeclared(SERVICE)) {
            Log.i(TAG, "$SERVICE is not declared on this device")
            mutableState.value = State.Unavailable
            return
        }
        mutableState.value = State.Connecting
        while (dac == null) {
            // Blocks until the HAL has started.
            val b = ServiceManager.waitForDeclaredService(SERVICE)
            if (b == null) {
                delay(RETRY_MS)
                continue
            }
            val d = IDac.Stub.asInterface(b)
            try {
                b.linkToDeath(deathRecipient, 0)
                d.registerCallback(callback)
                binder = b
                dac = d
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
        dac = null
        mutableState.value = State.Connecting
    }

    private fun refresh() {
        val d = dac ?: return
        mutableState.value = try {
            State.Ready(
                settings = Aidl.toConfig(d.settings),
                presets = d.presets.map(Aidl::toPreset),
                activePresetId = d.activePresetId,
                idlePowerDownMs = d.idlePowerDownMs,
            )
        } catch (e: RemoteException) {
            // The death recipient connects again.
            State.Connecting
        } catch (e: Exception) {
            Log.e(TAG, "cannot read the DAC settings", e)
            State.Failed(DacException.from(e))
        }
    }

    private companion object {
        const val TAG = "NyquistAudio"
        const val SERVICE = "vendor.nyquist.hardware.audio.dac.IDac/default"
        const val RETRY_MS = 1000L
    }
}
