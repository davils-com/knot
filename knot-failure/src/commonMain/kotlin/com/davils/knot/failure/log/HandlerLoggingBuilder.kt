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

package com.davils.knot.failure.log

import com.davils.knot.shutdown.log.FailureLogging
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import com.davils.kore.kheck.Logger

private const val SUBJECT: String = "failure handler logging"

/**
 * Declares the logging of a failure handler, for
 * [FailureHandlerBuilder.logging][com.davils.knot.failure.FailureHandlerBuilder.logging].
 *
 * Everything is safe by default: the logger is [Logger.None], which writes nothing, failures are shown by their type
 * only and their messages are left out.
 *
 * A builder is not thread-safe; it is used once, while the handler is declared.
 *
 * @since 2.1.0
 */
@DavilsDsl
public class HandlerLoggingBuilder internal constructor() : ValidatingBuilder<HandlerLogging>() {
    override val subject: String get() = SUBJECT

    /**
     * The logger the handler writes to, usually one the application takes from its kheck engine: [Logger.None] by
     * default.
     *
     * The handler makes its child logger `failure` once, when it is created, and calls the logger on the threads and
     * coroutines that report failures, never under a lock of its own. A logger that throws, even a cancellation, is
     * contained and counted in
     * [FailureMetrics.loggingFailures][com.davils.knot.failure.FailureMetrics.loggingFailures]; it never changes what
     * the handler does with a failure and never reaches the handler as another failure. A logger that reports a
     * failure into the same handler while it writes, on the same thread, is not called again for that failure: the
     * record is left out and counted in `loggingFailures`, so the handler and the logger never recurse.
     * As everywhere Kore's `isolated` contains foreign code, the fatal errors of the platform, a `VirtualMachineError`
     * on the JVM and an `OutOfMemoryError` on Kotlin/Native, and on the JVM an `InterruptedException` of the logger are
     * not contained but passed on, the interrupt flag set again, and a logger that blocks blocks the thread that
     * reports. On the JVM and Kotlin/Native the handler of uncaught exceptions hands every exception to the handler
     * before it, which may end the process, whatever the logger does.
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
     * How much of failures the log shows: [FailureLogging.Type] by default. [FailureLogging.Full] attaches the
     * failure, with its message and its stack, to the record.
     *
     * @throws IllegalStateException if the builder was evaluated already.
     * @since 2.1.0
     */
    public var failures: FailureLogging = FailureLogging.Type
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Whether the record of a reported failure carries its message as the field `knot.failure.message`: false by
     * default. The message of a failure is foreign text that may hold secrets or personal data, so this is an opt-in;
     * it is never part of the message of a record.
     *
     * @throws IllegalStateException if the builder was evaluated already.
     * @since 2.1.0
     */
    public var areMessagesLogged: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): HandlerLogging = HandlerLogging(
        logger = logger,
        failures = failures,
        areMessagesLogged = areMessagesLogged,
    )
}
