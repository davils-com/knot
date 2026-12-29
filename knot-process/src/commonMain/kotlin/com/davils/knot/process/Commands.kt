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

/**
 * Declares the command that a [ProcessLauncher] runs.
 *
 * ```kotlin
 * val status = command("git") {
 *     arguments("status", "--porcelain=v2", "-z")
 *     workingDirectory = "/srv/repository"
 *     environment = environment(Environment.SYSTEM) { filter { include("PATH", "HOME") } }
 *     timeout = 30.seconds
 * }
 * ```
 *
 * A command never runs through a shell: [executable] is started directly and every argument reaches the process as
 * it is, so no argument is ever split, expanded or interpreted. A bare name, such as `git`, is looked up on the
 * absolute directories of the `PATH` of the environment of the command, never in the working directory.
 *
 * @param executable a bare name, such as `git`, or an absolute path, such as `/usr/bin/git`.
 * @param block declares the arguments, the working directory, the environment, the input and the bounds.
 * @return the command.
 * @throws com.davils.kore.core.validation.report.ValidationException if the declaration breaks a rule; the report lists
 * every problem with the codes of [ProcessViolationCodes].
 * @since 4.0.0
 */
public fun command(executable: String, block: CommandBuilder.() -> Unit = {}): Command {
    val builder = CommandBuilder(executable)
    builder.block()
    return builder.build()
}
