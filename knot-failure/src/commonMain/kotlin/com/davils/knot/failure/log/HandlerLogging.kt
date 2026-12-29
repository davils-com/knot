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
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.kheck.Logger

/**
 * The logging of a failure handler, as [HandlerLoggingBuilder] declares it.
 *
 * A handler writes what happens in it to the child `failure` of [logger]: reported and ignored failures, the writes of
 * its sinks, the failures of its classification rules, its fatal action and, on the JVM and Kotlin/Native, its handler
 * of uncaught exceptions, and its closing. A reported failure writes one record that carries the number of failures the
 * storm guard suppressed since the last one; a suppressed failure writes none. Messages are constant sentences; the
 * names of sinks and origins appear only as values of fields. The message of a failure reaches the log only with
 * [areMessagesLogged] or [FailureLogging.Full].
 *
 * @property logger the logger of the handler; [Logger.None] writes nothing.
 * @property failures how much of failures the log shows.
 * @property areMessagesLogged whether the record of a reported failure carries its message as a field.
 * @since 2.1.0
 */
public class HandlerLogging internal constructor(
    public val logger: Logger,
    public val failures: FailureLogging,
    public val areMessagesLogged: Boolean,
) : Validatable {
    private val fields: List<Any>
        get() = listOf(logger, failures, areMessagesLogged)

    private val loggerName: String
        get() = isolated { logger.name.toString() }.getOrDefault(UNNAMED)

    /**
     * Checks nothing: every logger and every setting is valid.
     *
     * @receiver the validation that collects the violations.
     * @since 2.1.0
     */
    override fun ValidationScope.validate(): Unit = Unit

    /**
     * Tells whether [other] holds the same logger and the same settings.
     *
     * @param other the object to compare with.
     * @return true if [other] holds the same settings.
     * @since 2.1.0
     */
    override fun equals(other: Any?): Boolean = other is HandlerLogging && fields == other.fields

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 2.1.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the name of the logger, escaped, or `?` if the logger cannot tell it, and the settings.
     *
     * @return the settings as text.
     * @since 2.1.0
     */
    override fun toString(): String =
        "HandlerLogging(logger=$loggerName, failures=$failures, areMessagesLogged=$areMessagesLogged)"

    /**
     * The logging of a failure handler that declares none.
     *
     * @since 2.1.0
     */
    public companion object {
        private const val UNNAMED: String = "?"

        /**
         * The logging of a failure handler that declares none: it writes nothing.
         *
         * @since 2.1.0
         */
        public val None: HandlerLogging = HandlerLogging(
            logger = Logger.None,
            failures = FailureLogging.Type,
            areMessagesLogged = false,
        )
    }
}
