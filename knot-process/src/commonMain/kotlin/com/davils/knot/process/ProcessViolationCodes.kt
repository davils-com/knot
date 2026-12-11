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

import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes that the validation of a launcher and of a command report.
 *
 * Every code is a stable name in the `knot.process` namespace.
 *
 * @since 3.1.0
 */
public object ProcessViolationCodes {
    /**
     * The name of a launcher breaks the rules of a name, see [ProcessLimits.MAX_NAME_LENGTH].
     *
     * @since 3.1.0
     */
    public val INVALID_NAME: ViolationCode = ViolationCode("knot.process.invalid-name")

    /**
     * The termination grace of a launcher is not above zero or longer than [ProcessLimits.MAX_TERMINATION_GRACE].
     *
     * @since 3.1.0
     */
    public val INVALID_TERMINATION_GRACE: ViolationCode = ViolationCode("knot.process.invalid-termination-grace")

    /**
     * The executable of a command is empty, too long, holds a NUL character, or is neither a bare name nor an
     * absolute path.
     *
     * @since 3.1.0
     */
    public val INVALID_EXECUTABLE: ViolationCode = ViolationCode("knot.process.invalid-executable")

    /**
     * An argument of a command holds a NUL character or is longer than [ProcessLimits.MAX_ARGUMENT_LENGTH].
     *
     * @since 3.1.0
     */
    public val INVALID_ARGUMENT: ViolationCode = ViolationCode("knot.process.invalid-argument")

    /**
     * A command passes more than [ProcessLimits.MAX_ARGUMENTS] arguments.
     *
     * @since 3.1.0
     */
    public val TOO_MANY_ARGUMENTS: ViolationCode = ViolationCode("knot.process.too-many-arguments")

    /**
     * The arguments of a command hold more than [ProcessLimits.MAX_COMMAND_LENGTH] characters together.
     *
     * @since 3.1.0
     */
    public val COMMAND_TOO_LONG: ViolationCode = ViolationCode("knot.process.command-too-long")

    /**
     * The working directory of a command is empty, too long or holds a NUL character.
     *
     * @since 3.1.0
     */
    public val INVALID_WORKING_DIRECTORY: ViolationCode = ViolationCode("knot.process.invalid-working-directory")

    /**
     * The timeout of a command is not above zero or longer than [ProcessLimits.MAX_TIMEOUT].
     *
     * @since 3.1.0
     */
    public val INVALID_TIMEOUT: ViolationCode = ViolationCode("knot.process.invalid-timeout")

    /**
     * The output limit of a command lies outside 1 to [ProcessLimits.MAX_OUTPUT_LIMIT].
     *
     * @since 3.1.0
     */
    public val INVALID_OUTPUT_LIMIT: ViolationCode = ViolationCode("knot.process.invalid-output-limit")

    /**
     * The input of a command holds more than [ProcessLimits.MAX_INPUT_BYTES] bytes.
     *
     * @since 3.1.0
     */
    public val INPUT_TOO_LARGE: ViolationCode = ViolationCode("knot.process.input-too-large")
}
