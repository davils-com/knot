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

@file:OptIn(DavilsInternal::class)

package com.davils.knot.process

import com.davils.knot.environment.Environment
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

private const val EXECUTABLE_MESSAGE: String = "must be a bare name or an absolute path of 1 to " +
    "${ProcessLimits.MAX_PATH_LENGTH} characters without NUL"
private const val ARGUMENT_MESSAGE: String =
    "must hold no NUL and be at most ${ProcessLimits.MAX_ARGUMENT_LENGTH} characters long"
private const val TOO_MANY_ARGUMENTS_MESSAGE: String =
    "must not hold more than ${ProcessLimits.MAX_ARGUMENTS} arguments"
private const val COMMAND_LENGTH_MESSAGE: String =
    "must not hold more than ${ProcessLimits.MAX_COMMAND_LENGTH} characters together"
private const val DIRECTORY_MESSAGE: String =
    "must be 1 to ${ProcessLimits.MAX_PATH_LENGTH} characters without NUL"
private const val TIMEOUT_MESSAGE: String = "must be above zero and at most 24 hours"
private const val OUTPUT_LIMIT_MESSAGE: String = "must lie between 1 and ${ProcessLimits.MAX_OUTPUT_LIMIT}"
private const val INPUT_MESSAGE: String = "must not hold more than ${ProcessLimits.MAX_INPUT_BYTES} bytes"

/**
 * A command, as [command] built and checked it: what a [ProcessLauncher] starts and how it bounds it.
 *
 * A command is immutable and can be run any number of times. Its [toString] shows the program and the number of
 * arguments, never the arguments themselves, which may hold secrets.
 *
 * @since 3.1.0
 */
public class Command internal constructor(executable: String, builder: CommandBuilder) : Validatable {
    /**
     * The executable: a bare name or an absolute path.
     *
     * @since 3.1.0
     */
    public val executable: String = executable

    /**
     * The file name of [executable], such as `git` for `/usr/bin/git`, which events carry.
     *
     * @since 3.1.0
     */
    public val program: String = programOf(executable)

    /**
     * See [CommandBuilder.argument].
     *
     * @since 3.1.0
     */
    public val arguments: List<String> = builder.arguments.immutableList()

    /**
     * See [CommandBuilder.workingDirectory].
     *
     * @since 3.1.0
     */
    public val workingDirectory: String? = builder.workingDirectory

    /**
     * See [CommandBuilder.environment].
     *
     * @since 3.1.0
     */
    public val environment: Environment = builder.environment

    /**
     * See [CommandBuilder.input].
     *
     * @since 3.1.0
     */
    public val input: ByteString? = builder.input

    /**
     * See [CommandBuilder.timeout].
     *
     * @since 3.1.0
     */
    public val timeout: Duration = builder.timeout

    /**
     * See [CommandBuilder.outputLimit].
     *
     * @since 3.1.0
     */
    public val outputLimit: Int = builder.outputLimit

    private val hasTooManyArguments: Boolean = builder.hasTooManyArguments

    private val fields: List<Any?>
        get() = listOf(executable, arguments, workingDirectory, environment, input, timeout, outputLimit)

    /**
     * Checks the executable, the arguments, the working directory, the timeout, the output limit and the input.
     *
     * @since 3.1.0
     */
    override fun ValidationScope.validate() {
        if (!isValidExecutable(executable)) {
            fail(::executable, EXECUTABLE_MESSAGE, ProcessViolationCodes.INVALID_EXECUTABLE)
        }
        checkArguments()
        val directory = workingDirectory
        if (directory != null && !isValidPath(directory)) {
            fail(::workingDirectory, DIRECTORY_MESSAGE, ProcessViolationCodes.INVALID_WORKING_DIRECTORY)
        }
        if (!timeout.isPositive() || timeout > ProcessLimits.MAX_TIMEOUT) {
            fail(::timeout, TIMEOUT_MESSAGE, ProcessViolationCodes.INVALID_TIMEOUT)
        }
        if (outputLimit !in 1..ProcessLimits.MAX_OUTPUT_LIMIT) {
            fail(::outputLimit, OUTPUT_LIMIT_MESSAGE, ProcessViolationCodes.INVALID_OUTPUT_LIMIT)
        }
        val size = input?.size ?: 0
        if (size > ProcessLimits.MAX_INPUT_BYTES) fail(::input, INPUT_MESSAGE, ProcessViolationCodes.INPUT_TOO_LARGE)
    }

    /**
     * Compares the executable, the arguments, the working directory, the environment, the input and the bounds.
     *
     * @param other the value to compare with.
     * @return whether [other] is an equal command.
     * @since 3.1.0
     */
    override fun equals(other: Any?): Boolean = other is Command && fields == other.fields

    /**
     * Returns the hash of the values [equals] compares.
     *
     * @return the hash code.
     * @since 3.1.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Returns the program, escaped, and the number of arguments, but never the arguments.
     *
     * @return the command.
     * @since 3.1.0
     */
    override fun toString(): String =
        "Command(program=${SafeText.quoted(program)}, arguments=${arguments.size}, timeout=$timeout)"

    private fun ValidationScope.checkArguments() {
        if (hasTooManyArguments) {
            fail(::arguments, TOO_MANY_ARGUMENTS_MESSAGE, ProcessViolationCodes.TOO_MANY_ARGUMENTS)
        }
        val invalid = arguments.withIndex().filter { [_, argument] -> !isValidArgument(argument) }
        each(::arguments, invalid.associate { [index, _] -> index.toString() to index }) {
            fail(ARGUMENT_MESSAGE, ProcessViolationCodes.INVALID_ARGUMENT)
        }
        val length = arguments.sumOf { argument -> argument.length.toLong() }
        if (length > ProcessLimits.MAX_COMMAND_LENGTH) {
            fail(::arguments, COMMAND_LENGTH_MESSAGE, ProcessViolationCodes.COMMAND_TOO_LONG)
        }
    }

    private fun isValidArgument(argument: String): Boolean =
        argument.length <= ProcessLimits.MAX_ARGUMENT_LENGTH && !hasNul(argument)
}
