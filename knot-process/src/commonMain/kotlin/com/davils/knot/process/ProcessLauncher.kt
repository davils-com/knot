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

import kotlin.time.Duration

/**
 * Starts the processes of commands.
 *
 * [processLauncher] creates the launcher of the platform; the `ScriptedLauncher` of `knot-testing` stands in for it in
 * tests. Implementations are thread-safe.
 *
 * A call that is cancelled while its process starts ends the process before the cancellation is passed on, so no
 * process is left without somebody who holds it.
 *
 * @since 4.0.0
 */
public interface ProcessLauncher {
    /**
     * Runs [command] to its end and returns what its process wrote.
     *
     * The output and the error are kept up to the output limit of the command together; a process that writes more is
     * ended and reported as [ProcessResult.OutputExceeded]. Cancelling the caller ends the process and its
     * descendants before the cancellation is passed on.
     *
     * @param command the command.
     * @return how the process ended, or why it did not start.
     * @since 4.0.0
     */
    public suspend fun run(command: Command): ProcessResult

    /**
     * Starts [command] and returns at once, so that its output can be read while the process runs.
     *
     * The process runs in the scope of the launcher until it ends, its timeout passes or [RunningProcess.terminate]
     * ends it. A process that cannot start is returned as well: its output is empty and
     * [RunningProcess.await] returns [ProcessResult.NotStarted].
     *
     * @param command the command.
     * @return the process.
     * @since 4.0.0
     */
    public suspend fun start(command: Command): RunningProcess

    /**
     * Starts [command] and keeps its standard input open, so that the caller can talk with the process while it runs.
     *
     * The input of the command, if it has one, is written first. The process runs in the scope of the launcher until
     * it ends, its [lifetime] passes or [RunningProcess.terminate] ends it. The timeout of the command does not apply:
     * it bounds a command that does one thing, while a process that is talked with lives as long as the conversation.
     * As with [start], the output limit does not apply either, what is not read holds the process back, and a process
     * that cannot start is returned as well.
     *
     * An implementation outside of Knot that does not support it throws an [UnsupportedOperationException].
     *
     * @param command the command.
     * @param lifetime how long the process may run before it is ended, counted from its start; without a bound by
     * default.
     * @return the process.
     * @throws IllegalArgumentException if [lifetime] is not above zero.
     * @throws UnsupportedOperationException if the launcher does not support it.
     * @since 4.1.0
     */
    public suspend fun open(command: Command, lifetime: Duration = Duration.INFINITE): InteractiveProcess =
        throw UnsupportedOperationException("This launcher does not keep the input of a process open")
}
