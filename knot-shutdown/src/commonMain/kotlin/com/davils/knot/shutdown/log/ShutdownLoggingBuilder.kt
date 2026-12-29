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

package com.davils.knot.shutdown.log

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import com.davils.kore.kheck.Logger

private const val SUBJECT: String = "shutdown logging"

/**
 * Declares the logging of a shutdown, for [ShutdownBuilder.logging][com.davils.knot.shutdown.ShutdownBuilder.logging].
 *
 * Everything is safe by default: the logger is [Logger.None], which writes nothing, and failures are shown by their
 * type only.
 *
 * A builder is not thread-safe; it is used once, while the shutdown is declared.
 *
 * @since 2.1.0
 */
@DavilsDsl
public class ShutdownLoggingBuilder internal constructor() : ValidatingBuilder<ShutdownLogging>() {
    override val subject: String get() = SUBJECT

    /**
     * The logger the shutdown writes to, usually one the application takes from its kheck engine: [Logger.None] by
     * default.
     *
     * The shutdown makes its child logger `shutdown` once, when it is created, and calls the logger on the threads and
     * coroutines that run the shutdown, never under a lock of its own. A logger that throws, even a cancellation, is
     * contained and counted in
     * [ShutdownMetrics.loggingFailures][com.davils.knot.shutdown.ShutdownMetrics.loggingFailures]; it never changes the
     * shutdown or its report. As everywhere Kore's `isolated` contains foreign code, the fatal errors of the platform,
     * a `VirtualMachineError` on the JVM and an `OutOfMemoryError` on Kotlin/Native, and on the JVM an
     * `InterruptedException` of the logger are not contained but passed on, the interrupt flag set again; and a logger
     * that blocks blocks the thread that writes. The paths that end the process never depend on the logger: a fatal
     * error ends it whatever the handler before it throws, and the watchdog halts at the latest
     * [MAX_ESCALATION_RECORD_WAIT][com.davils.knot.shutdown.ShutdownLimits.MAX_ESCALATION_RECORD_WAIT] after it began
     * to write its escalation.
     *
     * @throws IllegalStateException if the builder was evaluated already.
     * @since 2.1.0
     */
    public var logger: Logger = Logger.None
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * How much of failures the log shows: [FailureLogging.Type] by default.
     *
     * @throws IllegalStateException if the builder was evaluated already.
     * @since 2.1.0
     */
    public var failures: FailureLogging = FailureLogging.Type
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): ShutdownLogging = ShutdownLogging(logger = logger, failures = failures)
}
