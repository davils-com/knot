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

import com.davils.knot.shutdown.Shutdown
import com.davils.knot.shutdown.ShutdownLimits
import com.davils.knot.shutdown.exit.ExitCode
import kotlin.time.Duration

private const val THREAD_PREFIX: String = "knot-shutdown-watchdog-"
private const val BACKSTOP_PREFIX: String = "knot-shutdown-backstop-"

internal class Watchdog(
    private val shutdown: Shutdown,
    private val runtime: ShutdownRuntime,
    private val escalation: Escalation,
) {
    private val name: String = shutdown.configuration.name

    fun arm(): AutoCloseable? {
        val halt = escalation as? Escalation.Halt ?: return null
        val after = shutdown.configuration.gracePeriod + halt.after
        return runtime.schedule(THREAD_PREFIX + name, after) { escalate(halt.exitCode, after) }
    }

    private fun escalate(exitCode: ExitCode, after: Duration) {
        try {
            told(exitCode, after)
        } finally {
            runtime.halt(exitCode)
        }
    }

    private fun told(exitCode: ExitCode, after: Duration) {
        val backstop = runtime.schedule(BACKSTOP_PREFIX + name, ShutdownLimits.MAX_ESCALATION_RECORD_WAIT) {
            runtime.halt(exitCode)
        }
        try {
            shutdown.telemetry.escalated(exitCode, after)
        } finally {
            backstop.close()
        }
    }
}
