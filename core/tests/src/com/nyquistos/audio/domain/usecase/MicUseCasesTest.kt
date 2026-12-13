/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.domain.usecase

import com.nyquistos.audio.domain.model.AudioServiceException
import com.nyquistos.audio.domain.model.MicConfig
import com.nyquistos.audio.domain.model.MicPreference
import com.nyquistos.audio.domain.model.MicState
import com.nyquistos.audio.domain.model.MicStatus
import com.nyquistos.audio.domain.repository.MicRepository
import com.nyquistos.audio.domain.repository.MicRouting
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MicUseCasesTest {
    private class FakeMic(var failWith: AudioServiceException.Kind? = null) : MicRepository {
        override val state = MutableStateFlow<MicState>(MicState.Connecting)

        override suspend fun status(): MicStatus? = null

        override suspend fun setSettings(settings: MicConfig): MicConfig {
            failWith?.let { throw AudioServiceException(it, "failed") }
            state.value = MicState.Ready(settings)
            return settings
        }
    }

    private class FakeRouting(var accept: Boolean = true) : MicRouting {
        val applied = mutableListOf<MicPreference>()

        override fun apply(preference: MicPreference): Boolean {
            applied += preference
            return accept
        }
    }

    private val automatic = MicConfig()
    private val builtIn = MicConfig(preference = MicPreference.BUILT_IN)

    @Test
    fun aNewMicrophoneIsRouted() = runBlocking {
        val routing = FakeRouting()
        val result = ChangeMicSettingsUseCase(FakeMic(), routing)(automatic, builtIn)
        assertEquals(ChangeMicSettingsUseCase.Result.APPLIED, result)
        assertEquals(listOf(MicPreference.BUILT_IN), routing.applied)
    }

    @Test
    fun otherChangesLeaveTheRoutingAlone() = runBlocking {
        val routing = FakeRouting()
        ChangeMicSettingsUseCase(FakeMic(), routing)(automatic, automatic.copy(gainDb = 6))
        assertEquals(emptyList<MicPreference>(), routing.applied)
    }

    @Test
    fun aRefusedRouteIsReported() = runBlocking {
        val result = ChangeMicSettingsUseCase(FakeMic(), FakeRouting(accept = false))(
            automatic, builtIn)
        assertEquals(ChangeMicSettingsUseCase.Result.ROUTING_REFUSED, result)
    }

    @Test
    fun settingsAppliedButNotStoredAreStillRouted() {
        val routing = FakeRouting()
        val change = ChangeMicSettingsUseCase(
            FakeMic(AudioServiceException.Kind.STORAGE), routing)
        assertThrows(AudioServiceException::class.java) {
            runBlocking { change(automatic, builtIn) }
        }
        assertEquals(listOf(MicPreference.BUILT_IN), routing.applied)
    }

    @Test
    fun refusedSettingsAreNotRouted() {
        val routing = FakeRouting()
        val change = ChangeMicSettingsUseCase(
            FakeMic(AudioServiceException.Kind.DRIVER), routing)
        assertThrows(AudioServiceException::class.java) {
            runBlocking { change(automatic, builtIn) }
        }
        assertEquals(emptyList<MicPreference>(), routing.applied)
    }

    @Test
    fun theStoredChoiceIsRestored() = runBlocking {
        val mic = FakeMic().apply { state.value = MicState.Ready(builtIn) }
        val routing = FakeRouting()
        assertTrue(RestoreMicRoutingUseCase(mic, routing)(timeoutMs = 1000))
        assertEquals(listOf(MicPreference.BUILT_IN), routing.applied)
    }

    @Test
    fun nothingIsRestoredWithoutTheService() = runBlocking {
        val routing = FakeRouting()
        val connecting = FakeMic()
        assertFalse(RestoreMicRoutingUseCase(connecting, routing)(timeoutMs = 10))
        val unavailable = FakeMic().apply { state.value = MicState.Unavailable }
        assertFalse(RestoreMicRoutingUseCase(unavailable, routing)(timeoutMs = 1000))
        assertEquals(emptyList<MicPreference>(), routing.applied)
    }
}
