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

package com.davils.knot.shutdown.process

import com.davils.knot.shutdown.ShutdownReason
import com.davils.kore.core.failure.isolated
import kotlinx.coroutines.runBlocking

internal class FatalErrorTrigger(
    private val installation: ProcessInstallation,
    private val runtime: ShutdownRuntime,
    private val policy: FatalErrorPolicy.Exit,
    val previous: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, cause: Throwable) {
        try {
            delegate(thread, cause)
        } finally {
            endIfFatal(thread, cause)
        }
    }

    private fun endIfFatal(thread: Thread, cause: Throwable) {
        val isFatal = isolated { policy.matching(cause) }.getOrDefault(false)
        if (!isFatal || installation.shutdown.isStarted) return
        runBlocking { installation.exit(ShutdownReason.FatalError(cause = cause, origin = thread.name)) }
    }

    private fun delegate(thread: Thread, cause: Throwable) {
        val handler = previous ?: return runtime.reportUncaught(thread, cause)
        isolated { handler.uncaughtException(thread, cause) }
    }
}
