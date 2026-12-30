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

import com.davils.knot.environment.Environment
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private const val SUBJECT: String = "command"

/**
 * Declares a command, for [command]: its arguments, its working directory, its environment, its input and its bounds.
 *
 * A builder is not thread-safe; it is evaluated once.
 *
 * @since 4.0.0
 */
@DavilsDsl
public class CommandBuilder internal constructor(private val executable: String) : ValidatingBuilder<Command>() {
    internal val arguments: MutableList<String> = mutableListOf()
    internal var hasTooManyArguments: Boolean = false

    override val subject: String get() = SUBJECT

    /**
     * The directory the process starts in, as an absolute path, or `null` for the working directory of the
     * application. It is not empty, holds no NUL character and is at most [ProcessLimits.MAX_PATH_LENGTH] long.
     *
     * @since 4.0.0
     */
    public var workingDirectory: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The environment variables the process receives, and nothing else; [Environment.EMPTY] by default. The process
     * inherits no variable of the application unless this environment holds it, such as through
     * `environment(Environment.SYSTEM) { }`. It is read when the process starts and is bounded by
     * [ProcessLimits.MAX_VARIABLES] and [ProcessLimits.MAX_VARIABLE_LENGTH].
     *
     * @since 4.0.0
     */
    public var environment: Environment = Environment.EMPTY
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The bytes written to the standard input of the process before it is closed, or `null` to close it at once. At
     * most [ProcessLimits.MAX_INPUT_BYTES] long. [ProcessLauncher.open] keeps the input open after them.
     *
     * @since 4.0.0
     */
    public var input: ByteString? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * How long the process may run before it is ended, counted from its start; 1 minute by default, above zero and at
     * most [ProcessLimits.MAX_TIMEOUT]. It does not apply to [ProcessLauncher.open], which takes a lifetime of its own.
     *
     * @since 4.0.0
     */
    public var timeout: Duration = DEFAULT_TIMEOUT
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The most bytes of the standard output and the standard error together that [ProcessLauncher.run] keeps before
     * it ends the process; 16 MiB by default, between 1 and [ProcessLimits.MAX_OUTPUT_LIMIT].
     *
     * @since 4.0.0
     */
    public var outputLimit: Int = DEFAULT_OUTPUT_LIMIT
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Appends [value] to the arguments. An argument beyond [ProcessLimits.MAX_ARGUMENTS] is not kept but reported as
     * [ProcessViolationCodes.TOO_MANY_ARGUMENTS].
     *
     * @param value the argument, passed to the process as it is.
     * @throws IllegalStateException if the builder was evaluated already.
     * @since 4.0.0
     */
    public fun argument(value: String) {
        checkOpen()
        hasTooManyArguments = hasTooManyArguments || arguments.size >= ProcessLimits.MAX_ARGUMENTS
        if (hasTooManyArguments) return
        arguments += value
    }

    /**
     * Appends [values] to the arguments, in their order; see [argument].
     *
     * @param values the arguments.
     * @throws IllegalStateException if the builder was evaluated already.
     * @since 4.0.0
     */
    public fun arguments(vararg values: String) {
        values.forEach(::argument)
    }

    /**
     * Appends [values] to the arguments, in their order; see [argument].
     *
     * @param values the arguments.
     * @throws IllegalStateException if the builder was evaluated already.
     * @since 4.0.0
     */
    public fun arguments(values: Iterable<String>) {
        values.forEach(::argument)
    }

    override fun assemble(): Command = Command(executable = executable, builder = this)

    /**
     * The defaults of a command.
     *
     * @since 4.0.0
     */
    public companion object {
        /**
         * The default [outputLimit]: 16 MiB.
         *
         * @since 4.0.0
         */
        public const val DEFAULT_OUTPUT_LIMIT: Int = 16 * 1_024 * 1_024

        /**
         * The default [timeout].
         *
         * @since 4.0.0
         */
        public val DEFAULT_TIMEOUT: Duration = 1.minutes
    }
}
