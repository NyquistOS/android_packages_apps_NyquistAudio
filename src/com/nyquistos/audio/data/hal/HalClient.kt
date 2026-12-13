/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.data.hal

import android.os.IBinder
import android.os.RemoteException
import android.os.ServiceManager
import android.util.Log
import com.nyquistos.audio.domain.model.AudioServiceException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The app's connection to a service of the audio HAL. Calls run one at a
 * time off the main thread, and every call is followed by a read of the
 * service's state. When the HAL dies (and init restarts it), the client
 * waits for it and connects again.
 *
 * Subclasses call [start] once their own fields are set.
 */
internal abstract class HalClient<S : Any>(
    private val serviceName: String,
    private val scope: CoroutineScope,
) {
    private val calls = Dispatchers.IO.limitedParallelism(1)

    // Only touched on 'calls'.
    private var service: S? = null
    private var binder: IBinder? = null

    private val deathRecipient = IBinder.DeathRecipient {
        scope.launch(calls) {
            Log.w(TAG, "the audio HAL died; waiting for $serviceName")
            disconnect()
            connect()
        }
    }

    /** The service's interface on [binder], with the client's callback registered. */
    protected abstract fun attach(binder: IBinder): S

    /** Reads the service's state into the repository's; runs on the calls' thread. */
    protected abstract fun read(service: S)

    /** The service is being waited for. */
    protected abstract fun onConnecting()

    /** The device does not have the service. */
    protected abstract fun onUnavailable()

    /** What a failed call threw, as the app's error. */
    protected abstract fun errorOf(e: Exception): AudioServiceException

    protected fun start() {
        scope.launch(calls) { connect() }
    }

    /** Reads the state again, as after a change by another client. */
    protected fun refresh() {
        scope.launch(calls) { service?.let(::read) }
    }

    /** Runs a call that changes the service, then reads the state whatever the outcome. */
    protected suspend fun <R> call(block: (S) -> R): R = withContext(calls) {
        val s = service ?: throw AudioServiceException(
            AudioServiceException.Kind.UNAVAILABLE, "$serviceName is not connected")
        try {
            block(s)
        } catch (e: Exception) {
            throw errorOf(e)
        } finally {
            read(s)
        }
    }

    /** Runs a call that only reads; null while the service is out of reach or fails. */
    protected suspend fun <R : Any> query(block: (S) -> R): R? = withContext(calls) {
        val s = service ?: return@withContext null
        try {
            block(s)
        } catch (e: RemoteException) {
            null
        } catch (e: RuntimeException) {
            Log.w(TAG, "a query of $serviceName failed", e)
            null
        }
    }

    private suspend fun connect() {
        if (!ServiceManager.isDeclared(serviceName)) {
            Log.i(TAG, "$serviceName is not declared on this device")
            onUnavailable()
            return
        }
        onConnecting()
        while (service == null) {
            // Blocks until the HAL has started.
            val b = ServiceManager.waitForDeclaredService(serviceName)
            if (b == null) {
                delay(RETRY_MS)
                continue
            }
            try {
                b.linkToDeath(deathRecipient, 0)
                service = attach(b)
                binder = b
            } catch (e: RemoteException) {
                Log.w(TAG, "the audio HAL died while connecting to $serviceName", e)
                unlink(b)
                delay(RETRY_MS)
            }
        }
        service?.let(::read)
    }

    private fun disconnect() {
        binder?.let(::unlink)
        binder = null
        service = null
        onConnecting()
    }

    private fun unlink(b: IBinder) {
        try {
            b.unlinkToDeath(deathRecipient, 0)
        } catch (_: RuntimeException) {
            // Not linked, or already dead.
        }
    }

    private companion object {
        const val TAG = "NyquistAudio"
        const val RETRY_MS = 1000L
    }
}
