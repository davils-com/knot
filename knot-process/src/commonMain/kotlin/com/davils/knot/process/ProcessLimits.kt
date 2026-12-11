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

import com.davils.kore.core.Limits
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * The upper bounds that a process launcher and its commands are held to.
 *
 * A command beyond a limit is refused before a process is started, so neither a runaway caller nor a hostile input
 * can exhaust the memory of the application or keep a child process alive forever. Raising a limit is a compatible
 * change, lowering one a breaking change.
 *
 * @since 3.1.0
 */
public object ProcessLimits {
    /**
     * The longest name of a launcher: an ASCII letter or digit first, then letters, digits, `.`, `_`, `:` and `-`.
     *
     * @since 3.1.0
     */
    public const val MAX_NAME_LENGTH: Int = 128

    /**
     * The longest path of an executable or a working directory, in characters.
     *
     * @since 3.1.0
     */
    public const val MAX_PATH_LENGTH: Int = 4_096

    /**
     * The most arguments one command passes.
     *
     * @since 3.1.0
     */
    public const val MAX_ARGUMENTS: Int = Limits.MAX_ARGUMENTS

    /**
     * The longest single argument, in characters.
     *
     * @since 3.1.0
     */
    public const val MAX_ARGUMENT_LENGTH: Int = Limits.MAX_ARGUMENT_LENGTH

    /**
     * The most characters all arguments of one command hold together.
     *
     * @since 3.1.0
     */
    public const val MAX_COMMAND_LENGTH: Int = 1_048_576

    /**
     * The most environment variables a child process receives.
     *
     * @since 3.1.0
     */
    public const val MAX_VARIABLES: Int = 4_096

    /**
     * The most characters the name and the value of one environment variable hold together.
     *
     * @since 3.1.0
     */
    public const val MAX_VARIABLE_LENGTH: Int = 131_072

    /**
     * The most bytes a command writes to the standard input of its process.
     *
     * @since 3.1.0
     */
    public const val MAX_INPUT_BYTES: Int = 64 * 1_024 * 1_024

    /**
     * The highest output limit of a command: the most bytes [ProcessLauncher.run] keeps of the standard output and
     * the standard error of a process together.
     *
     * @since 3.1.0
     */
    public const val MAX_OUTPUT_LIMIT: Int = 256 * 1_024 * 1_024

    /**
     * The longest timeout of a command.
     *
     * @since 3.1.0
     */
    public val MAX_TIMEOUT: Duration = 24.hours

    /**
     * The longest a launcher waits for a process to end after it asked it to before it kills it.
     *
     * @since 3.1.0
     */
    public val MAX_TERMINATION_GRACE: Duration = 1.minutes
}
