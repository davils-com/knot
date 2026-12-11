/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.knot.failure.internal

import com.davils.knot.failure.internal.log.FailureLog
import com.davils.knot.shutdown.process.ShutdownRuntime
import com.davils.knot.shutdown.process.UncaughtHandler
import com.davils.kore.core.failure.isolated
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class UncaughtInstallation(
    private val runtime: ShutdownRuntime,
    private val log: FailureLog,
    private val handle: (String, Throwable) -> Unit,
) {
    private val hasHandlingFailed: AtomicBoolean = AtomicBoolean(false)
    private val hasPreviousFailed: AtomicBoolean = AtomicBoolean(false)

    fun install(): AutoCloseable {
        val previous = runtime.uncaughtHandler()
        val own = UncaughtHandler { origin, cause ->
            try {
                isolated { handle(origin, cause) }.onFailure(::handlingFailed)
            } finally {
                delegate(previous, origin, cause)
            }
        }
        runtime.installUncaughtHandler(own)
        val closed = AtomicBoolean(false)
        return AutoCloseable {
            val isFirst = closed.compareAndSet(expectedValue = false, newValue = true)
            if (isFirst && runtime.uncaughtHandler() === own) runtime.installUncaughtHandler(previous)
        }
    }

    private fun delegate(previous: UncaughtHandler?, origin: String, cause: Throwable) {
        if (previous == null) return runtime.reportUncaught(origin, cause)
        isolated { previous.uncaught(origin, cause) }.onFailure(::previousFailed)
    }

    private fun handlingFailed(cause: Throwable) {
        if (hasHandlingFailed.compareAndSet(expectedValue = false, newValue = true)) log.uncaughtFailed(cause)
    }

    private fun previousFailed(cause: Throwable) {
        if (hasPreviousFailed.compareAndSet(expectedValue = false, newValue = true)) log.previousFailed(cause)
    }
}
