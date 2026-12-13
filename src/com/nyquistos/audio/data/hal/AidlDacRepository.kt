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
import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.DacPreset
import com.nyquistos.audio.domain.model.DacState
import com.nyquistos.audio.domain.model.DacStatus
import com.nyquistos.audio.domain.repository.DacRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import vendor.nyquist.hardware.audio.dac.IDac
import vendor.nyquist.hardware.audio.dac.IDacCallback

/** The DACs' settings and presets, served by the audio HAL (IDac). */
@Singleton
internal class AidlDacRepository @Inject constructor(
    @ApplicationScope scope: CoroutineScope,
) : HalClient<IDac>(SERVICE, scope), DacRepository {

    private val mutableState = MutableStateFlow<DacState>(DacState.Connecting)
    override val state: StateFlow<DacState> = mutableState.asStateFlow()

    private val callback = object : IDacCallback.Stub() {
        override fun onChanged() = refresh()

        override fun getInterfaceVersion(): Int = IDacCallback.VERSION

        override fun getInterfaceHash(): String = IDacCallback.HASH
    }

    init {
        start()
    }

    override suspend fun status(): DacStatus? = query { it.status.toDomain() }

    override suspend fun setSettings(settings: DacConfig) {
        call { it.setSettings(settings.toAidl()) }
    }

    override suspend fun applyPreset(id: String) {
        call { it.applyPreset(id) }
    }

    override suspend fun createPreset(name: String, settings: DacConfig): DacPreset =
        call { it.createPreset(name, settings.toAidl()).toDomain() }

    override suspend fun renamePreset(id: String, name: String) {
        call { it.renamePreset(id, name) }
    }

    override suspend fun deletePreset(id: String) {
        call { it.deletePreset(id) }
    }

    override suspend fun setIdlePowerDownMs(ms: Int) {
        call { it.setIdlePowerDownMs(ms) }
    }

    override fun attach(binder: IBinder): IDac =
        IDac.Stub.asInterface(binder).also { it.registerCallback(callback) }

    override fun read(service: IDac) {
        mutableState.value = try {
            DacState.Ready(
                settings = service.settings.toDomain(),
                presets = service.presets.map { it.toDomain() },
                activePresetId = service.activePresetId,
                idlePowerDownMs = service.idlePowerDownMs,
                maxUserPresets = IDac.MAX_USER_PRESETS,
            )
        } catch (e: RemoteException) {
            // The death recipient connects again.
            DacState.Connecting
        } catch (e: Exception) {
            Log.e(TAG, "cannot read the DAC settings", e)
            DacState.Failed(dacError(e))
        }
    }

    override fun onConnecting() {
        mutableState.value = DacState.Connecting
    }

    override fun onUnavailable() {
        mutableState.value = DacState.Unavailable
    }

    override fun errorOf(e: Exception): AudioServiceException = dacError(e)

    private companion object {
        const val TAG = "NyquistAudio"
        const val SERVICE = "vendor.nyquist.hardware.audio.dac.IDac/default"
    }
}
