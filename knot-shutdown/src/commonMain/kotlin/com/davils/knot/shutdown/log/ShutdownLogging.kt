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

import com.davils.kore.core.failure.isolated
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.kheck.Logger

/**
 * The logging of a shutdown, as [ShutdownLoggingBuilder] declares it.
 *
 * A shutdown writes what happens in it to the child `shutdown` of [logger]: refused registrations, its start, its
 * phases, every task, its end and, on the JVM and Kotlin/Native, the escalation of the watchdog, the shutdown hook, the
 * fatal error trigger and the uninstallation of a process installation. Messages are constant sentences; the names of
 * tasks and of the shutdown and the sources of a request appear only as values of fields. The message of a failure
 * reaches the log only with [FailureLogging.Full].
 *
 * @property logger the logger of the shutdown; [Logger.None] writes nothing.
 * @property failures how much of failures the log shows.
 * @since 2.1.0
 */
public class ShutdownLogging internal constructor(public val logger: Logger, public val failures: FailureLogging) :
    Validatable {
    private val fields: List<Any>
        get() = listOf(logger, failures)

    private val loggerName: String
        get() = isolated { logger.name.toString() }.getOrDefault(UNNAMED)

    /**
     * Checks nothing: every logger and every setting of [failures] is valid.
     *
     * @receiver the validation that collects the violations.
     * @since 2.1.0
     */
    override fun ValidationScope.validate(): Unit = Unit

    /**
     * Tells whether [other] holds the same logger and the same setting of failures.
     *
     * @param other the object to compare with.
     * @return true if [other] holds the same settings.
     * @since 2.1.0
     */
    override fun equals(other: Any?): Boolean = other is ShutdownLogging && fields == other.fields

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 2.1.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the name of the logger, escaped, or `?` if the logger cannot tell it, and the setting of failures.
     *
     * @return the settings as text.
     * @since 2.1.0
     */
    override fun toString(): String = "ShutdownLogging(logger=$loggerName, failures=$failures)"

    /**
     * The logging of a shutdown that declares none.
     *
     * @since 2.1.0
     */
    public companion object {
        private const val UNNAMED: String = "?"

        /**
         * The logging of a shutdown that declares none: it writes nothing.
         *
         * @since 2.1.0
         */
        public val None: ShutdownLogging = ShutdownLogging(logger = Logger.None, failures = FailureLogging.Type)
    }
}
