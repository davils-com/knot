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

package com.davils.knot.process

import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

private const val HASH_FACTOR: Int = 31

/**
 * How the process of a command ended, or why it never started.
 *
 * A result shows the sizes of what a process wrote in its [toString], never the bytes, which may hold secrets.
 *
 * @since 3.1.0
 */
public sealed interface ProcessResult {
    /**
     * How long the process ran, from its start to its end; zero for a process that never started.
     *
     * @since 3.1.0
     */
    public val elapsed: Duration

    /**
     * Whether the process exited with the exit code `0`.
     *
     * @since 3.1.0
     */
    public val isSuccess: Boolean get() = this is Exited && exitCode == SUCCESS_EXIT_CODE

    /**
     * The process exited by itself, or after [RunningProcess.terminate] ended it.
     *
     * @property exitCode the exit code the operating system reported.
     * @property output what the process wrote to its standard output; empty after [ProcessLauncher.start], which
     * delivers it through [RunningProcess.output] instead.
     * @property error what the process wrote to its standard error; empty after [ProcessLauncher.start].
     * @property elapsed how long the process ran.
     * @since 3.1.0
     */
    public class Exited(
        public val exitCode: Int,
        public val output: ByteString,
        public val error: ByteString,
        override val elapsed: Duration,
    ) : ProcessResult {
        private val fields: List<Any>
            get() = listOf(exitCode, output, error, elapsed)

        /**
         * Compares the exit code, the output, the error and the elapsed time.
         *
         * @param other the value to compare with.
         * @return whether [other] is an equal result.
         * @since 3.1.0
         */
        override fun equals(other: Any?): Boolean = other is Exited && fields == other.fields

        /**
         * Returns the hash of the values [equals] compares.
         *
         * @return the hash code.
         * @since 3.1.0
         */
        override fun hashCode(): Int = fields.hashCode()

        /**
         * Returns the exit code, the sizes of the output and the error and the elapsed time.
         *
         * @return the result.
         * @since 3.1.0
         */
        override fun toString(): String =
            "Exited(exitCode=$exitCode, output=${output.size}, error=${error.size}, elapsed=$elapsed)"
    }

    /**
     * The process ran longer than the timeout of its command and was ended, together with its descendants.
     *
     * @property output what the process wrote to its standard output before it was ended; empty after
     * [ProcessLauncher.start].
     * @property error what the process wrote to its standard error before it was ended; empty after
     * [ProcessLauncher.start].
     * @property elapsed how long the process ran until it was ended.
     * @since 3.1.0
     */
    public class TimedOut(
        public val output: ByteString,
        public val error: ByteString,
        override val elapsed: Duration,
    ) : ProcessResult {
        private val fields: List<Any>
            get() = listOf(output, error, elapsed)

        /**
         * Compares the output, the error and the elapsed time.
         *
         * @param other the value to compare with.
         * @return whether [other] is an equal result.
         * @since 3.1.0
         */
        override fun equals(other: Any?): Boolean = other is TimedOut && fields == other.fields

        /**
         * Returns the hash of the values [equals] compares.
         *
         * @return the hash code.
         * @since 3.1.0
         */
        override fun hashCode(): Int = fields.hashCode()

        /**
         * Returns the sizes of the output and the error and the elapsed time.
         *
         * @return the result.
         * @since 3.1.0
         */
        override fun toString(): String = "TimedOut(output=${output.size}, error=${error.size}, elapsed=$elapsed)"
    }

    /**
     * The process wrote more than the output limit of its command and was ended, together with its descendants;
     * what it wrote is dropped.
     *
     * @property limit the output limit of the command.
     * @property elapsed how long the process ran until it was ended.
     * @since 3.1.0
     */
    public class OutputExceeded(public val limit: Int, override val elapsed: Duration) : ProcessResult {
        /**
         * Compares the limit and the elapsed time.
         *
         * @param other the value to compare with.
         * @return whether [other] is an equal result.
         * @since 3.1.0
         */
        override fun equals(other: Any?): Boolean =
            other is OutputExceeded && limit == other.limit && elapsed == other.elapsed

        /**
         * Returns the hash of the values [equals] compares.
         *
         * @return the hash code.
         * @since 3.1.0
         */
        override fun hashCode(): Int = HASH_FACTOR * limit + elapsed.hashCode()

        /**
         * Returns the limit and the elapsed time.
         *
         * @return the result.
         * @since 3.1.0
         */
        override fun toString(): String = "OutputExceeded(limit=$limit, elapsed=$elapsed)"
    }

    /**
     * The process never started.
     *
     * @property reason why it did not start.
     * @since 3.1.0
     */
    public class NotStarted(public val reason: StartFailure) : ProcessResult {
        override val elapsed: Duration get() = Duration.ZERO

        /**
         * Compares the reason.
         *
         * @param other the value to compare with.
         * @return whether [other] is an equal result.
         * @since 3.1.0
         */
        override fun equals(other: Any?): Boolean = other is NotStarted && reason == other.reason

        /**
         * Returns the hash of the reason.
         *
         * @return the hash code.
         * @since 3.1.0
         */
        override fun hashCode(): Int = reason.hashCode()

        /**
         * Returns the reason.
         *
         * @return the result.
         * @since 3.1.0
         */
        override fun toString(): String = "NotStarted($reason)"
    }

    /**
     * The constants of a result.
     *
     * @since 3.1.0
     */
    public companion object {
        /**
         * The exit code of a process that succeeded.
         *
         * @since 3.1.0
         */
        public const val SUCCESS_EXIT_CODE: Int = 0
    }
}
